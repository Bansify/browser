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

internal fun WebViewPool.injectForceZoom(webView: WebView) {
    val script = """
        (function() {
            var meta = document.querySelector('meta[name=viewport]');
            if (meta) {
                meta.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes');
            }
        })();
    """.trimIndent()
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
        wantDesktop = tab.isDesktopSite || settings.defaultDesktopSite
        desiredUa = if (wantDesktop) {
            UserAgentUtils.toDesktop(deviceUa).takeIf { it != deviceUa } ?: WebViewPool.DESKTOP_USER_AGENT
        } else {
            deviceUa
        }
    }
    if (ws.userAgentString != desiredUa) {
        ws.userAgentString = desiredUa
    }
    ws.useWideViewPort = wantDesktop
    ws.loadWithOverviewMode = wantDesktop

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

// Returns true ONLY for Bansify internal schemes (`bansify://`, `about:blank`) and first-party
// Bansify origins (`https://bansify.com` and `*.bansify.com` over HTTPS). Every third-party host
// returns false so `@JavascriptInterface` bridges are never exposed to arbitrary websites.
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
    return host == "bansify.com" || host.endsWith(".bansify.com")
}

@SuppressLint("JavascriptInterface")
internal fun WebViewPool.syncPasswordBridgeForOrigin(
    webView: WebView,
    tab: BrowserTab,
    url: String?
) {
    if (!tab.isIncognito && isInternalBridgeAllowedOrigin(url)) {
        webView.addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onCredentialsSubmitted(origin: String, username: String, password: String) {
                    if (!currentSettings.saveFormDataEnabled) return
                    if (!isInternalBridgeAllowedOrigin(origin)) return
                    val cleanOrigin = PasswordCrypto.extractOrigin(origin)
                    if (cleanOrigin.isBlank() || password.isBlank()) return
                    webView.post {
                        callbacks.onPasswordCaptureSubmitted(
                            tabId = tab.id,
                            origin = cleanOrigin,
                            username = username.trim(),
                            plainPassword = password
                        )
                    }
                }

                @JavascriptInterface
                fun onPasswordFieldDetected(origin: String, hasPasswordField: Boolean) {
                    if (!currentSettings.saveFormDataEnabled) return
                    if (!isInternalBridgeAllowedOrigin(origin)) return
                    val cleanOrigin = PasswordCrypto.extractOrigin(origin)
                    webView.post {
                        callbacks.onPasswordFieldDetected(
                            tabId = tab.id,
                            origin = cleanOrigin,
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



