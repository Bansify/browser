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
 * Architecture & WebView Separation:
 * - Lives strictly inside `com.bansify.browser.browser.gecko` so WebView classes never depend on
 *   Mozilla GeckoView APIs directly.
 * - Lazy initialization: NOT initialized during `BansifyApplication.onCreate()`. Only created
 *   when a user explicitly opens a GeckoView tab, extension, or the Gecko smoke test.
 * - Safe fallback: Never throws on initialization failure; logs the error and returns `null` so
 *   the caller can gracefully fall back to Android System WebView.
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
                val runtimeSettingsBuilder = GeckoRuntimeSettings.Builder()
                    .aboutConfigEnabled(
                        settings != null && settings.developerModeUnlocked && settings.developerOptionsEnabled
                    )
                    .consoleOutput(false)
                    .extensionsWebAPIEnabled(true)
                    .extensionsProcessEnabled(true)
                    .javaScriptEnabled(settings?.javascriptEnabled ?: true)
                    .webFontsEnabled(true)
                    .automaticFontSizeAdjustment(true)
                    .forceUserScalableEnabled(settings?.forceEnableZoom ?: false)
                if (settings != null) {
                    runtimeSettingsBuilder
                        .allowInsecureConnections(GeckoSessionSettingsMapper.resolveAllowInsecureConnections(settings))
                        .preferredColorScheme(GeckoSessionSettingsMapper.resolvePreferredColorScheme(settings))
                }

                val runtime = GeckoRuntime.create(appContext, runtimeSettingsBuilder.build())
                val deferredFlags = pendingClearFlags
                if (deferredFlags != 0L) {
                    pendingClearFlags = 0L
                    runCatching { runtime.storageController.clearData(deferredFlags) }
                }
                if (settings != null) {
                    applySettingsToRuntime(runtime, settings)
                }
                instance = runtime
                _lastError.value = null
                _status.value = RuntimeStatus.READY
                runCatching { ExtensionManager.bind(runtime) }
                runCatching { EngineCookieSyncBridge.bind(runtime) }
                Log.i(TAG, "Real Mozilla GeckoRuntime initialized successfully")
                runtime
            } catch (t: Throwable) {
                Log.e(TAG, "GeckoRuntime initialization failed; falling back to WebView", t)
                _lastError.value = "${t.javaClass.simpleName}: ${t.message ?: "unknown error"}"
                _status.value = RuntimeStatus.FAILED
                null
            }
        }
    }

    /**
     * Synchronizes Bansify [BrowserSettings] (ETP level, Total Cookie Protection,
     * JavaScript, remote debugging) with the active [GeckoRuntimeSettings] when initialized.
     */
    fun syncSettingsIfInitialized(settings: BrowserSettings) {
        EngineCookieSyncBridge.cookiesEnabled = settings.cookiesEnabled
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
     * so they are applied immediately before any page loads if GeckoRuntime starts later.
     */
    fun clearBrowsingData(
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        onComplete: (() -> Unit)? = null
    ) {
        var flags = 0L
        if (clearCookies) {
            flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
            EngineCookieSyncBridge.clearSyncedCache()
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
            pendingClearFlags = pendingClearFlags or flags
            onComplete?.invoke()
            return
        }
        runCatching {
            runtime.storageController.clearData(flags).accept(
                { _ ->
                    onComplete?.invoke()
                },
                { t ->
                    Log.w(TAG, "GeckoView clearData failed", t)
                    onComplete?.invoke()
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "GeckoView clearBrowsingData invocation failed", t)
            onComplete?.invoke()
        }
    }

    /**
     * Clears cookies, site storage, and cache for [host] (and its registrable base host if `www.`)
     * inside GeckoView so cleared site logins never survive or sync back to WebView.
     */
    fun clearSiteDataForHost(host: String) {
        val cleanHost = host.trim().lowercase()
        if (cleanHost.isBlank()) return
        EngineCookieSyncBridge.clearSyncedCache()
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

    private fun applySettingsToRuntime(runtime: GeckoRuntime, settings: BrowserSettings) {
        try {
            EngineCookieSyncBridge.cookiesEnabled = settings.cookiesEnabled
            GeckoSessionSettingsMapper.applyRuntimeSettings(runtime, settings, isIncognitoModeActive)
            EngineCookieSyncBridge.bind(runtime)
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
