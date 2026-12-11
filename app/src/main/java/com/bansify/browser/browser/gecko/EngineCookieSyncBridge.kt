package com.bansify.browser.browser.gecko

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import com.bansify.browser.data.PasswordCrypto
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/**
 * Bidirectional Cookie & Login Session Synchronization Bridge between Android System WebView
 * ([CookieManager]) and Mozilla GeckoView ([GeckoRuntime] via built-in system WebExtension).
 *
 * Ensures that when a user signs into any website (Google, YouTube, GitHub, Bansify, etc.) in
 * WebView and switches to GeckoView — or signs in on GeckoView and switches to WebView — their
 * login session and cookies (including HttpOnly cookies) remain seamlessly active in both engines.
 */
object EngineCookieSyncBridge {

    private const val TAG = "EngineCookieSyncBridge"
    const val BUILTIN_COOKIE_SYNC_ID = "cookie-sync@bansify.com"
    const val BUILTIN_COOKIE_SYNC_URI = "resource://android/assets/extensions/bansify-cookie-sync/"
    private const val NATIVE_APP_NAME = "bansifyCookieBridge"
    private const val DEDUP_WINDOW_MS = 3_000L

    @Volatile
    private var boundRuntime: GeckoRuntime? = null

    @Volatile
    private var activePort: WebExtension.Port? = null

    @Volatile
    var cookiesEnabled: Boolean = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val recentSyncedSignatures = ConcurrentHashMap<String, Long>()
    private val lastWebViewCookieNamesByOrigin = ConcurrentHashMap<String, Set<String>>()
    private val pendingUrlQueue: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var lastGeckoPasswordSubmitMs: Long = 0L

    /**
     * Known URLs and primary authentication domains whose cookies are synchronized between
     * WebView's [CookieManager] and GeckoView's cookie store.
     */
    private val trackedUrls: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().apply {
        addAll(
            listOf(
                "https://bansify.com",
                "https://accounts.bansify.com",
                "https://mail.bansify.com",
                "https://drive.bansify.com",
                "https://notes.bansify.com",
                "https://pay.bansify.com",
                "https://google.com",
                "https://www.google.com",
                "https://accounts.google.com",
                "https://myaccount.google.com",
                "https://youtube.com",
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://github.com",
                "https://api.github.com",
                "https://gist.github.com",
                "https://x.com",
                "https://twitter.com",
                "https://reddit.com",
                "https://www.reddit.com",
                "https://instagram.com",
                "https://www.instagram.com",
                "https://facebook.com",
                "https://m.facebook.com",
                "https://www.facebook.com",
                "https://linkedin.com",
                "https://www.linkedin.com",
                "https://microsoft.com",
                "https://login.live.com",
                "https://login.microsoftonline.com",
                "https://amazon.in",
                "https://www.amazon.in",
                "https://amazon.com",
                "https://www.amazon.com",
                "https://flipkart.com",
                "https://www.flipkart.com",
                "https://chatgpt.com",
                "https://claude.ai",
                "https://wikipedia.org"
            )
        )
    }

    /**
     * Installs and binds the built-in system cookie-sync WebExtension on [runtime].
     * Safe to call multiple times; no-ops if already bound to the same [GeckoRuntime].
     */
    fun bind(runtime: GeckoRuntime) {
        if (boundRuntime === runtime && activePort != null) return
        boundRuntime = runtime
        runCatching {
            runtime.webExtensionController
                .ensureBuiltIn(BUILTIN_COOKIE_SYNC_URI, BUILTIN_COOKIE_SYNC_ID)
                .accept(
                    { extension ->
                        if (extension != null) {
                            attachMessageDelegate(extension)
                            Log.i(TAG, "Built-in cookie sync bridge bound (${extension.id})")
                        }
                    },
                    { t ->
                        Log.w(TAG, "Failed to ensureBuiltIn cookie sync extension", t)
                    }
                )
        }.onFailure { t ->
            Log.w(TAG, "Error binding EngineCookieSyncBridge", t)
        }
    }

    private fun attachMessageDelegate(extension: WebExtension) {
        val messageDelegate = object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                activePort = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        handleExtensionMessage(message)
                    }

                    override fun onDisconnect(port: WebExtension.Port) {
                        if (activePort === port) {
                            activePort = null
                        }
                    }
                })
                // Immediately push all WebView cookies into GeckoView upon port connection
                pushAllWebViewCookiesToGecko(isInitialBootstrap = true)
                flushPendingUrlQueue()
            }
        }
        extension.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
    }

    private const val MAX_TRACKED_URLS = 250

    /**
     * Dynamically seeds [trackedUrls] from the user's open tabs, bookmarks, shortcuts, and recent
     * history so dual-engine cookie sync covers any website the user actually uses, not only the
     * built-in default SSO list.
     */
    fun registerKnownUrls(urls: Collection<String>) {
        if (!cookiesEnabled || urls.isEmpty()) return
        val newlyAdded = mutableSetOf<String>()
        for (rawUrl in urls) {
            if (trackedUrls.size >= MAX_TRACKED_URLS) break
            val normalized = normalizeOriginUrl(rawUrl) ?: continue
            if (trackedUrls.add(normalized)) {
                newlyAdded.add(normalized)
            }
            val host = runCatching { Uri.parse(normalized).host?.lowercase() }.getOrNull().orEmpty()
            val baseDomain = extractBaseDomainFromHost(host)
            if (baseDomain.isNotBlank() && baseDomain != host && trackedUrls.size < MAX_TRACKED_URLS) {
                val baseUrl = "https://$baseDomain"
                if (trackedUrls.add(baseUrl)) {
                    newlyAdded.add(baseUrl)
                }
            }
        }
        if (newlyAdded.isNotEmpty()) {
            val port = activePort
            if (port != null) {
                pushWebViewCookiesForUrls(port, newlyAdded, isInitialBootstrap = false)
            } else {
                pendingUrlQueue.addAll(newlyAdded)
            }
        }
    }

    /**
     * Called when WebView starts or finishes loading a non-incognito page, or before switching
     * engines to GeckoView. Pushes all WebView cookies for [url] (and related SSO domains) to GeckoView.
     */
    fun syncWebViewCookiesToGeckoForUrl(url: String?, isIncognito: Boolean = false) {
        if (isIncognito || !cookiesEnabled || url.isNullOrBlank()) return
        val relatedUrls = expandRelatedCookieUrls(url)
        if (relatedUrls.isEmpty()) return
        if (trackedUrls.size < MAX_TRACKED_URLS) {
            trackedUrls.addAll(relatedUrls)
        }

        val port = activePort
        if (port == null) {
            pendingUrlQueue.addAll(relatedUrls)
            return
        }
        pushWebViewCookiesForUrls(port, relatedUrls, isInitialBootstrap = false)
    }

    /**
     * Clears deduplication signatures and queued URLs after a browsing-data clear or profile switch.
     */
    fun clearSyncedCache() {
        recentSyncedSignatures.clear()
        lastWebViewCookieNamesByOrigin.clear()
        pendingUrlQueue.clear()
    }

    /**
     * Requests the built-in GeckoView content script to fill a saved credential on the matching
     * non-incognito HTTPS tab without using `javascript:` URIs.
     */
    fun fillCredentialInGecko(
        origin: String,
        username: String,
        plainPassword: String
    ): Boolean {
        if (!origin.startsWith("https://", ignoreCase = true)) return false
        val port = activePort ?: return false
        return runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "fill_gecko_credential")
                    put("origin", origin)
                    put("username", username)
                    put("password", plainPassword)
                }
            )
            true
        }.getOrDefault(false)
    }

    /**
     * Pushes all known WebView cookies across all tracked URLs and SSO domains into GeckoView.
     */
    fun pushAllWebViewCookiesToGecko(isInitialBootstrap: Boolean = false) {
        if (!cookiesEnabled) return
        val port = activePort ?: return
        val snapshot = trackedUrls.toSet()
        pushWebViewCookiesForUrls(port, snapshot, isInitialBootstrap = isInitialBootstrap)
    }

    /**
     * Requests GeckoView to export its cookies for [url] (or all domains if `null`) back to WebView.
     */
    fun requestGeckoCookiesToWebView(url: String? = null, isIncognito: Boolean = false) {
        if (isIncognito || !cookiesEnabled) return
        if (!url.isNullOrBlank()) {
            trackedUrls.addAll(expandRelatedCookieUrls(url))
        }
        val port = activePort ?: return
        runCatching {
            val baseDomain = url?.let { extractBaseDomain(it) }
            val msg = JSONObject().apply {
                put("type", "export_gecko_cookies")
                if (!baseDomain.isNullOrBlank()) {
                    put("domain", baseDomain)
                }
                put("reason", "page_sync")
            }
            port.postMessage(msg)
        }
    }

    private fun flushPendingUrlQueue() {
        val port = activePort ?: return
        if (pendingUrlQueue.isEmpty()) return
        val batch = pendingUrlQueue.toSet()
        pendingUrlQueue.removeAll(batch)
        pushWebViewCookiesForUrls(port, batch, isInitialBootstrap = false)
    }

    private fun pushWebViewCookiesForUrls(
        port: WebExtension.Port,
        urls: Collection<String>,
        isInitialBootstrap: Boolean
    ) {
        if (!cookiesEnabled || urls.isEmpty()) return
        runCatching {
            val cookieManager = CookieManager.getInstance()
            val entriesArray = JSONArray()
            val removalsArray = JSONArray()
            val now = System.currentTimeMillis()
            pruneExpiredSignatures(now)

            for (rawUrl in urls) {
                val cleanUrl = normalizeOriginUrl(rawUrl) ?: continue
                val host = runCatching { Uri.parse(cleanUrl).host?.lowercase() }.getOrNull().orEmpty()
                if (host.isBlank()) continue
                val baseDomain = extractBaseDomainFromHost(host)

                val cookieHeader = runCatching { cookieManager.getCookie(cleanUrl) }.getOrNull()
                val currentNames = LinkedHashSet<String>()
                val cookiesJson = JSONArray()

                if (!cookieHeader.isNullOrBlank()) {
                    val pairs = cookieHeader.split(';')
                    for (rawPair in pairs) {
                        val trimmed = rawPair.trim()
                        val eqIdx = trimmed.indexOf('=')
                        if (eqIdx <= 0) continue
                        val name = trimmed.substring(0, eqIdx).trim()
                        val value = trimmed.substring(eqIdx + 1).trim()
                        if (name.isEmpty()) continue
                        currentNames.add(name)

                        val sig = "$baseDomain|$name|$value"
                        val lastSynced = recentSyncedSignatures[sig]
                        if (!isInitialBootstrap && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                            continue
                        }
                        recentSyncedSignatures[sig] = now

                        cookiesJson.put(
                            JSONObject().apply {
                                put("name", name)
                                put("value", value)
                            }
                        )
                    }
                }

                val previousNames = lastWebViewCookieNamesByOrigin.put(cleanUrl, currentNames)
                if (!isInitialBootstrap && previousNames != null && previousNames.isNotEmpty()) {
                    val removedNames = previousNames - currentNames
                    if (removedNames.isNotEmpty()) {
                        val removedJson = JSONArray()
                        removedNames.forEach { removedJson.put(it) }
                        removalsArray.put(
                            JSONObject().apply {
                                put("url", cleanUrl)
                                put("domain", baseDomain)
                                put("names", removedJson)
                            }
                        )
                    }
                }

                if (cookiesJson.length() > 0) {
                    // Add both host-level and base-domain-level entries so subdomain SSO cookies work
                    entriesArray.put(
                        JSONObject().apply {
                            put("url", cleanUrl)
                            put("cookies", cookiesJson)
                        }
                    )
                    if (baseDomain.isNotBlank() && baseDomain.contains('.')) {
                        entriesArray.put(
                            JSONObject().apply {
                                put("url", "https://$baseDomain/")
                                put("domain", ".$baseDomain")
                                put("cookies", cookiesJson)
                            }
                        )
                    }
                }
            }

            if (removalsArray.length() > 0) {
                port.postMessage(
                    JSONObject().apply {
                        put("type", "remove_webview_cookies")
                        put("entries", removalsArray)
                    }
                )
            }

            if (entriesArray.length() > 0) {
                val payload = JSONObject().apply {
                    put("type", "import_webview_cookies")
                    put("isInitialBootstrap", isInitialBootstrap)
                    put("entries", entriesArray)
                }
                port.postMessage(payload)
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to push WebView cookies to GeckoView", t)
        }
    }

    private fun handleExtensionMessage(message: Any) {
        val json = when (message) {
            is JSONObject -> message
            is String -> runCatching { JSONObject(message) }.getOrNull()
            else -> null
        } ?: return

        when (json.optString("type")) {
            "gecko_password_field" -> {
                val rawOrigin = json.optString("origin").trim()
                if (!rawOrigin.startsWith("https://", ignoreCase = true)) return
                val origin = PasswordCrypto.extractOrigin(rawOrigin)
                if (origin.isBlank()) return
                val hasField = json.optBoolean("hasPasswordField", false)
                val tabId = GeckoSessionRegistry.findNonIncognitoTabIdForOrigin(origin) ?: return
                mainHandler.post {
                    GeckoSessionRegistry.callbacks?.onPasswordFieldDetected(tabId, origin, hasField)
                }
                return
            }
            "gecko_password_submitted" -> {
                val rawOrigin = json.optString("origin").trim()
                if (!rawOrigin.startsWith("https://", ignoreCase = true)) return
                val origin = PasswordCrypto.extractOrigin(rawOrigin)
                val username = json.optString("username").trim()
                val password = json.optString("password")
                if (origin.isBlank() || password.isBlank() || username.length > 256 || password.length > 512) return
                val now = System.currentTimeMillis()
                if (now - lastGeckoPasswordSubmitMs < 1_500L) return
                lastGeckoPasswordSubmitMs = now
                val tabId = GeckoSessionRegistry.findNonIncognitoTabIdForOrigin(origin) ?: return
                mainHandler.post {
                    GeckoSessionRegistry.callbacks?.onPasswordCaptureSubmitted(tabId, origin, username, password)
                }
                return
            }
        }

        if (!cookiesEnabled) return

        when (json.optString("type")) {
            "gecko_cookie_changed" -> {
                val removed = json.optBoolean("removed", false)
                val cookieObj = json.optJSONObject("cookie") ?: return
                applyGeckoCookieToWebView(cookieObj, removed = removed, flushImmediately = true)
            }
            "gecko_cookies_bulk" -> {
                val arr = json.optJSONArray("cookies") ?: return
                var count = 0
                for (i in 0 until arr.length()) {
                    val cookieObj = arr.optJSONObject(i) ?: continue
                    if (applyGeckoCookieToWebView(cookieObj, removed = false, flushImmediately = false)) {
                        count++
                    }
                }
                if (count > 0) {
                    runCatching { CookieManager.getInstance().flush() }
                }
            }
            "webview_cookies_imported" -> {
                val isInitial = json.optBoolean("isInitialBootstrap", false)
                val appliedCount = json.optInt("appliedCount", 0)
                if (isInitial && appliedCount > 0) {
                    // Reload any currently open non-incognito GeckoSession so newly imported WebView login cookies take effect immediately
                    GeckoSessionRegistry.reloadOpenNonIncognitoSessions()
                }
            }
        }
    }

    private fun applyGeckoCookieToWebView(
        cookieObj: JSONObject,
        removed: Boolean,
        flushImmediately: Boolean
    ): Boolean {
        return runCatching {
            val name = cookieObj.optString("name").trim()
            if (name.isEmpty()) return false
            val value = cookieObj.optString("value", "")
            val rawDomain = cookieObj.optString("domain").trim()
            if (rawDomain.isEmpty()) return false
            val cleanHost = rawDomain.removePrefix(".")
            if (cleanHost.isEmpty()) return false
            val path = cookieObj.optString("path", "/").ifBlank { "/" }
            val secure = cookieObj.optBoolean("secure", true)
            val httpOnly = cookieObj.optBoolean("httpOnly", false)
            val expirationDate = cookieObj.optLong("expirationDate", 0L)

            val baseDomain = extractBaseDomainFromHost(cleanHost)
            val sig = "$baseDomain|$name|$value"
            val now = System.currentTimeMillis()
            val lastSynced = recentSyncedSignatures[sig]
            if (!removed && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                return false
            }
            recentSyncedSignatures[sig] = now

            val scheme = if (secure) "https" else "http"
            val targetUrl = "$scheme://$cleanHost$path"
            trackedUrls.add("$scheme://$cleanHost")

            val header = buildString {
                if (removed) {
                    append("$name=; Path=$path; Max-Age=0")
                } else {
                    append("$name=$value; Path=$path")
                    if (expirationDate > 0L) {
                        val maxAgeSec = (expirationDate - (now / 1000L)).coerceAtLeast(60L)
                        append("; Max-Age=$maxAgeSec")
                    }
                }
                if (rawDomain.startsWith(".") && !name.startsWith("__Host-")) {
                    append("; Domain=$rawDomain")
                }
                if (secure) {
                    append("; Secure")
                }
                if (httpOnly) {
                    append("; HttpOnly")
                }
            }

            val cm = CookieManager.getInstance()
            cm.setCookie(targetUrl, header)
            val originKey = "$scheme://$cleanHost"
            if (removed) {
                lastWebViewCookieNamesByOrigin[originKey]?.let { existingNames ->
                    lastWebViewCookieNamesByOrigin[originKey] = existingNames - name
                }
            } else {
                val existingNames = lastWebViewCookieNamesByOrigin[originKey].orEmpty()
                lastWebViewCookieNamesByOrigin[originKey] = existingNames + name
            }
            if (flushImmediately) {
                cm.flush()
            }
            true
        }.getOrDefault(false)
    }

    private fun expandRelatedCookieUrls(rawUrl: String): Set<String> {
        val normalized = normalizeOriginUrl(rawUrl) ?: return emptySet()
        val host = runCatching { Uri.parse(normalized).host?.lowercase() }.getOrNull().orEmpty()
        if (host.isBlank()) return setOf(normalized)
        val baseDomain = extractBaseDomainFromHost(host)

        return buildSet {
            add(normalized)
            add("https://$host")
            if (baseDomain.isNotBlank() && baseDomain != host) {
                add("https://$baseDomain")
                add("https://www.$baseDomain")
            }
            // Google / YouTube SSO cross-domain cookie sharing
            if (baseDomain == "youtube.com" || baseDomain.startsWith("google.")) {
                add("https://google.com")
                add("https://www.google.com")
                add("https://accounts.google.com")
                add("https://youtube.com")
                add("https://www.youtube.com")
                add("https://m.youtube.com")
            }
            // Bansify ecosystem SSO cross-domain cookie sharing
            if (baseDomain == "bansify.com") {
                add("https://bansify.com")
                add("https://accounts.bansify.com")
                add("https://mail.bansify.com")
                add("https://drive.bansify.com")
                add("https://notes.bansify.com")
                add("https://pay.bansify.com")
            }
        }
    }

    private fun normalizeOriginUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host.isBlank()) return null
        val portPart = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$portPart"
    }

    private fun extractBaseDomain(rawUrl: String): String {
        val host = runCatching { Uri.parse(rawUrl).host?.lowercase() }.getOrNull().orEmpty()
        return extractBaseDomainFromHost(host)
    }

    private fun extractBaseDomainFromHost(rawHost: String): String {
        val clean = rawHost.trim().lowercase().removePrefix("www.").trimEnd('.')
        val parts = clean.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return clean
        val secondLast = parts[parts.size - 2]
        val last = parts.last()
        return if (last.length == 2 && secondLast in setOf("co", "com", "org", "net", "gov", "edu", "ac")) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    private fun pruneExpiredSignatures(nowMs: Long) {
        if (recentSyncedSignatures.size < 256) return
        val iter = recentSyncedSignatures.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (nowMs - entry.value > DEDUP_WINDOW_MS * 2) {
                iter.remove()
            }
        }
    }
}
