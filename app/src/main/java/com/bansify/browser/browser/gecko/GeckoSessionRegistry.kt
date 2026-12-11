package com.bansify.browser.browser.gecko

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.util.Log
import android.webkit.URLUtil
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SitePermission
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * Isolated Mozilla [GeckoSession] lifecycle registry per tab ID (Phase 2.2 + Phase 4).
 *
 * - Keeps real [GeckoSession] instances completely separate from [com.bansify.browser.browser.WebViewPool].
 * - Every `getOrCreate()` has a paired `destroy(tabId)` called on tab close or engine switch.
 * - Wires `NavigationDelegate`, `ContentDelegate`, `ProgressDelegate`, `ContentBlocking.Delegate`,
 *   `PermissionDelegate`, and `SessionFinder` to reactive [StateFlow]s and [SessionCallbacks].
 */
object GeckoSessionRegistry {

    private const val TAG = "GeckoSessionRegistry"
    const val MAX_CONCURRENT_SESSIONS = 8

    interface SessionCallbacks {
        fun onPageStarted(tabId: String, url: String)
        fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean, isSecure: Boolean)
        fun onLocationChanged(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean)
        fun onTitleChanged(tabId: String, title: String)
        fun onProgressChanged(tabId: String, progress: Int)
        fun onSecurityChanged(tabId: String, isSecure: Boolean)
        fun onOpenNewTabRequest(url: String, isIncognito: Boolean)
        fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean)
        fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {}
        fun onDownloadStarted(fileName: String, url: String, mimeType: String, sizeBytes: Long, localPath: String, managerId: Long) {}
        fun onSitePermissionRequest(tabId: String, origin: String, permission: SitePermission, onResult: (Boolean) -> Unit) {
            onResult(false)
        }
        /** Returns true if a per-site engine rule hands this navigation off to WebView. */
        fun onShouldHandoffToWebView(tabId: String, url: String): Boolean = false
    }

    class ManagedGeckoSession(
        val tabId: String,
        val isIncognito: Boolean,
        val session: GeckoSession
    ) {
        internal val _canGoBack = MutableStateFlow(false)
        val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
        internal val _canGoForward = MutableStateFlow(false)
        val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()
        internal val _isLoading = MutableStateFlow(false)
        val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
        internal val _url = MutableStateFlow("")
        val url: StateFlow<String> = _url.asStateFlow()
        internal val _title = MutableStateFlow("")
        val title: StateFlow<String> = _title.asStateFlow()
        internal val _progress = MutableStateFlow(0)
        val progress: StateFlow<Int> = _progress.asStateFlow()
        internal val _isSecure = MutableStateFlow(false)
        val isSecure: StateFlow<Boolean> = _isSecure.asStateFlow()
        @Volatile var attachedView: GeckoView? = null
        @Volatile var lastAccessedAt: Long = System.currentTimeMillis()
    }

    private val managedSessions = ConcurrentHashMap<String, ManagedGeckoSession>()
    private val lock = Any()

    @Volatile
    var callbacks: SessionCallbacks? = null

    @Volatile
    private var appContextRef: Context? = null

    val count: Int
        get() = managedSessions.size

    fun getManaged(tabId: String): ManagedGeckoSession? = managedSessions[tabId]?.also {
        it.lastAccessedAt = System.currentTimeMillis()
    }

    fun getSession(tabId: String): GeckoSession? = getManaged(tabId)?.session

    /**
     * Gets an existing [ManagedGeckoSession] for [tab] or creates and opens a new one
     * on the shared [GeckoRuntimeProvider]. Returns `null` if the runtime cannot be initialized.
     */
    fun getOrCreate(
        context: Context,
        tab: BrowserTab,
        settings: BrowserSettings
    ): ManagedGeckoSession? {
        appContextRef = context.applicationContext
        managedSessions[tab.id]?.let { existing ->
            existing.lastAccessedAt = System.currentTimeMillis()
            applyTabAndSettings(existing, tab, settings)
            return existing
        }
        val runtime = GeckoRuntimeProvider.get(context, settings) ?: return null
        synchronized(lock) {
            managedSessions[tab.id]?.let { existing ->
                existing.lastAccessedAt = System.currentTimeMillis()
                applyTabAndSettings(existing, tab, settings)
                return existing
            }
            evictLruBackgroundSessionIfNeeded(keepTabId = tab.id)
            return try {
                val useEtp = GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(tab, settings)
                val sessionSettings = GeckoSessionSettings.Builder()
                    .usePrivateMode(tab.isIncognito)
                    .useTrackingProtection(useEtp)
                    .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                    .userAgentMode(
                        if (tab.isDesktopSite || settings.defaultDesktopSite) {
                            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                        } else {
                            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                        }
                    )
                    .build()

                val geckoSession = GeckoSession(sessionSettings)
                val managed = ManagedGeckoSession(
                    tabId = tab.id,
                    isIncognito = tab.isIncognito,
                    session = geckoSession
                )
                wireDelegates(context.applicationContext, managed)
                geckoSession.open(runtime)
                managedSessions[tab.id] = managed

                if (!tab.isNewTab) {
                    loadUrl(tab.id, tab.url, settings)
                }
                Log.i(TAG, "Created real GeckoSession for tab=${tab.id} (incognito=${tab.isIncognito})")
                managed
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to create GeckoSession for tab=${tab.id}", t)
                null
            }
        }
    }

    private fun evictLruBackgroundSessionIfNeeded(keepTabId: String) {
        if (managedSessions.size < MAX_CONCURRENT_SESSIONS) return
        val candidate = managedSessions.values
            .filter { it.tabId != keepTabId && it.attachedView == null }
            .minByOrNull { it.lastAccessedAt }
            ?: managedSessions.values
                .filter { it.tabId != keepTabId }
                .minByOrNull { it.lastAccessedAt }
        if (candidate != null) {
            Log.i(TAG, "LRU evicting background GeckoSession for tab=${candidate.tabId} (limit=$MAX_CONCURRENT_SESSIONS)")
            destroy(candidate.tabId)
        }
    }

    /**
     * Releases unattached background [GeckoSession]s when the OS signals memory pressure.
     */
    fun onTrimMemory(level: Int) {
        if (managedSessions.isEmpty()) return
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            val backgroundTabIds = managedSessions.values
                .filter { it.attachedView == null }
                .map { it.tabId }
            backgroundTabIds.forEach { tabId ->
                Log.i(TAG, "onTrimMemory($level): closing background GeckoSession tab=$tabId")
                destroy(tabId)
            }
        }
    }

    /**
     * Re-applies [BrowserSettings] across all open [ManagedGeckoSession]s when settings or
     * per-domain ETP bypasses change.
     */
    fun updateSettingsForAll(tabs: List<BrowserTab>, settings: BrowserSettings) {
        GeckoRuntimeProvider.syncSettingsIfInitialized(settings)
        val tabMap = tabs.associateBy { it.id }
        managedSessions.forEach { (tabId, managed) ->
            val tab = tabMap[tabId] ?: return@forEach
            applyTabAndSettings(managed, tab, settings)
        }
    }

    private fun applyTabAndSettings(
        managed: ManagedGeckoSession,
        tab: BrowserTab,
        settings: BrowserSettings
    ) {
        val currentUrl = managed._url.value.ifBlank { tab.url }
        GeckoSessionSettingsMapper.applySessionSettings(managed.session, tab, settings, currentUrl)
    }

    private fun wireDelegates(appContext: Context, managed: ManagedGeckoSession) {
        val tabId = managed.tabId
        val session = managed.session

        session.promptDelegate = GeckoPromptBridge.createDelegate()

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val targetUri = request.uri
                if (ExtensionManager.isAmoInstallUrl(targetUri)) {
                    ExtensionManager.install(appContext, targetUri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (!managed.isIncognito &&
                    !request.isRedirect &&
                    request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT &&
                    (targetUri.startsWith("http://", ignoreCase = true) ||
                        targetUri.startsWith("https://", ignoreCase = true)) &&
                    callbacks?.onShouldHandoffToWebView(tabId, targetUri) == true
                ) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: org.mozilla.geckoview.WebRequestError
            ): GeckoResult<String>? {
                val failedUrl = uri.orEmpty().ifBlank { managed._url.value }
                val isSsl = error.category == org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SECURITY
                val message = when (error.category) {
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SECURITY ->
                        "Secure connection failed — SSL/TLS certificate is invalid or untrusted"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_NETWORK ->
                        "Unable to connect — check your internet connection and try again"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_URI ->
                        "Invalid or unreachable web address"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_PROXY ->
                        "Proxy server refused the connection"
                    else -> "This page could not be loaded (error ${error.code})"
                }
                callbacks?.onPageError(tabId, failedUrl, message, isSsl)
                return GeckoResult.fromValue(null)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val cleanUrl = url.orEmpty()
                if (cleanUrl.isNotBlank() && !cleanUrl.startsWith("data:text/html")) {
                    managed._url.value = cleanUrl
                    managed._isSecure.value = cleanUrl.startsWith("https://", ignoreCase = true) ||
                        GeckoEngineController.isGeckoDiagnosticUrl(cleanUrl)
                    // Dynamically update per-domain ETP bypass if user navigated to a new host
                    runCatching {
                        val host = Uri.parse(cleanUrl).host?.lowercase().orEmpty()
                        if (host.isNotBlank() && GeckoEngineController.isHostEtpBypassed(host)) {
                            session.settings.useTrackingProtection = false
                        }
                    }
                    callbacks?.onLocationChanged(
                        tabId = tabId,
                        url = cleanUrl,
                        canGoBack = managed._canGoBack.value,
                        canGoForward = managed._canGoForward.value
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                managed._canGoBack.value = canGoBack
                callbacks?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = canGoBack,
                    canGoForward = managed._canGoForward.value
                )
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                managed._canGoForward.value = canGoForward
                callbacks?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = canGoForward
                )
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                if (uri.isNotBlank()) {
                    if (ExtensionManager.isAmoInstallUrl(uri)) {
                        ExtensionManager.install(appContext, uri)
                    } else {
                        callbacks?.onOpenNewTabRequest(uri, managed.isIncognito)
                    }
                }
                return GeckoResult.fromValue(null)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val cleanTitle = title.orEmpty()
                if (cleanTitle.isNotBlank()) {
                    managed._title.value = cleanTitle
                    callbacks?.onTitleChanged(tabId, cleanTitle)
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val downloadUrl = response.uri
                if (ExtensionManager.isAmoInstallUrl(downloadUrl)) {
                    ExtensionManager.install(appContext, downloadUrl)
                    return
                }
                enqueueGeckoDownload(appContext, response)
            }

            override fun onCrash(session: GeckoSession) {
                Log.w(TAG, "Gecko content process crashed for tab=$tabId; reopening session")
                runCatching {
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null && !session.isOpen) {
                        session.open(rt)
                        val lastUrl = managed._url.value
                        if (lastUrl.isNotBlank()) {
                            session.loadUri(lastUrl)
                        }
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                Log.i(TAG, "Gecko content process killed by OS for tab=$tabId; reopening on demand")
                runCatching {
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null && !session.isOpen) {
                        session.open(rt)
                        val lastUrl = managed._url.value
                        if (lastUrl.isNotBlank()) {
                            session.loadUri(lastUrl)
                        }
                    }
                }
            }
        }

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(
                session: GeckoSession,
                event: ContentBlocking.BlockEvent
            ) {
                GeckoEngineController.recordNativeGeckoContentBlock(event.antiTrackingCategory)
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                val sitePerm = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> SitePermission.LOCATION
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> SitePermission.NOTIFICATIONS
                    else -> return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT)
                }
                val host = runCatching { Uri.parse(perm.uri).host }.getOrNull().orEmpty().ifBlank { perm.uri }
                val res = GeckoResult<Int>()
                val cb = callbacks
                if (cb == null) {
                    res.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                } else {
                    cb.onSitePermissionRequest(tabId, host, sitePerm) { allowed ->
                        res.complete(
                            if (allowed) {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            } else {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            }
                        )
                    }
                }
                return res
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                managed._isLoading.value = true
                managed._progress.value = 15
                if (!url.startsWith("data:text/html")) {
                    managed._url.value = url
                    callbacks?.onPageStarted(tabId, url)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                managed._progress.value = clamped
                managed._isLoading.value = clamped in 1..99
                callbacks?.onProgressChanged(tabId, clamped)
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                managed._isSecure.value = securityInfo.isSecure
                callbacks?.onSecurityChanged(tabId, securityInfo.isSecure)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                managed._isLoading.value = false
                managed._progress.value = 100
                val currentUrl = managed._url.value
                val currentTitle = managed._title.value
                if (!managed.isIncognito && currentUrl.isNotBlank()) {
                    EngineCookieSyncBridge.requestGeckoCookiesToWebView(
                        url = currentUrl,
                        isIncognito = false
                    )
                }
                callbacks?.onPageFinished(
                    tabId = tabId,
                    url = currentUrl,
                    title = currentTitle,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = managed._canGoForward.value,
                    isSecure = managed._isSecure.value
                )
            }
        }
    }

    private fun enqueueGeckoDownload(context: Context, response: WebResponse) {
        val url = response.uri
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        val headers = response.headers
        val contentDisposition = headers["content-disposition"] ?: headers["Content-Disposition"] ?: ""
        val rawMime = headers["content-type"] ?: headers["Content-Type"] ?: ""
        val mimeType = rawMime.substringBefore(';').trim().ifBlank { "application/octet-stream" }
        val contentLength = (headers["content-length"] ?: headers["Content-Length"])
            ?.trim()
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
        val fileName = WebViewPool.sanitizeDownloadFileName(
            URLUtil.guessFileName(url, contentDisposition, mimeType)
        )
        var managerId = -1L
        runCatching {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                val cookies = runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                addRequestHeader("User-Agent", GeckoEngineController.buildGeckoUserAgent(isDesktop = false))
                setTitle(fileName)
                setDescription("Downloading with Bansify Browser (GeckoView)")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            managerId = dm.enqueue(request)
        }.onFailure { t ->
            Log.w(TAG, "Failed to enqueue GeckoView download for $url", t)
        }
        callbacks?.onDownloadStarted(
            fileName = fileName,
            url = url,
            mimeType = mimeType,
            sizeBytes = contentLength,
            localPath = "",
            managerId = managerId
        )
    }

    fun loadUrl(tabId: String, url: String, settings: BrowserSettings? = null) {
        val managed = managedSessions[tabId] ?: return
        if (url.isBlank() || url == BrowserTab.NEW_TAB_URL) {
            runCatching { managed.session.stop() }
            return
        }
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
            if (!managed.session.isOpen && rt != null) {
                managed.session.open(rt)
            }
            if (GeckoEngineController.isGeckoDiagnosticUrl(url)) {
                managed._url.value = GeckoEngineController.ABOUT_GECKO_URL
                managed._title.value = "about:gecko"
                managed._isSecure.value = true
                val html = GeckoEngineController.buildAboutGeckoHtml(
                    activeEngine = BrowserEngine.GECKOVIEW,
                    settings = settings ?: BrowserSettings(browserEngine = BrowserEngine.GECKOVIEW)
                )
                val encoded = android.util.Base64.encodeToString(
                    html.toByteArray(Charsets.UTF_8),
                    android.util.Base64.NO_WRAP
                )
                managed.session.loadUri("data:text/html;charset=utf-8;base64,$encoded")
                return
            }
            if (!managed.isIncognito) {
                EngineCookieSyncBridge.syncWebViewCookiesToGeckoForUrl(url, isIncognito = false)
            }
            val cleanHost = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull().orEmpty()
            if (settings != null) {
                managed.session.settings.useTrackingProtection =
                    settings.adBlockEnabled &&
                        settings.geckoEtpLevel != com.bansify.browser.data.GeckoEtpLevel.OFF &&
                        (cleanHost.isBlank() || !GeckoEngineController.isHostEtpBypassed(cleanHost))
            }
            managed._url.value = url
            managed.session.loadUri(url)
        }.onFailure { t ->
            Log.e(TAG, "loadUrl failed for tab=$tabId url=$url", t)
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
                callbacks?.onFindResults(0, 0)
            } else {
                session.finder.find(query, 0).accept(
                    { res -> callbacks?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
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
                { res -> callbacks?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
                { _ -> }
            )
        }
    }

    fun clearFindMatches(tabId: String) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            session.finder.clear()
            callbacks?.onFindResults(0, 0)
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

    fun reload(tabId: String) {
        managedSessions[tabId]?.let { runCatching { it.session.reload() } }
    }

    fun stopLoading(tabId: String) {
        managedSessions[tabId]?.let { runCatching { it.session.stop() } }
    }

    fun setDesktopSite(tabId: String, enabled: Boolean) {
        val managed = managedSessions[tabId] ?: return
        runCatching {
            managed.session.settings.userAgentMode = if (enabled) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            managed.session.reload()
        }
    }

    fun captureThumbnail(tabId: String): Bitmap? {
        val view = managedSessions[tabId]?.attachedView ?: return null
        if (view.width <= 0 || view.height <= 0) return null
        return runCatching {
            val scale = (440f / view.width.toFloat()).coerceIn(0.24f, 0.55f)
            val targetW = (view.width * scale).toInt().coerceAtLeast(1)
            val targetH = (view.height * scale).toInt()
                .coerceAtLeast(1)
                .coerceAtMost((targetW * 1.5f).toInt().coerceAtLeast(1))
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            view.draw(canvas)
            bitmap
        }.getOrNull()
    }

    fun destroy(tabId: String) {
        synchronized(lock) {
            managedSessions.remove(tabId)?.let { managed ->
                runCatching { managed.attachedView?.releaseSession() }
                managed.attachedView = null
                runCatching { managed.session.close() }
                    .onFailure { Log.w(TAG, "Error closing GeckoSession for tab=$tabId", it) }
                Log.i(TAG, "Destroyed GeckoSession for tab=$tabId")
            }
        }
    }

    fun destroyIncognitoSessions() {
        val incognitoIds = managedSessions.values.filter { it.isIncognito }.map { it.tabId }
        incognitoIds.forEach { destroy(it) }
    }

    fun destroyAll() {
        synchronized(lock) {
            val allIds = managedSessions.keys.toList()
            allIds.forEach { destroy(it) }
        }
    }
}
