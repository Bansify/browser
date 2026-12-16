package com.bansify.browser.browser.gecko

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.PasswordCrypto
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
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

    @Volatile
    private var preferWebViewOverInitialGeckoDump: Boolean = false

    @Volatile
    private var portConnectedDeferred: CompletableDeferred<WebExtension.Port>? = null

    private val syncRequestSeq = AtomicInteger(0)
    private val pendingBulkExportRequests = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val pendingImportRequests = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private val switchGateLock = Any()

    @Volatile
    private var activeSwitchGateEngine: BrowserEngine? = null
    private val switchGateWaiters = mutableListOf<Pair<BrowserEngine, () -> Unit>>()
    private var switchGateFailsafeRunnable: Runnable? = null

    /**
     * Blocks initial page loads targeting [targetEngine] while a bidirectional cookie transfer
     * is in flight during an engine switch, bounded by a 2.0s safety timeout so navigation
     * can never hang.
     */
    fun armEngineSwitchGate(targetEngine: BrowserEngine) {
        if (targetEngine == BrowserEngine.GECKOVIEW) {
            preferWebViewOverInitialGeckoDump = true
        }
        val toRunNow = mutableListOf<() -> Unit>()
        synchronized(switchGateLock) {
            val prev = activeSwitchGateEngine
            if (prev != null && prev != targetEngine) {
                val iter = switchGateWaiters.iterator()
                while (iter.hasNext()) {
                    val entry = iter.next()
                    if (entry.first == prev) {
                        toRunNow.add(entry.second)
                        iter.remove()
                    }
                }
            }
            activeSwitchGateEngine = targetEngine
            switchGateFailsafeRunnable?.let { mainHandler.removeCallbacks(it) }
            val timeoutRunnable = Runnable { releaseEngineSwitchGate(targetEngine) }
            switchGateFailsafeRunnable = timeoutRunnable
            mainHandler.postDelayed(timeoutRunnable, 2_000L)
        }
        if (toRunNow.isNotEmpty()) {
            mainHandler.post { toRunNow.forEach { runCatching { it() } } }
        }
    }

    fun releaseEngineSwitchGate(targetEngine: BrowserEngine? = null) {
        val waitersToRun: List<() -> Unit>
        synchronized(switchGateLock) {
            val current = activeSwitchGateEngine ?: return
            if (targetEngine != null && current != targetEngine) return
            activeSwitchGateEngine = null
            switchGateFailsafeRunnable?.let { mainHandler.removeCallbacks(it) }
            switchGateFailsafeRunnable = null
            waitersToRun = switchGateWaiters.map { it.second }
            switchGateWaiters.clear()
        }
        if (waitersToRun.isNotEmpty()) {
            mainHandler.post { waitersToRun.forEach { runCatching { it() } } }
        }
    }

    fun whenEngineReady(targetEngine: BrowserEngine, action: () -> Unit) {
        val runNow = synchronized(switchGateLock) {
            if (activeSwitchGateEngine != targetEngine) {
                true
            } else {
                switchGateWaiters.add(targetEngine to action)
                false
            }
        }
        if (runNow) {
            action()
        }
    }

    /**
     * Transient single-request CSRF / PKCE / nonce / pre-login handshake cookies bound exclusively
     * to the engine currently executing an in-flight challenge redirect.
     * Note: Persistent & session Google account cookies (`LSID`, `__Host-1PLSID`, `__Host-3PLSID`,
     * `OSID`, `__Secure-OSID`, `OTZ`, `LSOLH`, `ACCOUNT_CHOOSER`) MUST be synchronized across
     * engines so Google sign-in and "Sign in with Google" survive engine switches.
     */
    private val transientAuthCookieExactNames = setOf(
        "GAPS",
        "__Host-GAPS",
        "SMSV"
    )

    private fun isTransientAuthCookie(name: String): Boolean {
        if (name in transientAuthCookieExactNames) return true
        val lower = name.lowercase()
        return lower.startsWith("checkconnectiontempcookie") ||
            lower.startsWith("csrf") ||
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

    private fun isCrossSiteSsoCookie(name: String, targetUrl: String): Boolean {
        if (name.startsWith("__Secure-3P") ||
            name.startsWith("__Secure-1P") ||
            name.startsWith("__Host-1P") ||
            name.startsWith("__Host-3P") ||
            name.startsWith("__Secure-")
        ) {
            return true
        }
        if (name in crossSiteSsoCookieNames) return true
        val u = targetUrl.lowercase()
        return u.contains("accounts.google.") ||
            u.contains("accounts.youtube.com") ||
            u.contains("ogs.google.com") ||
            u.contains("apis.google.com") ||
            u.contains("accounts.bansify.com") ||
            u.contains("login.microsoftonline.com") ||
            u.contains("login.live.com") ||
            u.contains("appleid.apple.com")
    }

    private val crossSiteSsoCookieNames = setOf(
        "SAPISID", "APISID", "HSID", "SSID", "SID", "SIDCC",
        "LSID", "OSID", "OTZ", "LSOLH", "ACCOUNT_CHOOSER",
        "NID", "AEC", "SOCS", "LOGIN_INFO",
        "ESTSAUTH", "ESTSAUTHPERSISTENT"
    )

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

    private val defaultCoreTrackedUrls: List<String> = listOf(
        "https://bansify.com",
        "https://accounts.bansify.com",
        "https://mail.bansify.com",
        "https://drive.bansify.com",
        "https://notes.bansify.com",
        "https://pay.bansify.com",
        "https://google.com",
        "https://www.google.com",
        "https://google.co.uk",
        "https://www.google.co.uk",
        "https://google.co.in",
        "https://www.google.co.in",
        "https://accounts.google.com",
        "https://myaccount.google.com",
        "https://ogs.google.com",
        "https://apis.google.com",
        "https://mail.google.com",
        "https://drive.google.com",
        "https://youtube.com",
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://accounts.youtube.com",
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
        "https://appleid.apple.com",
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
                            portConnectedDeferred = null
                        }
                    }
                })
                portConnectedDeferred?.complete(port)
                // Push AdBlocker config, page zoom, and existing WebView cookies into GeckoView upon initial port connection.
                // Skip exporting stale Gecko cookies before import finishes if switching WebView -> GeckoView.
                val exportAfter = !preferWebViewOverInitialGeckoDump
                preferWebViewOverInitialGeckoDump = false
                pushAdBlockConfigToPort(port)
                pushPageZoomToPort(port)
                pushAllWebViewCookiesToGecko(
                    isInitialBootstrap = true,
                    exportAfterImport = exportAfter,
                    bypassDedup = !exportAfter
                )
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
     * Requests a full unpartitioned GeckoView cookie export into WebView and suspends until
     * WebView's [CookieManager] has applied and flushed every cookie (or [timeoutMs] elapses).
     */
    suspend fun exportGeckoCookiesAndAwait(
        timeoutMs: Long = 1_500L,
        reason: String = "profile_snapshot"
    ) {
        if (!cookiesEnabled) return
        val port = activePort ?: return
        val reqId = "exp_${syncRequestSeq.incrementAndGet()}"
        val deferred = CompletableDeferred<Unit>()
        pendingBulkExportRequests[reqId] = deferred
        val sent = runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "export_gecko_cookies")
                    put("reason", reason)
                    put("requestId", reqId)
                }
            )
            true
        }.getOrDefault(false)
        if (!sent) {
            pendingBulkExportRequests.remove(reqId)
            return
        }
        withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }
        pendingBulkExportRequests.remove(reqId)
    }

    /**
     * Convenience wrapper for engine switches to WebView: exports ALL unpartitioned GeckoView
     * cookies (never filtering to a single domain, so `accounts.google.com`, `.google.com`,
     * regional `google.*`, and 3P SSO cookies all transfer) and flushes [CookieManager].
     */
    suspend fun syncGeckoToWebViewAndAwait(timeoutMs: Long = 1_600L) {
        if (!cookiesEnabled) return
        exportGeckoCookiesAndAwait(timeoutMs = timeoutMs, reason = "engine_switch")
        runCatching { CookieManager.getInstance().flush() }
    }

    /**
     * Awaits GeckoView extension port readiness (when GeckoRuntime is initializing) and pushes
     * all WebView cookies across tracked + [extraUrls] into GeckoView before returning.
     */
    suspend fun syncWebViewToGeckoAndAwait(
        extraUrls: Collection<String> = emptyList(),
        timeoutMs: Long = 1_600L
    ) {
        if (!cookiesEnabled) return
        preferWebViewOverInitialGeckoDump = true
        extraUrls.forEach { raw ->
            expandRelatedCookieUrls(raw).forEach { trackUrl(it) }
        }
        var port = activePort
        if (port == null) {
            val waiter = portConnectedDeferred ?: CompletableDeferred<WebExtension.Port>().also {
                portConnectedDeferred = it
            }
            port = activePort ?: withTimeoutOrNull((timeoutMs * 2L) / 3L) {
                waiter.await()
            }
        }
        if (port == null) {
            pendingUrlQueue.addAll(getTrackedUrlsSnapshot())
            return
        }
        val reqId = "imp_${syncRequestSeq.incrementAndGet()}"
        val deferred = CompletableDeferred<Unit>()
        pendingImportRequests[reqId] = deferred
        val sent = pushWebViewCookiesForUrls(
            port = port,
            urls = getTrackedUrlsSnapshot(),
            isInitialBootstrap = false,
            requestId = reqId,
            exportAfterImport = false,
            bypassDedup = true
        )
        if (!sent) {
            pendingImportRequests.remove(reqId)
            return
        }
        withTimeoutOrNull(timeoutMs / 2L + 250L) {
            deferred.await()
        }
        pendingImportRequests.remove(reqId)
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
    fun pushAllWebViewCookiesToGecko(
        isInitialBootstrap: Boolean = false,
        exportAfterImport: Boolean = false,
        bypassDedup: Boolean = false
    ) {
        if (!cookiesEnabled) return
        val port = activePort ?: return
        val snapshot = getTrackedUrlsSnapshot()
        pushWebViewCookiesForUrls(
            port = port,
            urls = snapshot,
            isInitialBootstrap = isInitialBootstrap,
            exportAfterImport = exportAfterImport,
            bypassDedup = bypassDedup
        )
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
        pushWebViewCookiesForUrls(port, batch, isInitialBootstrap = false, bypassDedup = true)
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
        isInitialBootstrap: Boolean,
        requestId: String? = null,
        exportAfterImport: Boolean = false,
        bypassDedup: Boolean = false
    ): Boolean {
        if (!cookiesEnabled) return false
        return runCatching {
            val cookieManager = CookieManager.getInstance()
            val entriesArray = JSONArray()
            val now = System.currentTimeMillis()
            pruneExpiredSignatures(now)

            // Cache base-domain cookie pairs and track ONLY domain-scoped pairs emitted for `.$baseDomain`
            val baseDomainCookiesCache = HashMap<String, Set<Pair<String, String>>>()
            val emittedDomainScopedByBase = HashMap<String, MutableSet<Pair<String, String>>>()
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
                val emittedDomainPairs = emittedDomainScopedByBase.getOrPut(baseOriginUrl) { HashSet() }

                // 1. Emit base-domain cookies once with `.$baseDomain` scope (excluding `__Host-*` and transient auth cookies)
                if (baseDomain.contains('.') && emittedBaseDomains.add(baseOriginUrl) && basePairs.isNotEmpty()) {
                    val domainCookiesJson = JSONArray()
                    val baseHostOnlyJson = JSONArray()
                    for ((name, value) in basePairs) {
                        if (isTransientAuthCookie(name)) continue
                        val isHostPrefix = name.startsWith("__Host-")
                        val meta = cookieMetaCache["$baseDomain|$name"]
                        val isHostOnly = isHostPrefix || (meta?.hostOnly == true)
                        val scopeKey = if (isHostOnly) baseDomain else ".$baseDomain"
                        val sig = "$scopeKey|$name|$value"
                        val lastSynced = recentSyncedSignatures[sig]
                        if (!isInitialBootstrap && !bypassDedup && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                            if (!isHostOnly) emittedDomainPairs.add(name to value)
                            continue
                        }
                        recentSyncedSignatures[sig] = now
                        val obj = JSONObject().apply {
                            put("name", name)
                            put("value", value)
                            put("hostOnly", isHostOnly)
                            if (meta != null) {
                                put("secure", meta.secure)
                                put("httpOnly", meta.httpOnly)
                                put("sameSite", meta.sameSite)
                                put("path", meta.path)
                            }
                        }
                        if (isHostOnly) {
                            baseHostOnlyJson.put(obj)
                        } else {
                            emittedDomainPairs.add(name to value)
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

                // 2. For subdomains (e.g. accounts.google.com, www.google.co.uk), emit cookies NOT already
                // emitted as `.$baseDomain` domain-scoped cookies — marked strictly `hostOnly = true`.
                if (host != baseDomain) {
                    val hostPairs = parseCookieHeader(runCatching { cookieManager.getCookie(cleanUrl) }.getOrNull())
                    val hostOnlyJson = JSONArray()
                    for ((name, value) in hostPairs) {
                        if (isTransientAuthCookie(name)) continue
                        if ((name to value) in emittedDomainPairs) continue
                        val sig = "$host|$name|$value"
                        val lastSynced = recentSyncedSignatures[sig]
                        if (!isInitialBootstrap && !bypassDedup && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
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

            if (entriesArray.length() > 0 || !requestId.isNullOrBlank() || exportAfterImport) {
                val payload = JSONObject().apply {
                    put("type", "import_webview_cookies")
                    put("isInitialBootstrap", isInitialBootstrap)
                    put("exportAfterImport", exportAfterImport)
                    if (!requestId.isNullOrBlank()) {
                        put("requestId", requestId)
                    }
                    put("entries", entriesArray)
                }
                port.postMessage(payload)
                true
            } else {
                false
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to push WebView cookies to GeckoView", t)
        }.getOrDefault(false)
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
                val reason = json.optString("reason")
                val bypassDedup = reason == "engine_switch" || reason == "profile_snapshot" || reason == "initial_connect"
                var count = 0
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val cookieObj = arr.optJSONObject(i) ?: continue
                        if (applyGeckoCookieToWebView(
                                cookieObj = cookieObj,
                                removed = false,
                                flushImmediately = false,
                                bypassDedup = bypassDedup
                            )
                        ) {
                            count++
                        }
                    }
                }
                if (count > 0) {
                    runCatching { CookieManager.getInstance().flush() }
                }
                val reqId = json.optString("requestId")
                if (reqId.isNotBlank()) {
                    pendingBulkExportRequests.remove(reqId)?.complete(Unit)
                } else if (reason == "profile_snapshot" || reason == "engine_switch") {
                    pendingBulkExportRequests.values.forEach { it.complete(Unit) }
                    pendingBulkExportRequests.clear()
                }
            }
            "webview_cookies_imported" -> {
                val reqId = json.optString("requestId")
                if (reqId.isNotBlank()) {
                    pendingImportRequests.remove(reqId)?.complete(Unit)
                }
                // Intentionally do NOT force-reload active Gecko sessions here; reloading mid-login
                // breaks OAuth handshakes and active sign-in flows.
            }
        }
    }

    private fun applyGeckoCookieToWebView(
        cookieObj: JSONObject,
        removed: Boolean,
        flushImmediately: Boolean,
        bypassDedup: Boolean = false
    ): Boolean {
        return runCatching {
            val name = cookieObj.optString("name").trim()
            if (name.isEmpty() || isTransientAuthCookie(name)) return false
            val value = cookieObj.optString("value", "")
            val rawDomain = cookieObj.optString("domain").trim()
            if (rawDomain.isEmpty()) return false
            val cleanHost = rawDomain.removePrefix(".")
            if (cleanHost.isEmpty()) return false
            val isHostPrefix = name.startsWith("__Host-")
            val hostOnly = isHostPrefix || cookieObj.optBoolean("hostOnly", !rawDomain.startsWith("."))
            val path = if (isHostPrefix) "/" else cookieObj.optString("path", "/").ifBlank { "/" }
            val sameSite = cookieObj.optString("sameSite", "unspecified").lowercase()
            val isSameSiteNone = sameSite == "no_restriction"
            val isSecurePrefix = name.startsWith("__Secure-") || isHostPrefix
            val httpOnly = cookieObj.optBoolean("httpOnly", false)
            val isSession = cookieObj.optBoolean("session", false)
            val expirationDate = cookieObj.optDouble("expirationDate", 0.0).toLong()
            val now = System.currentTimeMillis()
            val nowSec = now / 1000L

            if (!removed && !isSession && expirationDate > 0L && expirationDate <= nowSec) {
                return false
            }

            val schemeHint = if (cookieObj.optBoolean("secure", true) || isSameSiteNone || isSecurePrefix) "https" else "http"
            val targetUrl = "$schemeHint://$cleanHost$path"
            val inferNone = sameSite == "unspecified" &&
                (schemeHint == "https") &&
                isCrossSiteSsoCookie(name, targetUrl)
            val effectiveSameSite = if (inferNone) "no_restriction" else sameSite
            val secure = cookieObj.optBoolean("secure", true) || isSameSiteNone || inferNone || isSecurePrefix

            val scopeKey = if (hostOnly) cleanHost else ".$cleanHost"
            val sig = "$scopeKey|$name|$value"
            val lastSynced = recentSyncedSignatures[sig]
            if (!removed && !bypassDedup && lastSynced != null && (now - lastSynced) < DEDUP_WINDOW_MS) {
                return false
            }
            recentSyncedSignatures[sig] = now

            trackUrl("$schemeHint://$cleanHost")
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
                    sameSite = effectiveSameSite
                )
            }

            val header = buildString {
                if (removed) {
                    append("$name=; Path=$path; Max-Age=0")
                } else {
                    append("$name=$value; Path=$path")
                    if (!isSession && expirationDate > nowSec) {
                        val maxAgeSec = (expirationDate - nowSec).coerceAtLeast(1L)
                        append("; Max-Age=$maxAgeSec")
                    }
                }
                if (!hostOnly && rawDomain.startsWith(".") && !isHostPrefix) {
                    append("; Domain=$rawDomain")
                }
                when (effectiveSameSite) {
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
            cm.setAcceptCookie(true)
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
            } else if (baseDomain.isNotBlank()) {
                add("https://www.$baseDomain")
            }
            // Google / YouTube SSO cross-domain cookie sharing (including regional google.* TLDs)
            if (baseDomain == "youtube.com" || baseDomain.startsWith("google.")) {
                add("https://google.com")
                add("https://www.google.com")
                add("https://google.co.uk")
                add("https://www.google.co.uk")
                add("https://google.co.in")
                add("https://www.google.co.in")
                add("https://accounts.google.com")
                add("https://myaccount.google.com")
                add("https://ogs.google.com")
                add("https://apis.google.com")
                add("https://mail.google.com")
                add("https://drive.google.com")
                add("https://youtube.com")
                add("https://www.youtube.com")
                add("https://m.youtube.com")
                add("https://accounts.youtube.com")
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
