package com.bansify.browser.browser.gecko

import android.content.Context
import android.util.Log
import org.mozilla.geckoview.GeckoRuntime

/**
 * Lazy singleton provider for GeckoRuntime (phase 1.2).
 *
 * NOT initialized at app startup — only when first Gecko tab opens.
 * Never throws; returns null on failure so callers fall back to WebView.
 */
object GeckoRuntimeProvider {

    private const val TAG = "GeckoRuntimeProvider"

    @Volatile
    private var instance: GeckoRuntime? = null
    private val lock = Any()

    /** Returns the shared GeckoRuntime, creating it on first call. Null on failure. */
    fun get(context: Context): GeckoRuntime? {
        instance?.let { return it }
        synchronized(lock) {
            instance?.let { return it }
            return try {
                val runtime = GeckoRuntime.create(context.applicationContext)
                instance = runtime
                Log.i(TAG, "GeckoRuntime created")
                runtime
            } catch (t: Throwable) {
                Log.e(TAG, "GeckoRuntime init failed", t)
                null
            }
        }
    }

    /** True if runtime already initialized (no side effects). */
    val isInitialized: Boolean get() = instance != null

    /** Drop the reference; Gecko cleans up. Next get() recreates. */
    fun reset() {
        synchronized(lock) { instance = null }
    }
}
