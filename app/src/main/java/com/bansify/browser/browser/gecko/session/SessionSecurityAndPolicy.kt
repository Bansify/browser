package com.bansify.browser.browser.gecko.session

import android.net.Uri
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.PasswordCrypto
import java.util.Locale
import org.mozilla.geckoview.GeckoSession

/**
 * Pure, stateless security, URL classification, capacity, serialization, and eviction policies
 * used by [GeckoSessionRegistry] and its session collaborators.
 *
 * Safe to call on pure-JVM unit tests (never touches `Looper` or global Android singletons).
 */
internal object SessionSecurityAndPolicy {

    const val MAX_SERIALIZED_STATE_CHARS = 180_000
    const val MAX_SAVED_STATE_BYTES = 180 * 1024
    const val MAX_SAVED_STATE_TABS = 3
    const val MAX_PENDING_SESSION_STATES = 24
    const val MAX_PENDING_SERIALIZED_STATES = 48
    const val STATE_KEY_PREFIX = "gecko_state_"
    const val RESTORE_WATCHDOG_DELAY_MS = 2_200L
    const val STATE_PERSIST_DEBOUNCE_MS = 2_500L

    val INTERNAL_GECKO_SCHEMES = setOf(
        "http",
        "https",
        "about",
        "data",
        "blob",
        "moz-extension",
        "javascript",
        "resource",
        "chrome",
        "view-source"
    )

    private val OAUTH_AND_SSO_HOSTS = setOf(
        "accounts.google.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "login.live.com",
        "github.com",
        "oauth.googleusercontent.com"
    )

    fun selectDetachedTabIdsToDropPriority(
        detachedCandidates: List<Triple<String, Long, Boolean>>,
        activeTabId: String?,
        maxWarmDetachedTabs: Int = GeckoSessionRegistry.MAX_WARM_DETACHED_PRIORITY_TABS
    ): List<String> {
        if (detachedCandidates.isEmpty()) return emptyList()
        val eligible = detachedCandidates.filter { (tabId, _, isPlayingMedia) ->
            tabId != activeTabId && !isPlayingMedia
        }
        return eligible
            .sortedByDescending { it.second }
            .drop(maxWarmDetachedTabs.coerceAtLeast(0))
            .map { it.first }
    }

    fun isExpectedSecureUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("moz-extension://", ignoreCase = true) ||
            clean.startsWith("about:", ignoreCase = true) ||
            GeckoEngineController.isGeckoDiagnosticUrl(clean)
    }

    fun isTransientBlankUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.isBlank() ||
            clean.equals("about:blank", ignoreCase = true) ||
            clean == BrowserTab.NEW_TAB_URL ||
            clean.startsWith("data:text/html", ignoreCase = true)
    }

    fun isRestorableSessionState(state: GeckoSession.SessionState?): Boolean {
        if (state == null || state.isEmpty()) return false
        val idx = state.currentIndex
        if (idx in 0 until state.size) {
            val currentUri = state[idx].uri.orEmpty().trim()
            if (!isTransientBlankUrl(currentUri)) return true
        }
        return state.any { item -> !isTransientBlankUrl(item.uri.orEmpty()) }
    }

    fun resolveRestorableUrlFromState(state: GeckoSession.SessionState?): String {
        if (state == null || state.isEmpty()) return ""
        val idx = state.currentIndex
        if (idx in 0 until state.size) {
            val currentUri = state[idx].uri.orEmpty().trim()
            if (!isTransientBlankUrl(currentUri)) return currentUri
        }
        return state.lastOrNull { !isTransientBlankUrl(it.uri.orEmpty()) }?.uri.orEmpty().trim()
    }

    fun resolveSecurityChangeUpdate(
        currentUrl: String,
        committedUrl: String,
        hasCommittedDocument: Boolean,
        secIsSecure: Boolean,
        secIsException: Boolean,
        secSecurityMode: Int,
        secHost: String?,
        secOrigin: String?
    ): Boolean? {
        val effectiveUrl = committedUrl.ifBlank { currentUrl }.trim()
        if (effectiveUrl.isBlank() ||
            effectiveUrl.equals("about:blank", ignoreCase = true) ||
            effectiveUrl == BrowserTab.NEW_TAB_URL ||
            effectiveUrl.startsWith("about:", ignoreCase = true) ||
            effectiveUrl.startsWith("moz-extension://", ignoreCase = true) ||
            effectiveUrl.startsWith("data:", ignoreCase = true) ||
            GeckoEngineController.isGeckoDiagnosticUrl(effectiveUrl)
        ) {
            return null
        }

        val cleanSecOrigin = secOrigin.orEmpty().trim()
        val cleanSecHost = secHost.orEmpty().trim()
        if (cleanSecOrigin.equals("null", ignoreCase = true) ||
            cleanSecOrigin.startsWith("about:", ignoreCase = true) ||
            cleanSecOrigin.startsWith("data:", ignoreCase = true)
        ) {
            return null
        }

        if (effectiveUrl.startsWith("https://", ignoreCase = true) && !secIsSecure && !secIsException) {
            // Ignore transient pre-commit or process-teardown SECURITY_MODE_UNKNOWN resets that
            // happen before the HTTPS document commits (which otherwise permanently latch WarningAmber).
            if (!hasCommittedDocument &&
                secSecurityMode == GeckoSession.ProgressDelegate.SecurityInformation.SECURITY_MODE_UNKNOWN &&
                cleanSecHost.isBlank()
            ) {
                return null
            }
        }
        return secIsSecure
    }

    fun resolveLocationSecurityState(
        url: String,
        verifiedOrigin: String,
        verifiedIsSecure: Boolean?
    ): Boolean {
        val cleanUrl = url.trim()
        return when {
            cleanUrl.startsWith("moz-extension://", ignoreCase = true) ||
                cleanUrl.startsWith("about:", ignoreCase = true) ||
                GeckoEngineController.isGeckoDiagnosticUrl(cleanUrl) -> true
            cleanUrl.startsWith("https://", ignoreCase = true) -> {
                val newOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                if (newOrigin.isNotEmpty() && verifiedOrigin == newOrigin && verifiedIsSecure != null) {
                    verifiedIsSecure
                } else {
                    true
                }
            }
            else -> false
        }
    }

    fun clearVerifiedSecurity(managed: ManagedGeckoSession, nextUrl: String? = null) {
        managed.lastSecurityOrigin = ""
        managed.verifiedSecurityOrigin = ""
        managed.verifiedSecurityIsSecure = null
        if (!nextUrl.isNullOrBlank()) {
            managed._isSecure.value = isExpectedSecureUrl(nextUrl)
        }
    }

    fun resolveLiveSessionCapacity(
        totalRamBytes: Long,
        memoryClassMb: Int,
        isLowRamDevice: Boolean
    ): Int {
        return when {
            isLowRamDevice ||
                (totalRamBytes in 1L..2_147_483_648L) ||
                (memoryClassMb in 1..128) -> GeckoSessionRegistry.MIN_CONCURRENT_SESSIONS
            (totalRamBytes in 1L..4_294_967_296L) ||
                (memoryClassMb in 1..256) -> 6
            totalRamBytes in 1L..6_442_450_944L -> 8
            totalRamBytes > 6_442_450_944L -> GeckoSessionRegistry.MAX_CONCURRENT_SESSIONS
            else -> 8
        }
    }

    /**
     * Dynamically lowers the live GeckoSession cap under real [availableRamBytes] / [isLowMemory]
     * pressure so constrained 1.9–2 GB devices hibernate older background tabs before LMK hits.
     */
    fun resolvePressureAdjustedSessionCapacity(
        baseCapacity: Int,
        totalRamBytes: Long,
        availableRamBytes: Long,
        isLowMemory: Boolean
    ): Int {
        val safeBase = baseCapacity.coerceIn(2, GeckoSessionRegistry.MAX_CONCURRENT_SESSIONS)
        if (isLowMemory) return 2
        if (totalRamBytes <= 0L || availableRamBytes < 0L) return safeBase
        val availRatio = availableRamBytes.toDouble() / totalRamBytes.toDouble()
        val criticalFloorBytes = 256L * 1024L * 1024L // 256 MiB
        val warningFloorBytes = 384L * 1024L * 1024L // 384 MiB
        return when {
            availableRamBytes < criticalFloorBytes || availRatio < 0.15 -> minOf(safeBase, 2)
            availableRamBytes < warningFloorBytes || availRatio < 0.25 -> minOf(safeBase, 3)
            else -> safeBase
        }
    }

    fun serializeSessionState(
        state: GeckoSession.SessionState?,
        maxChars: Int = MAX_SERIALIZED_STATE_CHARS
    ): String? {
        if (!isRestorableSessionState(state)) return null
        val raw = runCatching { state?.toString() }.getOrNull()?.trim().orEmpty()
        if (raw.isEmpty() || raw.length > maxChars) return null
        return raw
    }

    fun deserializeSessionState(raw: String?): GeckoSession.SessionState? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > MAX_SERIALIZED_STATE_CHARS) return null
        val parsed = runCatching { GeckoSession.SessionState.fromString(clean) }.getOrNull()
        return parsed?.takeIf { isRestorableSessionState(it) }
    }

    fun shouldDeferProcessRecovery(
        hasAttachedView: Boolean,
        isActivityPaused: Boolean,
        isActivityStopped: Boolean
    ): Boolean = !hasAttachedView || isActivityPaused || isActivityStopped

    fun shouldCheckHttpAppLinksForNavigation(
        currentPageUrl: String,
        targetUri: Uri,
        isDirectNavigation: Boolean,
        hasUserGesture: Boolean,
        isRedirect: Boolean
    ): Boolean {
        if (isDirectNavigation) return false
        if (!hasUserGesture && !isRedirect) return false
        val scheme = targetUri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") return false
        val targetHost = targetUri.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (targetHost.isBlank()) return false
        if (targetHost in OAUTH_AND_SSO_HOSTS ||
            targetHost.endsWith(".auth0.com") ||
            targetHost.endsWith(".okta.com")
        ) {
            return false
        }
        val pathLower = targetUri.encodedPath?.lowercase(Locale.US).orEmpty()
        if (pathLower.contains("/oauth") ||
            pathLower.contains("/authorize") ||
            pathLower.contains("/sso")
        ) {
            return false
        }
        val currentHost = runCatching { Uri.parse(currentPageUrl).host }.getOrNull()
            ?.lowercase(Locale.US)
            ?.removePrefix("www.")
            ?.removePrefix("m.")
            .orEmpty()
        val normalizedTargetHost = targetHost.removePrefix("www.").removePrefix("m.")
        if (currentHost.isNotBlank() && currentHost == normalizedTargetHost && !isRedirect) {
            return false
        }
        return true
    }

    fun selectIdleTabsToHibernate(
        candidates: List<Triple<String, Long, Boolean>>,
        activeTabId: String?,
        nowMs: Long,
        idleAfterMs: Long = GeckoSessionRegistry.DEFAULT_IDLE_HIBERNATION_MS,
        minWarmBackgroundTabs: Int = 2
    ): List<String> {
        if (candidates.isEmpty()) return emptyList()
        val eligible = candidates.filter { (tabId, _, keepHot) ->
            tabId != activeTabId && !keepHot
        }
        return eligible
            .sortedByDescending { it.second }
            .drop(minWarmBackgroundTabs.coerceAtLeast(0))
            .filter { (_, lastAccessedAt, _) ->
                lastAccessedAt > 0L && (nowMs - lastAccessedAt) >= idleAfterMs
            }
            .map { it.first }
    }

    fun shouldEvictBackgroundSessionsForTrimLevel(level: Int): Boolean {
        // ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN (20) is numerically greater than
        // TRIM_MEMORY_RUNNING_LOW (10) and fires on every normal Home/app switch;
        // only evict on critical running pressure or genuine background LRU trim.
        return level == GeckoSessionRegistry.TRIM_THRESHOLD_RUNNING_CRITICAL ||
            level >= GeckoSessionRegistry.TRIM_THRESHOLD_BACKGROUND
    }

    fun selectBackgroundTabIdsToEvict(
        level: Int,
        candidates: List<Pair<String, Long>>,
        isLowRamMode: Boolean = false
    ): List<String> {
        if (!shouldEvictBackgroundSessionsForTrimLevel(level) || candidates.isEmpty()) {
            return emptyList()
        }
        // Keep the most recently used background tabs warm during transient memory pressure so
        // rapid A <-> B tab switching stays instant like Firefox, evicting older tabs first.
        // In low-RAM / Lite mode, shed warm background tabs more aggressively.
        val keepWarmCount = when {
            level >= GeckoSessionRegistry.TRIM_THRESHOLD_COMPLETE -> 0
            isLowRamMode && (level >= GeckoSessionRegistry.TRIM_THRESHOLD_MODERATE || level == GeckoSessionRegistry.TRIM_THRESHOLD_RUNNING_CRITICAL) -> 0
            isLowRamMode -> 1
            level >= GeckoSessionRegistry.TRIM_THRESHOLD_MODERATE -> 1
            else -> 2
        }
        return candidates
            .sortedByDescending { it.second }
            .drop(keepWarmCount)
            .map { it.first }
    }

    fun shouldLoadUrlInsteadOfSessionReload(
        isSessionOpen: Boolean,
        hasCommittedDocument: Boolean,
        needsRecovery: Boolean,
        committedLocationUrl: String,
        targetUrl: String
    ): Boolean {
        if (!isSessionOpen || !hasCommittedDocument || needsRecovery) return true
        val cleanCommitted = committedLocationUrl.trim()
        if (cleanCommitted.isBlank() ||
            cleanCommitted.equals("about:blank", ignoreCase = true) ||
            cleanCommitted.startsWith("about:neterror", ignoreCase = true) ||
            cleanCommitted.startsWith("about:certerror", ignoreCase = true)
        ) {
            return true
        }
        return GeckoEngineController.isGeckoDiagnosticUrl(targetUrl)
    }
}
