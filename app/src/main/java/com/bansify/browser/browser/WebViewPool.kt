package com.bansify.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SafeBrowsingResponse
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.cancel

/**
 * Keeps live Android WebView instances alive per tab ID so switching tabs, opening Settings,
 * or toggling the Tab Switcher preserves exact scroll position, DOM state, and back/forward history.
 */
class WebViewPool(
    internal val context: Context,
    internal val callbacks: Callbacks
) {

    internal val adBlocker = AdBlocker(context)
    var isTvModeActive: Boolean = false

    init {
        active = this
        ensureWebViewCacheDirs()
        runCatching { CookieManager.getInstance().setAcceptCookie(currentSettings.cookiesEnabled) }
    }

    private fun ensureWebViewCacheDirs() {
        runCatching {
            java.io.File(context.cacheDir, "WebView/Default/HTTP Cache/Code Cache/js").mkdirs()
            java.io.File(context.cacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm").mkdirs()
        }
    }

    fun adBlockerInstance(): AdBlocker = adBlocker

    fun setRemoteDebuggingEnabled(enabled: Boolean) {
        if (lastRemoteDebuggingState == enabled) return
        lastRemoteDebuggingState = enabled
        runCatching {
            WebView.setWebContentsDebuggingEnabled(enabled)
        }
    }

    /**
     * Gives the visible tab the important renderer priority and demotes the rest, so a stack of
     * background tabs is reclaimed by the system before the tab the user is reading.
     */
    fun updateRendererPriorities(activeTabId: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        webViews.forEach { (tabId, webView) ->
            runCatching {
                if (tabId == activeTabId) {
                    webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                } else {
                    webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                }
            }
        }
    }

    /**
     * Pauses WebViews when the activity goes to the background to reduce CPU/battery drain,
     * keeping the active tab's media playback running if [allowBackgroundMedia] is enabled.
     */
    fun onActivityPaused(activeTabId: String?, allowBackgroundMedia: Boolean) {
        webViews.forEach { (tabId, webView) ->
            val keepPlaying = allowBackgroundMedia && tabId == activeTabId
            if (!keepPlaying) {
                runCatching { webView.onPause() }
            }
        }
    }

    /**
     * Resumes WebViews when the activity returns to the foreground.
     */
    fun onActivityResumed(activeTabId: String?) {
        webViews.forEach { (tabId, webView) ->
            if (tabId == activeTabId || webView.parent != null) {
                runCatching { webView.onResume() }
            }
        }
    }

    interface Callbacks {
        fun onPageStarted(tabId: String, url: String)
        fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
        fun onProgressChanged(tabId: String, progress: Int)
        fun onTitleReceived(tabId: String, title: String)
        fun onFaviconReceived(tabId: String, icon: Bitmap?)
        fun onThumbnailCaptured(tabId: String, bitmap: Bitmap)
        fun onDownloadStarted(
            fileName: String,
            url: String,
            mimeType: String,
            sizeBytes: Long,
            localPath: String,
            managerId: Long
        )
        fun onJsDialog(dialog: JsDialogState)
        fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback)
        fun onHideCustomView()
        fun onFileChooserRequested(
            filePathCallback: ValueCallback<Array<Uri>>,
            acceptTypes: Array<String>,
            allowMultiple: Boolean = false
        )
        fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int)
        fun onOpenNewTabRequest(url: String, isIncognito: Boolean)

        /** A site called window.open(): a WebView is already created and loading for this tab id. */
        fun onPopupTabCreated(tabId: String, isIncognito: Boolean, openerTabId: String? = null)

        /** A popup or script called window.close() inside WebView. */
        fun onCloseWindowRequest(tabId: String) {}

        /** Main-frame load failure, including blocked certificate errors. */
        fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean)

        /** The renderer process for this tab died (crash or OOM); the WebView is already gone. */
        fun onRendererGone(tabId: String, didCrash: Boolean)

        /** A site asked for camera/mic/location. Answer through [onResult]. */
        fun onSitePermissionRequest(
            tabId: String,
            origin: String,
            permission: SitePermission,
            onResult: (Boolean) -> Unit
        )

        /** Safe Browsing flagged this page; the caller must answer the response. */
        fun onSafeBrowsingHit(
            tabId: String,
            url: String,
            threatType: Int,
            response: SafeBrowsingResponse
        )

        fun onExternalUrlError(message: String)

        fun onPasswordCaptureSubmitted(
            tabId: String,
            origin: String,
            username: String,
            plainPassword: String
        ) {}

        fun onPasswordFieldDetected(
            tabId: String,
            origin: String,
            hasPasswordField: Boolean
        ) {}

        fun onConsoleMessage(
            tabId: String,
            level: DeveloperModeTools.ConsoleLevel,
            message: String,
            sourceId: String,
            lineNumber: Int
        ) {}

        fun onDevErrorLogged(
            tabId: String,
            type: DeveloperModeTools.DevErrorType,
            url: String,
            code: String,
            description: String,
            isMainFrame: Boolean
        ) {}

        fun onVideoDetected(
            tabId: String,
            videoUrl: String,
            videoTitle: String
        ) {}

        /** Called on main-frame http(s) navigation to hand off to GeckoView when a per-site rule matches. */
        fun onShouldHandoffToGecko(tabId: String, url: String): Boolean = false

        /** Called when settings.askWhereToSaveDownloads is enabled so the user can confirm/rename before downloading. */
        fun onRequestDownloadConfirmation(
            suggestedFileName: String,
            url: String,
            mimeType: String,
            sizeBytes: Long,
            onConfirm: (String) -> Unit,
            onCancel: () -> Unit
        ) {
            onConfirm(suggestedFileName)
        }
    }

    internal val webViews = mutableMapOf<String, WebView>()
    internal val webViewLastUsedMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val hibernatedStates = java.util.concurrent.ConcurrentHashMap<String, Bundle>()
    internal val defaultUserAgents = mutableMapOf<String, String>()
    internal val desktopModeTabs = mutableMapOf<String, Boolean>()
    internal val pendingDesktopOverrides = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    internal val desktopCacheBypassTabs: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val desktopRedirectRewrites = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    internal val tabEngineOverrides = java.util.concurrent.ConcurrentHashMap<String, com.bansify.browser.data.BrowserEngine>()
    internal val activePageHosts = java.util.concurrent.ConcurrentHashMap<String, String>()
    internal val lastUserTouchMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val passwordBridges = java.util.concurrent.ConcurrentHashMap<String, TabPasswordBridge>()
    internal val videoBridges = java.util.concurrent.ConcurrentHashMap<String, TabVideoBridge>()
    internal val incognitoTabIds: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val thumbnailRunnables = java.util.concurrent.ConcurrentHashMap<String, Runnable>()
    internal val poolScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )
    private var lastRemoteDebuggingState: Boolean = false

    fun resolveEffectiveEngine(
        tabId: String,
        settings: BrowserSettings = currentSettings
    ): com.bansify.browser.data.BrowserEngine {
        return tabEngineOverrides[tabId] ?: settings.browserEngine
    }

    /** Hosts & origins an incognito WebView tab visited, plus pre-existing cookie names for safe cleanup. */
    internal val incognitoHosts: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val incognitoOrigins: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    internal val incognitoBaselineCookieNames = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()
    internal var popupCounter = 0
    internal var currentSettings: BrowserSettings = BrowserSettings()

    /** Hosts the user allowed ads on; kept in sync by the UI so interception stays synchronous. */
    @Volatile
    var adBlockAllowlistHosts: Set<String> = emptySet()

    var adsAllowedFor: (String) -> Boolean = { host ->
        AdBlocker.matchHost(host, adBlockAllowlistHosts)
    }

    companion object {
        /** Maximum live WebView instances kept in RAM simultaneously before oldest background tabs hibernate. */
        internal const val MAX_LIVE_WEBVIEWS = 5
        /** Safe Binder budget for onSaveInstanceState so many tabs never trigger TransactionTooLargeException. */
        private const val MAX_SAVED_STATE_BYTES = 220 * 1024
        private const val MAX_SAVED_STATE_TABS = 3

        /** Live pool for the process, so the activity can save WebView state on rotation/kill. */
        @Volatile
        var active: WebViewPool? = null
            private set

        /** State handed back by the activity after a configuration change or process restore. */
        @Volatile
        var pendingState: Bundle? = null

        /** Fallback only; the real desktop UA is derived from the device UA (see UserAgentUtils). */
        internal const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        internal fun sanitizeDownloadFileName(raw: String): String {
            val cleaned = raw
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
                .trim()
                .trim('.')
            return cleaned.ifBlank { "download_${System.currentTimeMillis()}.bin" }
        }
    }

    fun getOrCreateWebView(tab: BrowserTab, settings: BrowserSettings): WebView {
        currentSettings = settings
        setRemoteDebuggingEnabled(settings.isRemoteDebuggingActive)
        webViewLastUsedMs[tab.id] = System.currentTimeMillis()
        if (tab.isIncognito) {
            incognitoTabIds.add(tab.id)
        }
        val existing = webViews[tab.id]
        if (existing != null) {
            applySettingsToWebView(existing, tab, settings)
            return existing
        }

        trimBackgroundWebViews(activeTabId = tab.id)

        val webView = createWebView(tab, settings)
        webViews[tab.id] = webView
        val hibernated = hibernatedStates.remove(tab.id)
        if (hibernated != null) {
            val restored = runCatching { webView.restoreState(hibernated) }.getOrNull()
            if (restored == null && !tab.isNewTab) {
                loadUrl(tab.id, tab.url, settings)
            }
        } else if (!tab.isNewTab) {
            loadUrl(tab.id, tab.url, settings)
        }
        return webView
    }

    private fun trimBackgroundWebViews(activeTabId: String?) {
        if (webViews.size < MAX_LIVE_WEBVIEWS) return
        val candidates = webViews.keys
            .filter { it != activeTabId }
            .sortedBy { webViewLastUsedMs[it] ?: 0L }
        val toHibernateCount = (webViews.size - MAX_LIVE_WEBVIEWS + 1).coerceAtLeast(1)
        candidates.take(toHibernateCount).forEach { bgTabId ->
            hibernateTabWebView(bgTabId)
        }
    }

    private fun hibernateTabWebView(tabId: String) {
        val wv = webViews.remove(tabId) ?: return
        thumbnailRunnables.remove(tabId)?.let { wv.removeCallbacks(it) }
        passwordBridges.remove(tabId)
        videoBridges.remove(tabId)
        runCatching {
            val state = Bundle()
            wv.saveState(state)
            if (!state.isEmpty) {
                hibernatedStates[tabId] = state
            }
        }
        runCatching {
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.onPause()
            wv.removeAllViews()
            wv.destroy()
        }
    }

    fun getWebViewIfExists(tabId: String): WebView? = webViews[tabId]

    fun updateSettingsForAll(tabs: List<BrowserTab>, settings: BrowserSettings) {
        currentSettings = settings
        setRemoteDebuggingEnabled(settings.isRemoteDebuggingActive)
        val tabMap = tabs.associateBy { it.id }
        webViews.forEach { (id, wv) ->
            val tab = tabMap[id]
            if (tab != null) {
                applySettingsToWebView(wv, tab, settings)
            }
        }
    }

    fun setPageZoomPercent(tabId: String, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(50, 200)
        webViews[tabId]?.settings?.textZoom = clamped
    }

    fun loadUrl(
        tabId: String,
        url: String,
        settings: BrowserSettings = currentSettings,
        bypassCache: Boolean = false
    ) {
        val webView = webViews[tabId] ?: return
        if (url == BrowserTab.NEW_TAB_URL || url.isBlank()) {
            webView.stopLoading()
            return
        }
        val activeEngine = resolveEffectiveEngine(tabId, settings)
        if (GeckoEngineController.isGeckoDiagnosticUrl(url)) {
            val html = GeckoEngineController.buildAboutGeckoHtml(activeEngine, settings)
            webView.loadDataWithBaseURL(
                GeckoEngineController.ABOUT_GECKO_URL,
                html,
                "text/html",
                "utf-8",
                GeckoEngineController.ABOUT_GECKO_URL
            )
            return
        }
        val headers = mutableMapOf<String, String>()
        if (settings.doNotTrackEnabled) {
            headers["DNT"] = "1"
        }
        if (activeEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
            headers.putAll(GeckoEngineController.buildGeckoRequestHeaders(settings))
        }
        if (bypassCache) {
            desktopCacheBypassTabs.add(tabId)
            if (webView.settings.cacheMode != WebSettings.LOAD_NO_CACHE) {
                webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            }
            headers["Cache-Control"] = "no-cache"
            headers["Pragma"] = "no-cache"
        }
        val langTag = when {
            settings.preferredLanguage.startsWith("Hindi") -> "hi-IN,hi;q=0.9,en;q=0.8"
            settings.preferredLanguage.startsWith("Marathi") -> "mr-IN,mr;q=0.9,en;q=0.8"
            settings.preferredLanguage.startsWith("Spanish") -> "es-ES,es;q=0.9,en;q=0.8"
            settings.preferredLanguage.startsWith("French") -> "fr-FR,fr;q=0.9,en;q=0.8"
            settings.preferredLanguage.startsWith("German") -> "de-DE,de;q=0.9,en;q=0.8"
            settings.preferredLanguage.startsWith("Japanese") -> "ja-JP,ja;q=0.9,en;q=0.8"
            else -> "en-US,en;q=0.9"
        }
        headers["Accept-Language"] = langTag
        runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { host ->
            activePageHosts[tabId] = host.lowercase()
        }
        ExitDataCleaner.whenWebViewReady {
            val proceedLoad = {
                if (webViews[tabId] === webView) {
                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(settings.cookiesEnabled)
                        val allowThirdParty = when {
                            !settings.cookiesEnabled -> false
                            settings.thirdPartyCookiePolicy == com.bansify.browser.data.ThirdPartyCookiePolicy.BLOCK_ALL -> false
                            settings.thirdPartyCookiePolicy == com.bansify.browser.data.ThirdPartyCookiePolicy.BLOCK_INCOGNITO &&
                                incognitoTabIds.contains(tabId) -> false
                            else -> true
                        }
                        cm.setAcceptThirdPartyCookies(webView, allowThirdParty)
                    }
                    runCatching { webView.loadUrl(url, headers) }
                }
            }
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.whenEngineReady(
                    com.bansify.browser.data.BrowserEngine.WEBVIEW,
                    proceedLoad
                )
            } else {
                proceedLoad()
            }
        }
    }

    fun reload(tabId: String) {
        BansifyFeedback.event(SoundEvent.PULL_REFRESH)
        webViews[tabId]?.reload()
    }

    fun stopLoading(tabId: String) {
        webViews[tabId]?.stopLoading()
    }

    fun goBack(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoForward()) {
            wv.goForward()
            true
        } else {
            false
        }
    }

    fun setDesktopSite(tab: BrowserTab, enabled: Boolean) {
        pendingDesktopOverrides[tab.id] = enabled
        desktopModeTabs[tab.id] = enabled
        desktopRedirectRewrites.remove(tab.id)
        val wv = webViews[tab.id] ?: return
        val updatedTab = tab.copy(
            isDesktopSite = enabled,
            userAgentPreset = UserAgentPreset.DEFAULT
        )
        applySettingsToWebView(wv, updatedTab, currentSettings)
        wv.setInitialScale(0)
        if (!tab.isNewTab) {
            val currentUrl = wv.url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: tab.url
            val targetUrl = if (enabled) {
                rewriteMobileHostToDesktop(currentUrl)
            } else {
                currentUrl
            }
            if (targetUrl.isNotBlank() && targetUrl != BrowserTab.NEW_TAB_URL) {
                loadUrl(tab.id, targetUrl, currentSettings, bypassCache = true)
            } else {
                desktopCacheBypassTabs.add(tab.id)
                if (wv.settings.cacheMode != WebSettings.LOAD_NO_CACHE) {
                    wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                }
                wv.reload()
            }
        }
    }

    fun getDeviceDefaultUserAgent(tabId: String): String {
        defaultUserAgents[tabId]?.takeIf { it.isNotBlank() }?.let { return it }
        val existingWv = webViews[tabId]
        if (existingWv != null) {
            val normalized = UserAgentUtils.normalize(existingWv.settings.userAgentString)
            defaultUserAgents[tabId] = normalized
            return normalized
        }
        val raw = runCatching {
            WebSettings.getDefaultUserAgent(context)
        }.getOrDefault(UserAgentUtils.FALLBACK_CHROME_ANDROID_UA)
        return UserAgentUtils.normalize(raw)
    }

    fun getEffectiveUserAgent(tab: BrowserTab, settings: BrowserSettings = currentSettings): String {
        webViews[tab.id]?.settings?.userAgentString?.takeIf { it.isNotBlank() }?.let { return it }
        val deviceUa = getDeviceDefaultUserAgent(tab.id)
        return if (tab.userAgentPreset != UserAgentPreset.DEFAULT) {
            UserAgentUtils.resolvePreset(tab.userAgentPreset, deviceUa, tab.customUserAgent)
        } else {
            val wantDesktop = tab.isDesktopSite
            if (tab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                GeckoEngineController.buildGeckoUserAgent(isDesktop = wantDesktop)
            } else if (wantDesktop) {
                UserAgentUtils.toDesktop(deviceUa).takeIf { it != deviceUa } ?: DESKTOP_USER_AGENT
            } else {
                deviceUa
            }
        }
    }

    /**
     * Immediately reconfigures all live tabs when the user switches between Android WebView (Blink)
     * and Mozilla GeckoView (Quantum), updating User-Agent, ETP, Total Cookie Protection, and the
     * runtime DOM bridge, and optionally reloading the active webpage.
     */
    fun applyEngineChange(
        tabs: List<BrowserTab>,
        settings: BrowserSettings,
        reloadTabId: String? = null
    ) {
        updateSettingsForAll(tabs, settings)
        val tabMap = tabs.associateBy { it.id }
        webViews.forEach { (id, wv) ->
            val tab = tabMap[id] ?: return@forEach
            val isDesktop = desktopModeTabs[id] == true
            if (settings.javascriptEnabled) {
                wv.evaluateJavascript(
                    GeckoEngineController.buildEngineDomBridgeJs(
                        engine = tab.effectiveEngine(settings),
                        isDesktop = isDesktop,
                        resistFingerprinting = settings.geckoResistFingerprinting
                    ),
                    null
                )
            }
            if (id == reloadTabId && !tab.isNewTab) {
                wv.reload()
            }
        }
    }

    /**
     * Immediately applies the active tab's User-Agent preset or custom UA to its live WebView
     * without prompting for or forcing a page reload, reusing [defaultUserAgents] and [applySettingsToWebView].
     */
    fun applyUserAgentForTab(tab: BrowserTab, settings: BrowserSettings = currentSettings) {
        currentSettings = settings
        val wv = webViews[tab.id] ?: return
        applySettingsToWebView(wv, tab, settings)
    }

    fun findInPage(tabId: String, query: String) {
        val wv = webViews[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
            callbacks.onFindResults(0, 0)
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        webViews[tabId]?.findNext(forward)
    }

    fun clearFindMatches(tabId: String) {
        webViews[tabId]?.clearMatches()
    }

    fun fillAddressInTab(tabId: String, address: com.bansify.browser.data.SavedAddress, onResult: (Int) -> Unit = {}) {
        val wv = webViews[tabId] ?: run {
            onResult(0)
            return
        }
        wv.evaluateJavascript(com.bansify.browser.data.SavedAddressStore.buildAutofillJs(address)) { raw ->
            val count = raw?.trim()?.toIntOrNull() ?: 0
            onResult(count)
        }
    }

    fun captureThumbnail(tabId: String) {
        val wv = webViews[tabId] ?: return
        if (wv.width <= 0 || wv.height <= 0) return
        try {
            val scale = (440f / wv.width.toFloat()).coerceIn(0.24f, 0.55f)
            val targetW = (wv.width * scale).toInt().coerceAtLeast(1)
            val targetH = (wv.height * scale).toInt()
                .coerceAtLeast(1)
                .coerceAtMost((targetW * 1.5f).toInt().coerceAtLeast(1))
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            callbacks.onThumbnailCaptured(tabId, bitmap)
        } catch (_: Exception) {
            // Skip thumbnail if WebView is not currently laid out
        }
    }

    fun clearAllCaches() {
        // WebView.clearCache(true) clears the application-wide cache directory; calling it
        // once avoids concurrent directory deletion races in Chromium's Simple Cache Backend.
        webViews.values.firstOrNull()?.clearCache(true)
        ensureWebViewCacheDirs()
    }

    fun clearAllHistories() {
        webViews.values.forEach { wv ->
            runCatching { wv.clearHistory() }
        }
    }

    fun destroyTab(tabId: String) {
        if (incognitoTabIds.remove(tabId)) {
            webViews[tabId]?.let { incWv ->
                runCatching {
                    incWv.clearCache(false)
                    incWv.clearFormData()
                    incWv.clearHistory()
                }
            }
        }
        defaultUserAgents.remove(tabId)
        desktopModeTabs.remove(tabId)
        pendingDesktopOverrides.remove(tabId)
        desktopCacheBypassTabs.remove(tabId)
        desktopRedirectRewrites.remove(tabId)
        tabEngineOverrides.remove(tabId)
        activePageHosts.remove(tabId)
        lastUserTouchMs.remove(tabId)
        passwordBridges.remove(tabId)
        videoBridges.remove(tabId)
        webViewLastUsedMs.remove(tabId)
        hibernatedStates.remove(tabId)
        val wv = webViews.remove(tabId) ?: return
        thumbnailRunnables.remove(tabId)?.let { wv.removeCallbacks(it) }
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.clearHistory()
        wv.removeAllViews()
        wv.destroy()
    }

    fun destroyAll() {
        runCatching { poolScope.cancel() }
        webViews.keys.toList().forEach { destroyTab(it) }
        hibernatedStates.clear()
        webViewLastUsedMs.clear()
        lastUserTouchMs.clear()
        incognitoTabIds.clear()
        thumbnailRunnables.clear()
        if (active === this) active = null
    }

    /**
     * Writes a strictly size-bounded subset of live non-incognito WebView states into [outState]
     * (prioritizing [activeTabId] and up to [MAX_SAVED_STATE_TABS] most-recently-used tabs, capped
     * at [MAX_SAVED_STATE_BYTES]) so backgrounding with many tabs never throws
     * `TransactionTooLargeException`. Remaining tabs cleanly reload from Room/DataStore URLs.
     */
    fun saveStateTo(outState: Bundle, activeTabId: String? = null) {
        val candidates = webViews.entries
            .filter { (tabId, _) -> tabId !in incognitoTabIds }
            .sortedByDescending { (tabId, _) ->
                if (tabId == activeTabId) Long.MAX_VALUE else (webViewLastUsedMs[tabId] ?: 0L)
            }
            .take(MAX_SAVED_STATE_TABS)

        var totalBytes = 0
        for ((tabId, webView) in candidates) {
            runCatching {
                val state = Bundle()
                webView.saveState(state)
                if (state.isEmpty) return@runCatching
                val parcel = android.os.Parcel.obtain()
                val sizeBytes = try {
                    parcel.writeBundle(state)
                    parcel.dataSize()
                } finally {
                    parcel.recycle()
                }
                if (totalBytes + sizeBytes <= MAX_SAVED_STATE_BYTES) {
                    outState.putBundle("wv_state_$tabId", state)
                    totalBytes += sizeBytes
                }
            }
        }
    }

    internal fun recordIncognitoNavigation(url: String) {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val host = parsed.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return
        val scheme = parsed.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: "https"
        incognitoHosts.add(host)
        incognitoOrigins.add("$scheme://$host")
        if (!incognitoBaselineCookieNames.containsKey(host)) {
            val cm = CookieManager.getInstance()
            val existingNames = buildSet {
                listOf("https://$host/", "http://$host/").forEach { probe ->
                    cm.getCookie(probe).orEmpty().split(';').forEach { pair ->
                        val name = pair.substringBefore('=', "").trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }
            }
            incognitoBaselineCookieNames.putIfAbsent(host, existingNames)
        }
    }

    /**
     * Called when the last incognito tab closes.
     *
     * Incognito tabs default to GeckoView private mode (isolated in-memory cookie jar). When
     * WebView fallback was used, wipes WebStorage (localStorage/IndexedDB) and cookies for
     * visited incognito hosts, while preserving pre-existing cookies of hosts still open in
     * active normal tabs (deleting only cookies newly added during the incognito session).
     */
    fun clearIncognitoData(activeNormalHosts: Set<String> = emptySet()) {
        val protectedHosts = buildSet {
            addAll(activeNormalHosts.map { it.lowercase() })
            activePageHosts.forEach { (tabId, host) ->
                if (tabId !in incognitoTabIds && host.isNotBlank()) {
                    add(host.lowercase())
                }
            }
        }
        val cookieManager = CookieManager.getInstance()
        val hosts = incognitoHosts.toList()
        val origins = incognitoOrigins.toList()
        val baselines = HashMap(incognitoBaselineCookieNames)
        incognitoHosts.clear()
        incognitoOrigins.clear()
        incognitoBaselineCookieNames.clear()

        hosts.forEach { host ->
            val lowerHost = host.lowercase()
            val isProtectedByNormalTab = protectedHosts.any { normal ->
                normal == lowerHost || normal.endsWith(".$lowerHost") || lowerHost.endsWith(".$normal")
            }
            val baselineNames = baselines[lowerHost].orEmpty()
            listOf("https://$host/", "http://$host/").forEach { url ->
                val cookies = cookieManager.getCookie(url).orEmpty()
                if (cookies.isBlank()) return@forEach
                cookies.split(';').forEach { pair ->
                    val name = pair.substringBefore('=', "").trim()
                    if (name.isEmpty()) return@forEach
                    if (isProtectedByNormalTab && name in baselineNames) return@forEach
                    cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/")
                    cookieManager.setCookie(url, "$name=; Max-Age=0; Path=/; Secure")
                    cookieManager.setCookie(url, "$name=; Max-Age=0; Domain=$host; Path=/")
                    cookieManager.setCookie(url, "$name=; Max-Age=0; Domain=.$host; Path=/")
                }
            }
        }
        cookieManager.flush()

        val webStorage = runCatching { android.webkit.WebStorage.getInstance() }.getOrNull()
        if (webStorage != null) {
            origins.forEach { origin ->
                val host = runCatching { Uri.parse(origin).host?.lowercase() }.getOrNull().orEmpty()
                val isProtectedByNormalTab = host.isNotBlank() && protectedHosts.any { normal ->
                    normal == host || normal.endsWith(".$host") || host.endsWith(".$normal")
                }
                if (!isProtectedByNormalTab) {
                    runCatching { webStorage.deleteOrigin(origin) }
                }
            }
        }
        runCatching {
            android.webkit.WebViewDatabase.getInstance(context).apply {
                clearFormData()
                clearHttpAuthUsernamePassword()
            }
        }

        val remainingIncognitoIds = incognitoTabIds.toList()
        incognitoTabIds.clear()
        remainingIncognitoIds.forEach { tabId ->
            hibernatedStates.remove(tabId)
            webViews[tabId]?.let { incWv ->
                runCatching {
                    incWv.clearCache(false)
                    incWv.clearFormData()
                    incWv.clearHistory()
                }
            }
        }
    }
}
