package com.bansify.browser.browser.gecko

import android.content.Context
import android.util.Log
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.StorageController

/**
 * Isolated, thread-safe lazy singleton provider for Mozilla [GeckoRuntime].
 *
 * - Safe failure handling: logs any initialization error and returns `null` cleanly.
 */
object GeckoRuntimeProvider {

    private const val TAG = "GeckoRuntimeProvider"

    enum class RuntimeStatus {
        UNINITIALIZED,
        INITIALIZING,
        READY,
        FAILED
    }

    @Volatile
    private var instance: GeckoRuntime? = null
    private val lock = Any()

    @Volatile
    private var pendingClearFlags: Long = 0L

    @Volatile
    private var activeClearInFlight: Boolean = false

    private val clearGateLock = Any()
    private val clearWaiters = mutableListOf<() -> Unit>()
    private val deferredClearCallbacks = mutableListOf<() -> Unit>()
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    @Volatile
    private var isIncognitoModeActive: Boolean = false

    private val _status = MutableStateFlow(RuntimeStatus.UNINITIALIZED)
    val status: StateFlow<RuntimeStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** True if the shared [GeckoRuntime] is currently initialized in memory. */
    val isInitialized: Boolean
        get() = instance != null

    /** Returns the existing [GeckoRuntime] if already initialized, without triggering creation. */
    val currentOrNull: GeckoRuntime?
        get() = instance

    private const val CLEAR_GATE_FALLBACK_TIMEOUT_MS = 8_000L

    /**
     * Runs [action] immediately if no GeckoView storage clear is in flight; otherwise queues it
     * on the main looper to run as soon as the in-flight clear completes (bounded by an 8s guard).
     */
    fun whenClearComplete(action: () -> Unit) {
        val runNow = synchronized(clearGateLock) {
            if (!activeClearInFlight) {
                true
            } else {
                clearWaiters.add(action)
                false
            }
        }
        if (runNow) {
            action()
        }
    }

    private fun releaseClearGate() {
        val waiters: List<() -> Unit>
        synchronized(clearGateLock) {
            activeClearInFlight = false
            waiters = clearWaiters.toList()
            clearWaiters.clear()
        }
        if (waiters.isNotEmpty()) {
            mainHandler.post {
                waiters.forEach { w -> runCatching { w() } }
            }
        }
    }

    /**
     * Returns the shared [GeckoRuntime] singleton, creating it on first request.
     * Applies initial [BrowserSettings] if provided. Returns `null` if native initialization fails.
     */
    fun get(context: Context, settings: BrowserSettings? = null): GeckoRuntime? {
        instance?.let { existing ->
            if (settings != null) {
                applySettingsToRuntime(existing, settings)
            }
            return existing
        }
        synchronized(lock) {
            instance?.let { existing ->
                if (settings != null) {
                    applySettingsToRuntime(existing, settings)
                }
                return existing
            }
            _status.value = RuntimeStatus.INITIALIZING
            return try {
                val appContext = context.applicationContext
                val initialZoomFactor = if (settings != null && !settings.javascriptEnabled) {
                    settings.textZoomPercent.coerceIn(50, 200) / 100f
                } else {
                    1.0f
                }
                val runtimeSettingsBuilder = GeckoRuntimeSettings.Builder()
                    .aboutConfigEnabled(
                        settings != null && settings.developerModeUnlocked && settings.developerOptionsEnabled
                    )
                    .consoleOutput(false)
                    .extensionsWebAPIEnabled(true)
                    .extensionsProcessEnabled(true)
                    .javaScriptEnabled(settings?.javascriptEnabled ?: true)
                    .webFontsEnabled(true)
                    .automaticFontSizeAdjustment(false)
                    .fontSizeFactor(initialZoomFactor)
                    .forceUserScalableEnabled(settings?.forceEnableZoom ?: false)
                if (settings != null) {
                    runtimeSettingsBuilder
                        .allowInsecureConnections(GeckoSessionSettingsMapper.resolveAllowInsecureConnections(settings))
                        .preferredColorScheme(GeckoSessionSettingsMapper.resolvePreferredColorScheme(settings))
                        .globalPrivacyControlEnabled(GeckoSessionSettingsMapper.resolveGlobalPrivacyControl(settings))
                }

                val runtime = GeckoRuntime.create(appContext, runtimeSettingsBuilder.build())
                val deferredFlags: Long
                val deferredCbs: List<() -> Unit>
                synchronized(clearGateLock) {
                    deferredFlags = pendingClearFlags
                    pendingClearFlags = 0L
                    deferredCbs = deferredClearCallbacks.toList()
                    deferredClearCallbacks.clear()
                    if (deferredFlags != 0L) {
                        activeClearInFlight = true
                    }
                }
                if (settings != null) {
                    applySettingsToRuntime(runtime, settings, bindCookieSync = deferredFlags == 0L)
                }
                instance = runtime
                _lastError.value = null
                _status.value = RuntimeStatus.READY
                runCatching { ExtensionManager.bind(runtime, appContext) }

                if (deferredFlags != 0L) {
                    val gateReleased = java.util.concurrent.atomic.AtomicBoolean(false)
                    val callbacksFired = java.util.concurrent.atomic.AtomicBoolean(false)
                    val finishDeferredClear = { confirmedApplied: Boolean ->
                        if (gateReleased.compareAndSet(false, true)) {
                            runCatching { EngineCookieSyncBridge.bind(runtime) }
                            releaseClearGate()
                        }
                        if (confirmedApplied && callbacksFired.compareAndSet(false, true)) {
                            deferredCbs.forEach { cb -> runCatching { cb() } }
                        }
                    }
                    mainHandler.postDelayed({ finishDeferredClear(false) }, CLEAR_GATE_FALLBACK_TIMEOUT_MS)
                    runCatching {
                        runtime.storageController.clearData(deferredFlags).accept(
                            { _ -> finishDeferredClear(true) },
                            { t ->
                                Log.w(TAG, "Deferred GeckoView clearData failed", t)
                                finishDeferredClear(false)
                            }
                        )
                    }.onFailure { t ->
                        Log.w(TAG, "Deferred GeckoView clearData invocation failed", t)
                        finishDeferredClear(false)
                    }
                } else {
                    runCatching { EngineCookieSyncBridge.bind(runtime) }
                }
                Log.i(TAG, "Real Mozilla GeckoRuntime initialized successfully")
                runtime
            } catch (t: Throwable) {
                Log.e(TAG, "GeckoRuntime initialization failed", t)
                _lastError.value = "${t.javaClass.simpleName}: ${t.message ?: "unknown error"}"
                _status.value = RuntimeStatus.FAILED
                releaseClearGate()
                null
            }
        }
    }

    /**
     * Synchronizes Bansify [BrowserSettings] (ETP level, Total Cookie Protection,
     * JavaScript, remote debugging) with the active [GeckoRuntimeSettings] when initialized.
     */
    fun syncSettingsIfInitialized(settings: BrowserSettings) {
        val runtime = instance ?: return
        applySettingsToRuntime(runtime, settings)
    }

    /**
     * Updates GeckoView's runtime [ContentBlocking.CookieBehavior] when the active tab switches
     * between normal and Incognito mode so [ThirdPartyCookiePolicy.BLOCK_INCOGNITO] is enforced.
     */
    fun syncCookieBehaviorForActiveTab(settings: BrowserSettings, isIncognitoTab: Boolean) {
        isIncognitoModeActive = isIncognitoTab
        val runtime = instance ?: return
        runCatching {
            runtime.settings.contentBlocking.setCookieBehavior(
                GeckoSessionSettingsMapper.resolveCookieBehavior(settings, isIncognitoTab)
            )
        }.onFailure { t ->
            Log.w(TAG, "Failed to update GeckoView cookie behavior for incognito=$isIncognitoTab", t)
        }
    }

    /**
     * Clears cookies, caches, and/or site storage inside Mozilla GeckoView's [StorageController].
     * If GeckoRuntime is not yet initialized in this process, records the requested clear flags
     * so they are applied immediately before any page loads or cookie sync runs if Gecko starts later.
     *
     * When [deferCallbackUntilApplied] is true and GeckoRuntime is not yet initialized, [onComplete]
     * is held until `GeckoRuntime.create()` actually completes `storageController.clearData(...)`
     * rather than firing immediately.
     */
    fun clearBrowsingData(
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        deferCallbackUntilApplied: Boolean = false,
        onTimeoutWithoutConfirm: (() -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        var flags = 0L
        if (clearCookies) {
            flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
        }
        if (clearCache) {
            flags = flags or StorageController.ClearFlags.ALL_CACHES
        }
        if (clearSiteData) {
            flags = flags or StorageController.ClearFlags.SITE_DATA
        }
        if (flags == 0L) {
            onComplete?.invoke()
            return
        }
        val runtime = instance
        if (runtime == null) {
            synchronized(clearGateLock) {
                pendingClearFlags = pendingClearFlags or flags
                if (deferCallbackUntilApplied && onComplete != null) {
                    deferredClearCallbacks.add(onComplete)
                }
            }
            if (!deferCallbackUntilApplied) {
                onComplete?.invoke()
            }
            return
        }
        synchronized(clearGateLock) {
            activeClearInFlight = true
        }
        val gateReleased = java.util.concurrent.atomic.AtomicBoolean(false)
        val callbackFired = java.util.concurrent.atomic.AtomicBoolean(false)
        val finishClear = { confirmedApplied: Boolean ->
            if (gateReleased.compareAndSet(false, true)) {
                releaseClearGate()
            }
            if (confirmedApplied) {
                if (callbackFired.compareAndSet(false, true)) {
                    onComplete?.invoke()
                }
            } else {
                onTimeoutWithoutConfirm?.invoke()
            }
        }
        mainHandler.postDelayed({ finishClear(false) }, CLEAR_GATE_FALLBACK_TIMEOUT_MS)
        runCatching {
            runtime.storageController.clearData(flags).accept(
                { _ -> finishClear(true) },
                { t ->
                    Log.w(TAG, "GeckoView clearData failed", t)
                    finishClear(false)
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "GeckoView clearBrowsingData invocation failed", t)
            finishClear(false)
        }
    }

    /**
     * Clears cookies, site storage, and cache for [host] (and its registrable base host if `www.`)
     * inside GeckoView so cleared site logins do not persist.
     */
    fun clearSiteDataForHost(host: String) {
        val cleanHost = host.trim().lowercase()
        if (cleanHost.isBlank()) return
        val runtime = instance ?: return
        val flags = StorageController.ClearFlags.COOKIES or
            StorageController.ClearFlags.SITE_DATA or
            StorageController.ClearFlags.ALL_CACHES
        val targets = buildSet {
            add(cleanHost)
            val withoutWww = cleanHost.removePrefix("www.")
            if (withoutWww.isNotBlank() && withoutWww != cleanHost) {
                add(withoutWww)
            }
        }
        targets.forEach { targetHost ->
            runCatching {
                runtime.storageController.clearDataFromHost(targetHost, flags)
            }.onFailure { t ->
                Log.w(TAG, "GeckoView clearDataFromHost failed for $targetHost", t)
            }
        }
    }

    private fun applySettingsToRuntime(
        runtime: GeckoRuntime,
        settings: BrowserSettings,
        bindCookieSync: Boolean = true
    ) {
        try {
            GeckoSessionSettingsMapper.applyRuntimeSettings(runtime, settings, isIncognitoModeActive)
            if (bindCookieSync) {
                EngineCookieSyncBridge.bind(runtime)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to apply settings to GeckoRuntime", t)
        }
    }

    /**
     * Shuts down and clears the held [GeckoRuntime] reference.
     */
    fun shutdown() {
        synchronized(lock) {
            try {
                instance?.shutdown()
            } catch (_: Throwable) {
            }
            instance = null
            _status.value = RuntimeStatus.UNINITIALIZED
        }
    }
}
