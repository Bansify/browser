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
 * Preserves host-only vs domain-scoped cookies, SameSite=None/Lax/Strict attributes, and
 * filters out transient single-flow OAuth/CSRF handshake cookies (such as Google `GAPS` / `LSID`)
 * so "Sign in with Google" and cross-site login sessions work cleanly in both engines.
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

    @Volatile
    private var adBlockEnabled: Boolean = true

    @Volatile
    private var adBlockAllowlist: Set<String> = emptySet()

    @Volatile
    private var pageZoomPercent: Int = 100

    val isPortConnected: Boolean
        get() = activePort != null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val recentSyncedSignatures = ConcurrentHashMap<String, Long>()
    private val pendingUrlQueue: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var lastGeckoPasswordSubmitMs: Long = 0L

    /**
     * Transient single-flow OAuth / CSRF / Google login handshake cookies that belong exclusively
     * to the engine currently executing the redirect/popup handshake. Copying these across engines
     * (or onto `.google.com`) triggers Google's "Cookies are disabled" error page.
     */
    private val transientAuthCookieExactNames = setOf(
        "GAPS",
        "__Host-GAPS",
        "SMSV",
        "ACCOUNT_CHOOSER",
        "LSID",
        "__Host-1PLSID",
        "__Host-3PLSID",
        "OSID",
        "__Secure-OSID",
        "OTZ",
        "LSOLH"
    )

    private fun isTransientAuthCookie(name: String): Boolean {
        if (name in transientAuthCookieExactNames) return true
        val lower = name.lowercase()
        return lower.startsWith("csrf") ||
            lower.startsWith("xsrf") ||
            lower.startsWith("_csrf") ||
            lower.startsWith("__host-csrf") ||
            lower.startsWith("oauth_state") ||
            lower.startsWith("g_state") ||
            lower.startsWith("g_csrf_token") ||
            lower == "state" ||
            lower == "nonce" ||
            lower == "pkce" ||
            lower.endsWith("csrf") ||
            lower.endsWith("xsrf") ||
            lower.endsWith("nonce") ||
            lower.endsWith("oauth_state") ||
            lower.endsWith("pkce")
    }

    data class CookieMeta(
        val domain: String,
        val hostOnly: Boolean,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val sameSite: String
    )

    private const val MAX_TRACKED_URLS = 500
    private const val MAX_COOKIE_META_ENTRIES = 2_000

    private val cookieMetaCache = ConcurrentHashMap<String, CookieMeta>()

    @Volatile
    private var pendingBulkExportDeferred: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    private val defaultCoreTrackedUrls: List<String> = listOf(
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

    private val coreTrackedUrlSet: Set<String> = defaultCoreTrackedUrls.toSet()

    /**
     * LRU-managed map of known URLs and primary authentication domains whose cookies are
     * synchronized between WebView's [CookieManager] and GeckoView's cookie store.
     * Evicts the oldest non-core entry once [MAX_TRACKED_URLS] is reached so newly visited
     * sites always continue syncing.
     */
    private val trackedUrlsLock = Any()
    private val trackedUrlsLru: LinkedHashMap<String, Boolean> =
        object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                if (size <= MAX_TRACKED_URLS) return false
                val key = eldest?.key ?: return false
                return key !in coreTrackedUrlSet
            }
        }.apply {
            defaultCoreTrackedUrls.forEach { put(it, true) }
        }

    private fun trackUrl(url: String): Boolean {
        synchronized(trackedUrlsLock) {
            val isNew = !trackedUrlsLru.containsKey(url)
            trackedUrlsLru[url] = true
            if (trackedUrlsLru.size > MAX_TRACKED_URLS) {
                val iter = trackedUrlsLru.entries.iterator()
                while (trackedUrlsLru.size > MAX_TRACKED_URLS && iter.hasNext()) {
                    val entry = iter.next()
                    if (entry.key !in coreTrackedUrlSet) {
                        iter.remove()
                    }
                }
            }
            return isNew
        }
    }

    fun getTrackedUrlsSnapshot(): Set<String> = synchronized(trackedUrlsLock) {
        trackedUrlsLru.keys.toSet()
    }

    fun getCookieMeta(host: String, name: String): CookieMeta? {
        val cleanHost = host.trim().lowercase().removePrefix(".")
        return cookieMetaCache["$cleanHost|$name"]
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
                // Push AdBlocker config, page zoom, and existing WebView cookies into GeckoView upon initial port connection
                pushAdBlockConfigToPort(port)
                pushPageZoomToPort(port)
                pushAllWebViewCookiesToGecko(isInitialBootstrap = true)
                flushPendingUrlQueue()
            }
        }
        extension.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
    }

    /**
     * Pushes the user's page zoom percentage (50% - 200%) to the built-in GeckoView extension
     * so all open and future GeckoView tabs scale smoothly in real time.
     */
    fun updatePageZoomPercent(zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(50, 200)
        pageZoomPercent = clamped
        activePort?.let { pushPageZoomToPort(it) }
    }

    private fun pushPageZoomToPort(port: WebExtension.Port) {
        runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "update_zoom_percent")
                    put("zoomPercent", pageZoomPercent)
                }
            )
        }
    }

    /**
     * Pushes the current AdBlocker enabled state and per-site allowlist to the GeckoView
     * built-in extension so cosmetic & YouTube ad-blocking stays in sync with WebView.
     */
    fun updateAdBlockConfig(enabled: Boolean, allowlist: Set<String>) {
        adBlockEnabled = enabled
        adBlockAllowlist = allowlist.toSet()
        activePort?.let { pushAdBlockConfigToPort(it) }
    }

    private fun pushAdBlockConfigToPort(port: WebExtension.Port) {
        runCatching {
            val allowlistJson = JSONArray()
            adBlockAllowlist.forEach { host ->
                if (host.isNotBlank()) allowlistJson.put(host)
            }
            port.postMessage(
                JSONObject().apply {
                    put("type", "update_adblock_config")
                    put("enabled", adBlockEnabled)
                    put("allowlist", allowlistJson)
                }
            )
        }
    }

    /**
     * Dynamically seeds [trackedUrlsLru] from the user's open tabs, bookmarks, shortcuts, and recent
     * history so dual-engine cookie sync covers any website the user actually uses.
     */
    fun registerKnownUrls(urls: Collection<String>) {
        if (!cookiesEnabled || urls.isEmpty()) return
        val newlyAdded = mutableSetOf<String>()
        for (rawUrl in urls) {
            val normalized = normalizeOriginUrl(rawUrl) ?: continue
            if (trackUrl(normalized)) {
                newlyAdded.add(normalized)
            }
            val host = runCatching { Uri.parse(normalized).host?.lowercase() }.getOrNull().orEmpty()
            val baseDomain = extractBaseDomainFromHost(host)
            if (baseDomain.isNotBlank() && baseDomain != host) {
                val baseUrl = "https://$baseDomain"
                if (trackUrl(baseUrl)) {
                    newlyAdded.add(baseUrl)
                }
            }
        }
        if (newlyAdded.isNotEmpty()) {
            val port = activePort
            if (port != null) {
                pushWebViewCookiesForUrls(port, newlyAdded, isInitialBootstrap = false)
            } else if (GeckoRuntimeProvider.isInitialized) {
                pendingUrlQueue.addAll(newlyAdded)
            }
        }
    }

    /**
     * Called when WebView finishes loading a non-incognito page, or before switching
     * engines to GeckoView. Pushes non-transient WebView cookies for [url] to GeckoView.
     */
    fun syncWebViewCookiesToGeckoForUrl(url: String?, isIncognito: Boolean = false) {
        if (isIncognito || !cookiesEnabled || url.isNullOrBlank()) return
        val relatedUrls = expandRelatedCookieUrls(url)
        if (relatedUrls.isEmpty()) return
        relatedUrls.forEach { trackUrl(it) }

        val port = activePort
        if (port == null) {
            if (GeckoRuntimeProvider.isInitialized) {
                pendingUrlQueue.addAll(relatedUrls)
            }
            return
        }
        pushWebViewCookiesForUrls(port, relatedUrls, isInitialBootstrap = false)
    }

    /**
     * Clears deduplication signatures and queued URLs after a browsing-data clear or profile switch.
     */
    fun clearSyncedCache() {
        recentSyncedSignatures.clear()
        pendingUrlQueue.clear()
    }

    /**
     * Resets tracked custom domains, metadata cache, and deduplication state on profile switch
     * so previous profile domains and cookie attributes never bleed into the new profile.
     */
    fun resetForProfileSwitch() {
        clearSyncedCache()
        cookieMetaCache.clear()
        synchronized(trackedUrlsLock) {
            trackedUrlsLru.clear()
            defaultCoreTrackedUrls.forEach { trackedUrlsLru[it] = true }
        }
    }

    /**
     * Requests a full GeckoView cookie export into WebView and suspends until the bulk export
     * completes (or [timeoutMs] elapses), so profile switches capture GeckoView-only logins.
     */
    suspend fun exportGeckoCookiesAndAwait(timeoutMs: Long = 1_500L) {
        if (!cookiesEnabled) return
        val port = activePort ?: return
        val deferred = kotlinx.coroutines.CompletableDeferred<Unit>()
        pendingBulkExportDeferred = deferred
        val sent = runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "export_gecko_cookies")
                    put("reason", "profile_snapshot")
                }
            )
            true
        }.getOrDefault(false)
        if (!sent) {
            pendingBulkExportDeferred = null
            return
        }
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }
        if (pendingBulkExportDeferred === deferred) {
            pendingBulkExportDeferred = null
        }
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
        val snapshot = getTrackedUrlsSnapshot()
        pushWebViewCookiesForUrls(port, snapshot, isInitialBootstrap = isInitialBootstrap)
    }

    /**
     * Requests GeckoView to export its cookies for [url] (or all domains if `null`) back to WebView.
     */
    fun requestGeckoCookiesToWebView(url: String? = null, isIncognito: Boolean = false) {
        if (isIncognito || !cookiesEnabled) return
        if (!url.isNullOrBlank()) {
            expandRelatedCookieUrls(url).forEach { trackUrl(it) }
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

    private fun parseCookieHeader(cookieHeader: String?): List<Pair<String, String>> {
        if (cookieHeader.isNullOrBlank()) return emptyList()
        val result = ArrayList<Pair<String, String>>()
        for (rawPair in cookieHeader.split(';')) {
            val trimmed = rawPair.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) continue
            val name = trimmed.substring(0, eqIdx).trim()
            val value = trimmed.substring(eqIdx + 1).trim()
            if (name.isNotEmpty()) {
                result.add(name to value)
            }
        }
        return result
    }

    /**
     * Separates domain-level cookies (visible on `https://<baseDomain>`) from subdomain host-only
     * cookies (visible ONLY on `https://<sub>.<baseDomain>`) so host-only cookies are NEVER copied
     * onto `.<baseDomain>` in GeckoView.
     */
    private fun pushWebViewCookiesForUrls(
        port: WebExtension.Port,
        urls: Collection<String>,
        isInitialBootstrap: Boolean
    ) {
        if (!cookiesEnabled || urls.isEmpty()) return
        runCatching {
            val cookieManager = CookieManager.getInstance()
            val entriesArray = JSONArray()
            val now = System.currentTimeMillis()
            pruneExpiredSignatures(now)

            // Cache base-domain cookie pairs so subdomains can distinguish inherited `.baseDomain`
            // cookies from true host-only cookies.
            val baseDomainCookiesCache = HashMap<String, Set<Pair<String, String>>>()
            val emittedBaseDomains = HashSet<String>()

            for (rawUrl in urls) {
                val cleanUrl = normalizeOriginUrl(rawUrl) ?: continue
                val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: continue
                val scheme = uri.scheme?.lowercase() ?: "https"
                val host = uri.host?.lowercase().orEmpty()
                if (host.isBlank()) continue
                val baseDomain = extractBaseDomainFromHost(host)

                val baseOriginUrl = "$scheme://$baseDomain"
                val basePairs = baseDomainCookiesCache.getOrPut(baseOriginUrl) {
                    parseCookieHeader(runCatching { cookieManager.getCookie(baseOriginUrl) }.getOrNull())
                        .toSet()
                }

                // 1. Emit base-domain cookies once with `.$baseDomain` scope (excluding `__Host-*` and transient auth cookies)
                if (baseDomain.contains('.') && emittedBaseDomains.add(baseOriginUrl) && basePairs.isNotEmpty()) {
                    val domainCookiesJson = JSONArray()
                    val baseHostOnlyJson = JSONArray()
                    for ((name, value) in basePairs) {
                        if (isTransientAuthCookie(name)) continue
                        val isHostPrefix = name.startsWith("__Host-")
                        val scopeKey = if (isHostPrefix) baseDomain else ".$baseDomain"
                        val sig = "$scopeKey|$name|$value"
                        val lastSynced = recentSyncedSignatures[sig]
                        if (!isInitialBootstrap && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                            continue
                        }
                        recentSyncedSignatures[sig] = now
                        val meta = cookieMetaCache["$baseDomain|$name"]
                        val obj = JSONObject().apply {
                            put("name", name)
                            put("value", value)
                            put("hostOnly", isHostPrefix || (meta?.hostOnly == true))
                            if (meta != null) {
                                put("secure", meta.secure)
                                put("httpOnly", meta.httpOnly)
                                put("sameSite", meta.sameSite)
                                put("path", meta.path)
                            }
                        }
                        if (isHostPrefix || meta?.hostOnly == true) {
                            baseHostOnlyJson.put(obj)
                        } else {
                            domainCookiesJson.put(obj)
                        }
                    }
                    if (domainCookiesJson.length() > 0) {
                        entriesArray.put(
                            JSONObject().apply {
                                put("url", "$baseOriginUrl/")
                                put("domain", ".$baseDomain")
                                put("cookies", domainCookiesJson)
                            }
                        )
                    }
                    if (baseHostOnlyJson.length() > 0) {
                        entriesArray.put(
                            JSONObject().apply {
                                put("url", "$baseOriginUrl/")
                                put("cookies", baseHostOnlyJson)
                            }
                        )
                    }
                }

                // 2. For subdomains (e.g. accounts.google.com, mail.bansify.com), ONLY emit cookies
                // that are NOT already present on baseDomain — and mark them strictly `hostOnly = true`!
                if (host != baseDomain) {
                    val hostPairs = parseCookieHeader(runCatching { cookieManager.getCookie(cleanUrl) }.getOrNull())
                    val hostOnlyJson = JSONArray()
                    for ((name, value) in hostPairs) {
                        if (isTransientAuthCookie(name)) continue
                        if ((name to value) in basePairs) continue
                        val sig = "$host|$name|$value"
                        val lastSynced = recentSyncedSignatures[sig]
                        if (!isInitialBootstrap && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                            continue
                        }
                        recentSyncedSignatures[sig] = now
                        val meta = cookieMetaCache["$host|$name"]
                        hostOnlyJson.put(
                            JSONObject().apply {
                                put("name", name)
                                put("value", value)
                                put("hostOnly", true)
                                if (meta != null) {
                                    put("secure", meta.secure)
                                    put("httpOnly", meta.httpOnly)
                                    put("sameSite", meta.sameSite)
                                    put("path", meta.path)
                                }
                            }
                        )
                    }
                    if (hostOnlyJson.length() > 0) {
                        entriesArray.put(
                            JSONObject().apply {
                                put("url", "$cleanUrl/")
                                put("cookies", hostOnlyJson)
                            }
                        )
                    }
                }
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
                val cause = json.optString("cause", "")
                // Never delete cookies on Gecko's overwrite rotation event
                if (removed && (cause == "overwrite" || cause == "expired_overwrite")) {
                    return
                }
                val cookieObj = json.optJSONObject("cookie") ?: return
                applyGeckoCookieToWebView(cookieObj, removed = removed, flushImmediately = true)
            }
            "gecko_cookies_bulk" -> {
                val arr = json.optJSONArray("cookies")
                var count = 0
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val cookieObj = arr.optJSONObject(i) ?: continue
                        if (applyGeckoCookieToWebView(cookieObj, removed = false, flushImmediately = false)) {
                            count++
                        }
                    }
                }
                if (count > 0) {
                    runCatching { CookieManager.getInstance().flush() }
                }
                if (json.optString("reason") == "profile_snapshot") {
                    pendingBulkExportDeferred?.complete(Unit)
                }
            }
            "webview_cookies_imported" -> {
                // Intentionally do NOT force-reload active Gecko sessions here; reloading mid-login
                // breaks OAuth handshakes and active sign-in flows.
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
            if (name.isEmpty() || isTransientAuthCookie(name)) return false
            val value = cookieObj.optString("value", "")
            val rawDomain = cookieObj.optString("domain").trim()
            if (rawDomain.isEmpty()) return false
            val cleanHost = rawDomain.removePrefix(".")
            if (cleanHost.isEmpty()) return false
            val hostOnly = cookieObj.optBoolean("hostOnly", !rawDomain.startsWith("."))
            val path = cookieObj.optString("path", "/").ifBlank { "/" }
            val sameSite = cookieObj.optString("sameSite", "unspecified").lowercase()
            val isSameSiteNone = sameSite == "no_restriction"
            val secure = cookieObj.optBoolean("secure", true) || isSameSiteNone
            val httpOnly = cookieObj.optBoolean("httpOnly", false)
            val isSession = cookieObj.optBoolean("session", false)
            val expirationDate = cookieObj.optLong("expirationDate", 0L)

            val scopeKey = if (hostOnly) cleanHost else ".$cleanHost"
            val sig = "$scopeKey|$name|$value"
            val now = System.currentTimeMillis()
            val lastSynced = recentSyncedSignatures[sig]
            if (!removed && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                return false
            }
            recentSyncedSignatures[sig] = now

            val scheme = if (secure) "https" else "http"
            val targetUrl = "$scheme://$cleanHost$path"
            trackUrl("$scheme://$cleanHost")
            if (removed) {
                cookieMetaCache.remove("${cleanHost.lowercase()}|$name")
            } else {
                if (cookieMetaCache.size > MAX_COOKIE_META_ENTRIES) {
                    cookieMetaCache.clear()
                }
                cookieMetaCache["${cleanHost.lowercase()}|$name"] = CookieMeta(
                    domain = rawDomain,
                    hostOnly = hostOnly,
                    path = path,
                    secure = secure,
                    httpOnly = httpOnly,
                    sameSite = sameSite
                )
            }

            val header = buildString {
                if (removed) {
                    append("$name=; Path=$path; Max-Age=0")
                } else {
                    append("$name=$value; Path=$path")
                    if (!isSession && expirationDate > 0L) {
                        val maxAgeSec = (expirationDate - (now / 1000L)).coerceAtLeast(60L)
                        append("; Max-Age=$maxAgeSec")
                    }
                }
                if (!hostOnly && rawDomain.startsWith(".") && !name.startsWith("__Host-")) {
                    append("; Domain=$rawDomain")
                }
                when (sameSite) {
                    "no_restriction" -> append("; SameSite=None")
                    "lax" -> append("; SameSite=Lax")
                    "strict" -> append("; SameSite=Strict")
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
