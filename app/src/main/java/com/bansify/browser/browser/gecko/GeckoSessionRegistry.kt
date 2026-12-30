package com.bansify.browser.browser.gecko

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.bansify.browser.browser.ExternalAppCandidate
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.browser.gecko.session.GeckoActivityLifecycleCoordinator
import com.bansify.browser.browser.gecko.session.GeckoContentDelegateBinder
import com.bansify.browser.browser.gecko.session.GeckoExternalNavigationHandler
import com.bansify.browser.browser.gecko.session.GeckoNavigationDelegateBinder
import com.bansify.browser.browser.gecko.session.GeckoPermissionsAndProgressBinder
import com.bansify.browser.browser.gecko.session.GeckoSessionDisplayControls
import com.bansify.browser.browser.gecko.session.GeckoSessionFactory
import com.bansify.browser.browser.gecko.session.GeckoSessionRecoveryHelper
import com.bansify.browser.browser.gecko.session.GeckoStatePersistenceHelper
import com.bansify.browser.browser.gecko.session.SessionSecurityAndPolicy
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ExternalAppLinksMode
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.SitePermission
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Isolated Mozilla [GeckoSession] lifecycle registry facade per tab ID.
 *
 * Delegates policies, state persistence, external navigation, delegate binding, recovery,
 * activity grace windows, and display controls to focused helpers under `browser.gecko.session`.
 */
object GeckoSessionRegistry {

    private const val TAG = "GeckoSessionRegistry"
    const val MAX_CONCURRENT_SESSIONS = 12
    internal const val MIN_CONCURRENT_SESSIONS = 4
    internal const val DEFAULT_IDLE_HIBERNATION_MS = 300_000L
    internal const val BACKGROUND_PAUSE_GRACE_MS = 75_000L
    internal const val TAB_DETACH_PRIORITY_GRACE_MS = 45_000L
    internal const val MAX_WARM_DETACHED_PRIORITY_TABS = 2

    // Android ComponentCallbacks2 numeric trim levels preserved here without deprecated field warnings.
    internal const val TRIM_THRESHOLD_RUNNING_MODERATE = 5
    internal const val TRIM_THRESHOLD_RUNNING_LOW = 10
    internal const val TRIM_THRESHOLD_RUNNING_CRITICAL = 15
    internal const val TRIM_THRESHOLD_UI_HIDDEN = 20
    internal const val TRIM_THRESHOLD_BACKGROUND = 40
    internal const val TRIM_THRESHOLD_MODERATE = 60
    internal const val TRIM_THRESHOLD_COMPLETE = 80

    data class GeckoTelemetrySnapshot(
        val liveSessionsCount: Int,
        val liveSessionCapacity: Int,
        val hibernatedStatesCount: Int,
        val totalHibernations: Long,
        val totalKills: Long,
        val totalCrashes: Long,
        val restoreStateHits: Long,
        val watchdogFallbacks: Long,
        val lastSwitchToPaintMs: Long
    )

    data class PendingExternalAppRequest(
        val tabId: String,
        val candidate: ExternalAppCandidate,
        val isIncognito: Boolean,
        val stayInBrowserUrl: String?,
        val onStayInBrowser: ((String) -> Unit)? = null
    )

    interface SessionCallbacks {
        fun onPageStarted(tabId: String, url: String)
        fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean, isSecure: Boolean)
        fun onLocationChanged(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean, isSecure: Boolean = false)
        fun onTitleChanged(tabId: String, title: String)
        fun onProgressChanged(tabId: String, progress: Int)
        fun onSecurityChanged(tabId: String, isSecure: Boolean)
        fun onFaviconReceived(tabId: String, icon: Bitmap?) {}
        fun onOpenNewTabRequest(url: String, isIncognito: Boolean)
        /** A site called window.open() in GeckoView: a linked GeckoSession is already registered under [tabId]. */
        fun onPopupTabCreated(tabId: String, url: String, isIncognito: Boolean, openerTabId: String) {}
        /** A popup or script called window.close() inside GeckoView. */
        fun onCloseTabRequest(tabId: String) {}
        fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean)
        fun onExternalUrlError(message: String) {}
        fun onExternalAppRequest(request: PendingExternalAppRequest) {}
        fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {}
        fun onRequestSessionRecoveryLoad(tabId: String, url: String) {}
        fun onSessionStatePersisted(tabId: String, serializedState: String) {}
        fun onDevError(tabId: String, isSslError: Boolean, isCrash: Boolean, url: String, code: String, description: String, isMainFrame: Boolean) {}
        fun onDownloadStarted(fileName: String, url: String, mimeType: String, sizeBytes: Long, localPath: String, managerId: Long, isIncognito: Boolean = false) {}
        fun onDownloadFailed(fileName: String, url: String, mimeType: String, sizeBytes: Long, isIncognito: Boolean = false) {}
        suspend fun onStreamDownloadStarted(fileName: String, url: String, mimeType: String, totalBytes: Long, isIncognito: Boolean = false): Long = -1L
        fun onStreamDownloadProgress(downloadId: Long, progress: Float) {}
        fun onStreamDownloadFinished(downloadId: Long, fileName: String, success: Boolean, cancelled: Boolean, sizeBytes: Long, localPath: String, isIncognito: Boolean = false) {}
        fun onRequestDownloadConfirmation(request: PendingGeckoDownload) { request.onConfirm(request.suggestedFileName) }
        fun onSitePermissionRequest(tabId: String, origin: String, permission: SitePermission, onResult: (Boolean) -> Unit) { onResult(false) }
        fun onPasswordFieldDetected(tabId: String, origin: String, hasPasswordField: Boolean) {}
        fun onPasswordCaptureSubmitted(tabId: String, origin: String, username: String, plainPassword: String, tabUrl: String = "", isNewPasswordField: Boolean = false) {}
        fun onPasswordOutcome(tabId: String, origin: String, tabUrl: String, hasPasswordField: Boolean, hasErrorMarker: Boolean) {}
        fun onTranslationStateChange(tabId: String, state: TabTranslationState) {}
        fun onOfferTranslate(tabId: String) {}
    }

    class ManagedGeckoSession(
        val tabId: String,
        val isIncognito: Boolean,
        val session: GeckoSession
    ) {
        internal val _canGoBack = MutableStateFlow(false)
        val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
        internal val _canGoForward = MutableStateFlow(false)
        val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()
        internal val _isLoading = MutableStateFlow(false)
        val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
        internal val _url = MutableStateFlow("")
        val url: StateFlow<String> = _url.asStateFlow()
        internal val _title = MutableStateFlow("")
        val title: StateFlow<String> = _title.asStateFlow()
        internal val _progress = MutableStateFlow(0)
        val progress: StateFlow<Int> = _progress.asStateFlow()
        internal val _isSecure = MutableStateFlow(false)
        val isSecure: StateFlow<Boolean> = _isSecure.asStateFlow()
        internal val _hasRenderedFirstComposite = MutableStateFlow(false)
        val hasRenderedFirstComposite: StateFlow<Boolean> = _hasRenderedFirstComposite.asStateFlow()
        @Volatile var attachedView: GeckoView? = null
        @Volatile var lastAccessedAt: Long = System.currentTimeMillis()
        @Volatile var lastLoadRequestUrl: String = ""
        @Volatile var lastLoadRequestTimeMs: Long = 0L
        @Volatile var scrollY: Int = 0
        @Volatile var awaitingExternalOpen: Boolean = false
        @Volatile var isDestroyed: Boolean = false
        @Volatile var lastSavedSessionState: GeckoSession.SessionState? = null
        @Volatile var lastPersistedStateTimeMs: Long = 0L
        @Volatile var lastSecurityOrigin: String = ""
        @Volatile var verifiedSecurityOrigin: String = ""
        @Volatile var verifiedSecurityIsSecure: Boolean? = null
        @Volatile var committedLocationUrl: String = ""
        @Volatile var hasCommittedDocument: Boolean = false
        @Volatile var needsRecovery: Boolean = false
        @Volatile var isUserStopped: Boolean = false
        @Volatile var restoreAttemptToken: Long = 0L
        @Volatile var receivedRealLoadForToken: Long = 0L
        @Volatile var viewAttachStartMs: Long = 0L
        @Volatile var lastFirstCompositeAtMs: Long = 0L
        @Volatile var lastSurfaceRefreshAtMs: Long = 0L
        @Volatile var lastAppliedSettingsSignature: String = ""
        internal val crashTimestamps = ArrayDeque<Long>()
    }

    private val managedSessions = ConcurrentHashMap<String, ManagedGeckoSession>()
    private val lock = Any()
    private val popupCounter = AtomicInteger(0)
    private val restoreTokenSeq = AtomicLong(0L)
    private val hibernatedTotalCounter = AtomicLong(0L)
    private val killCounter = AtomicLong(0L)
    private val crashCounter = AtomicLong(0L)
    private val restoreStateHitCounter = AtomicLong(0L)
    private val watchdogFallbackCounter = AtomicLong(0L)

    @Volatile private var lastSwitchToPaintMs: Long = 0L
    @Volatile private var cachedLiveCapacity: Int? = null
    @Volatile private var cachedLiveCapacityAtMs: Long = 0L
    @Volatile var activeProfileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    @Volatile var callbacks: SessionCallbacks? = null
    @Volatile private var appContextRef: Context? = null
    @Volatile private var foregroundActivityRef: WeakReference<Activity>? = null
    @Volatile private var latestSettings: BrowserSettings = BrowserSettings()
    @Volatile private var performanceConfig: PerformanceConfig = PerformanceConfig()
    @Volatile var lowMemoryTrimEnabled: Boolean = false
    @Volatile var onMemoryTrimCallback: ((Int) -> Unit)? = null

    fun applyPerformanceConfig(config: PerformanceConfig) {
        performanceConfig = config
        cachedLiveCapacity = null
        cachedLiveCapacityAtMs = 0L
    }

    private val statePersistence = GeckoStatePersistenceHelper(TAG)
    private val externalNavigation = GeckoExternalNavigationHandler(
        currentActivityOrNull = { currentActivityOrNull() },
        callbacksProvider = { callbacks },
        externalAppLinksModeProvider = { latestSettings.externalAppLinksMode },
        loadUrlInTab = { tabId, url -> loadUrl(tabId, url, latestSettings) }
    )
    private val recoveryHelper = GeckoSessionRecoveryHelper(
        tag = TAG,
        statePersistenceHelper = statePersistence,
        restoreTokenSeq = restoreTokenSeq,
        restoreStateHitCounter = restoreStateHitCounter,
        watchdogFallbackCounter = watchdogFallbackCounter,
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings },
        runOnMainThread = ::runOnMainThread,
        postDelayedMain = ::postDelayedMain,
        loadUrl = ::loadUrl
    )
    private val displayControls = GeckoSessionDisplayControls(
        tag = TAG,
        managedSessions = managedSessions,
        appContextProvider = { appContextRef },
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings },
        updateLatestSettings = { latestSettings = it },
        runOnMainThread = ::runOnMainThread,
        rebindSessionToView = { view, managed, cover -> recoveryHelper.rebindSessionToView(view, managed, cover) }
    )
    private val lifecycleCoordinator = GeckoActivityLifecycleCoordinator(
        tag = TAG,
        managedSessions = managedSessions,
        statePersistenceHelper = statePersistence,
        recoveryHelper = recoveryHelper,
        appContextProvider = { appContextRef },
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings },
        mainHandlerOrNull = ::mainHandlerOrNull,
        postDelayedMain = ::postDelayedMain,
        hibernateIdleBackgroundTabs = { activeId -> hibernateIdleBackgroundTabs(activeTabId = activeId) }
    )
    private val navigationBinder = GeckoNavigationDelegateBinder(
        tag = TAG,
        lock = lock,
        managedSessions = managedSessions,
        popupCounter = popupCounter,
        externalNavigationHandler = externalNavigation,
        currentActivityOrNull = { currentActivityOrNull() },
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings },
        evictLruBackgroundSessionIfNeeded = ::evictLruBackgroundSessionIfNeeded,
        wireAllDelegates = ::wireDelegates
    )
    private val contentBinder = GeckoContentDelegateBinder(
        tag = TAG,
        crashCounter = crashCounter,
        killCounter = killCounter,
        externalNavigationHandler = externalNavigation,
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings },
        isActivityPausedProvider = { lifecycleCoordinator.isActivityPaused },
        isActivityStoppedProvider = { lifecycleCoordinator.isActivityStopped },
        onSwitchToPaintMeasured = { lastSwitchToPaintMs = it },
        runOnMainThread = ::runOnMainThread,
        reopenManagedSessionIfNeeded = { m, rt, fb, auto -> recoveryHelper.reopenManagedSessionIfNeeded(m, rt, fb, auto) },
        rebindSessionToView = { view, managed, cover -> recoveryHelper.rebindSessionToView(view, managed, cover) }
    )
    private val permissionsAndProgressBinder = GeckoPermissionsAndProgressBinder(
        callbacksProvider = { callbacks },
        latestSettingsProvider = { latestSettings }
    )
    private val sessionFactory = GeckoSessionFactory(
        tag = TAG,
        lock = lock,
        managedSessions = managedSessions,
        popupCounter = popupCounter,
        statePersistenceHelper = statePersistence,
        recoveryHelper = recoveryHelper,
        wireDelegates = ::wireDelegates,
        hibernateIdleBackgroundTabs = { activeId -> hibernateIdleBackgroundTabs(activeTabId = activeId) },
        evictLruBackgroundSessionIfNeeded = ::evictLruBackgroundSessionIfNeeded,
        currentLiveSessionCapacity = { currentLiveSessionCapacity() },
        loadUrl = ::loadUrl
    )

    val count: Int get() = managedSessions.size

    fun bindActivity(activity: Activity) {
        appContextRef = activity.applicationContext
        foregroundActivityRef = WeakReference(activity)
    }

    fun unbindActivity(activity: Activity) {
        if (foregroundActivityRef?.get() === activity) foregroundActivityRef = null
    }

    fun currentActivityOrNull(): Activity? =
        foregroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    private fun mainHandlerOrNull(): Handler? {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull() ?: return null
        return runCatching { Handler(mainLooper) }.getOrNull()
    }

    private fun runOnMainThread(action: () -> Unit) {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (mainLooper == null || Looper.myLooper() === mainLooper) action() else Handler(mainLooper).post { action() }
    }

    private fun postDelayedMain(delayMs: Long, action: () -> Unit) {
        mainHandlerOrNull()?.postDelayed({ action() }, delayMs)
    }

    private fun wireDelegates(appContext: Context, managed: ManagedGeckoSession) {
        managed.session.promptDelegate = GeckoPromptBridge.createDelegate()
        managed.session.mediaSessionDelegate = GeckoMediaSessionController.createDelegate(appContext, managed.tabId)
        navigationBinder.bind(appContext, managed)
        contentBinder.bind(appContext, managed)
        permissionsAndProgressBinder.bind(managed)
    }

    @VisibleForTesting internal fun selectDetachedTabIdsToDropPriority(detachedCandidates: List<Triple<String, Long, Boolean>>, activeTabId: String?, maxWarmDetachedTabs: Int = MAX_WARM_DETACHED_PRIORITY_TABS): List<String> =
        SessionSecurityAndPolicy.selectDetachedTabIdsToDropPriority(detachedCandidates, activeTabId, maxWarmDetachedTabs)

    @VisibleForTesting internal fun isExpectedSecureUrl(url: String): Boolean = SessionSecurityAndPolicy.isExpectedSecureUrl(url)
    @VisibleForTesting internal fun isTransientBlankUrl(url: String): Boolean = SessionSecurityAndPolicy.isTransientBlankUrl(url)
    @VisibleForTesting internal fun isRestorableSessionState(state: GeckoSession.SessionState?): Boolean = SessionSecurityAndPolicy.isRestorableSessionState(state)
    @VisibleForTesting internal fun resolveSecurityChangeUpdate(currentUrl: String, committedUrl: String, hasCommittedDocument: Boolean, secIsSecure: Boolean, secIsException: Boolean, secSecurityMode: Int, secHost: String?, secOrigin: String?): Boolean? =
        SessionSecurityAndPolicy.resolveSecurityChangeUpdate(currentUrl, committedUrl, hasCommittedDocument, secIsSecure, secIsException, secSecurityMode, secHost, secOrigin)
    @VisibleForTesting internal fun resolveLocationSecurityState(url: String, verifiedOrigin: String, verifiedIsSecure: Boolean?): Boolean =
        SessionSecurityAndPolicy.resolveLocationSecurityState(url, verifiedOrigin, verifiedIsSecure)
    @VisibleForTesting internal fun resolveLiveSessionCapacity(totalRamBytes: Long, memoryClassMb: Int, isLowRamDevice: Boolean): Int =
        SessionSecurityAndPolicy.resolveLiveSessionCapacity(totalRamBytes, memoryClassMb, isLowRamDevice)
    @VisibleForTesting internal fun serializeSessionState(state: GeckoSession.SessionState?, maxChars: Int = SessionSecurityAndPolicy.MAX_SERIALIZED_STATE_CHARS): String? =
        SessionSecurityAndPolicy.serializeSessionState(state, maxChars)
    @VisibleForTesting internal fun deserializeSessionState(raw: String?): GeckoSession.SessionState? =
        SessionSecurityAndPolicy.deserializeSessionState(raw)
    @VisibleForTesting internal fun shouldDeferProcessRecovery(hasAttachedView: Boolean, isActivityPaused: Boolean, isActivityStopped: Boolean): Boolean =
        SessionSecurityAndPolicy.shouldDeferProcessRecovery(hasAttachedView, isActivityPaused, isActivityStopped)
    @VisibleForTesting internal fun shouldCheckHttpAppLinksForNavigation(currentPageUrl: String, targetUri: Uri, isDirectNavigation: Boolean, hasUserGesture: Boolean, isRedirect: Boolean): Boolean =
        SessionSecurityAndPolicy.shouldCheckHttpAppLinksForNavigation(currentPageUrl, targetUri, isDirectNavigation, hasUserGesture, isRedirect)
    @VisibleForTesting internal fun selectIdleTabsToHibernate(candidates: List<Triple<String, Long, Boolean>>, activeTabId: String?, nowMs: Long, idleAfterMs: Long = DEFAULT_IDLE_HIBERNATION_MS, minWarmBackgroundTabs: Int = 2): List<String> =
        SessionSecurityAndPolicy.selectIdleTabsToHibernate(candidates, activeTabId, nowMs, idleAfterMs, minWarmBackgroundTabs)
    @VisibleForTesting internal fun shouldEvictBackgroundSessionsForTrimLevel(level: Int): Boolean =
        SessionSecurityAndPolicy.shouldEvictBackgroundSessionsForTrimLevel(level)
    @VisibleForTesting internal fun selectBackgroundTabIdsToEvict(level: Int, candidates: List<Pair<String, Long>>, isLowRamMode: Boolean = false): List<String> =
        SessionSecurityAndPolicy.selectBackgroundTabIdsToEvict(level, candidates, isLowRamMode)
    @VisibleForTesting internal fun shouldLoadUrlInsteadOfSessionReload(isSessionOpen: Boolean, hasCommittedDocument: Boolean, needsRecovery: Boolean, committedLocationUrl: String, targetUrl: String): Boolean =
        SessionSecurityAndPolicy.shouldLoadUrlInsteadOfSessionReload(isSessionOpen, hasCommittedDocument, needsRecovery, committedLocationUrl, targetUrl)

    fun currentLiveSessionCapacity(context: Context? = appContextRef): Int {
        val nowMs = System.currentTimeMillis()
        cachedLiveCapacity?.let { cached ->
            if (nowMs - cachedLiveCapacityAtMs in 0L..2_000L) return cached
        }
        if (context == null) {
            return PerformanceConfig.resolveEffectiveSessionCapacity(
                config = performanceConfig,
                baseCapacity = 8,
                totalRamBytes = 0L,
                isLowRamDevice = false
            )
        }
        val resolved = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val base = resolveLiveSessionCapacity(memInfo.totalMem, am?.memoryClass ?: 0, am?.isLowRamDevice == true)
            val modeCap = PerformanceConfig.resolveEffectiveSessionCapacity(
                config = performanceConfig,
                baseCapacity = base,
                totalRamBytes = memInfo.totalMem,
                isLowRamDevice = am?.isLowRamDevice == true
            )
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = modeCap,
                totalRamBytes = memInfo.totalMem,
                availableRamBytes = memInfo.availMem,
                isLowMemory = memInfo.lowMemory
            )
        }.getOrDefault(8)
        cachedLiveCapacity = resolved
        cachedLiveCapacityAtMs = nowMs
        return resolved
    }

    fun getTelemetrySnapshot(): GeckoTelemetrySnapshot = GeckoTelemetrySnapshot(
        liveSessionsCount = managedSessions.size,
        liveSessionCapacity = currentLiveSessionCapacity(),
        hibernatedStatesCount = statePersistence.uniqueHibernatedCount(),
        totalHibernations = hibernatedTotalCounter.get(),
        totalKills = killCounter.get(),
        totalCrashes = crashCounter.get(),
        restoreStateHits = restoreStateHitCounter.get(),
        watchdogFallbacks = watchdogFallbackCounter.get(),
        lastSwitchToPaintMs = lastSwitchToPaintMs
    )

    fun restoreSerializedStates(states: Map<String, String>, replaceExisting: Boolean = false) = statePersistence.restoreSerializedStates(states, replaceExisting)
    fun exportSerializedSessionStates(onlyTabIds: Set<String>? = null): Map<String, String> = statePersistence.exportSerializedSessionStates(managedSessions.values, onlyTabIds)
    fun clearAllSerializedStates() = statePersistence.clearAllSerializedStates()
    fun saveStateTo(outState: Bundle, activeTabId: String? = null) = statePersistence.saveStateTo(outState, managedSessions.values, activeTabId)
    fun restorePendingStatesFrom(savedState: Bundle?) = statePersistence.restorePendingStatesFrom(savedState)

    fun onActivityPaused(activeTabId: String?, allowBackgroundMedia: Boolean) = lifecycleCoordinator.onActivityPaused(activeTabId, allowBackgroundMedia)
    fun onActivityStopped() = lifecycleCoordinator.onActivityStopped()
    fun onActivityResumed(activeTabId: String?) = lifecycleCoordinator.onActivityResumed(activeTabId)
    fun refreshSurfaceOnResume(managed: ManagedGeckoSession, view: GeckoView) = lifecycleCoordinator.refreshSurfaceOnResume(managed, view)

    fun loadUrlBypassingExternalApps(tabId: String, url: String) = externalNavigation.recordExternalAppBypass(tabId, url)
    fun loadUrlBypassingUserscripts(tabId: String, url: String) = externalNavigation.recordUserscriptBypass(tabId, url)
    fun launchExternalCandidateNow(context: Context, candidate: ExternalAppCandidate, onFallbackUrl: (String) -> Unit, onError: (String) -> Unit) =
        externalNavigation.launchExternalCandidateNow(context, candidate, onFallbackUrl, onError)
    internal fun dispatchExternalCandidateForMode(tabId: String, appContext: Context, candidate: ExternalAppCandidate, isIncognito: Boolean, mode: ExternalAppLinksMode, onStayInBrowser: (String) -> Unit, onFallbackUrl: (String) -> Unit, onError: (String) -> Unit): Boolean =
        externalNavigation.dispatchExternalCandidateForMode(tabId, appContext, candidate, isIncognito, mode, onStayInBrowser, onFallbackUrl, onError)

    fun getAllManaged(): List<ManagedGeckoSession> = managedSessions.values.toList()
    fun findTabIdForSession(session: GeckoSession): String? = managedSessions.values.firstOrNull { it.session === session }?.tabId
    fun peekManaged(tabId: String): ManagedGeckoSession? = managedSessions[tabId]
    fun getManaged(tabId: String): ManagedGeckoSession? = managedSessions[tabId]?.also { it.lastAccessedAt = System.currentTimeMillis() }
    fun getSession(tabId: String): GeckoSession? = getManaged(tabId)?.session

    fun attachView(managed: ManagedGeckoSession, view: GeckoView, fallbackUrl: String = managed._url.value, coverColor: Int? = null) {
        if (managed.isDestroyed || managedSessions[managed.tabId] !== managed) return
        lifecycleCoordinator.cancelPendingPriorityDrop(managed.tabId)
        runCatching {
            val previousSession = view.session
            if (previousSession != null && previousSession !== managed.session) {
                val prevManaged = managedSessions.values.firstOrNull { it.session === previousSession }
                if (prevManaged != null) {
                    if (prevManaged.attachedView === view) prevManaged.attachedView = null
                    ExtensionActionController.setTabActive(prevManaged.tabId, previousSession, false)
                    lifecycleCoordinator.scheduleDetachedPriorityDrop(prevManaged, activeTabId = managed.tabId)
                } else if (previousSession.isOpen) {
                    runCatching { previousSession.setPriorityHint(GeckoSession.PRIORITY_DEFAULT); previousSession.setActive(false) }
                }
                runCatching { view.releaseSession() }
            }
            if (managed.isDestroyed) return
            managed.attachedView = view
            managed.lastAccessedAt = System.currentTimeMillis()
            val rt = GeckoRuntimeProvider.currentOrNull
            val reopenedNow = if (rt != null) {
                recoveryHelper.reopenManagedSessionIfNeeded(managed, rt, fallbackUrl, true)
            } else {
                if (managed.session.isOpen) managed.awaitingExternalOpen = false
                false
            }
            if (managed.isDestroyed) return
            if (view.session !== managed.session) {
                managed._hasRenderedFirstComposite.value = false
                managed.viewAttachStartMs = System.currentTimeMillis()
                if (coverColor != null) runCatching { view.coverUntilFirstPaint(coverColor) }
                if (managed.session.isOpen) runCatching { managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH); managed.session.setActive(true) }
                view.setSession(managed.session)
            } else if (reopenedNow) {
                recoveryHelper.rebindSessionToView(view, managed, coverColor)
            } else if (managed.session.isOpen) {
                managed.awaitingExternalOpen = false
                runCatching { managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH); managed.session.setActive(true) }
            }
            if (!managed.isDestroyed) {
                if (managed.session.isOpen && view.isFocused) runCatching { managed.session.setFocused(true) }
                ExtensionActionController.setTabActive(managed.tabId, managed.session, true)
            }
        }.onFailure { Log.w(TAG, "attachView failed for tab=${managed.tabId}", it) }
    }

    fun detachViewIfAttached(managed: ManagedGeckoSession) {
        runCatching {
            val view = managed.attachedView
            managed.attachedView = null
            if (view != null && view.session === managed.session) view.releaseSession()
            val currentAttachedId = managedSessions.values.firstOrNull { !it.isDestroyed && it.attachedView != null }?.tabId
            if (!managed.isDestroyed && managed.session.isOpen) lifecycleCoordinator.scheduleDetachedPriorityDrop(managed, activeTabId = currentAttachedId)
            ExtensionActionController.setTabActive(managed.tabId, managed.session, false)
        }
    }

    fun detachAnyView(view: GeckoView) {
        runCatching {
            val currentSession = view.session ?: return@runCatching
            val owner = managedSessions.values.firstOrNull { it.session === currentSession }
            if (owner != null) {
                if (owner.attachedView === view) owner.attachedView = null
                ExtensionActionController.setTabActive(owner.tabId, currentSession, false)
                lifecycleCoordinator.scheduleDetachedPriorityDrop(owner, activeTabId = null)
            } else if (currentSession.isOpen) {
                runCatching { currentSession.setPriorityHint(GeckoSession.PRIORITY_DEFAULT); currentSession.setActive(false) }
            }
            view.releaseSession()
        }
    }

    fun createSessionForExtensionTab(context: Context, initialUrl: String, isIncognito: Boolean, settings: BrowserSettings, profileId: String = activeProfileId, defaultDesktopSite: Boolean = settings.defaultDesktopSite): Pair<String, GeckoSession>? {
        val appContext = context.applicationContext
        appContextRef = appContext
        latestSettings = settings
        return sessionFactory.createSessionForExtensionTab(appContext, initialUrl, isIncognito, settings, profileId, defaultDesktopSite)
    }

    fun findNonIncognitoTabIdForOrigin(origin: String, preferredUrl: String = ""): String? {
        if (origin.isBlank()) return null
        val matches = managedSessions.values.filter { !it.isIncognito && PasswordCrypto.extractOrigin(it._url.value) == origin }
        if (matches.isEmpty()) return null
        val cleanPreferred = preferredUrl.trim()
        if (cleanPreferred.isNotBlank()) {
            matches.firstOrNull { it.attachedView != null && it._url.value.trim() == cleanPreferred }?.let { return it.tabId }
            matches.firstOrNull { it._url.value.trim() == cleanPreferred }?.let { return it.tabId }
        }
        return matches.firstOrNull { it.attachedView != null }?.tabId ?: matches.maxByOrNull { it.lastAccessedAt }?.tabId
    }

    fun getOrCreate(context: Context, tab: BrowserTab, settings: BrowserSettings, autoLoadInitialUrl: Boolean = true, profileId: String = activeProfileId): ManagedGeckoSession? {
        appContextRef = context.applicationContext
        latestSettings = settings
        GeckoPromptBridge.popupsAllowed = settings.popupsAllowed
        GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(settings, tab.isIncognito)
        val expectedContextId = GeckoSessionSettingsMapper.resolveSessionContextId(profileId, tab.isIncognito)
        managedSessions[tab.id]?.let { existing ->
            if (!tab.isIncognito && existing.session.settings.contextId != expectedContextId) {
                destroy(tab.id, preserveState = false)
            } else if (existing.session.isOpen) {
                existing.awaitingExternalOpen = false
                existing.lastAccessedAt = System.currentTimeMillis()
                displayControls.applyTabAndSettings(existing, tab, settings)
                if (autoLoadInitialUrl && existing.needsRecovery && !tab.isNewTab) recoveryHelper.restoreOrReloadSessionContent(existing, tab.url)
                return existing
            } else if (existing.awaitingExternalOpen) {
                existing.lastAccessedAt = System.currentTimeMillis()
                return existing
            }
        }
        val runtime = GeckoRuntimeProvider.get(context, settings) ?: return null
        GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(settings, tab.isIncognito)
        synchronized(lock) {
            managedSessions[tab.id]?.let { existing ->
                if (!tab.isIncognito && existing.session.settings.contextId != expectedContextId) {
                    destroy(tab.id, preserveState = false)
                } else {
                    if (existing.awaitingExternalOpen && !existing.session.isOpen) { existing.lastAccessedAt = System.currentTimeMillis(); return existing }
                    if (!existing.session.isOpen) {
                        val reopened = recoveryHelper.reopenManagedSessionIfNeeded(existing, runtime, tab.url, autoLoadInitialUrl)
                        if (!reopened && !existing.session.isOpen) managedSessions.remove(tab.id)
                    } else if (autoLoadInitialUrl && existing.needsRecovery && !tab.isNewTab) {
                        recoveryHelper.restoreOrReloadSessionContent(existing, tab.url)
                    }
                    if (existing.session.isOpen && managedSessions[tab.id] === existing) {
                        existing.awaitingExternalOpen = false
                        existing.lastAccessedAt = System.currentTimeMillis()
                        displayControls.applyTabAndSettings(existing, tab, settings)
                        return existing
                    }
                }
            }
            hibernateIdleBackgroundTabs(activeTabId = tab.id)
            evictLruBackgroundSessionIfNeeded(keepTabId = tab.id)
            return sessionFactory.createAndOpenTabSession(context.applicationContext, runtime, tab, settings, expectedContextId, autoLoadInitialUrl)
        }
    }

    fun hibernateIdleBackgroundTabs(
        activeTabId: String? = null,
        idleAfterMs: Long = PerformanceConfig.resolveIdleHibernationMs(performanceConfig),
        nowMs: Long = System.currentTimeMillis()
    ) {
        val minWarm = if (lowMemoryTrimEnabled) 1 else 2
        if (!performanceConfig.autoSuspendIdleTabs || managedSessions.size <= (if (lowMemoryTrimEnabled) 1 else 3)) return
        val snapshot = managedSessions.values.map { Triple(it.tabId, it.lastAccessedAt, it.attachedView != null || GeckoMediaSessionController.isTabPlaying(it.tabId)) }
        selectIdleTabsToHibernate(snapshot, activeTabId, nowMs, idleAfterMs, minWarm).forEach { tabId ->
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "Auto-hibernating idle background GeckoSession tab=$tabId")
            destroy(tabId, preserveState = true)
        }
    }

    /**
     * Hibernates all detached, non-playing background tabs immediately (preserving their session
     * state so switching back restores them). Returns the count of freed background sessions.
     */
    fun trimAllBackgroundSessions(activeTabId: String? = null): Int {
        val candidates = managedSessions.values
            .filter {
                it.tabId != activeTabId &&
                    it.attachedView == null &&
                    !GeckoMediaSessionController.isTabPlaying(it.tabId)
            }
            .map { it.tabId }
        candidates.forEach { tabId ->
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "Manual RAM trim: hibernating background GeckoSession tab=$tabId")
            destroy(tabId, preserveState = true)
        }
        return candidates.size
    }

    fun hibernateSingleTab(tabId: String, activeTabId: String? = null): Boolean {
        val managed = managedSessions[tabId] ?: return false
        if (tabId == activeTabId || managed.attachedView != null) return false
        hibernatedTotalCounter.incrementAndGet()
        Log.i(TAG, "User-triggered hibernation for tab=$tabId")
        destroy(tabId, preserveState = true)
        return true
    }

    private fun evictLruBackgroundSessionIfNeeded(keepTabId: String) {
        val liveCapacity = currentLiveSessionCapacity()
        while (managedSessions.size >= liveCapacity) {
            val candidate = managedSessions.values.filter { it.tabId != keepTabId && it.attachedView == null && !GeckoMediaSessionController.isTabPlaying(it.tabId) }.minByOrNull { it.lastAccessedAt }
                ?: managedSessions.values.filter { it.tabId != keepTabId && it.attachedView == null }.minByOrNull { it.lastAccessedAt }
                ?: managedSessions.values.filter { it.tabId != keepTabId }.minByOrNull { it.lastAccessedAt } ?: break
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "LRU hibernating background GeckoSession for tab=${candidate.tabId} (live=${managedSessions.size}, cap=$liveCapacity)")
            destroy(candidate.tabId, preserveState = true)
        }
    }

    fun onTrimMemory(level: Int) {
        onMemoryTrimCallback?.invoke(level)
        if (managedSessions.isEmpty() || !shouldEvictBackgroundSessionsForTrimLevel(level)) return
        val candidates = managedSessions.values.filter { it.attachedView == null && (level >= TRIM_THRESHOLD_COMPLETE || !GeckoMediaSessionController.isTabPlaying(it.tabId)) }.map { it.tabId to it.lastAccessedAt }
        selectBackgroundTabIdsToEvict(level, candidates, lowMemoryTrimEnabled).forEach { tabId ->
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "onTrimMemory($level): hibernating background GeckoSession tab=$tabId")
            destroy(tabId, preserveState = true)
        }
    }

    fun updateSettingsForAll(tabs: List<BrowserTab>, settings: BrowserSettings) = displayControls.updateSettingsForAll(tabs, settings)
    fun loadUrl(tabId: String, url: String, settings: BrowserSettings? = null) = displayControls.loadUrl(tabId, url, settings)
    fun reloadOpenNonIncognitoSessions() = displayControls.reloadOpenNonIncognitoSessions()
    fun findInPage(tabId: String, query: String) = displayControls.findInPage(tabId, query)
    fun findNext(tabId: String, forward: Boolean) = displayControls.findNext(tabId, forward)
    fun clearFindMatches(tabId: String) = displayControls.clearFindMatches(tabId)
    fun goBack(tabId: String): Boolean = displayControls.goBack(tabId)
    fun goForward(tabId: String): Boolean = displayControls.goForward(tabId)
    fun reload(tabId: String, fallbackUrl: String? = null, bypassCache: Boolean = false) = displayControls.reload(tabId, fallbackUrl, bypassCache)
    fun stopLoading(tabId: String) = displayControls.stopLoading(tabId)
    fun setDesktopSite(tabId: String, enabled: Boolean) = displayControls.setDesktopSite(tabId, enabled)
    fun applyUserAgentForTab(tab: BrowserTab, settings: BrowserSettings = latestSettings, reloadIfOpen: Boolean = true) = displayControls.applyUserAgentForTab(tab, settings, reloadIfOpen)
    fun setPageZoomPercent(zoomPercent: Int, settings: BrowserSettings = latestSettings) = displayControls.setPageZoomPercent(zoomPercent, settings)
    fun setDarkModeState(isDark: Boolean, forceDark: Boolean, settings: BrowserSettings = latestSettings) = displayControls.setDarkModeState(isDark, forceDark, settings)
    fun captureThumbnailAsync(tabId: String, onCaptured: (Bitmap) -> Unit) = displayControls.captureThumbnailAsync(tabId, onCaptured)
    fun sampleBottomEdgeColorAsync(tabId: String, onColor: (Int) -> Unit) = displayControls.sampleBottomEdgeColorAsync(tabId, onColor)

    fun destroy(tabId: String, preserveState: Boolean = false) {
        lifecycleCoordinator.cancelPendingPriorityDrop(tabId)
        externalNavigation.clearTabBypasses(tabId)
        if (GeckoContextMenuBridge.fullscreenTabId.value == tabId) GeckoContextMenuBridge.setFullscreen(tabId, false)
        GeckoContextMenuBridge.clearPendingPermissionsForTab(tabId)
        EngineCookieSyncBridge.clearTabMapping(tabId)
        GeckoMediaSessionController.clearIfMatches(tabId)
        var serializedToPersist: String? = null
        synchronized(lock) {
            val managed = managedSessions.remove(tabId)
            if (preserveState && managed != null && !managed.isIncognito) {
                managed.lastSavedSessionState?.let { saved -> serializedToPersist = statePersistence.stashSessionStateOnDestroy(tabId, saved) }
            } else {
                statePersistence.removePendingState(tabId)
            }
            managed?.let { target ->
                target.isDestroyed = true
                GeckoPromptBridge.dismissPromptsForSession(target.session)
                ExtensionActionController.detachSessionDelegates(tabId, target.session)
                val view = target.attachedView
                target.attachedView = null
                if (view != null && view.session === target.session) runCatching { view.releaseSession() }
                if (target.session.isOpen) runCatching { target.session.setActive(false) }
                runCatching { target.session.close() }.onFailure { Log.w(TAG, "Error closing GeckoSession for tab=$tabId", it) }
                Log.i(TAG, "Destroyed GeckoSession for tab=$tabId (preserveState=$preserveState)")
            }
        }
        serializedToPersist?.let { raw -> callbacks?.onSessionStatePersisted(tabId, raw) }
    }

    fun destroyIncognitoSessions() {
        managedSessions.values.filter { it.isIncognito }.map { it.tabId }.forEach { destroy(it) }
        runCatching { WebNotificationManager.clearPrivateNotifications() }
    }

    fun destroyAll() {
        lifecycleCoordinator.cancelPendingPauseGrace()
        lifecycleCoordinator.cancelAllPendingPriorityDrops()
        externalNavigation.clearAllBypasses()
        GeckoMediaSessionController.clearAll()
        runCatching { WebNotificationManager.clearPrivateNotifications() }
        statePersistence.clearAllSerializedStates()
        synchronized(lock) { managedSessions.keys.toList().forEach { destroy(it) } }
    }
}
