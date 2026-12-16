package com.bansify.browser.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.attachWebViewStepScrollSound
import kotlinx.coroutines.launch

/**
 * Builds the WebView a window.open() call will load into. It is registered in the pool
 * under [popupId] so the tab the UI adds afterwards adopts this exact instance.
 */
internal fun WebViewPool.createPopupWebView(
    popupId: String,
    parent: BrowserTab,
    settings: BrowserSettings
): WebView {
    val popupTab = BrowserTab(
        id = popupId,
        url = "about:blank",
        title = "Sign in",
        isIncognito = parent.isIncognito,
        isDesktopSite = parent.isDesktopSite,
        engineOverride = parent.engineOverride,
        openerTabId = parent.id,
        isSecure = true
    )
    val webView = createWebView(popupTab, settings)
    webViews[popupId] = webView
    return webView
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
internal fun WebViewPool.createWebView(tab: BrowserTab, settings: BrowserSettings): WebView {
    val webView = PullAwareWebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        isFocusable = true
        isFocusableInTouchMode = true
    }

    defaultUserAgents[tab.id] = UserAgentUtils.normalize(webView.settings.userAgentString)
    applySettingsToWebView(webView, tab, settings)
    webView.attachWebViewStepScrollSound()
    webView.setOnTouchListener { _, event ->
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN ||
            event.actionMasked == android.view.MotionEvent.ACTION_UP
        ) {
            lastUserTouchMs[tab.id] = System.currentTimeMillis()
        }
        false
    }

    attachPasswordBridge(webView, tab)
    attachVideoBridge(webView, tab)

    webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
        callbacks.onFindResults(
            activeMatchOrdinal = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
            numberOfMatches = numberOfMatches
        )
    }

    webView.webViewClient = buildBansifyWebViewClient(tab)
    webView.webChromeClient = buildBansifyWebChromeClient(tab)

    webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
        val suggestedName = WebViewPool.sanitizeDownloadFileName(
            URLUtil.guessFileName(url, contentDisposition, mimeType)
        )
        val resolvedMime = mimeType.ifBlank { "application/octet-stream" }
        val startDownload: (String) -> Unit = { chosenFileName ->
            val fileName = WebViewPool.sanitizeDownloadFileName(chosenFileName)
            var managerId = -1L
            if (url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
            ) {
                runCatching {
                    val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    } else {
                        DownloadManager.Request.VISIBILITY_HIDDEN
                    }
                    val request = DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(resolvedMime)
                        if (!tab.isIncognito) {
                            val cookies = CookieManager.getInstance().getCookie(url)
                            if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                        }
                        addRequestHeader("User-Agent", userAgent)
                        setTitle(fileName)
                        setDescription("Downloading with Bansify Browser")
                        setNotificationVisibility(notifyVisibility)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    managerId = dm.enqueue(request)
                }
            }
            callbacks.onDownloadStarted(
                fileName = fileName,
                url = url,
                mimeType = resolvedMime,
                sizeBytes = contentLength.coerceAtLeast(0L),
                localPath = "",
                managerId = managerId
            )
        }
        if (currentSettings.askWhereToSaveDownloads) {
            callbacks.onRequestDownloadConfirmation(
                suggestedFileName = suggestedName,
                url = url,
                mimeType = resolvedMime,
                sizeBytes = contentLength.coerceAtLeast(0L),
                onConfirm = startDownload,
                onCancel = {}
            )
        } else {
            startDownload(suggestedName)
        }
    }

    WebViewPool.pendingState?.let { bundle ->
        bundle.getBundle("wv_state_${tab.id}")?.let { saved ->
            runCatching { webView.restoreState(saved) }
            // Drop only this tab's slice so sibling tabs can still restore from the same bundle.
            bundle.remove("wv_state_${tab.id}")
            if (bundle.isEmpty) WebViewPool.pendingState = null
        }
    }

    return webView
}

private fun WebViewPool.buildBansifyWebViewClient(tab: BrowserTab): WebViewClient {
    val tabId = tab.id
    val isIncognito = tab.isIncognito
    val initialUrl = tab.url
    val initialTitle = tab.title
    return object : WebViewClient() {
        @Volatile
        private var liveUrl = initialUrl

        @Volatile
        private var liveTitle = initialTitle
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            if (request == null) return null
            val url = request.url?.toString() ?: return null
            val host = request.url?.host.orEmpty()
            val lowerHost = host.lowercase()
            val isMain = request.isForMainFrame
            if (isMain && lowerHost.isNotBlank()) {
                activePageHosts[tabId] = lowerHost
                if (isIncognito) {
                    recordIncognitoNavigation(url)
                }
            }
            val pageHost = activePageHosts[tabId].orEmpty().ifBlank {
                runCatching { Uri.parse(liveUrl).host?.lowercase() }.getOrNull().orEmpty()
            }
            // Prevent stray localhost widget scripts embedded on remote pages (e.g. localhost:3000/widget/account-menu.js)
            // from triggering net::ERR_CONNECTION_REFUSED in WebView.
            if (!isMain &&
                (lowerHost == "localhost" || lowerHost == "127.0.0.1") &&
                pageHost.isNotBlank() &&
                pageHost != "localhost" &&
                pageHost != "127.0.0.1"
            ) {
                return adBlocker.emptyResponse()
            }
            if ((lowerHost.isNotBlank() && AdBlocker.isProtectedSsoHost(lowerHost)) ||
                (pageHost.isNotBlank() && AdBlocker.isProtectedSsoHost(pageHost))
            ) {
                return null
            }
            if ((lowerHost.isNotBlank() && adsAllowedFor(lowerHost)) ||
                (pageHost.isNotBlank() && adsAllowedFor(pageHost))
            ) {
                return null
            }
            if (currentSettings.adBlockEnabled &&
                adBlocker.shouldBlock(
                    url = url,
                    isForMainFrame = isMain,
                    allowlistedHosts = adBlockAllowlistHosts,
                    pageHost = pageHost
                )
            ) {
                return adBlocker.emptyResponse()
            }
            if (resolveEffectiveEngine(tab.id, currentSettings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW &&
                GeckoEngineController.shouldBlockWithGeckoEtp(
                    url = url,
                    isMainFrame = isMain,
                    level = currentSettings.geckoEtpLevel,
                    pageHost = pageHost,
                    allowlistedHosts = adBlockAllowlistHosts
                )
            ) {
                return adBlocker.emptyResponse()
            }
            return null
        }

        override fun onSafeBrowsingHit(
            view: WebView?,
            request: WebResourceRequest?,
            threatType: Int,
            callback: SafeBrowsingResponse?
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1 || callback == null) return
            callbacks.onSafeBrowsingHit(tab.id, request?.url?.toString().orEmpty(), threatType, callback)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val uri = request?.url ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme == "http" || scheme == "https") {
                val forceHttps = currentSettings.httpsFirstEnabled ||
                    (resolveEffectiveEngine(tab.id, currentSettings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW &&
                        currentSettings.geckoHttpsOnlyMode)
                val targetUrl = if (scheme == "http" && forceHttps && request.isForMainFrame) {
                    uri.buildUpon().scheme("https").build().toString()
                } else {
                    uri.toString()
                }
                if (request.isForMainFrame && !tab.isIncognito &&
                    callbacks.onShouldHandoffToGecko(tab.id, targetUrl)
                ) {
                    return true
                }
                if (request.isForMainFrame && desktopModeTabs[tabId] == true) {
                    val desktopUrl = rewriteMobileHostToDesktop(targetUrl)
                    if (desktopUrl != targetUrl) {
                        val now = System.currentTimeMillis()
                        val last = desktopRedirectRewrites[tabId]
                        if (last == null || last.first != desktopUrl || (now - last.second) > 5_000L) {
                            desktopRedirectRewrites[tabId] = desktopUrl to now
                            loadUrl(tab.id, desktopUrl, currentSettings, bypassCache = true)
                            return true
                        }
                    }
                }
                if (scheme == "http" && forceHttps && request.isForMainFrame) {
                    loadUrl(tab.id, targetUrl, currentSettings)
                    return true
                }
                return false
            }
            if (scheme == "about" || scheme == "data" || scheme == "blob") return false
            return handleExternalScheme(uri) { fallbackUrl ->
                loadUrl(tab.id, fallbackUrl, currentSettings)
            }
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val actualUrl = url?.trim() ?: return
            if (actualUrl.isBlank() || actualUrl.equals("about:blank", ignoreCase = true)) return
            liveUrl = actualUrl
            view?.let { wv ->
                syncPasswordBridgeForOrigin(wv, tabId, isIncognito, actualUrl)
                val activeEng = resolveEffectiveEngine(tabId, currentSettings)
                if (activeEng == com.bansify.browser.data.BrowserEngine.GECKOVIEW && currentSettings.javascriptEnabled) {
                    wv.evaluateJavascript(
                        GeckoEngineController.buildEngineDomBridgeJs(
                            engine = activeEng,
                            isDesktop = desktopModeTabs[tabId] == true,
                            resistFingerprinting = currentSettings.geckoResistFingerprinting
                        ),
                        null
                    )
                }
            }
            val parsedHost = runCatching { Uri.parse(actualUrl).host }.getOrNull()?.takeIf { it.isNotBlank() }
            if (parsedHost != null) {
                val lowerParsed = parsedHost.lowercase()
                activePageHosts[tabId] = lowerParsed
                if (!isIncognito && AdBlocker.isProtectedSsoHost(lowerParsed)) {
                    runCatching { CookieManager.getInstance().flush() }
                }
            }
            if (isIncognito) {
                recordIncognitoNavigation(actualUrl)
            } else {
                callbacks.onPasswordFieldDetected(tabId, PasswordCrypto.extractOrigin(actualUrl), false)
            }
            callbacks.onPageStarted(tabId, actualUrl)
        }

        override fun onPageCommitVisible(view: WebView?, url: String?) {
            val wv = view ?: return
            val actualUrl = url?.trim() ?: return
            if (actualUrl.isBlank() || actualUrl.equals("about:blank", ignoreCase = true)) return
            val isDesktop = desktopModeTabs[tab.id] == true
            if (isDesktop || currentSettings.forceEnableZoom) {
                injectViewportForMode(wv, isDesktop = isDesktop, forceZoom = currentSettings.forceEnableZoom)
            }
            val activeEng = resolveEffectiveEngine(tab.id, currentSettings)
            if (activeEng == com.bansify.browser.data.BrowserEngine.GECKOVIEW && currentSettings.javascriptEnabled) {
                wv.evaluateJavascript(
                    GeckoEngineController.buildEngineDomBridgeJs(
                        engine = activeEng,
                        isDesktop = isDesktop,
                        resistFingerprinting = currentSettings.geckoResistFingerprinting
                    ),
                    null
                )
            }
            val pageHost = activePageHosts[tab.id].orEmpty()
            if (currentSettings.adBlockEnabled &&
                currentSettings.javascriptEnabled &&
                (pageHost.isBlank() || !adsAllowedFor(pageHost))
            ) {
                wv.evaluateJavascript(AdBlocker.YOUTUBE_AND_COSMETIC_ADBLOCK_JS, null)
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val actualUrl = url?.trim() ?: return
            if (actualUrl.isBlank() || actualUrl.equals("about:blank", ignoreCase = true)) return
            val wv = view ?: return
            liveUrl = actualUrl
            wv.title?.takeIf { it.isNotBlank() }?.let { liveTitle = it }
            syncPasswordBridgeForOrigin(wv, tabId, isIncognito, actualUrl)
            if (desktopCacheBypassTabs.remove(tabId) && !isIncognito &&
                wv.settings.cacheMode != WebSettings.LOAD_DEFAULT
            ) {
                wv.settings.cacheMode = WebSettings.LOAD_DEFAULT
            }
            val isDesktop = desktopModeTabs[tabId] == true
            injectViewportForMode(wv, isDesktop = isDesktop, forceZoom = currentSettings.forceEnableZoom)
            if (currentSettings.javascriptEnabled) {
                wv.evaluateJavascript(
                    GeckoEngineController.buildEngineDomBridgeJs(
                        engine = resolveEffectiveEngine(tab.id, currentSettings),
                        isDesktop = isDesktop,
                        resistFingerprinting = currentSettings.geckoResistFingerprinting
                    ),
                    null
                )
                val pageHost = activePageHosts[tab.id].orEmpty()
                if (currentSettings.adBlockEnabled && (pageHost.isBlank() || !adsAllowedFor(pageHost))) {
                    wv.evaluateJavascript(AdBlocker.YOUTUBE_AND_COSMETIC_ADBLOCK_JS, null)
                }
                wv.evaluateJavascript(VIDEO_DETECTION_JS, null)
            }
            val lowerActual = actualUrl.lowercase()
            if (lowerActual.endsWith(".mp4") || lowerActual.endsWith(".webm") || lowerActual.endsWith(".m3u8") ||
                lowerActual.contains(".mp4?") || lowerActual.contains(".m3u8?")
            ) {
                callbacks.onVideoDetected(
                    tabId = tab.id,
                    videoUrl = actualUrl,
                    videoTitle = wv.title?.takeIf { it.isNotBlank() } ?: UrlUtils.extractDisplayHost(actualUrl)
                )
            }
            if (!tab.isIncognito && currentSettings.saveFormDataEnabled && currentSettings.javascriptEnabled) {
                if (isInternalBridgeAllowedOrigin(actualUrl)) {
                    wv.evaluateJavascript(PasswordCrypto.PASSWORD_CAPTURE_JS, null)
                } else {
                    wv.evaluateJavascript("(function(){return document.querySelectorAll('input[type=\"password\"]').length>0;})();") { raw ->
                        callbacks.onPasswordFieldDetected(tab.id, PasswordCrypto.extractOrigin(actualUrl), raw?.trim() == "true")
                    }
                }
            }
            callbacks.onPageFinished(
                tabId = tab.id,
                url = actualUrl,
                title = wv.title?.takeIf { it.isNotBlank() } ?: UrlUtils.extractDisplayHost(actualUrl),
                canGoBack = wv.canGoBack(),
                canGoForward = wv.canGoForward()
            )
            if (!tab.isIncognito) {
                runCatching { CookieManager.getInstance().flush() }
                if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW &&
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
                ) {
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewCookiesToGeckoForUrl(
                        url = actualUrl,
                        isIncognito = false
                    )
                }
            }
            thumbnailRunnables.remove(tab.id)?.let { prev -> wv.removeCallbacks(prev) }
            val thumbRunnable = Runnable {
                thumbnailRunnables.remove(tab.id)
                captureThumbnail(tab.id)
            }
            thumbnailRunnables[tab.id] = thumbRunnable
            wv.postDelayed(thumbRunnable, 250L)
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            val reqUrl = request?.url?.toString().orEmpty()
            val errCode = error?.errorCode ?: -1
            val description = error?.description?.toString().orEmpty()
                .ifBlank { "The page could not be loaded" }
            val isMainFrame = request?.isForMainFrame == true
            val reqHost = request?.url?.host.orEmpty().lowercase()
            val isBenignSubresourceNoise = !isMainFrame && (
                description.contains("ERR_BLOCKED_BY_ORB", ignoreCase = true) ||
                    reqHost == "localhost" ||
                    reqHost == "127.0.0.1"
                )
            if (reqUrl.isNotBlank() && reqUrl != "about:blank" && !isBenignSubresourceNoise) {
                callbacks.onDevErrorLogged(
                    tabId = tab.id,
                    type = DeveloperModeTools.DevErrorType.NETWORK,
                    url = reqUrl,
                    code = "ERR_$errCode",
                    description = description,
                    isMainFrame = isMainFrame
                )
            }
            if (!isMainFrame) return
            callbacks.onPageError(
                tabId = tab.id,
                url = reqUrl,
                message = description,
                isSslError = false
            )
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?
        ) {
            handler?.cancel()
            val rawUrl = error?.url.orEmpty()
            val host = runCatching { Uri.parse(rawUrl).host }.getOrNull()
            val sslCode = when (error?.primaryError) {
                SslError.SSL_NOTYETVALID -> "SSL_NOTYETVALID"
                SslError.SSL_EXPIRED -> "SSL_EXPIRED"
                SslError.SSL_IDMISMATCH -> "SSL_IDMISMATCH"
                SslError.SSL_UNTRUSTED -> "SSL_UNTRUSTED"
                SslError.SSL_DATE_INVALID -> "SSL_DATE_INVALID"
                SslError.SSL_INVALID -> "SSL_INVALID"
                else -> "SSL_ERROR"
            }
            val msg = "The certificate for ${host ?: "this site"} is not trusted, so the connection was blocked."
            callbacks.onDevErrorLogged(
                tabId = tab.id,
                type = DeveloperModeTools.DevErrorType.SSL,
                url = rawUrl.ifBlank { host.orEmpty() },
                code = sslCode,
                description = msg,
                isMainFrame = true
            )
            callbacks.onPageError(
                tabId = tab.id,
                url = rawUrl,
                message = msg,
                isSslError = true
            )
        }

        @RequiresApi(Build.VERSION_CODES.O)
        private fun didRendererCrashApi26(detail: RenderProcessGoneDetail?): Boolean =
            detail?.didCrash() ?: true

        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?
        ): Boolean {
            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                didRendererCrashApi26(detail)
            } else {
                true
            }
            val lastUrl = runCatching { view?.url }.getOrNull().orEmpty().ifBlank { liveUrl }
            val lastTitle = runCatching { view?.title }.getOrNull().orEmpty().ifBlank { liveTitle }
            callbacks.onDevErrorLogged(
                tabId = tab.id,
                type = DeveloperModeTools.DevErrorType.CRASH,
                url = lastUrl,
                code = if (didCrash) "RENDERER_CRASH" else "RENDERER_OOM",
                description = "${if (didCrash) "Renderer crashed" else "Renderer killed by OS"} — ${lastTitle.ifBlank { "Tab" }}",
                isMainFrame = true
            )
            webViews.remove(tab.id)
            defaultUserAgents.remove(tab.id)
            desktopModeTabs.remove(tab.id)
            pendingDesktopOverrides.remove(tab.id)
            desktopCacheBypassTabs.remove(tab.id)
            desktopRedirectRewrites.remove(tab.id)
            tabEngineOverrides.remove(tab.id)
            activePageHosts.remove(tab.id)
            passwordBridges.remove(tab.id)
            videoBridges.remove(tab.id)
            webViewLastUsedMs.remove(tab.id)
            thumbnailRunnables.remove(tab.id)?.let { r -> runCatching { view?.removeCallbacks(r) } }
            runCatching {
                (view?.parent as? ViewGroup)?.removeView(view)
                view?.stopLoading()
                view?.destroy()
            }
            callbacks.onRendererGone(tab.id, didCrash)
            return true
        }

        override fun onReceivedHttpAuthRequest(
            view: WebView?,
            handler: android.webkit.HttpAuthHandler?,
            host: String?,
            realm: String?
        ) {
            if (handler == null) return
            WebViewHttpAuthBridge.present(
                host = host.orEmpty().ifBlank { UrlUtils.extractDisplayHost(view?.url.orEmpty()) },
                realm = realm.orEmpty(),
                handler = handler
            )
        }
    }
}

object WebViewHttpAuthBridge {
    data class PendingHttpAuth(
        val host: String,
        val realm: String,
        private val handler: android.webkit.HttpAuthHandler
    ) {
        private val completed = java.util.concurrent.atomic.AtomicBoolean(false)

        fun proceed(username: String, password: String) {
            if (completed.compareAndSet(false, true)) {
                clearIfCurrent(this)
                runCatching { handler.proceed(username, password) }
            }
        }

        fun cancel() {
            if (completed.compareAndSet(false, true)) {
                clearIfCurrent(this)
                runCatching { handler.cancel() }
            }
        }
    }

    private val _activeRequest = kotlinx.coroutines.flow.MutableStateFlow<PendingHttpAuth?>(null)
    val activeRequest: kotlinx.coroutines.flow.StateFlow<PendingHttpAuth?> = _activeRequest

    fun present(host: String, realm: String, handler: android.webkit.HttpAuthHandler) {
        _activeRequest.value?.cancel()
        _activeRequest.value = PendingHttpAuth(
            host = host.trim().ifBlank { "Site" },
            realm = realm.trim(),
            handler = handler
        )
    }

    private fun clearIfCurrent(req: PendingHttpAuth) {
        if (_activeRequest.value === req) {
            _activeRequest.value = null
        }
    }
}

private fun WebViewPool.buildBansifyWebChromeClient(tab: BrowserTab): WebChromeClient {
    val tabId = tab.id
    val isIncognito = tab.isIncognito
    return object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            callbacks.onProgressChanged(tabId, newProgress)
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrBlank()) {
                callbacks.onTitleReceived(tabId, title)
            }
        }

        override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
            val iconUrl = view?.url?.takeIf { it.isNotBlank() }
                ?: activePageHosts[tabId]?.let { "https://$it" }
                ?: tab.url
            if (icon != null && iconUrl.isNotBlank()) {
                FaviconCache.put(iconUrl, icon)
            }
            callbacks.onFaviconReceived(tabId, icon)
        }

        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            val msg = consoleMessage ?: return false
            callbacks.onConsoleMessage(
                tabId = tab.id,
                level = DeveloperModeTools.ConsoleLevel.fromWebViewLevel(msg.messageLevel()),
                message = msg.message().orEmpty(),
                sourceId = msg.sourceId().orEmpty(),
                lineNumber = msg.lineNumber()
            )
            return true
        }

        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
            if (result == null) return false
            callbacks.onJsDialog(JsDialogState.Alert(url.orEmpty(), message.orEmpty(), result))
            return true
        }

        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
            if (result == null) return false
            callbacks.onJsDialog(JsDialogState.Confirm(url.orEmpty(), message.orEmpty(), result))
            return true
        }

        override fun onJsPrompt(
            view: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: JsPromptResult?
        ): Boolean {
            if (result == null) return false
            callbacks.onJsDialog(JsDialogState.Prompt(url.orEmpty(), message.orEmpty(), defaultValue.orEmpty(), result))
            return true
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view != null && callback != null) {
                callbacks.onShowCustomView(view, callback)
            }
        }

        override fun onHideCustomView() {
            callbacks.onHideCustomView()
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            if (filePathCallback == null) return false
            val acceptTypes = fileChooserParams?.acceptTypes ?: arrayOf("*/*")
            val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            callbacks.onFileChooserRequested(filePathCallback, acceptTypes, allowMultiple)
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            val req = request ?: return
            val origin = runCatching { Uri.parse(req.origin.toString()).host }.getOrNull().orEmpty()
            val wanted = buildList {
                if (req.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) add(SitePermission.CAMERA)
                if (req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) add(SitePermission.MICROPHONE)
            }
            if (wanted.isEmpty()) {
                runCatching { req.deny() }
                return
            }
            val granted = mutableSetOf<String>()
            var outstanding = wanted.size
            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
            wanted.forEach { permission ->
                callbacks.onSitePermissionRequest(tabId, origin, permission) { allowed ->
                    var shouldResolve = false
                    var grantArray: Array<String> = emptyArray()
                    synchronized(granted) {
                        if (allowed) {
                            when (permission) {
                                SitePermission.CAMERA -> granted.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                                SitePermission.MICROPHONE -> granted.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                                else -> Unit
                            }
                        }
                        outstanding -= 1
                        if (outstanding == 0) {
                            shouldResolve = true
                            grantArray = granted.toTypedArray()
                        }
                    }
                    if (shouldResolve) {
                        mainHandler.post {
                            runCatching {
                                if (grantArray.isEmpty()) req.deny() else req.grant(grantArray)
                            }
                        }
                    }
                }
            }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?
        ) {
            if (origin == null || callback == null) return
            val host = runCatching { Uri.parse(origin).host }.getOrNull().orEmpty()
            callbacks.onSitePermissionRequest(tab.id, host, SitePermission.LOCATION) { allowed ->
                callback.invoke(origin, allowed, true)
            }
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            if (resultMsg == null) return false
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            val openerUrl = view?.url.orEmpty().lowercase()
            val isLikelyAuthOpener = openerUrl.contains("login") ||
                openerUrl.contains("signin") ||
                openerUrl.contains("sign-in") ||
                openerUrl.contains("auth") ||
                openerUrl.contains("oauth") ||
                openerUrl.contains("accounts.google.") ||
                openerUrl.contains("accounts.youtube.com") ||
                openerUrl.contains("accounts.bansify.com") ||
                openerUrl.contains("login.microsoftonline.com") ||
                openerUrl.contains("login.live.com") ||
                openerUrl.contains("appleid.apple.com") ||
                openerUrl.contains("firebaseapp.com")
            val nowMs = System.currentTimeMillis()
            val recentTouch = lastUserTouchMs[tabId]?.let { (nowMs - it) in 0L..3_500L } == true
            if (!isUserGesture && !isDialog && !currentSettings.popupsAllowed && !isLikelyAuthOpener && !recentTouch) {
                return false
            }
            if (!isUserGesture && recentTouch) {
                lastUserTouchMs.remove(tabId)
            }
            val popupId = "popup_${System.currentTimeMillis()}_${popupCounter++}"
            val liveParentSnapshot = tab.copy(
                url = view?.url.orEmpty().ifBlank { tab.url },
                isDesktopSite = desktopModeTabs[tabId] == true,
                engineOverride = tabEngineOverrides[tabId]
            )
            val popup = createPopupWebView(popupId, liveParentSnapshot, currentSettings)
            transport.webView = popup
            resultMsg.sendToTarget()
            callbacks.onPopupTabCreated(popupId, isIncognito, openerTabId = tabId)
            return true
        }

        override fun onCloseWindow(window: WebView?) {
            if (!isIncognito) {
                runCatching { CookieManager.getInstance().flush() }
                if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW &&
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
                ) {
                    val closedUrl = window?.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                        ?: activePageHosts[tabId]?.let { "https://$it" }
                        ?: tab.url
                    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewCookiesToGeckoForUrl(
                        url = closedUrl,
                        isIncognito = false
                    )
                    tab.openerTabId?.let { openerId ->
                        activePageHosts[openerId]?.takeIf { it.isNotBlank() }?.let { openerHost ->
                            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewCookiesToGeckoForUrl(
                                url = "https://$openerHost",
                                isIncognito = false
                            )
                        }
                    }
                }
            }
            callbacks.onCloseWindowRequest(tab.id)
        }
    }
}

