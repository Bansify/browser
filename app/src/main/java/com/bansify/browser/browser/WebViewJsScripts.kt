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
                Thread {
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
                    wv.post {
                        onResult(
                            WebManifestParser.parseManifestJson(
                                manifestJson = fetchedJson,
                                manifestBaseUrl = manifestUrl.ifBlank { pageUrl },
                                fallbackTitle = pageTitle,
                                fallbackUrl = pageUrl,
                                fallbackIconUrl = pageIconUrl,
                                fallbackThemeColor = themeColor,
                                fallbackFavicon = tab.favicon
                            )
                        )
                    }
                }.start()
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
    val script = if (isDesktop) {
        """
        (function() {
            var desktopWidth = 1280;
            var sw = Math.min(window.screen ? window.screen.width : 390, window.outerWidth || 390);
            if (!sw || sw <= 0 || sw > 960) sw = 390;
            var scale = Math.max(0.2, Math.min(1.0, sw / desktopWidth)).toFixed(4);
            var head = document.head || document.getElementsByTagName('head')[0] || document.documentElement;
            if (!head) return;
            var meta = document.querySelector('meta[name="viewport"]');
            if (!meta) {
                meta = document.createElement('meta');
                meta.setAttribute('name', 'viewport');
                head.appendChild(meta);
            }
            if (!meta.hasAttribute('data-bansify-orig-vp')) {
                meta.setAttribute('data-bansify-orig-vp', meta.getAttribute('content') || '');
            }
            meta.setAttribute(
                'content',
                'width=' + desktopWidth + ', initial-scale=' + scale + ', minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes'
            );
        })();
        """.trimIndent()
    } else if (forceZoom) {
        """
        (function() {
            var meta = document.querySelector('meta[name="viewport"]');
            if (meta) {
                var orig = meta.getAttribute('data-bansify-orig-vp');
                if (orig !== null) meta.removeAttribute('data-bansify-orig-vp');
                meta.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes');
            }
        })();
        """.trimIndent()
    } else {
        """
        (function() {
            var meta = document.querySelector('meta[name="viewport"]');
            if (meta && meta.hasAttribute('data-bansify-orig-vp')) {
                var orig = meta.getAttribute('data-bansify-orig-vp');
                meta.removeAttribute('data-bansify-orig-vp');
                if (orig && orig.length > 0) {
                    meta.setAttribute('content', orig);
                } else {
                    meta.setAttribute('content', 'width=device-width, initial-scale=1.0');
                }
            }
        })();
        """.trimIndent()
    }
    webView.evaluateJavascript(script, null)
}

internal fun WebViewPool.handleExternalScheme(uri: Uri): Boolean {
    return try {
        val intent = if (uri.scheme.equals("intent", ignoreCase = true)) {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        callbacks.onExternalUrlError("No app found to open ${uri.scheme} link")
        true
    } catch (_: Exception) {
        true
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun WebViewPool.applySettingsToWebView(
    webView: WebView,
    tab: BrowserTab,
    settings: BrowserSettings
) {
    val ws = webView.settings
    ws.javaScriptEnabled = settings.javascriptEnabled
    ws.domStorageEnabled = !tab.isIncognito
    ws.databaseEnabled = !tab.isIncognito
    ws.loadsImagesAutomatically = settings.loadImagesEnabled
    ws.javaScriptCanOpenWindowsAutomatically = settings.popupsAllowed
    ws.mediaPlaybackRequiresUserGesture = !settings.mediaAutoplayEnabled
    ws.textZoom = settings.textZoomPercent.coerceIn(50, 200)
    ws.builtInZoomControls = true
    ws.displayZoomControls = false
    ws.setSupportZoom(true)
    ws.allowFileAccess = false
    ws.allowContentAccess = true
    ws.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    ws.cacheMode = if (tab.isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
    ws.setSupportMultipleWindows(true)
    ws.setGeolocationEnabled(true)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ws.safeBrowsingEnabled = settings.safeBrowsingLevel != SafeBrowsingLevel.NONE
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
            (tab.userAgentPreset == UserAgentPreset.CUSTOM && !desiredUa.contains("Mobile", ignoreCase = true))
    } else {
        wantDesktop = tab.isDesktopSite ||
            settings.defaultDesktopSite ||
            (isTvModeActive && settings.tvForceDesktopSite)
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
    ws.useWideViewPort = wantDesktop
    ws.loadWithOverviewMode = wantDesktop
    ws.layoutAlgorithm = if (wantDesktop) {
        WebSettings.LayoutAlgorithm.NORMAL
    } else {
        WebSettings.LayoutAlgorithm.NARROW_COLUMNS
    }

    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(settings.cookiesEnabled)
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
 * Returns true for URLs a password-manager bridge may attach to.
 *
 * Two cases:
 * 1. Bansify internal/first-party origins (`bansify://`, `about:blank`, `https://bansify.com`,
 *    HTTPS subdomains of bansify.com) — used for service embeds and account pages.
 * 2. Any other **https** origin — real login pages (github.com, banks, …). Capture is only
 *    ever surfaced to the user as a confirm/save sheet; the bridge never auto-saves, and
 *    `http://` origins are refused so passwords never travel in cleartext.
 *
 * Non-https third-party origins always return false.
 *
 * The page's own origin is authenticated in [syncPasswordBridgeForOrigin]: a hostile page
 * cannot claim another site's origin to the ViewModel.
 */
fun isInternalBridgeAllowedOrigin(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    val lower = trimmed.lowercase()
    if (lower.startsWith("bansify://") || lower == "about:blank") return true
    val colonIdx = lower.indexOf("://")
    if (colonIdx <= 0) return false
    val scheme = lower.substring(0, colonIdx)
    if (scheme != "https") return false
    val authorityPart = lower.substring(colonIdx + 3).substringBefore('/').substringBefore('?').substringBefore('#')
    val host = authorityPart.substringBefore(':').trim()
    if (host.isEmpty()) return false
    // First-party Bansify (explicit, for clarity) and every other https host.
    return true
}

@SuppressLint("JavascriptInterface")
internal fun WebViewPool.syncPasswordBridgeForOrigin(
    webView: WebView,
    tab: BrowserTab,
    url: String?
) {
    val pageOrigin = PasswordCrypto.extractOrigin(url.orEmpty())
    if (!tab.isIncognito && isInternalBridgeAllowedOrigin(url)) {
        webView.addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onCredentialsSubmitted(origin: String, username: String, password: String) {
                    if (!currentSettings.saveFormDataEnabled) return
                    if (!isInternalBridgeAllowedOrigin(origin)) return
                    // Hostile pages must not claim another site's origin.
                    val claimed = PasswordCrypto.extractOrigin(origin)
                    if (claimed != pageOrigin) return
                    if (claimed.isBlank() || password.isBlank()) return
                    webView.post {
                        callbacks.onPasswordCaptureSubmitted(
                            tabId = tab.id,
                            origin = claimed,
                            username = username.trim(),
                            plainPassword = password
                        )
                    }
                }

                @JavascriptInterface
                fun onPasswordFieldDetected(origin: String, hasPasswordField: Boolean) {
                    if (!currentSettings.saveFormDataEnabled) return
                    if (!isInternalBridgeAllowedOrigin(origin)) return
                    val claimed = PasswordCrypto.extractOrigin(origin)
                    if (claimed != pageOrigin) return
                    webView.post {
                        callbacks.onPasswordFieldDetected(
                            tabId = tab.id,
                            origin = claimed,
                            hasPasswordField = hasPasswordField
                        )
                    }
                }
            },
            PASSWORD_BRIDGE_NAME
        )
    } else {
        webView.removeJavascriptInterface(PASSWORD_BRIDGE_NAME)
    }
}



