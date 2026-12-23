package com.bansify.browser.browser.gecko.session

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.ThumbnailStore
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.browser.gecko.computeThumbnailCropPlan
import com.bansify.browser.browser.gecko.pickDominantBottomEdgeColor
import com.bansify.browser.browser.rewriteMobileHostToDesktop
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

/**
 * Handles navigation commands, find-in-page, desktop/UA switching, page zoom, force-dark sync,
 * settings re-application, and thumbnail capture on live [ManagedGeckoSession] instances.
 */
internal class GeckoSessionDisplayControls(
    private val tag: String,
    private val managedSessions: ConcurrentHashMap<String, ManagedGeckoSession>,
    private val appContextProvider: () -> Context?,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings,
    private val updateLatestSettings: (BrowserSettings) -> Unit,
    private val runOnMainThread: (() -> Unit) -> Unit,
    private val rebindSessionToView: (GeckoView, ManagedGeckoSession, Int?) -> Unit
) {
    @Volatile
    private var lastSyncedZoomPercent: Int = 100

    @Volatile
    private var lastDarkSyncSignature: String = ""

    fun loadUrl(tabId: String, url: String, settings: BrowserSettings? = null) {
        if (settings != null) updateLatestSettings(settings)
        val managed = managedSessions[tabId] ?: return
        if (managed.isDestroyed) return
        if (url.isBlank() || url == BrowserTab.NEW_TAB_URL) {
            if (managed.session.isOpen) {
                runCatching { managed.session.stop() }
            }
            return
        }
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
            if (!managed.session.isOpen && rt != null) {
                managed.session.open(rt)
                managed.attachedView?.let { rebindSessionToView(it, managed, null) }
            }
            managed.needsRecovery = false
            managed.isUserStopped = false
            if (GeckoEngineController.isGeckoDiagnosticUrl(url)) {
                managed._url.value = GeckoEngineController.ABOUT_GECKO_URL
                managed._title.value = "about:gecko"
                managed.committedLocationUrl = GeckoEngineController.ABOUT_GECKO_URL
                managed.hasCommittedDocument = true
                SessionSecurityAndPolicy.clearVerifiedSecurity(managed, GeckoEngineController.ABOUT_GECKO_URL)
                val html = GeckoEngineController.buildAboutGeckoHtml(
                    settings = settings ?: BrowserSettings()
                )
                val encoded = Base64.encodeToString(
                    html.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
                managed.session.loadUri("data:text/html;charset=utf-8;base64,$encoded")
                return
            }
            if (settings != null) {
                managed.session.settings.useTrackingProtection =
                    GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                        url = url,
                        isIncognito = managed.isIncognito,
                        settings = settings
                    )
            }
            val now = System.currentTimeMillis()
            if (managed.lastLoadRequestUrl == url &&
                (now - managed.lastLoadRequestTimeMs) < 900L &&
                managed._isLoading.value &&
                managed.session.isOpen
            ) {
                return
            }
            managed.lastLoadRequestUrl = url
            managed.lastLoadRequestTimeMs = now
            managed._url.value = url
            managed._isLoading.value = true
            SessionSecurityAndPolicy.clearVerifiedSecurity(managed, url)
            GeckoRuntimeProvider.whenClearComplete {
                runOnMainThread {
                    if (!managed.isDestroyed && managed.session.isOpen) {
                        runCatching { managed.session.loadUri(url) }
                    }
                }
            }
        }.onFailure { t ->
            Log.e(tag, "loadUrl failed for tab=$tabId url=$url", t)
        }
    }

    fun reloadOpenNonIncognitoSessions() {
        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            if (!managed.isIncognito &&
                currentUrl.isNotBlank() &&
                currentUrl != BrowserTab.NEW_TAB_URL &&
                !GeckoEngineController.isGeckoDiagnosticUrl(currentUrl)
            ) {
                runCatching { managed.session.reload() }
            }
        }
    }

    fun findInPage(tabId: String, query: String) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            if (query.isBlank()) {
                session.finder.clear()
                callbacksProvider()?.onFindResults(0, 0)
            } else {
                session.finder.find(query, 0).accept(
                    { res -> callbacksProvider()?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
                    { _ -> }
                )
            }
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            val flag = if (forward) 0 else GeckoSession.FINDER_FIND_BACKWARDS
            session.finder.find(null, flag).accept(
                { res -> callbacksProvider()?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
                { _ -> }
            )
        }
    }

    fun clearFindMatches(tabId: String) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            session.finder.clear()
            callbacksProvider()?.onFindResults(0, 0)
        }
    }

    fun goBack(tabId: String): Boolean {
        val managed = managedSessions[tabId] ?: return false
        if (!managed._canGoBack.value) return false
        runCatching { managed.session.goBack() }
        return true
    }

    fun goForward(tabId: String): Boolean {
        val managed = managedSessions[tabId] ?: return false
        if (!managed._canGoForward.value) return false
        runCatching { managed.session.goForward() }
        return true
    }

    fun reload(tabId: String, fallbackUrl: String? = null, bypassCache: Boolean = false) {
        val managed = managedSessions[tabId]
        val stateUrl = SessionSecurityAndPolicy.resolveRestorableUrlFromState(managed?.lastSavedSessionState)
        val candidateUrl = listOf(managed?._url?.value, fallbackUrl, stateUrl)
            .firstOrNull { !SessionSecurityAndPolicy.isTransientBlankUrl(it.orEmpty()) }
            .orEmpty()

        if (managed == null || managed.isDestroyed) {
            if (candidateUrl.isNotBlank()) {
                callbacksProvider()?.onRequestSessionRecoveryLoad(tabId, candidateUrl)
            }
            return
        }

        managed.lastLoadRequestTimeMs = 0L
        managed.lastLoadRequestUrl = ""
        managed.isUserStopped = false
        SessionSecurityAndPolicy.clearVerifiedSecurity(managed, candidateUrl.ifBlank { null })
        if (candidateUrl.isNotBlank()) {
            callbacksProvider()?.onSecurityChanged(tabId, managed._isSecure.value)
        }

        runOnMainThread {
            if (managed.isDestroyed) return@runOnMainThread
            if (!managed.session.isOpen) {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextProvider()?.let { GeckoRuntimeProvider.get(it, latestSettingsProvider()) }
                if (rt != null) {
                    val reopened = runCatching {
                        managed.session.open(rt)
                        true
                    }.getOrDefault(false)
                    if (reopened && managed.session.isOpen) {
                        managed.awaitingExternalOpen = false
                        managed.attachedView?.let { rebindSessionToView(it, managed, null) }
                    }
                }
            }
            if (!managed.session.isOpen) {
                if (candidateUrl.isNotBlank()) {
                    callbacksProvider()?.onRequestSessionRecoveryLoad(tabId, candidateUrl)
                }
                return@runOnMainThread
            }

            val useLoadUrl = SessionSecurityAndPolicy.shouldLoadUrlInsteadOfSessionReload(
                isSessionOpen = managed.session.isOpen,
                hasCommittedDocument = managed.hasCommittedDocument,
                needsRecovery = managed.needsRecovery,
                committedLocationUrl = managed.committedLocationUrl,
                targetUrl = candidateUrl
            )
            if (useLoadUrl && candidateUrl.isNotBlank()) {
                managed._isLoading.value = true
                managed._progress.value = 15
                callbacksProvider()?.onPageStarted(tabId, candidateUrl)
                loadUrl(tabId, candidateUrl, latestSettingsProvider())
            } else {
                val displayUrl = candidateUrl.ifBlank { managed._url.value }
                if (displayUrl.isNotBlank() && !SessionSecurityAndPolicy.isTransientBlankUrl(displayUrl)) {
                    managed._isLoading.value = true
                    managed._progress.value = 15
                    callbacksProvider()?.onPageStarted(tabId, displayUrl)
                }
                runCatching {
                    if (bypassCache) {
                        managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
                    } else {
                        managed.session.reload()
                    }
                }.onFailure {
                    if (candidateUrl.isNotBlank()) {
                        loadUrl(tabId, candidateUrl, latestSettingsProvider())
                    }
                }
            }
        }
    }

    fun stopLoading(tabId: String) {
        managedSessions[tabId]?.let {
            it.isUserStopped = true
            it._isLoading.value = false
            runCatching { it.session.stop() }
        }
    }

    fun setDesktopSite(tabId: String, enabled: Boolean) {
        val managed = managedSessions[tabId] ?: return
        runCatching {
            managed.session.settings.userAgentOverride = null
            managed.session.settings.userAgentMode = if (enabled) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            managed.session.settings.viewportMode = if (enabled) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            val currentUrl = managed._url.value
            val targetUrl = if (enabled && currentUrl.isNotBlank() && currentUrl != BrowserTab.NEW_TAB_URL) {
                rewriteMobileHostToDesktop(currentUrl)
            } else {
                currentUrl
            }
            if (targetUrl.isNotBlank() && targetUrl != currentUrl) {
                managed.session.loadUri(targetUrl)
            } else {
                managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
            }
        }
    }

    fun applyUserAgentForTab(
        tab: BrowserTab,
        settings: BrowserSettings = latestSettingsProvider(),
        reloadIfOpen: Boolean = true
    ) {
        val managed = managedSessions[tab.id] ?: return
        applyTabAndSettings(managed, tab, settings)
        if (reloadIfOpen && managed.session.isOpen) {
            val currentUrl = managed._url.value
            if (currentUrl.isNotBlank() && currentUrl != BrowserTab.NEW_TAB_URL) {
                runCatching { managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE) }
            }
        }
    }

    fun updateSettingsForAll(tabs: List<BrowserTab>, settings: BrowserSettings) {
        updateLatestSettings(settings)
        GeckoRuntimeProvider.syncSettingsIfInitialized(settings)
        val normalizedZoom = settings.textZoomPercent.coerceIn(50, 200)
        if (normalizedZoom != lastSyncedZoomPercent) {
            lastSyncedZoomPercent = normalizedZoom
            setPageZoomPercent(normalizedZoom, settings)
        } else {
            EngineCookieSyncBridge.updatePageZoomPercent(normalizedZoom)
        }
        val tabMap = tabs.associateBy { it.id }
        managedSessions.forEach { (tabId, managed) ->
            val tab = tabMap[tabId] ?: return@forEach
            applyTabAndSettings(managed, tab, settings)
        }
    }

    fun applyTabAndSettings(
        managed: ManagedGeckoSession,
        tab: BrowserTab,
        settings: BrowserSettings
    ) {
        val currentUrl = managed._url.value.ifBlank { tab.url }
        val bypassed = GeckoEngineController.isHostEtpBypassed(currentUrl)
        val sig = buildString {
            append(currentUrl).append('|')
            append(tab.isDesktopSite).append('|')
            append(tab.userAgentPreset.name).append('|')
            append(tab.customUserAgent).append('|')
            append(settings.javascriptEnabled).append('|')
            append(settings.geckoEtpLevel.name).append('|')
            append(settings.thirdPartyCookiePolicy.name).append('|')
            append(bypassed)
        }
        if (managed.lastAppliedSettingsSignature == sig) return
        managed.lastAppliedSettingsSignature = sig
        GeckoSessionSettingsMapper.applySessionSettings(managed.session, tab, settings, currentUrl)
    }

    fun setPageZoomPercent(
        zoomPercent: Int,
        settings: BrowserSettings = latestSettingsProvider()
    ) {
        val clamped = zoomPercent.coerceIn(50, 200)
        lastSyncedZoomPercent = clamped
        updateLatestSettings(settings.copy(textZoomPercent = clamped))
        EngineCookieSyncBridge.updatePageZoomPercent(clamped)
        GeckoRuntimeProvider.currentOrNull?.let { rt ->
            runCatching {
                val rs = rt.settings
                if (rs.automaticFontSizeAdjustment) {
                    rs.automaticFontSizeAdjustment = false
                }
                rs.fontSizeFactor = if (settings.javascriptEnabled) 1.0f else (clamped / 100f)
            }
        }
        if (!settings.javascriptEnabled) return
        val portReady = EngineCookieSyncBridge.isPortConnected
        val factorStr = String.format(Locale.US, "%.2f", clamped / 100f)
        val jsUri = if (clamped == 100) {
            "javascript:(function(){try{var el=document.getElementById('__bansify_page_zoom__');if(el&&el.parentNode)el.parentNode.removeChild(el);}catch(_){}})();"
        } else {
            "javascript:(function(){try{var id='__bansify_page_zoom__';var css=':root{zoom:$factorStr!important;}';var el=document.getElementById(id);if(el){el.textContent=css;}else{el=document.createElement('style');el.id=id;el.textContent=css;(document.head||document.documentElement).appendChild(el);}}catch(_){}})();"
        }
        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            val isDiagnostic = GeckoEngineController.isGeckoDiagnosticUrl(currentUrl)
            if (managed.session.isOpen && (isDiagnostic || !portReady)) {
                runCatching { managed.session.loadUri(jsUri) }
            }
        }
    }

    fun setDarkModeState(
        isDark: Boolean,
        forceDark: Boolean,
        settings: BrowserSettings = latestSettingsProvider()
    ) {
        val nextSig = "$isDark|$forceDark|${settings.javascriptEnabled}|${EngineCookieSyncBridge.isPortConnected}"
        if (lastDarkSyncSignature == nextSig && EngineCookieSyncBridge.isPortConnected) {
            return
        }
        lastDarkSyncSignature = nextSig
        updateLatestSettings(settings.copy(forceDarkWebsites = forceDark))
        EngineCookieSyncBridge.updateDarkModeState(isDark, forceDark)
        if (!settings.javascriptEnabled) return
        val portReady = EngineCookieSyncBridge.isPortConnected
        if (portReady) return

        val jsUri = if (!isDark || !forceDark) {
            "javascript:(function(){try{document.documentElement&&document.documentElement.removeAttribute('data-bansify-fd');var s=document.getElementById('__bansify_force_dark__');if(s&&s.parentNode)s.parentNode.removeChild(s);}catch(_){}})();"
        } else {
            "javascript:(function(){try{var id='__bansify_force_dark__';var parse=function(c){var m=String(c||'').match(/rgba?\\(\\s*([\\d.]+)\\s*,\\s*([\\d.]+)\\s*,\\s*([\\d.]+)(?:\\s*,\\s*([\\d.]+))?\\s*\\)/i);if(!m)return null;var a=m[4]!==undefined?Number(m[4]):1;if(!isFinite(a)||a<=0.08)return null;return(0.2126*Number(m[1])+0.7152*Number(m[2])+0.0722*Number(m[3]))/255;};var bg=(document.body&&parse(getComputedStyle(document.body).backgroundColor))??parse(getComputedStyle(document.documentElement).backgroundColor);if(bg!==null&&bg<0.44){document.documentElement&&document.documentElement.removeAttribute('data-bansify-fd');var ex=document.getElementById(id);if(ex&&ex.parentNode)ex.parentNode.removeChild(ex);return;}document.documentElement&&document.documentElement.setAttribute('data-bansify-fd','dynamic');var css='html[data-bansify-fd=\"dynamic\"],html[data-bansify-fd=\"dynamic\"] body{background-color:#131318!important;color:#e6e6ee!important;color-scheme:dark!important;min-height:100vh!important;}html[data-bansify-fd=\"dynamic\"] a{color:#8ab4f8!important;}html[data-bansify-fd=\"dynamic\"] input,html[data-bansify-fd=\"dynamic\"] textarea,html[data-bansify-fd=\"dynamic\"] select{background-color:#202028!important;color:#f1f1f6!important;border-color:#444452!important;}';var el=document.getElementById(id);if(el){el.textContent=css;}else{el=document.createElement('style');el.id=id;el.textContent=css;(document.head||document.documentElement).appendChild(el);}}catch(_){}})();"
        }

        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            val isWebUrl = currentUrl.startsWith("http://", ignoreCase = true) ||
                currentUrl.startsWith("https://", ignoreCase = true)
            if (managed.session.isOpen && isWebUrl) {
                runCatching { managed.session.loadUri(jsUri) }
            }
        }
    }

    fun captureThumbnailAsync(tabId: String, onCaptured: (Bitmap) -> Unit) {
        val managed = managedSessions[tabId] ?: return
        if (managed.isDestroyed || !managed.session.isOpen) return
        val view = managed.attachedView ?: return
        if (view.width <= 0 || view.height <= 0) return
        runCatching {
            view.capturePixels().accept(
                { rawBitmap ->
                    if (managed.isDestroyed || managedSessions[tabId] !== managed) return@accept
                    if (rawBitmap == null || rawBitmap.isRecycled || rawBitmap.width <= 0 || rawBitmap.height <= 0) return@accept
                    runCatching {
                        val plan = computeThumbnailCropPlan(
                            rawWidth = rawBitmap.width,
                            rawHeight = rawBitmap.height,
                            targetMaxWidth = 440,
                            maxAspectRatio = 1.5f
                        )
                        val cropped = if (plan.cropHeight < rawBitmap.height) {
                            Bitmap.createBitmap(rawBitmap, 0, 0, plan.cropWidth, plan.cropHeight).also {
                                if (it !== rawBitmap) rawBitmap.recycle()
                            }
                        } else {
                            rawBitmap
                        }
                        val scaled = Bitmap.createScaledBitmap(cropped, plan.targetWidth, plan.targetHeight, true)
                        if (scaled !== cropped) cropped.recycle()
                        if (!scaled.isRecycled &&
                            !managed.isDestroyed &&
                            managedSessions[tabId] === managed &&
                            ThumbnailStore.hasMeaningfulContent(scaled)
                        ) {
                            onCaptured(scaled)
                        }
                    }
                },
                { _ -> }
            )
        }
    }

    /**
     * Samples the median color along the rendered webpage's bottom edge so the Android navigation
     * bar seamlessly matches the website background when the address bar sits at the top.
     */
    fun sampleBottomEdgeColorAsync(tabId: String, onColor: (Int) -> Unit) {
        val managed = managedSessions[tabId] ?: return
        if (managed.isDestroyed || !managed.session.isOpen) return
        val view = managed.attachedView ?: return
        if (view.width <= 0 || view.height <= 0) return
        runCatching {
            view.capturePixels().accept(
                { rawBitmap ->
                    if (managed.isDestroyed || managedSessions[tabId] !== managed) {
                        rawBitmap?.takeIf { !it.isRecycled }?.recycle()
                        return@accept
                    }
                    if (rawBitmap == null || rawBitmap.isRecycled || rawBitmap.width < 4 || rawBitmap.height < 8) {
                        return@accept
                    }
                    val color = runCatching {
                        val w = rawBitmap.width
                        val h = rawBitmap.height
                        val sampleY = (h - 1 - (h * 0.015f).toInt().coerceAtLeast(2)).coerceIn(0, h - 1)
                        val count = 9
                        val samples = IntArray(count) { i ->
                            val x = ((w - 1) * (i + 1) / (count + 1)).coerceIn(0, w - 1)
                            rawBitmap.getPixel(x, sampleY)
                        }
                        pickDominantBottomEdgeColor(samples)
                    }.getOrNull()
                    if (!rawBitmap.isRecycled) rawBitmap.recycle()
                    if (color != null && !managed.isDestroyed && managedSessions[tabId] === managed) {
                        onColor(color)
                    }
                },
                { _ -> }
            )
        }
    }
}
