package com.bansify.browser.browser

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.data.WebAppManifestInfo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun WebViewPool.extractReadableArticle(
    tabId: String,
    onResult: (title: String, paragraphs: List<String>) -> Unit
) {
    val wv = webViews[tabId]
    if (wv == null) {
        onResult("", emptyList())
        return
    }
    val js = """
        (function() {
            var title = document.title || '';
            var root = document.querySelector('article') || document.querySelector('main') || document.body;
            var nodes = root ? root.querySelectorAll('h1, h2, h3, p, li') : [];
            var out = [];
            for (var i = 0; i < nodes.length && out.length < 80; i++) {
                var t = (nodes[i].innerText || '').trim().replace(/\s+/g, ' ');
                if (t.length >= 25) out.push(t);
            }
            if (out.length === 0 && root && root.innerText) {
                var lines = root.innerText.split('\n');
                for (var j = 0; j < lines.length && out.length < 60; j++) {
                    var l = lines[j].trim();
                    if (l.length >= 20) out.push(l);
                }
            }
            return JSON.stringify({ title: title, paragraphs: out });
        })();
    """.trimIndent()
    wv.evaluateJavascript(js) { raw ->
        try {
            if (raw == null || raw == "null") {
                onResult(wv.title.orEmpty(), emptyList())
                return@evaluateJavascript
            }
            val jsonText = org.json.JSONTokener(raw).nextValue() as? String ?: raw
            val obj = org.json.JSONObject(jsonText)
            val title = obj.optString("title", wv.title.orEmpty())
            val arr = obj.optJSONArray("paragraphs")
            val list = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i).trim()
                    if (p.isNotEmpty()) list.add(p)
                }
            }
            onResult(title, list)
        } catch (_: Exception) {
            onResult(wv.title.orEmpty(), emptyList())
        }
    }
}

fun WebViewPool.fillCredentialInTab(
    tabId: String,
    username: String,
    plainPassword: String,
    onFilled: (Boolean) -> Unit = {}
) {
    val wv = webViews[tabId]
    if (wv == null) {
        onFilled(false)
        return
    }
    val js = PasswordCrypto.buildFillCredentialJs(username, plainPassword)
    wv.evaluateJavascript(js) { raw ->
        onFilled(raw?.trim() == "true")
    }
}

/**
 * Inspects `<link rel="manifest">` and fetches its JSON from inside the WebView context
 * (if available) to resolve the best name, start_url, and icon for "Add to Home screen".
 */
fun WebViewPool.inspectWebAppManifest(
    tab: BrowserTab,
    onResult: (WebAppManifestInfo) -> Unit
) {
    val wv = webViews[tab.id]
    if (wv == null || tab.isNewTab) {
        onResult(
            WebManifestParser.parseManifestJson(
                manifestJson = null,
                manifestBaseUrl = tab.url,
                fallbackTitle = tab.title,
                fallbackUrl = tab.url,
                fallbackFavicon = tab.favicon
            )
        )
        return
    }
    val js = """
        (function() {
            try {
                var manifestLink = document.querySelector('link[rel="manifest"]');
                var manifestHref = manifestLink ? manifestLink.href : '';
                var iconLink = document.querySelector('link[rel="apple-touch-icon"], link[rel="icon"], link[rel="shortcut icon"]');
                var iconHref = iconLink ? iconLink.href : '';
                var themeMeta = document.querySelector('meta[name="theme-color"]');
                var themeColor = themeMeta ? (themeMeta.getAttribute('content') || '') : '';
                return JSON.stringify({
                    manifestUrl: manifestHref || '',
                    pageTitle: document.title || '',
                    pageUrl: window.location.href || '',
                    pageIconUrl: iconHref || '',
                    themeColor: themeColor || ''
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()
    wv.evaluateJavascript(js) { raw ->
        try {
            if (raw.isNullOrBlank() || raw == "null") {
                onResult(
                    WebManifestParser.parseManifestJson(
                        manifestJson = null,
                        manifestBaseUrl = tab.url,
                        fallbackTitle = tab.title,
                        fallbackUrl = tab.url,
                        fallbackFavicon = tab.favicon
                    )
                )
                return@evaluateJavascript
            }
            val unquoted = org.json.JSONTokener(raw).nextValue() as? String ?: raw
            if (unquoted.isBlank()) {
                onResult(
                    WebManifestParser.parseManifestJson(
                        manifestJson = null,
                        manifestBaseUrl = tab.url,
                        fallbackTitle = tab.title,
                        fallbackUrl = tab.url,
                        fallbackFavicon = tab.favicon
                    )
                )
                return@evaluateJavascript
            }
            val obj = org.json.JSONObject(unquoted)
            val manifestUrl = obj.optString("manifestUrl", "")
            val pageTitle = obj.optString("pageTitle", "").ifBlank { tab.title }
            val pageUrl = obj.optString("pageUrl", "").ifBlank { tab.url }
            val pageIconUrl = obj.optString("pageIconUrl", "").takeIf { it.isNotBlank() }
            val themeColor = obj.optString("themeColor", "").takeIf { it.isNotBlank() }

            if (manifestUrl.startsWith("http://") || manifestUrl.startsWith("https://")) {
                poolScope.launch(Dispatchers.IO) {
                    val fetchedJson = runCatching {
                        val conn = (java.net.URL(manifestUrl).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 3500
                            readTimeout = 3500
                            instanceFollowRedirects = true
                        }
                        try {
                            if (conn.responseCode in 200..299) {
                                conn.inputStream.bufferedReader().use { it.readText() }
                            } else null
                        } finally {
                            conn.disconnect()
                        }
                    }.getOrNull()
                    val parsedInfo = WebManifestParser.parseManifestJson(
                        manifestJson = fetchedJson,
                        manifestBaseUrl = manifestUrl.ifBlank { pageUrl },
                        fallbackTitle = pageTitle,
                        fallbackUrl = pageUrl,
                        fallbackIconUrl = pageIconUrl,
                        fallbackThemeColor = themeColor,
                        fallbackFavicon = tab.favicon
                    )
                    withContext(Dispatchers.Main) {
                        onResult(parsedInfo)
                    }
                }
            } else {
                onResult(
                    WebManifestParser.parseManifestJson(
                        manifestJson = null,
                        manifestBaseUrl = pageUrl,
                        fallbackTitle = pageTitle,
                        fallbackUrl = pageUrl,
                        fallbackIconUrl = pageIconUrl,
                        fallbackThemeColor = themeColor,
                        fallbackFavicon = tab.favicon
                    )
                )
            }
        } catch (_: Exception) {
            onResult(
                WebManifestParser.parseManifestJson(
                    manifestJson = null,
                    manifestBaseUrl = tab.url,
                    fallbackTitle = tab.title,
                    fallbackUrl = tab.url,
                    fallbackFavicon = tab.favicon
                )
            )
        }
    }
}

fun WebViewPool.saveCurrentPageArchive(tabId: String, title: String, url: String) {
    val wv = webViews[tabId] ?: return
    val safeName = (title.ifBlank { UrlUtils.extractDisplayHost(url).ifBlank { "page" } })
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .take(40) + ".mht"
    val dir = File(
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
        "saved_pages"
    )
    if (!dir.exists()) dir.mkdirs()
    val destFile = File(dir, safeName)
    wv.saveWebArchive(destFile.absolutePath, false) { savedPath ->
        val actualPath = savedPath ?: destFile.absolutePath
        val size = runCatching { File(actualPath).length() }.getOrDefault(0L)
        callbacks.onDownloadStarted(
            fileName = safeName,
            url = url,
            mimeType = "multipart/related",
            sizeBytes = size,
            localPath = actualPath,
            managerId = -1L
        )
    }
}

internal fun rewriteMobileHostToDesktop(url: String): String {
    if (url.isBlank()) return url
    return runCatching {
        val uri = Uri.parse(url)
        val host = uri.host ?: return url
        val lower = host.lowercase()
        val newHost = when {
            lower.startsWith("m.") && host.length > 2 -> {
                val rest = host.substring(2)
                if (rest.count { it == '.' } == 1) "www.$rest" else rest
            }
            lower.startsWith("mobile.") && host.length > 7 -> {
                val rest = host.substring(7)
                if (rest.count { it == '.' } == 1) "www.$rest" else rest
            }
            lower.contains(".m.") -> host.replaceFirst(Regex("(?i)\\.m\\."), ".")
            else -> host
        }
        if (newHost != host) {
            uri.buildUpon().authority(
                if (uri.port != -1) "$newHost:${uri.port}" else newHost
            ).build().toString()
        } else {
            url
        }
    }.getOrDefault(url)
}

internal fun WebViewPool.injectViewportForMode(
    webView: WebView,
    isDesktop: Boolean,
    forceZoom: Boolean
) {
    val dm = webView.resources.displayMetrics
    val density = dm.density.takeIf { it > 0f } ?: 1f
    val rawWidthPx = webView.width.takeIf { it > 0 } ?: dm.widthPixels
    val screenWidthDp = (rawWidthPx / density).coerceIn(280f, 1280f)
    val desktopWidth = 1280
    val scaleStr = String.format(
        java.util.Locale.US,
        "%.4f",
        (screenWidthDp / desktopWidth.toFloat()).coerceIn(0.2f, 1.0f)
    )
    val script = if (isDesktop) {
        """
        (function() {
            var desiredContent = 'width=$desktopWidth, initial-scale=$scaleStr, minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes';
            var applyDesktopViewport = function() {
                var head = document.head || document.getElementsByTagName('head')[0] || document.documentElement;
                if (!head) return false;
                var metas = document.querySelectorAll('meta[name="viewport" i]');
                var meta = metas.length > 0 ? metas[0] : null;
                var changed = false;
                for (var i = 1; i < metas.length; i++) {
                    try {
                        if (metas[i].parentNode) {
                            metas[i].parentNode.removeChild(metas[i]);
                            changed = true;
                        }
                    } catch (e) {}
                }
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.setAttribute('name', 'viewport');
                    head.insertBefore(meta, head.firstChild);
                    changed = true;
                }
                if (!meta.hasAttribute('data-bansify-orig-vp')) {
                    meta.setAttribute('data-bansify-orig-vp', meta.getAttribute('content') || '');
                }
                if (meta.getAttribute('content') !== desiredContent) {
                    meta.setAttribute('content', desiredContent);
                    changed = true;
                }
                return changed;
            };
            var didChange = applyDesktopViewport();
            var observeRoot = document.documentElement || document.head;
            if (typeof MutationObserver !== 'undefined' && observeRoot && window.__bansifyDesktopVpRoot !== observeRoot) {
                if (window.__bansifyDesktopVpObserver) {
                    try { window.__bansifyDesktopVpObserver.disconnect(); } catch (e) {}
                }
                try {
                    window.__bansifyDesktopVpRoot = observeRoot;
                    window.__bansifyDesktopVpObserver = new MutationObserver(function() {
                        if (applyDesktopViewport()) {
                            try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                        }
                    });
                    window.__bansifyDesktopVpObserver.observe(observeRoot, {
                        childList: true,
                        subtree: true,
                        attributes: true,
                        attributeFilter: ['content', 'name']
                    });
                } catch (e) {}
            }
            if (window.__bansifyDesktopVpTimers) {
                for (var t = 0; t < window.__bansifyDesktopVpTimers.length; t++) {
                    try { clearTimeout(window.__bansifyDesktopVpTimers[t]); } catch (e) {}
                }
            }
            window.__bansifyDesktopVpTimers = [
                setTimeout(applyDesktopViewport, 200),
                setTimeout(applyDesktopViewport, 750)
            ];
            if (didChange) {
                try { window.dispatchEvent(new Event('resize')); } catch (e) {}
            }
        })();
        """.trimIndent()
    } else if (forceZoom) {
        """
        (function() {
            if (window.__bansifyDesktopVpTimers) {
                for (var t = 0; t < window.__bansifyDesktopVpTimers.length; t++) {
                    try { clearTimeout(window.__bansifyDesktopVpTimers[t]); } catch (e) {}
                }
                window.__bansifyDesktopVpTimers = null;
            }
            if (window.__bansifyDesktopVpObserver) {
                try { window.__bansifyDesktopVpObserver.disconnect(); } catch (e) {}
                try { delete window.__bansifyDesktopVpObserver; } catch (e) { window.__bansifyDesktopVpObserver = null; }
                window.__bansifyDesktopVpRoot = null;
            }
            var meta = document.querySelector('meta[name="viewport" i]');
            if (meta) {
                var orig = meta.getAttribute('data-bansify-orig-vp');
                if (orig !== null) meta.removeAttribute('data-bansify-orig-vp');
                var nextContent = 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes';
                if (meta.getAttribute('content') !== nextContent) {
                    meta.setAttribute('content', nextContent);
                    try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                }
            }
        })();
        """.trimIndent()
    } else {
        """
        (function() {
            if (window.__bansifyDesktopVpTimers) {
                for (var t = 0; t < window.__bansifyDesktopVpTimers.length; t++) {
                    try { clearTimeout(window.__bansifyDesktopVpTimers[t]); } catch (e) {}
                }
                window.__bansifyDesktopVpTimers = null;
            }
            if (window.__bansifyDesktopVpObserver) {
                try { window.__bansifyDesktopVpObserver.disconnect(); } catch (e) {}
                try { delete window.__bansifyDesktopVpObserver; } catch (e) { window.__bansifyDesktopVpObserver = null; }
                window.__bansifyDesktopVpRoot = null;
            }
            var meta = document.querySelector('meta[name="viewport" i]');
            if (meta && meta.hasAttribute('data-bansify-orig-vp')) {
                var orig = meta.getAttribute('data-bansify-orig-vp');
                meta.removeAttribute('data-bansify-orig-vp');
                if (orig && orig.length > 0) {
                    meta.setAttribute('content', orig);
                } else {
                    meta.setAttribute('content', 'width=device-width, initial-scale=1.0');
                }
                try { window.dispatchEvent(new Event('resize')); } catch (e) {}
            }
        })();
        """.trimIndent()
    }
    runCatching { webView.evaluateJavascript(script, null) }
}

private val BLOCKED_EXTERNAL_SCHEMES = setOf(
    "javascript",
    "file",
    "content",
    "data",
    "blob",
    "about",
    "vbscript"
)

/**
 * Shared external app / deep-link URI dispatcher used by both Android WebView and Mozilla
 * GeckoView (`upi://`, `intent://`, `mailto:`, `tel:`, `sms:`, `market://`, `whatsapp://`, etc.).
 * Blocks unsafe schemes and self-targeting intents; returns `true` when the URI was handled
 * (or blocked) externally and must not be loaded by the browser engine.
 */
fun handleExternalBrowserScheme(
    context: android.content.Context,
    uri: Uri,
    onFallbackUrl: ((String) -> Unit)? = null,
    onError: ((String) -> Unit)? = null
): Boolean {
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme.isBlank() || scheme in BLOCKED_EXTERNAL_SCHEMES) {
        return true
    }
    var fallbackUrl: String? = null
    return try {
        val intent = if (scheme == "intent") {
            val parsed = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                ?.trim()
                ?.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }
            // Strip component/selector/URI-grant flags and block self-targeting intents
            // so untrusted web pages cannot launch internal activities or probe app data.
            parsed.component = null
            parsed.selector = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.flags = parsed.flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ).inv()
            if (parsed.`package`?.equals(context.packageName, ignoreCase = true) == true) {
                return true
            }
            val targetDataScheme = parsed.data?.scheme?.lowercase().orEmpty()
            if (targetDataScheme in BLOCKED_EXTERNAL_SCHEMES) {
                return true
            }
            parsed
        } else {
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        val safeFallback = fallbackUrl
        if (safeFallback != null && onFallbackUrl != null) {
            onFallbackUrl(safeFallback)
        } else {
            onError?.invoke("No app found to open ${uri.scheme} link")
        }
        true
    } catch (_: Exception) {
        true
    }
}

internal fun WebViewPool.handleExternalScheme(
    uri: Uri,
    onFallbackUrl: ((String) -> Unit)? = null
): Boolean = handleExternalBrowserScheme(
    context = context,
    uri = uri,
    onFallbackUrl = onFallbackUrl,
    onError = { msg -> callbacks.onExternalUrlError(msg) }
)

@SuppressLint("SetJavaScriptEnabled")
internal fun WebViewPool.applySettingsToWebView(
    webView: WebView,
    tab: BrowserTab,
    settings: BrowserSettings
) {
    val ws = webView.settings
    if (ws.javaScriptEnabled != settings.javascriptEnabled) {
        ws.javaScriptEnabled = settings.javascriptEnabled
    }
    if (!ws.domStorageEnabled) {
        ws.domStorageEnabled = true
    }
    val wantDb = !tab.isIncognito
    if (ws.databaseEnabled != wantDb) {
        ws.databaseEnabled = wantDb
    }
    @Suppress("DEPRECATION")
    val wantSaveFormData = !tab.isIncognito && settings.saveFormDataEnabled
    @Suppress("DEPRECATION")
    if (ws.saveFormData != wantSaveFormData) {
        ws.saveFormData = wantSaveFormData
    }
    if (ws.loadsImagesAutomatically != settings.loadImagesEnabled) {
        ws.loadsImagesAutomatically = settings.loadImagesEnabled
    }
    val wantBlockNetworkImage = !settings.loadImagesEnabled
    if (ws.blockNetworkImage != wantBlockNetworkImage) {
        ws.blockNetworkImage = wantBlockNetworkImage
    }
    // Keep true so async OAuth / Sign in with Google popups (e.g. GSI / Firebase signInWithPopup)
    // reach WebChromeClient.onCreateWindow, where settings.popupsAllowed and user gesture are enforced.
    if (!ws.javaScriptCanOpenWindowsAutomatically) {
        ws.javaScriptCanOpenWindowsAutomatically = true
    }
    val wantMediaGesture = !settings.mediaAutoplayEnabled
    if (ws.mediaPlaybackRequiresUserGesture != wantMediaGesture) {
        ws.mediaPlaybackRequiresUserGesture = wantMediaGesture
    }
    val desiredTextZoom = settings.textZoomPercent.coerceIn(50, 200)
    if (ws.textZoom != desiredTextZoom) {
        ws.textZoom = desiredTextZoom
    }
    if (!ws.builtInZoomControls) {
        ws.builtInZoomControls = true
    }
    if (ws.displayZoomControls) {
        ws.displayZoomControls = false
    }
    if (!ws.supportZoom()) {
        ws.setSupportZoom(true)
    }
    if (ws.allowFileAccess) {
        ws.allowFileAccess = false
    }
    if (ws.allowContentAccess) {
        ws.allowContentAccess = false
    }
    val desiredMixedContent = if (settings.httpsFirstEnabled || settings.geckoHttpsOnlyMode) {
        WebSettings.MIXED_CONTENT_NEVER_ALLOW
    } else {
        WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    }
    if (ws.mixedContentMode != desiredMixedContent) {
        ws.mixedContentMode = desiredMixedContent
    }
    val desiredCacheMode = if (tab.isIncognito || desktopCacheBypassTabs.contains(tab.id)) {
        WebSettings.LOAD_NO_CACHE
    } else {
        WebSettings.LOAD_DEFAULT
    }
    if (ws.cacheMode != desiredCacheMode) {
        ws.cacheMode = desiredCacheMode
    }
    if (!ws.supportMultipleWindows()) {
        ws.setSupportMultipleWindows(true)
    }
    ws.setGeolocationEnabled(true)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val wantSafeBrowsing = settings.safeBrowsingLevel != SafeBrowsingLevel.NONE
        if (ws.safeBrowsingEnabled != wantSafeBrowsing) {
            ws.safeBrowsingEnabled = wantSafeBrowsing
        }
    }

    if (tab.engineOverride != null) {
        tabEngineOverrides[tab.id] = tab.engineOverride
    } else {
        tabEngineOverrides.remove(tab.id)
    }

    // Protect an in-flight Desktop Site toggle against stale Compose recompositions emitted
    // before ViewModel's combined activeTab StateFlow catches up.
    val pendingDesktop = pendingDesktopOverrides[tab.id]
    val effectiveIsDesktopSite = if (pendingDesktop != null) {
        if (tab.isDesktopSite == pendingDesktop) {
            pendingDesktopOverrides.remove(tab.id)
        }
        pendingDesktop
    } else {
        tab.isDesktopSite
    }

    val deviceUa = defaultUserAgents[tab.id]
        ?: UserAgentUtils.normalize(ws.userAgentString)
    val wantDesktop: Boolean
    val desiredUa: String
    if (tab.userAgentPreset != UserAgentPreset.DEFAULT) {
        desiredUa = UserAgentUtils.resolvePreset(
            preset = tab.userAgentPreset,
            deviceDefaultUa = deviceUa,
            customUserAgent = tab.customUserAgent
        )
        wantDesktop = tab.userAgentPreset == UserAgentPreset.DESKTOP_CHROME ||
            tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX ||
            (tab.userAgentPreset == UserAgentPreset.CUSTOM && !desiredUa.contains("Mobile", ignoreCase = true))
    } else {
        wantDesktop = effectiveIsDesktopSite ||
            (isTvModeActive && settings.tvForceDesktopSite)
        // Keep the HTTP User-Agent aligned with the underlying Blink/WebKit engine and its
        // Sec-CH-UA client-hint headers (Rule 7) so Google Search, GitHub, and Cloudflare
        // always serve full modern layouts and images instead of legacy fallback pages.
        desiredUa = if (wantDesktop) {
            UserAgentUtils.toDesktop(deviceUa).takeIf { it != deviceUa } ?: WebViewPool.DESKTOP_USER_AGENT
        } else {
            deviceUa
        }
    }
    desktopModeTabs[tab.id] = wantDesktop
    if (ws.userAgentString != desiredUa) {
        ws.userAgentString = desiredUa
    }
    if (!ws.useWideViewPort) {
        ws.useWideViewPort = true
    }
    if (!ws.loadWithOverviewMode) {
        ws.loadWithOverviewMode = true
    }
    if (ws.layoutAlgorithm != WebSettings.LayoutAlgorithm.NORMAL) {
        ws.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
    }

    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(settings.cookiesEnabled)
    // Driven strictly by the user's cookie policy (Rule 7). Never force third-party cookies
    // off in GeckoView mode because Android WebView's setAcceptThirdPartyCookies(false) blocks
    // cross-domain image/avatar CDNs (avatars.githubusercontent.com, lh3.googleusercontent.com).
    val allowThirdParty = when {
        !settings.cookiesEnabled -> false
        settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_ALL -> false
        settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_INCOGNITO && tab.isIncognito -> false
        else -> true
    }
    cookieManager.setAcceptThirdPartyCookies(webView, allowThirdParty)
}

internal const val PASSWORD_BRIDGE_NAME = "BansifyPasswordBridge"

/**
 * Returns true for URLs a password-manager bridge may attach to (Bansify internal/first-party
 * origins and any HTTPS origin; non-https third-party origins always return false).
 */
fun isInternalBridgeAllowedOrigin(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.trim().lowercase()
    if (lower.startsWith("bansify://") || lower == "about:blank") return true
    val colonIdx = lower.indexOf("://")
    if (colonIdx <= 0 || lower.substring(0, colonIdx) != "https") return false
    val authorityPart = lower.substring(colonIdx + 3).substringBefore('/').substringBefore('?').substringBefore('#')
    return authorityPart.substringBefore(':').trim().isNotEmpty()
}

internal class TabPasswordBridge(
    private val pool: WebViewPool,
    private val webView: WebView,
    private val tabId: String,
    @Volatile var currentPageOrigin: String
) {
    @Volatile
    private var lastSubmissionMs: Long = 0L

    @JavascriptInterface
    fun onCredentialsSubmitted(origin: String, username: String, password: String) {
        val activeOrigin = currentPageOrigin
        if (activeOrigin.isBlank() || !pool.currentSettings.saveFormDataEnabled || !isInternalBridgeAllowedOrigin(origin)) return
        val claimed = PasswordCrypto.extractOrigin(origin)
        val cleanUser = username.trim()
        if (claimed != activeOrigin ||
            claimed.isBlank() ||
            password.isBlank() ||
            cleanUser.length > MAX_USERNAME_LEN ||
            password.length > MAX_PASSWORD_LEN
        ) return
        val now = System.currentTimeMillis()
        if (now - lastSubmissionMs < MIN_SUBMISSION_INTERVAL_MS) return
        lastSubmissionMs = now
        webView.post {
            val liveOrigin = PasswordCrypto.extractOrigin(webView.url.orEmpty())
            if (liveOrigin != claimed || !isInternalBridgeAllowedOrigin(webView.url)) return@post
            pool.callbacks.onPasswordCaptureSubmitted(
                tabId = tabId,
                origin = claimed,
                username = cleanUser,
                plainPassword = password
            )
        }
    }

    @JavascriptInterface
    fun onPasswordFieldDetected(origin: String, hasPasswordField: Boolean) {
        val activeOrigin = currentPageOrigin
        if (activeOrigin.isBlank() || !pool.currentSettings.saveFormDataEnabled || !isInternalBridgeAllowedOrigin(origin)) return
        val claimed = PasswordCrypto.extractOrigin(origin)
        if (claimed != activeOrigin) return
        webView.post {
            val liveOrigin = PasswordCrypto.extractOrigin(webView.url.orEmpty())
            if (liveOrigin != claimed) return@post
            pool.callbacks.onPasswordFieldDetected(
                tabId = tabId,
                origin = claimed,
                hasPasswordField = hasPasswordField
            )
        }
    }

    companion object {
        private const val MIN_SUBMISSION_INTERVAL_MS = 1_500L
        private const val MAX_USERNAME_LEN = 256
        private const val MAX_PASSWORD_LEN = 512
    }
}

@SuppressLint("JavascriptInterface")
internal fun WebViewPool.attachPasswordBridge(
    webView: WebView,
    tab: BrowserTab
) {
    if (tab.isIncognito) return
    val initialOrigin = if (isInternalBridgeAllowedOrigin(tab.url)) {
        PasswordCrypto.extractOrigin(tab.url)
    } else {
        ""
    }
    val bridge = TabPasswordBridge(
        pool = this,
        webView = webView,
        tabId = tab.id,
        currentPageOrigin = initialOrigin
    )
    passwordBridges[tab.id] = bridge
    webView.addJavascriptInterface(bridge, PASSWORD_BRIDGE_NAME)
}

internal fun WebViewPool.syncPasswordBridgeForOrigin(
    webView: WebView,
    tabId: String,
    isIncognito: Boolean,
    url: String?
) {
    if (isIncognito) return
    val bridge = passwordBridges[tabId] ?: return
    bridge.currentPageOrigin = if (isInternalBridgeAllowedOrigin(url)) {
        PasswordCrypto.extractOrigin(url.orEmpty())
    } else {
        ""
    }
}

internal const val VIDEO_BRIDGE_NAME = "BansifyVideoBridge"

internal class TabVideoBridge(
    private val pool: WebViewPool,
    private val webView: WebView,
    private val tabId: String
) {
    @Volatile
    private var lastNotifyMs: Long = 0L

    @JavascriptInterface
    fun onVideoSourceDetected(videoUrl: String, pageTitle: String) {
        val cleanUrl = videoUrl.trim()
        if (cleanUrl.isBlank() || cleanUrl.length > MAX_VIDEO_URL_LEN) return
        val allowed = cleanUrl.equals("bansify://dom-video", ignoreCase = true) ||
            cleanUrl.startsWith("http://", ignoreCase = true) ||
            cleanUrl.startsWith("https://", ignoreCase = true)
        if (!allowed) return
        val now = System.currentTimeMillis()
        if (now - lastNotifyMs < MIN_VIDEO_NOTIFY_INTERVAL_MS) return
        lastNotifyMs = now
        val safeTitle = pageTitle.trim().take(MAX_VIDEO_TITLE_LEN)
        webView.post {
            pool.callbacks.onVideoDetected(
                tabId = tabId,
                videoUrl = cleanUrl,
                videoTitle = safeTitle
            )
        }
    }

    companion object {
        private const val MIN_VIDEO_NOTIFY_INTERVAL_MS = 500L
        private const val MAX_VIDEO_URL_LEN = 4096
        private const val MAX_VIDEO_TITLE_LEN = 240
    }
}

@SuppressLint("JavascriptInterface")
internal fun WebViewPool.attachVideoBridge(
    webView: WebView,
    tab: BrowserTab
) {
    val bridge = TabVideoBridge(
        pool = this,
        webView = webView,
        tabId = tab.id
    )
    videoBridges[tab.id] = bridge
    webView.addJavascriptInterface(bridge, VIDEO_BRIDGE_NAME)
}

internal val VIDEO_DETECTION_JS: String = """
    (function() {
        if (window.__bansifyVideoHooked) return;
        window.__bansifyVideoHooked = true;
        function resolveBestVideoUrl(v) {
            if (!v) return '';
            var src = v.currentSrc || v.src || '';
            if (!src || src.indexOf('blob:') === 0) {
                var sourceEl = v.querySelector('source[src]');
                if (sourceEl && sourceEl.src && sourceEl.src.indexOf('blob:') !== 0) {
                    src = sourceEl.src;
                }
            }
            if (src && (src.indexOf('http://') === 0 || src.indexOf('https://') === 0)) {
                return src;
            }
            return 'bansify://dom-video';
        }
        function notifyVideo(v) {
            try {
                if (!window.BansifyVideoBridge || !v) return;
                var player = document.querySelector('.html5-video-player');
                if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
                    return;
                }
                var url = resolveBestVideoUrl(v);
                if (url) {
                    window.BansifyVideoBridge.onVideoSourceDetected(url, document.title || '');
                }
            } catch (_) {}
        }
        document.addEventListener('play', function(e) {
            if (e && e.target && e.target.tagName === 'VIDEO') {
                notifyVideo(e.target);
            }
        }, true);
        document.addEventListener('loadedmetadata', function(e) {
            if (e && e.target && e.target.tagName === 'VIDEO') {
                notifyVideo(e.target);
            }
        }, true);
        var existing = document.querySelector('video');
        if (existing && (existing.currentSrc || existing.src || !existing.paused)) {
            notifyVideo(existing);
        }
    })();
""".trimIndent()




