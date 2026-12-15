package com.bansify.browser.browser

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.bansify.browser.BuildConfig
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserSettings
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Automatic "Clear Data on Exit" engine (Chromium/Firefox-style, zero manual Quit button).
 *
 * Uses a multi-layer durable guarantee so selected browsing data is always cleared across every
 * Android exit path (Android 8 through Android 16, Dual-Engine and WebView-Only):
 * 1. Root Back-press exit on Android 12+ (`BrowserApp` BackHandler -> [performExitCleanupAndThen]
 *    -> `finishAndRemoveTask()`), because Android 12+ otherwise moves the root task to back without
 *    calling `onDestroy()`.
 * 2. Recents swipe-away (`ExitCleanupService.onTaskRemoved` -> [performExitCleanupFromTaskRemoved]).
 * 3. Normal Activity finish (`MainActivity.onDestroy` when `isFinishing && !isChangingConfigurations`).
 * 4. Cold-start & warm-relaunch durable recovery (`BansifyApplication.onCreate` ->
 *    [runColdStartCleanupIfNeeded] and `MainActivity.onCreate` -> [runActivityLaunchCleanupIfNeeded]):
 *    uses synchronously `.commit()`-ed per-category pending flags so even if Android SIGKILLs the
 *    process mid-exit or in background, every selected store (Room history/tabs, ProfileStore tabs &
 *    cookies, tab thumbnails, WebView cookies/storage/cache, and GeckoView cookies/site data/cache)
 *    is wiped BEFORE saved tabs restore or any page loads.
 */
object ExitDataCleaner {

    private const val TAG = "ExitDataCleaner"
    private const val PREFS_NAME = "bansify_boot_cache"

    private const val KEY_ENABLED = "clear_data_on_exit_enabled"
    private const val KEY_HISTORY = "clear_on_exit_history"
    private const val KEY_COOKIES = "clear_on_exit_cookies"
    private const val KEY_CACHE = "clear_on_exit_cache"
    private const val KEY_TABS = "clear_on_exit_tabs"

    private const val KEY_SESSION_DIRTY = "exit_session_dirty"
    private const val KEY_PENDING_HISTORY = "exit_pending_history"
    private const val KEY_PENDING_TABS = "exit_pending_tabs"
    private const val KEY_PENDING_WEBVIEW_COOKIES = "exit_pending_webview_cookies"
    private const val KEY_PENDING_WEBVIEW_CACHE = "exit_pending_webview_cache"
    private const val KEY_PENDING_GECKO_COOKIES = "exit_pending_gecko_cookies"
    private const val KEY_PENDING_GECKO_CACHE = "exit_pending_gecko_cache"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cleanupInFlight = AtomicBoolean(false)
    private val exiting = AtomicBoolean(false)
    private val hasActiveForegroundSession = AtomicBoolean(false)

    private val webViewGateLock = Any()
    @Volatile
    private var webViewClearInFlight: Boolean = false
    private val webViewReadyWaiters = mutableListOf<() -> Unit>()

    @Volatile
    private var liveInMemoryClearRef: WeakReference<(Boolean, Boolean) -> Unit>? = null

    @Volatile
    private var lastColdStartResult: ExitCleanupResult? = null

    /** True while exit teardown is in progress so in-flight coroutines cannot write stale data back. */
    val isExiting: Boolean
        get() = exiting.get()

    data class ExitCleanupResult(
        val ran: Boolean = false,
        val clearedHistory: Boolean = false,
        val clearedCookies: Boolean = false,
        val clearedCache: Boolean = false,
        val clearedTabs: Boolean = false
    )

    private data class ExitPolicy(
        val enabled: Boolean,
        val history: Boolean,
        val cookies: Boolean,
        val cache: Boolean,
        val tabs: Boolean
    ) {
        val hasAnyTarget: Boolean get() = history || cookies || cache || tabs
    }

    private fun readPolicy(context: Context): ExitPolicy {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ExitPolicy(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            history = prefs.getBoolean(KEY_HISTORY, true),
            cookies = prefs.getBoolean(KEY_COOKIES, true),
            cache = prefs.getBoolean(KEY_CACHE, true),
            tabs = prefs.getBoolean(KEY_TABS, false)
        )
    }

    fun isClearOnExitEnabled(context: Context): Boolean = readPolicy(context).enabled

    /** Registers the live ViewModel's in-memory reset callback so `onTaskRemoved` also clears RAM state. */
    fun registerLiveInMemoryClear(callback: (clearHistory: Boolean, clearTabs: Boolean) -> Unit) {
        liveInMemoryClearRef = WeakReference(callback)
    }

    /**
     * Runs [action] immediately if no startup WebView cookie/storage clear is currently in flight;
     * otherwise defers it on the main looper until `CookieManager.removeAllCookies` + `flush()`
     * finishes (bounded by a 1.5s safety guard).
     */
    fun whenWebViewReady(action: () -> Unit) {
        val runNow = synchronized(webViewGateLock) {
            if (!webViewClearInFlight) {
                true
            } else {
                webViewReadyWaiters.add(action)
                false
            }
        }
        if (runNow) {
            action()
        }
    }

    private fun releaseWebViewGate() {
        val waiters: List<() -> Unit>
        synchronized(webViewGateLock) {
            webViewClearInFlight = false
            waiters = webViewReadyWaiters.toList()
            webViewReadyWaiters.clear()
        }
        if (waiters.isNotEmpty()) {
            mainHandler.post {
                waiters.forEach { w -> runCatching { w() } }
            }
        }
    }

    /**
     * Synchronously mirrors [BrowserSettings] into the boot cache and arms or disarms
     * [ExitCleanupService] immediately when the user toggles settings.
     */
    fun syncWithSettings(context: Context, settings: BrowserSettings) {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, settings.clearDataOnExitEnabled)
                .putBoolean(KEY_HISTORY, settings.clearOnExitHistory)
                .putBoolean(KEY_COOKIES, settings.clearOnExitCookies)
                .putBoolean(KEY_CACHE, settings.clearOnExitCache)
                .putBoolean(KEY_TABS, settings.clearOnExitTabs)
                .commit()
        }
        if (settings.clearDataOnExitEnabled) {
            markSessionActive(appCtx)
        } else {
            exiting.set(false)
            runCatching {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SESSION_DIRTY, false)
                    .putBoolean(KEY_PENDING_HISTORY, false)
                    .putBoolean(KEY_PENDING_TABS, false)
                    .putBoolean(KEY_PENDING_WEBVIEW_COOKIES, false)
                    .putBoolean(KEY_PENDING_WEBVIEW_CACHE, false)
                    .putBoolean(KEY_PENDING_GECKO_COOKIES, false)
                    .putBoolean(KEY_PENDING_GECKO_CACHE, false)
                    .commit()
                appCtx.stopService(Intent(appCtx, ExitCleanupService::class.java))
            }
        }
    }

    /**
     * Marks the foreground browsing session as active and arms [ExitCleanupService] so swiping
     * the app away from Recents triggers immediate cleanup.
     */
    fun markSessionActive(context: Context) {
        val appCtx = context.applicationContext
        exiting.set(false)
        hasActiveForegroundSession.set(true)
        if (!isClearOnExitEnabled(appCtx)) return
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SESSION_DIRTY, true)
                .commit()
            appCtx.startService(Intent(appCtx, ExitCleanupService::class.java))
        }.onFailure { err ->
            Log.w(TAG, "Unable to arm ExitCleanupService (startup recovery guard remains active)", err)
        }
    }

    /**
     * Runs once at the very start of `BansifyApplication.onCreate()` BEFORE `MainActivity`,
     * `BrowserViewModel`, `WebView`, or `GeckoRuntime` exist.
     */
    fun runColdStartCleanupIfNeeded(context: Context): ExitCleanupResult {
        val appCtx = context.applicationContext
        val result = executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
        lastColdStartResult = result
        return result
    }

    /**
     * Runs in `MainActivity.onCreate()` BEFORE saved tabs or WebView/GeckoView states are restored.
     * - On cold process launch, returns (and supplements if needed) the result from
     *   [runColdStartCleanupIfNeeded].
     * - On warm-process fresh task launch (`isFreshLaunch == true`, i.e., `savedInstanceState == null`
     *   after `onTaskRemoved` or Back-exit), completes any remaining pending cleanup without ever
     *   triggering during screen rotation (`savedInstanceState != null`).
     */
    fun runActivityLaunchCleanupIfNeeded(
        context: Context,
        isFreshLaunch: Boolean
    ): ExitCleanupResult {
        val appCtx = context.applicationContext
        val cold = lastColdStartResult
        if (cold != null) {
            lastColdStartResult = null
            if (cold.ran) {
                return cold
            }
        }
        val shouldTreatDirtyAsExit = isFreshLaunch && !hasActiveForegroundSession.get()
        return executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = shouldTreatDirtyAsExit,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
    }

    /**
     * Backwards-compatible entry point used by `BrowserViewModel.init` to ensure no pending
     * history/tab clear remains before restoring tabs.
     */
    fun runStartupRecoveryCleanupIfNeeded(context: Context): ExitCleanupResult {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!hasAnyPendingFlags(prefs)) {
            return ExitCleanupResult()
        }
        return executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = false,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
    }

    /**
     * Runs full exit cleanup when the user presses Back from the root screen to exit (especially
     * on Android 12+ where system root Back otherwise only moves the task to background).
     * Awaits WebView/GeckoView async clears non-blockingly up to 650ms, then invokes [onComplete]
     * so the caller can `finishAndRemoveTask()`.
     */
    fun performExitCleanupAndThen(
        context: Context,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)? = null,
        onComplete: () -> Unit
    ) {
        val appCtx = context.applicationContext
        exiting.set(true)
        hasActiveForegroundSession.set(false)
        val doneOnce = AtomicBoolean(false)
        val finishNow = {
            if (doneOnce.compareAndSet(false, true)) {
                runCatching {
                    appCtx.stopService(Intent(appCtx, ExitCleanupService::class.java))
                }
                mainHandler.post { onComplete() }
            }
        }
        mainHandler.postDelayed(finishNow, 650L)
        executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = false,
            onInMemoryClear = onInMemoryClear,
            onAsyncDone = finishNow
        )
    }

    /**
     * Runs full exit cleanup from [ExitCleanupService.onTaskRemoved] when the user swipes
     * Bansify Browser away from Android Recents. Synchronous stores are wiped immediately and
     * async stores hold durable pending flags until their callbacks confirm completion.
     */
    fun performExitCleanupFromTaskRemoved(
        context: Context,
        onFinished: () -> Unit
    ) {
        val appCtx = context.applicationContext
        exiting.set(true)
        hasActiveForegroundSession.set(false)
        val doneOnce = AtomicBoolean(false)
        val finishNow = {
            if (doneOnce.compareAndSet(false, true)) {
                mainHandler.post { onFinished() }
            }
        }
        mainHandler.postDelayed(finishNow, 450L)
        executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = false,
            onInMemoryClear = liveInMemoryClearRef?.get(),
            onAsyncDone = finishNow
        )
    }

    /**
     * Synchronous exit cleanup entry point for `MainActivity.onDestroy()` when finishing normally.
     */
    fun performExitCleanupBlocking(
        context: Context,
        isStartupRecovery: Boolean = false,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)? = null
    ): ExitCleanupResult {
        if (!isStartupRecovery) {
            exiting.set(true)
            hasActiveForegroundSession.set(false)
        }
        return executePendingOrDirtyCleanup(
            context = context.applicationContext,
            treatDirtyAsExit = true,
            isStartupRecovery = isStartupRecovery,
            onInMemoryClear = onInMemoryClear ?: liveInMemoryClearRef?.get(),
            onAsyncDone = null
        )
    }

    private fun hasAnyPendingFlags(prefs: android.content.SharedPreferences): Boolean {
        return prefs.getBoolean(KEY_PENDING_HISTORY, false) ||
            prefs.getBoolean(KEY_PENDING_TABS, false) ||
            prefs.getBoolean(KEY_PENDING_WEBVIEW_COOKIES, false) ||
            prefs.getBoolean(KEY_PENDING_WEBVIEW_CACHE, false) ||
            prefs.getBoolean(KEY_PENDING_GECKO_COOKIES, false) ||
            prefs.getBoolean(KEY_PENDING_GECKO_CACHE, false)
    }

    private fun executePendingOrDirtyCleanup(
        context: Context,
        treatDirtyAsExit: Boolean,
        isStartupRecovery: Boolean,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)?,
        onAsyncDone: (() -> Unit)?
    ): ExitCleanupResult {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val policy = readPolicy(appCtx)

        val wasDirty = prefs.getBoolean(KEY_SESSION_DIRTY, false)
        val includeSessionTargets = treatDirtyAsExit && policy.enabled && wasDirty && policy.hasAnyTarget

        val doHistory = (includeSessionTargets && policy.history) || prefs.getBoolean(KEY_PENDING_HISTORY, false)
        val doTabs = (includeSessionTargets && policy.tabs) || prefs.getBoolean(KEY_PENDING_TABS, false)
        val doWebViewCookies = (includeSessionTargets && policy.cookies) || prefs.getBoolean(KEY_PENDING_WEBVIEW_COOKIES, false)
        val doWebViewCache = (includeSessionTargets && policy.cache) || prefs.getBoolean(KEY_PENDING_WEBVIEW_CACHE, false)
        val doGeckoCookies = BuildConfig.HAS_GECKOVIEW &&
            ((includeSessionTargets && policy.cookies) || prefs.getBoolean(KEY_PENDING_GECKO_COOKIES, false))
        val doGeckoCache = BuildConfig.HAS_GECKOVIEW &&
            ((includeSessionTargets && policy.cache) || prefs.getBoolean(KEY_PENDING_GECKO_CACHE, false))

        val anythingToDo = doHistory || doTabs || doWebViewCookies || doWebViewCache || doGeckoCookies || doGeckoCache
        if (!anythingToDo) {
            if (includeSessionTargets || (!policy.enabled && wasDirty)) {
                prefs.edit().putBoolean(KEY_SESSION_DIRTY, false).commit()
            }
            onAsyncDone?.invoke()
            return ExitCleanupResult()
        }

        if (!cleanupInFlight.compareAndSet(false, true)) {
            onAsyncDone?.invoke()
            return ExitCleanupResult()
        }

        try {
            // Persist exact per-category pending flags FIRST and clear session_dirty atomically so
            // even an immediate OS SIGKILL mid-cleanup leaves durable instructions for next boot.
            prefs.edit()
                .putBoolean(KEY_PENDING_HISTORY, doHistory)
                .putBoolean(KEY_PENDING_TABS, doTabs)
                .putBoolean(KEY_PENDING_WEBVIEW_COOKIES, doWebViewCookies)
                .putBoolean(KEY_PENDING_WEBVIEW_CACHE, doWebViewCache)
                .putBoolean(KEY_PENDING_GECKO_COOKIES, doGeckoCookies)
                .putBoolean(KEY_PENDING_GECKO_CACHE, doGeckoCache)
                .putBoolean(KEY_SESSION_DIRTY, false)
                .commit()

            // 1. Synchronous Room + ProfileStore + ThumbnailStore wipes (History & Open Tabs).
            if (doHistory || doTabs) {
                if (doTabs) {
                    BrowserProfileStore.clearAllSavedTabsSync(appCtx)
                    ThumbnailStore.clearAllSync(appCtx)
                    WebViewPool.pendingState = null
                }
                val roomOk = runCatching {
                    runBlocking(Dispatchers.IO) {
                        withTimeoutOrNull(2_500L) {
                            val dao = BrowserDatabase.getInstance(appCtx).browserDao()
                            if (doHistory) {
                                dao.clearAllHistoryEveryProfile()
                            }
                            if (doTabs) {
                                dao.clearAllSavedTabsEveryProfile()
                            }
                            true
                        } ?: false
                    }
                }.getOrDefault(false)
                if (roomOk) {
                    prefs.edit()
                        .putBoolean(KEY_PENDING_HISTORY, false)
                        .putBoolean(KEY_PENDING_TABS, false)
                        .commit()
                }
            }

            // 2. Synchronous encrypted per-profile cookie snapshots wipe.
            if (doWebViewCookies || doGeckoCookies) {
                BrowserProfileStore.clearAllSavedCookiesSync(appCtx)
                if (BuildConfig.HAS_GECKOVIEW) {
                    runCatching {
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.clearSyncedCache()
                        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.resetForProfileSwitch()
                    }
                }
            }

            // 3. Live in-memory ViewModel, WebViewPool & GeckoSessionRegistry teardown.
            if (!isStartupRecovery) {
                val liveClear = onInMemoryClear ?: liveInMemoryClearRef?.get()
                runOnMainSyncOrPost {
                    runCatching { liveClear?.invoke(doHistory, doTabs) }
                    if (doTabs) {
                        runCatching { WebViewPool.active?.destroyAll() }
                        if (BuildConfig.HAS_GECKOVIEW) {
                            runCatching {
                                com.bansify.browser.browser.gecko.GeckoSessionRegistry.destroyAll()
                            }
                        }
                    } else if (doHistory) {
                        runCatching { WebViewPool.active?.clearAllHistories() }
                    }
                }
            }

            // 4. WebView on-disk & live cache clear.
            if (doWebViewCache) {
                runOnMainSyncOrPost {
                    runCatching { WebViewPool.active?.clearAllCaches() }
                }
                runCatching {
                    val webViewCacheDir = File(appCtx.cacheDir, "WebView")
                    if (webViewCacheDir.exists()) {
                        webViewCacheDir.deleteRecursively()
                    }
                }
                prefs.edit().putBoolean(KEY_PENDING_WEBVIEW_CACHE, false).commit()
            }

            // 5. Async WebView cookies/storage & GeckoView cookies/cache clears.
            // Each pending flag is ONLY cleared inside its actual completion callback (.commit()).
            val pendingAsyncCount = AtomicInteger(0)
            val notifyOneAsyncFinished = {
                if (pendingAsyncCount.decrementAndGet() <= 0) {
                    onAsyncDone?.invoke()
                }
            }

            val needWebViewCookieAsync = doWebViewCookies
            val geckoInitialized = if (BuildConfig.HAS_GECKOVIEW && (doGeckoCookies || doGeckoCache)) {
                runCatching {
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
                }.getOrDefault(false)
            } else {
                false
            }
            val needGeckoRuntimeAsyncNow = BuildConfig.HAS_GECKOVIEW &&
                (doGeckoCookies || doGeckoCache) &&
                geckoInitialized

            var totalAsync = 0
            if (needWebViewCookieAsync) totalAsync++
            if (needGeckoRuntimeAsyncNow) totalAsync++
            pendingAsyncCount.set(totalAsync)

            if (needWebViewCookieAsync) {
                if (isStartupRecovery) {
                    synchronized(webViewGateLock) {
                        webViewClearInFlight = true
                    }
                    mainHandler.postDelayed({ releaseWebViewGate() }, 1_500L)
                }
                val finishWvCookies = {
                    runCatching { CookieManager.getInstance().flush() }
                    prefs.edit().putBoolean(KEY_PENDING_WEBVIEW_COOKIES, false).commit()
                    releaseWebViewGate()
                    notifyOneAsyncFinished()
                }
                runOnMainSyncOrPost {
                    runCatching {
                        WebStorage.getInstance().deleteAllData()
                    }.onFailure { Log.w(TAG, "WebStorage deleteAllData failed on exit", it) }

                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.removeAllCookies { _ ->
                            finishWvCookies()
                        }
                        cm.flush()
                    }.onFailure { err ->
                        Log.w(TAG, "WebView removeAllCookies failed on exit", err)
                        releaseWebViewGate()
                        notifyOneAsyncFinished()
                    }
                }
            }

            if (BuildConfig.HAS_GECKOVIEW && (doGeckoCookies || doGeckoCache)) {
                val clearGeckoPendingFlags = {
                    prefs.edit()
                        .putBoolean(KEY_PENDING_GECKO_COOKIES, false)
                        .putBoolean(KEY_PENDING_GECKO_CACHE, false)
                        .commit()
                }
                if (geckoInitialized) {
                    runCatching {
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = doGeckoCookies,
                            clearCache = doGeckoCache,
                            clearSiteData = doGeckoCookies,
                            deferCallbackUntilApplied = false
                        ) {
                            clearGeckoPendingFlags()
                            notifyOneAsyncFinished()
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "GeckoView clearBrowsingData failed on exit", err)
                        notifyOneAsyncFinished()
                    }
                } else {
                    // GeckoRuntime is not running yet; keep KEY_PENDING_GECKO_* = true on disk and
                    // register a deferred clear on GeckoRuntimeProvider that clears the durable
                    // flags ONLY once GeckoRuntime.create() actually completes storageController.clearData().
                    runCatching {
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = doGeckoCookies,
                            clearCache = doGeckoCache,
                            clearSiteData = doGeckoCookies,
                            deferCallbackUntilApplied = true
                        ) {
                            clearGeckoPendingFlags()
                        }
                    }
                }
            }

            if (totalAsync == 0) {
                onAsyncDone?.invoke()
            }

            return ExitCleanupResult(
                ran = true,
                clearedHistory = doHistory,
                clearedCookies = doWebViewCookies || doGeckoCookies,
                clearedCache = doWebViewCache || doGeckoCache,
                clearedTabs = doTabs
            )
        } finally {
            cleanupInFlight.set(false)
        }
    }

    private fun runOnMainSyncOrPost(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
