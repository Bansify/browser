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
import com.bansify.browser.data.BrowserSettings
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Automatic "Clear Data on Exit" engine (Chromium/Firefox-style, zero manual Quit button).
 *
 * Uses a 3-layer guarantee so data is cleared reliably no matter how the user exits Android:
 * 1. `MainActivity.onDestroy()` when `isFinishing && !isChangingConfigurations` (Back press / finish).
 * 2. [ExitCleanupService.onTaskRemoved] when the user swipes Bansify Browser away from Recents.
 * 3. Startup fail-safe recovery (`exit_session_dirty`): if Android kills the process in the
 *    background before either callback can complete, the next cold launch clears the selected
 *    data BEFORE restoring saved tabs or loading any page.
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
    private const val KEY_PENDING_GECKO_COOKIES = "exit_pending_gecko_cookies"
    private const val KEY_PENDING_GECKO_CACHE = "exit_pending_gecko_cache"

    private val startupRecoveryCompleted = AtomicBoolean(false)
    private val cleanupInFlight = AtomicBoolean(false)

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

    /**
     * Mirrors the latest [BrowserSettings] into the synchronous boot cache and starts or stops
     * [ExitCleanupService] immediately when the user flips the switch in Settings.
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
                .apply()
        }
        if (settings.clearDataOnExitEnabled) {
            markSessionActive(appCtx)
        } else {
            runCatching {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SESSION_DIRTY, false)
                    .apply()
                appCtx.stopService(Intent(appCtx, ExitCleanupService::class.java))
            }
        }
    }

    /**
     * Marks the current foreground browsing session as active and arms [ExitCleanupService]
     * so swiping the app away from Recents triggers automatic cleanup.
     */
    fun markSessionActive(context: Context) {
        val appCtx = context.applicationContext
        if (!isClearOnExitEnabled(appCtx)) return
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SESSION_DIRTY, true)
                .apply()
            appCtx.startService(Intent(appCtx, ExitCleanupService::class.java))
        }.onFailure { err ->
            Log.w(TAG, "Unable to arm ExitCleanupService (startup recovery guard remains active)", err)
        }
    }

    /**
     * Runs once per cold process launch BEFORE saved tabs or WebView/GeckoView state bundles are
     * restored. If the previous process was killed without running `onTaskRemoved`/`onDestroy`,
     * executes the configured exit cleanup right away so the browser opens completely clean.
     */
    fun runStartupRecoveryCleanupIfNeeded(context: Context): ExitCleanupResult {
        if (!startupRecoveryCompleted.compareAndSet(false, true)) {
            return ExitCleanupResult()
        }
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Flush any deferred GeckoView clears from a previous exit where GeckoRuntime wasn't running.
        if (BuildConfig.HAS_GECKOVIEW) {
            val pendingGeckoCookies = prefs.getBoolean(KEY_PENDING_GECKO_COOKIES, false)
            val pendingGeckoCache = prefs.getBoolean(KEY_PENDING_GECKO_CACHE, false)
            if (pendingGeckoCookies || pendingGeckoCache) {
                runCatching {
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                        clearCookies = pendingGeckoCookies,
                        clearCache = pendingGeckoCache,
                        clearSiteData = pendingGeckoCookies
                    )
                }
                prefs.edit()
                    .putBoolean(KEY_PENDING_GECKO_COOKIES, false)
                    .putBoolean(KEY_PENDING_GECKO_CACHE, false)
                    .apply()
            }
        }

        val policy = readPolicy(appCtx)
        val wasDirty = prefs.getBoolean(KEY_SESSION_DIRTY, false)
        if (!policy.enabled || !wasDirty || !policy.hasAnyTarget) {
            return ExitCleanupResult()
        }
        return performExitCleanupBlocking(appCtx, isStartupRecovery = true)
    }

    /**
     * Executes the configured automatic exit cleanup synchronously with a short bounded timeout
     * (safe to call from `Service.onTaskRemoved`, `Activity.onDestroy`, or cold-start recovery).
     */
    fun performExitCleanupBlocking(
        context: Context,
        isStartupRecovery: Boolean = false,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)? = null
    ): ExitCleanupResult {
        val appCtx = context.applicationContext
        val policy = readPolicy(appCtx)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!policy.enabled || !policy.hasAnyTarget) {
            prefs.edit().putBoolean(KEY_SESSION_DIRTY, false).apply()
            return ExitCleanupResult()
        }
        if (!cleanupInFlight.compareAndSet(false, true)) {
            return ExitCleanupResult()
        }
        try {
            // 1. WebView cookies & site storage (all profiles share the Android WebView store).
            if (policy.cookies) {
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.removeAllCookies(null)
                    cm.flush()
                }.onFailure { Log.w(TAG, "WebView cookie clear failed on exit", it) }

                runCatching {
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        WebStorage.getInstance().deleteAllData()
                    } else {
                        Handler(Looper.getMainLooper()).post {
                            runCatching { WebStorage.getInstance().deleteAllData() }
                        }
                    }
                }.onFailure { Log.w(TAG, "WebStorage clear failed on exit", it) }
            }

            // 2. WebView caches (in-memory pool + on-disk cache directory).
            if (policy.cache) {
                runCatching {
                    val pool = WebViewPool.active
                    if (pool != null) {
                        if (Looper.myLooper() == Looper.getMainLooper()) {
                            pool.clearAllCaches()
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                runCatching { pool.clearAllCaches() }
                            }
                        }
                    }
                }
                runCatching {
                    val webViewCacheDir = File(appCtx.cacheDir, "WebView")
                    if (webViewCacheDir.exists()) {
                        webViewCacheDir.deleteRecursively()
                    }
                }
            }

            // 3. Mozilla GeckoView cookies, site data, and caches (Dual-Engine builds only).
            if (BuildConfig.HAS_GECKOVIEW && (policy.cookies || policy.cache)) {
                val geckoInitialized = runCatching {
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
                }.getOrDefault(false)
                if (geckoInitialized) {
                    runCatching {
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = policy.cookies,
                            clearCache = policy.cache,
                            clearSiteData = policy.cookies
                        )
                    }.onFailure { Log.w(TAG, "GeckoView clearBrowsingData failed on exit", it) }
                } else if (!isStartupRecovery) {
                    // GeckoRuntime isn't running right now; schedule it to clear before first page load.
                    prefs.edit()
                        .putBoolean(KEY_PENDING_GECKO_COOKIES, policy.cookies)
                        .putBoolean(KEY_PENDING_GECKO_CACHE, policy.cache)
                        .apply()
                } else {
                    // During cold-start recovery, queue directly onto GeckoRuntimeProvider.pendingClearFlags.
                    runCatching {
                        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = policy.cookies,
                            clearCache = policy.cache,
                            clearSiteData = policy.cookies
                        )
                    }
                }
            }

            // 4. Room history & saved tabs (bounded timeout so exit/startup never blocks long).
            if (policy.history || policy.tabs) {
                runCatching {
                    runBlocking(Dispatchers.IO) {
                        withTimeoutOrNull(2_500L) {
                            val dao = BrowserDatabase.getInstance(appCtx).browserDao()
                            if (policy.history) {
                                dao.clearAllHistoryEveryProfile()
                            }
                            if (policy.tabs) {
                                dao.clearAllSavedTabsEveryProfile()
                            }
                        }
                    }
                }.onFailure { Log.w(TAG, "Room exit cleanup failed", it) }
            }

            // 5. Notify live in-memory ViewModel state if still attached.
            runCatching {
                onInMemoryClear?.invoke(policy.history, policy.tabs)
            }

            // Commit synchronously so the clean state survives immediate OS process termination.
            prefs.edit().putBoolean(KEY_SESSION_DIRTY, false).commit()

            return ExitCleanupResult(
                ran = true,
                clearedHistory = policy.history,
                clearedCookies = policy.cookies,
                clearedCache = policy.cache,
                clearedTabs = policy.tabs
            )
        } finally {
            cleanupInFlight.set(false)
        }
    }
}
