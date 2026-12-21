package com.bansify.browser.browser.gecko.session

import android.content.Context
import android.os.Handler
import android.util.Log
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.GeckoMediaSessionController
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.ManagedGeckoSession
import com.bansify.browser.browser.gecko.GeckoSessionRegistry.SessionCallbacks
import com.bansify.browser.data.BrowserSettings
import java.util.concurrent.ConcurrentHashMap
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Coordinates Activity pause/stop/resume grace windows, detached tab priority demotion,
 * and surface refresh on resume for [GeckoSessionRegistry].
 */
internal class GeckoActivityLifecycleCoordinator(
    private val tag: String,
    private val managedSessions: ConcurrentHashMap<String, ManagedGeckoSession>,
    private val statePersistenceHelper: GeckoStatePersistenceHelper,
    private val recoveryHelper: GeckoSessionRecoveryHelper,
    private val appContextProvider: () -> Context?,
    private val callbacksProvider: () -> SessionCallbacks?,
    private val latestSettingsProvider: () -> BrowserSettings,
    private val mainHandlerOrNull: () -> Handler?,
    private val postDelayedMain: (Long, () -> Unit) -> Unit,
    private val hibernateIdleBackgroundTabs: (String?) -> Unit
) {
    @Volatile
    var isActivityPaused: Boolean = false
        private set

    @Volatile
    var isActivityStopped: Boolean = false
        private set

    @Volatile
    private var pendingPauseRunnable: Runnable? = null

    private val pendingPriorityDropRunnables = ConcurrentHashMap<String, Runnable>()

    fun cancelPendingPauseGrace() {
        val existing = pendingPauseRunnable ?: return
        pendingPauseRunnable = null
        mainHandlerOrNull()?.removeCallbacks(existing)
    }

    fun cancelPendingPriorityDrop(tabId: String) {
        val existing = pendingPriorityDropRunnables.remove(tabId) ?: return
        mainHandlerOrNull()?.removeCallbacks(existing)
    }

    fun cancelAllPendingPriorityDrops() {
        pendingPriorityDropRunnables.keys.toList().forEach { cancelPendingPriorityDrop(it) }
    }

    fun trimWarmDetachedTabPriorities(activeTabId: String?) {
        val candidates = managedSessions.values
            .filter { !it.isDestroyed && it.session.isOpen && it.attachedView == null }
            .map { Triple(it.tabId, it.lastAccessedAt, GeckoMediaSessionController.isTabPlaying(it.tabId)) }
        val toDemote = SessionSecurityAndPolicy.selectDetachedTabIdsToDropPriority(
            detachedCandidates = candidates,
            activeTabId = activeTabId,
            maxWarmDetachedTabs = GeckoSessionRegistry.MAX_WARM_DETACHED_PRIORITY_TABS
        )
        toDemote.forEach { tabId ->
            cancelPendingPriorityDrop(tabId)
            managedSessions[tabId]?.let { managed ->
                if (!managed.isDestroyed && managed.session.isOpen && managed.attachedView == null) {
                    runCatching {
                        managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        managed.session.setActive(false)
                    }
                }
            }
        }
    }

    fun scheduleDetachedPriorityDrop(
        managed: ManagedGeckoSession,
        activeTabId: String?
    ) {
        if (managed.isDestroyed || !managed.session.isOpen) return
        val tabId = managed.tabId
        if (GeckoMediaSessionController.isTabPlaying(tabId)) return
        runCatching {
            // Keep process importance elevated during the brief grace window so rapid A <-> B tab
            // switches do not get killed immediately by Android/OEM LMK while stopping offscreen rendering.
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(false)
        }
        trimWarmDetachedTabPriorities(activeTabId = activeTabId)
        cancelPendingPriorityDrop(tabId)
        val handler = mainHandlerOrNull() ?: return
        val runnable = Runnable {
            pendingPriorityDropRunnables.remove(tabId)
            val current = managedSessions[tabId] ?: return@Runnable
            if (current.isDestroyed || !current.session.isOpen) return@Runnable
            if (current.attachedView != null || GeckoMediaSessionController.isTabPlaying(tabId)) return@Runnable
            runCatching {
                current.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                current.session.setActive(false)
            }
        }
        pendingPriorityDropRunnables[tabId] = runnable
        handler.postDelayed(runnable, GeckoSessionRegistry.TAB_DETACH_PRIORITY_GRACE_MS)
    }

    fun onActivityPaused(activeTabId: String?, allowBackgroundMedia: Boolean) {
        isActivityPaused = true
        statePersistenceHelper.persistRestorableSessionStatesNow(
            managedSessions.values,
            activeTabId,
            callbacksProvider()
        )
        if (!allowBackgroundMedia) {
            GeckoMediaSessionController.pausePlayingSessionsOnBackground()
        }
        cancelPendingPauseGrace()
        managedSessions.values.forEach { managed ->
            val keepGraceHot = managed.tabId == activeTabId ||
                managed.attachedView != null ||
                (allowBackgroundMedia && GeckoMediaSessionController.isTabPlaying(managed.tabId))
            if (!keepGraceHot && !managed.isDestroyed && managed.session.isOpen) {
                runCatching {
                    managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                    managed.session.setActive(false)
                }
            }
        }
        val handler = mainHandlerOrNull()
        if (handler == null) {
            hibernateIdleBackgroundTabs(activeTabId)
            return
        }
        val pauseRunnable = Runnable {
            pendingPauseRunnable = null
            if (!isActivityPaused) return@Runnable
            managedSessions.values.forEach { managed ->
                val keepPlaying = allowBackgroundMedia && GeckoMediaSessionController.isTabPlaying(managed.tabId)
                if (!keepPlaying && !managed.isDestroyed && managed.session.isOpen) {
                    runCatching {
                        managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        managed.session.setActive(false)
                    }
                }
            }
            hibernateIdleBackgroundTabs(activeTabId)
        }
        pendingPauseRunnable = pauseRunnable
        handler.postDelayed(pauseRunnable, GeckoSessionRegistry.BACKGROUND_PAUSE_GRACE_MS)
    }

    fun onActivityStopped() {
        isActivityPaused = true
        isActivityStopped = true
        statePersistenceHelper.persistRestorableSessionStatesNow(
            managedSessions.values,
            activeTabId = null,
            callbacks = callbacksProvider()
        )
    }

    fun onActivityResumed(activeTabId: String?) {
        val wasStopped = isActivityStopped
        isActivityPaused = false
        isActivityStopped = false
        cancelPendingPauseGrace()
        val active = activeTabId?.let { managedSessions[it] }
            ?: managedSessions.values.firstOrNull { !it.isDestroyed && it.attachedView != null }
            ?: return
        cancelPendingPriorityDrop(active.tabId)
        if (active.isDestroyed) return
        val attached = active.attachedView ?: return
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
                ?: appContextProvider()?.let { GeckoRuntimeProvider.get(it, latestSettingsProvider()) }
            var didReopen = false
            if (rt != null) {
                didReopen = recoveryHelper.reopenManagedSessionIfNeeded(
                    managed = active,
                    runtime = rt,
                    fallbackUrl = active._url.value,
                    autoRecoverContent = true
                )
                if ((didReopen || attached.session !== active.session) &&
                    !active.isDestroyed &&
                    active.session.isOpen
                ) {
                    recoveryHelper.rebindSessionToView(attached, active, coverColor = null)
                }
            } else if (active.session.isOpen) {
                active.awaitingExternalOpen = false
            }
            if (!active.isDestroyed && active.session.isOpen) {
                active.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                active.session.setActive(true)
                if (attached.isFocused) {
                    runCatching { active.session.setFocused(true) }
                }
                ExtensionActionController.setTabActive(active.tabId, active.session, true)
                if (wasStopped && !didReopen) {
                    val resumeTimestamp = System.currentTimeMillis()
                    recoveryHelper.requestSurfaceRefreshLocked(active, attached, resumeTimestamp)
                    postDelayedMain(240L) {
                        if (!isActivityPaused &&
                            !isActivityStopped &&
                            !active.isDestroyed &&
                            active.session.isOpen &&
                            active.attachedView === attached &&
                            active.hasCommittedDocument &&
                            active.lastFirstCompositeAtMs < resumeTimestamp
                        ) {
                            recoveryHelper.rebindSessionToView(attached, active, coverColor = null)
                        }
                    }
                }
            }
        }
    }

    fun refreshSurfaceOnResume(managed: ManagedGeckoSession, view: GeckoView) {
        if (managed.isDestroyed || managedSessions[managed.tabId] !== managed) return
        cancelPendingPriorityDrop(managed.tabId)
        runCatching {
            if (!managed.session.isOpen || managed.needsRecovery) {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextProvider()?.let { GeckoRuntimeProvider.get(it, latestSettingsProvider()) }
                if (rt != null) {
                    recoveryHelper.reopenManagedSessionIfNeeded(
                        managed = managed,
                        runtime = rt,
                        fallbackUrl = managed._url.value,
                        autoRecoverContent = true
                    )
                }
                if (managed.session.isOpen) {
                    recoveryHelper.rebindSessionToView(view, managed, coverColor = null)
                }
                return
            }
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(true)
            if (view.session !== managed.session) {
                recoveryHelper.rebindSessionToView(view, managed, coverColor = null)
            } else {
                recoveryHelper.requestSurfaceRefreshLocked(managed, view, System.currentTimeMillis())
            }
        }.onFailure { t ->
            Log.w(tag, "refreshSurfaceOnResume failed for tab=${managed.tabId}", t)
        }
    }
}
