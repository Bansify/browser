package com.bansify.browser.browser.gecko.session

import android.util.Log
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.data.BrowserSettings
import java.util.concurrent.atomic.AtomicLong
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Handles surface rebinding, GPU refresh throttling, session state restore with watchdog fallback,
 * and reopening closed/killed [ManagedGeckoSession] instances.
 */
internal class GeckoSessionRecoveryHelper(
    private val tag: String,
    private val statePersistenceHelper: GeckoStatePersistenceHelper,
    private val restoreTokenSeq: AtomicLong,
    private val restoreStateHitCounter: AtomicLong,
    private val watchdogFallbackCounter: AtomicLong,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings,
    private val runOnMainThread: (() -> Unit) -> Unit,
    private val postDelayedMain: (Long, () -> Unit) -> Unit,
    private val loadUrl: (String, String, BrowserSettings?) -> Unit
) {
    fun requestSurfaceRefreshLocked(
        managed: ManagedGeckoSession,
        view: GeckoView,
        nowMs: Long
    ) {
        if (nowMs - managed.lastSurfaceRefreshAtMs < 200L) return
        managed.lastSurfaceRefreshAtMs = nowMs
        runCatching {
            view.requestNewSurface()
            view.invalidate()
            view.requestLayout()
        }
    }

    fun rebindSessionToView(
        view: GeckoView,
        managed: ManagedGeckoSession,
        coverColor: Int? = null
    ) {
        if (managed.isDestroyed || !managed.session.isOpen) return
        managed._hasRenderedFirstComposite.value = false
        managed.viewAttachStartMs = System.currentTimeMillis()
        if (view.session === managed.session) {
            runCatching { view.releaseSession() }
        }
        if (coverColor != null) {
            runCatching { view.coverUntilFirstPaint(coverColor) }
        }
        runCatching {
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(true)
            view.setSession(managed.session)
        }
    }

    fun restoreOrReloadSessionContent(
        managed: ManagedGeckoSession,
        fallbackUrl: String
    ) {
        if (managed.isDestroyed) return
        val pending = if (!managed.isIncognito) {
            val existingSaved = managed.lastSavedSessionState
            val pendingSaved = statePersistenceHelper.consumeRestorablePendingState(managed.tabId)
            when {
                SessionSecurityAndPolicy.isRestorableSessionState(existingSaved) -> existingSaved
                SessionSecurityAndPolicy.isRestorableSessionState(pendingSaved) -> pendingSaved
                else -> null
            }
        } else {
            statePersistenceHelper.removePendingState(managed.tabId)
            null
        }
        val stateUrl = SessionSecurityAndPolicy.resolveRestorableUrlFromState(pending)
        val targetUrl = listOf(fallbackUrl, managed._url.value, stateUrl)
            .firstOrNull { !SessionSecurityAndPolicy.isTransientBlankUrl(it) }
            .orEmpty()

        managed.needsRecovery = false
        managed.isUserStopped = false
        managed.lastLoadRequestTimeMs = 0L
        managed.lastLoadRequestUrl = ""
        SessionSecurityAndPolicy.clearVerifiedSecurity(managed, targetUrl.ifBlank { null })

        if (targetUrl.isNotBlank()) {
            managed._url.value = targetUrl
            managed._isLoading.value = true
            managed._progress.value = 15
            callbacksProvider()?.onPageStarted(managed.tabId, targetUrl)
        }

        if (pending != null && !GeckoEngineController.isGeckoDiagnosticUrl(targetUrl)) {
            restoreStateHitCounter.incrementAndGet()
            managed.lastSavedSessionState = pending
            val token = restoreTokenSeq.incrementAndGet()
            managed.restoreAttemptToken = token
            GeckoRuntimeProvider.whenClearComplete {
                runOnMainThread {
                    if (managed.isDestroyed || !managed.session.isOpen) return@runOnMainThread
                    runCatching {
                        managed.session.restoreState(pending)
                    }.onFailure {
                        if (targetUrl.isNotBlank()) {
                            loadUrl(managed.tabId, targetUrl, latestSettingsProvider())
                        }
                    }
                    if (targetUrl.isNotBlank()) {
                        postDelayedMain(SessionSecurityAndPolicy.RESTORE_WATCHDOG_DELAY_MS) {
                            if (!managed.isDestroyed &&
                                managed.session.isOpen &&
                                managed.restoreAttemptToken == token &&
                                managed.receivedRealLoadForToken != token &&
                                !managed.hasCommittedDocument &&
                                !managed.isUserStopped &&
                                managed.attachedView != null
                            ) {
                                watchdogFallbackCounter.incrementAndGet()
                                Log.i(tag, "restoreState watchdog fallback loadUrl for tab=${managed.tabId} url=$targetUrl")
                                managed.lastLoadRequestTimeMs = 0L
                                managed.lastLoadRequestUrl = ""
                                loadUrl(managed.tabId, targetUrl, latestSettingsProvider())
                            }
                        }
                    }
                }
            }
        } else if (targetUrl.isNotBlank()) {
            loadUrl(managed.tabId, targetUrl, latestSettingsProvider())
        }
    }

    /**
     * Reopens a closed [ManagedGeckoSession] (e.g. after background `onKill`/`onCrash`) or recovers
     * an uncommitted blank session. Returns `true` if `session.open(runtime)` was performed.
     */
    fun reopenManagedSessionIfNeeded(
        managed: ManagedGeckoSession,
        runtime: GeckoRuntime,
        fallbackUrl: String = managed._url.value,
        autoRecoverContent: Boolean = true
    ): Boolean {
        if (managed.isDestroyed) return false
        var openedNow = false
        if (!managed.session.isOpen) {
            if (managed.awaitingExternalOpen) return false
            openedNow = runCatching {
                managed.session.open(runtime)
                true
            }.getOrDefault(false)
            if (!openedNow || !managed.session.isOpen) {
                return false
            }
            managed.awaitingExternalOpen = false
            managed.needsRecovery = true
        } else {
            managed.awaitingExternalOpen = false
        }

        if (!autoRecoverContent) {
            managed.needsRecovery = false
            return openedNow
        }

        val targetUrl = listOf(fallbackUrl, managed._url.value)
            .firstOrNull { !SessionSecurityAndPolicy.isTransientBlankUrl(it) }
            .orEmpty()
        val stalledBlank = !managed.hasCommittedDocument &&
            !managed._isLoading.value &&
            !managed.isUserStopped &&
            targetUrl.isNotBlank() &&
            managed.attachedView != null

        if (openedNow || managed.needsRecovery || stalledBlank) {
            restoreOrReloadSessionContent(managed, targetUrl)
        }
        return openedNow
    }
}
