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
                    .aboutConfigEnabled(true)
                    .consoleOutput(false)
                    .javaScriptEnabled(settings?.javascriptEnabled ?: true)
                    .webFontsEnabled(true)
                    .automaticFontSizeAdjustment(true)
                    .forceUserScalableEnabled(settings?.forceEnableZoom ?: false)

                val runtime = GeckoRuntime.create(appContext, runtimeSettingsBuilder.build())
                if (settings != null) {
                    applySettingsToRuntime(runtime, settings)
                }
                instance = runtime
                _lastError.value = null
                _status.value = RuntimeStatus.READY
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
        val runtime = instance ?: return
        applySettingsToRuntime(runtime, settings)
    }

    private fun applySettingsToRuntime(runtime: GeckoRuntime, settings: BrowserSettings) {
        try {
            val rtSettings = runtime.settings
            rtSettings.javaScriptEnabled = settings.javascriptEnabled
            rtSettings.remoteDebuggingEnabled =
                settings.developerOptionsEnabled && settings.remoteDebuggingEnabled
            rtSettings.forceUserScalableEnabled = settings.forceEnableZoom

            // Map Bansify GeckoEtpLevel to real GeckoView ContentBlocking anti-tracking flags
            val antiTrackingFlags = when (settings.geckoEtpLevel) {
                GeckoEtpLevel.OFF -> ContentBlocking.AntiTracking.NONE
                GeckoEtpLevel.STANDARD -> ContentBlocking.AntiTracking.DEFAULT
                GeckoEtpLevel.STRICT -> ContentBlocking.AntiTracking.STRICT
            }
            rtSettings.contentBlocking.setAntiTracking(antiTrackingFlags)

            // Map Total Cookie Protection (dFPI = ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            val cookieBehavior = when {
                !settings.cookiesEnabled -> ContentBlocking.CookieBehavior.ACCEPT_NONE
                settings.geckoTotalCookieProtection ->
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_ALL ->
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
                else -> ContentBlocking.CookieBehavior.ACCEPT_ALL
            }
            rtSettings.contentBlocking.setCookieBehavior(cookieBehavior)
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
