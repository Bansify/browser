package com.bansify.browser.ui.screens

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.CookieManager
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
import androidx.core.net.toUri
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.attachWebViewStepScrollSound
import java.net.URI
import kotlin.math.abs

/**
 * Result of classifying a navigation URL inside a Bansify Service container.
 */
sealed interface ServiceNavAction {
    /** Host belongs to `bansify.com` / `*.bansify.com` (or internal web scheme) — keep inside container. */
    data object AllowInContainer : ServiceNavAction

    /** Any non-Bansify http(s) host — open in a real browser tab and close the container. */
    data class OpenInBrowserTab(val url: String) : ServiceNavAction

    /** External intent schemes such as `mailto:` and `tel:` — hand off to Android. */
    data class OpenExternalScheme(val uriString: String) : ServiceNavAction
}

/**
 * Pure URL routing classifier for the chrome-less Bansify Services container:
 * - `*.bansify.com` and `bansify.com` stay inside the container.
 * - Any other http(s) host opens in a real browser tab so the user is never trapped.
 * - `mailto:`, `tel:`, and other non-web schemes delegate to the Android system handler.
 */
fun classifyServiceNavigation(rawUrl: String): ServiceNavAction {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ServiceNavAction.AllowInContainer

    val scheme = trimmed.substringBefore(':', "").lowercase()
    if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") {
        return ServiceNavAction.AllowInContainer
    }
    if (scheme == "mailto" || scheme == "tel") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }
    if (scheme != "http" && scheme != "https") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }

    val host = extractHostLowercase(trimmed)
    return if (isBansifyServiceHost(host)) {
        ServiceNavAction.AllowInContainer
    } else {
        ServiceNavAction.OpenInBrowserTab(trimmed)
    }
}

/**
 * Returns true strictly for `bansify.com` and its subdomains (`*.bansify.com`).
 */
fun isBansifyServiceHost(host: String?): Boolean {
    val clean = host?.trim()?.lowercase().orEmpty()
    if (clean.isEmpty()) return false
    return clean == "bansify.com" || clean.endsWith(".bansify.com")
}

/**
 * Removes the `embed=1` query parameter when promoting a service page into a regular browser tab
 * so the site restores its normal browser navigation chrome.
 */
fun stripServiceEmbedParam(url: String): String {
    val trimmed = url.trim()
    if (!trimmed.contains("embed=1")) return trimmed
    val hashIndex = trimmed.indexOf('#')
    val fragment = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
    val withoutFragment = if (hashIndex >= 0) trimmed.substring(0, hashIndex) else trimmed
    val qIndex = withoutFragment.indexOf('?')
    if (qIndex < 0) return trimmed
    val base = withoutFragment.substring(0, qIndex)
    val query = withoutFragment.substring(qIndex + 1)
    val remainingParams = query.split('&').filter { it.isNotEmpty() && it != "embed=1" }
    return if (remainingParams.isEmpty()) {
        base + fragment
    } else {
        "$base?${remainingParams.joinToString("&")}$fragment"
    }
}

private fun extractHostLowercase(url: String): String {
    val fromJavaUri = runCatching { URI(url).host }.getOrNull()
    if (!fromJavaUri.isNullOrBlank()) return fromJavaUri.lowercase()
    val afterScheme = url.substringAfter("://", "")
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    return hostPort.substringBefore(':').trim().lowercase()
}

/**
 * Lightweight WebView subclass that supports natural pull-to-refresh only when scrolled to the
 * very top (`scrollY == 0` and cannot scroll up further), feeding progress directly into Compose's
 * accent-colored indicator without adding external view dependencies.
 */
internal class ServicePullRefreshWebView(context: Context) : WebView(context) {
    var onPullFractionChange: (Float) -> Unit = {}
    var onPullRefreshTriggered: () -> Unit = {}
    var pullEnabled: Boolean = true
    @Volatile
    var adBlockAllowlist: Set<String> = emptySet()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val refreshThresholdPx = 140f * resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var lastY = 0f
    private var pullOriginY = 0f
    private var pulling = false
    private var overscrolledAtTop = false
    private var currentFraction = 0f

    override fun onOverScrolled(
        scrollX: Int,
        scrollY: Int,
        clampedX: Boolean,
        clampedY: Boolean
    ) {
        super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
        if (clampedY && scrollY <= 0) {
            overscrolledAtTop = true
        } else if (scrollY > 0) {
            overscrolledAtTop = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!pullEnabled) {
            resetPull()
            return super.onTouchEvent(event)
        }
        // Always let Chromium/Blink process the touch event first so internal scrollable
        // DOM elements (e.g. Mail list, Drive file list, Notes, Pay) scroll without interruption
        // and fire onOverScrolled(clampedY = true, scrollY = 0) ONLY when genuinely at the top.
        val handled = super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                lastY = event.y
                pullOriginY = event.y
                pulling = false
                overscrolledAtTop = false
                currentFraction = 0f
            }

            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - startY
                val dx = event.x - startX
                val stepDy = event.y - lastY
                lastY = event.y

                if (stepDy < -touchSlop) {
                    overscrolledAtTop = false
                    if (pulling && event.y <= pullOriginY) {
                        resetPull()
                    }
                }

                val atRootTop = scrollY == 0 && !canScrollVertically(-1)
                if (!pulling && overscrolledAtTop && atRootTop && dy > touchSlop * 2 && dy > abs(dx) * 1.6f) {
                    pulling = true
                    pullOriginY = event.y
                }
                if (pulling) {
                    val pullDy = event.y - pullOriginY
                    if (pullDy <= 0f) {
                        resetPull()
                    } else {
                        val dampened = (pullDy * 0.55f / refreshThresholdPx).coerceIn(0f, 1.35f)
                        currentFraction = dampened
                        onPullFractionChange(dampened)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    val shouldRefresh = event.actionMasked == MotionEvent.ACTION_UP && currentFraction >= 1f
                    resetPull()
                    overscrolledAtTop = false
                    if (shouldRefresh) {
                        onPullRefreshTriggered()
                    }
                } else {
                    overscrolledAtTop = false
                }
            }
        }
        return handled
    }

    private fun resetPull() {
        if (pulling || currentFraction != 0f) {
            pulling = false
            currentFraction = 0f
            onPullFractionChange(0f)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
internal fun configureServiceWebView(
    webView: ServicePullRefreshWebView,
    context: Context,
    settings: BrowserSettings,
    adBlockAllowlist: Set<String> = emptySet(),
    canvasBgArgb: Int,
    onUrlChanged: (String) -> Unit,
    onLoadingStateChange: (isLoading: Boolean, progress: Int) -> Unit,
    onMainFrameError: () -> Unit,
    onOpenInRealTab: (String) -> Unit,
    onFileChooserRequested: ((ValueCallback<Array<Uri>>, Array<String>, Boolean) -> Unit)?
) {
    webView.adBlockAllowlist = adBlockAllowlist
    webView.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )
    webView.isFocusable = true
    webView.isFocusableInTouchMode = true
    webView.setBackgroundColor(canvasBgArgb)

    var lastTouchMs = 0L
    webView.setOnTouchListener { _, event ->
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN ||
            event.actionMasked == android.view.MotionEvent.ACTION_UP
        ) {
            lastTouchMs = System.currentTimeMillis()
        }
        false
    }

    val ws = webView.settings
    ws.javaScriptEnabled = settings.javascriptEnabled
    ws.domStorageEnabled = true
    ws.databaseEnabled = true
    ws.loadsImagesAutomatically = settings.loadImagesEnabled
    ws.blockNetworkImage = !settings.loadImagesEnabled
    ws.javaScriptCanOpenWindowsAutomatically = true
    ws.mediaPlaybackRequiresUserGesture = !settings.mediaAutoplayEnabled
    ws.textZoom = settings.textZoomPercent.coerceIn(50, 200)
    ws.builtInZoomControls = true
    ws.displayZoomControls = false
    ws.setSupportZoom(true)
    ws.allowFileAccess = false
    ws.allowContentAccess = false
    ws.mixedContentMode = if (settings.httpsFirstEnabled || settings.geckoHttpsOnlyMode) {
        WebSettings.MIXED_CONTENT_NEVER_ALLOW
    } else {
        WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    }
    ws.cacheMode = WebSettings.LOAD_DEFAULT
    ws.setSupportMultipleWindows(true)
    ws.useWideViewPort = true
    ws.loadWithOverviewMode = true

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ws.safeBrowsingEnabled = settings.safeBrowsingLevel != SafeBrowsingLevel.NONE
    }

    // Normalised UA (no `; wv`, no `Version/4.0`) so Bansify services & auth never treat it as an embedded WebView.
    ws.userAgentString = UserAgentUtils.normalize(ws.userAgentString)

    // Share *.bansify.com cookies with accounts.bansify.com (same-site SSO inside the
    // container). acceptCookie still respects the user's global cookie setting; third-party
    // follows the privacy policy instead of being forced on.
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(settings.cookiesEnabled)
    val allowThirdParty = when {
        !settings.cookiesEnabled -> false
        settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_ALL -> false
        else -> true
    }
    cookieManager.setAcceptThirdPartyCookies(webView, allowThirdParty)

    webView.attachWebViewStepScrollSound()

    // Reuse the shared AdBlocker instance; main frame is never blocked, and user allowlist is respected.
    val serviceAdBlocker = com.bansify.browser.browser.WebViewPool.active?.adBlockerInstance()
        ?: com.bansify.browser.browser.AdBlocker(context.applicationContext)
    var currentPageHost = ""

    webView.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            if (request == null) return null
            val url = request.url?.toString() ?: return null
            val host = request.url?.host.orEmpty().lowercase()
            val isMain = request.isForMainFrame
            if (isMain && host.isNotBlank()) {
                currentPageHost = host
            }
            if (!isMain && (host == "localhost" || host == "127.0.0.1")) {
                return serviceAdBlocker.emptyResponse()
            }
            if (!settings.adBlockEnabled) return null
            if (host.isNotBlank() &&
                (isBansifyServiceHost(host) || com.bansify.browser.browser.AdBlocker.isProtectedSsoHost(host))
            ) {
                return null
            }
            val allowedHosts = webView.adBlockAllowlist
            if (allowedHosts.isNotEmpty() &&
                ((host.isNotBlank() && com.bansify.browser.browser.AdBlocker.matchHost(host, allowedHosts)) ||
                    (currentPageHost.isNotBlank() && com.bansify.browser.browser.AdBlocker.matchHost(currentPageHost, allowedHosts)))
            ) {
                return null
            }
            return if (
                serviceAdBlocker.shouldBlock(
                    url = url,
                    isForMainFrame = isMain,
                    allowlistedHosts = allowedHosts,
                    pageHost = currentPageHost
                )
            ) {
                serviceAdBlocker.emptyResponse()
            } else {
                null
            }
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return false
            val url = uri.toString()
            if (request.isForMainFrame.not() && (uri.scheme == "http" || uri.scheme == "https")) {
                return false
            }
            return when (val action = classifyServiceNavigation(url)) {
                ServiceNavAction.AllowInContainer -> false
                is ServiceNavAction.OpenInBrowserTab -> {
                    onOpenInRealTab(action.url)
                    true
                }
                is ServiceNavAction.OpenExternalScheme -> {
                    launchExternalScheme(context, action.uriString, onFallbackUrl = onOpenInRealTab)
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val actualUrl = url ?: return
            if (actualUrl == "about:blank") return
            onUrlChanged(actualUrl)
            onLoadingStateChange(true, 15)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val actualUrl = url ?: return
            if (actualUrl == "about:blank") return
            onUrlChanged(actualUrl)
            runCatching { CookieManager.getInstance().flush() }
            onLoadingStateChange(false, 100)
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            if (request?.isForMainFrame != true) return
            onMainFrameError()
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?
        ) {
            handler?.cancel()
            onMainFrameError()
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            onLoadingStateChange(newProgress < 100, newProgress)
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            if (resultMsg == null) return false
            val recentTouch = (System.currentTimeMillis() - lastTouchMs) in 0L..3_500L
            if (!isUserGesture && !isDialog && !settings.popupsAllowed && !recentTouch) {
                return false
            }
            if (!isUserGesture && recentTouch) {
                lastTouchMs = 0L
            }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            val popupProbe = WebView(context)
            var dispatched = false
            var destroyed = false

            fun destroyProbeOnce() {
                if (destroyed) return
                destroyed = true
                destroyServiceWebView(popupProbe)
            }

            val cleanupRunnable = Runnable { destroyProbeOnce() }
            popupProbe.postDelayed(cleanupRunnable, 4_000L)

            fun dispatchAndDispose(targetUrl: String) {
                if (dispatched) return
                val trimmed = targetUrl.trim()
                if (trimmed.isEmpty() || trimmed == "about:blank") return
                dispatched = true
                popupProbe.removeCallbacks(cleanupRunnable)
                when (val action = classifyServiceNavigation(trimmed)) {
                    is ServiceNavAction.OpenExternalScheme -> {
                        launchExternalScheme(context, action.uriString, onFallbackUrl = onOpenInRealTab)
                    }
                    else -> onOpenInRealTab(stripServiceEmbedParam(trimmed))
                }
                popupProbe.post { destroyProbeOnce() }
            }

            popupProbe.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    probeView: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString().orEmpty()
                    if (target.isNotBlank()) {
                        dispatchAndDispose(target)
                        return true
                    }
                    return false
                }

                override fun onPageStarted(probeView: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank() && url != "about:blank") {
                        dispatchAndDispose(url)
                    }
                }
            }
            transport.webView = popupProbe
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            if (filePathCallback == null || onFileChooserRequested == null) return false
            val acceptTypes = fileChooserParams?.acceptTypes ?: arrayOf("*/*")
            val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            onFileChooserRequested(filePathCallback, acceptTypes, allowMultiple)
            return true
        }
    }

    webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) return@setDownloadListener
        val fileName = com.bansify.browser.browser.WebViewPool.sanitizeDownloadFileName(
            URLUtil.guessFileName(url, contentDisposition, mimeType)
        )
        val resolvedMime = mimeType.ifBlank { "application/octet-stream" }
        runCatching {
            val notifyVisibility = if (settings.downloadNotificationsEnabled) {
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            } else {
                DownloadManager.Request.VISIBILITY_HIDDEN
            }
            val request = DownloadManager.Request(url.toUri()).apply {
                setMimeType(resolvedMime)
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                addRequestHeader("User-Agent", userAgent)
                setTitle(fileName)
                setNotificationVisibility(notifyVisibility)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
        }
    }
}

internal fun destroyServiceWebView(webView: WebView) {
    runCatching {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.onPause()
        webView.clearHistory()
        webView.removeAllViews()
        webView.destroy()
    }
}

private val BLOCKED_SERVICE_EXTERNAL_SCHEMES = setOf(
    "javascript",
    "file",
    "content",
    "data",
    "blob",
    "about",
    "vbscript"
)

private fun launchExternalScheme(
    context: Context,
    rawUri: String,
    onFallbackUrl: ((String) -> Unit)? = null
) {
    val uri = runCatching { rawUri.toUri() }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme.isBlank() || scheme in BLOCKED_SERVICE_EXTERNAL_SCHEMES) return
    var fallbackUrl: String? = null
    runCatching {
        val intent = if (scheme == "intent") {
            val parsed = Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME)
            fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                ?.trim()
                ?.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }
            parsed.component = null
            parsed.selector = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.flags = parsed.flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ).inv()
            if (parsed.`package`?.equals(context.packageName, ignoreCase = true) == true) return
            val targetDataScheme = parsed.data?.scheme?.lowercase().orEmpty()
            if (targetDataScheme in BLOCKED_SERVICE_EXTERNAL_SCHEMES) return
            parsed
        } else {
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        val safeFallback = fallbackUrl
        if (!safeFallback.isNullOrBlank()) {
            onFallbackUrl?.invoke(safeFallback)
        }
    }
}
