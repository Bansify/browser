package com.bansify.browser.browser.gecko

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * GeckoSessionRegistry skeleton (task 2.2) — tabId -> GeckoSession lifecycle.
 * Every create() has paired destroy(). Leak-free by design.
 */
object GeckoSessionRegistry {

    private const val TAG = "GeckoSessionRegistry"

    private val sessions = mutableMapOf<String, GeckoSession>()
    private val lock = Any()

    /** Create + open a session for tab. Null if runtime unavailable. */
    fun create(tabId: String, runtime: GeckoRuntime?): GeckoSession? {
        if (runtime == null) return null
        synchronized(lock) {
            sessions[tabId]?.let { return it }  // idempotent
            return try {
                val session = GeckoSession()
                session.open(runtime)
                session.settings.allowJavascript = true
                session.settings.allowPinchZoom = true
                session.settings.displayMode = GeckoSessionSettings.DISPLAY_MODE_BROWSER
                sessions[tabId] = session
                Log.i(TAG, "session created: $tabId")
                session
            } catch (t: Throwable) {
                Log.e(TAG, "create failed: $tabId", t)
                null
            }
        }
    }

    fun get(tabId: String): GeckoSession? = synchronized(lock) { sessions[tabId] }

    /** Destroy single session — always call on tab close. */
    fun destroy(tabId: String) {
        synchronized(lock) {
            sessions.remove(tabId)?.let { session ->
                runCatching { session.close() }
                    .onFailure { Log.e(TAG, "close failed: $tabId", it) }
                Log.i(TAG, "session destroyed: $tabId")
            }
        }
    }

    /** Destroy all — app shutdown / engine OFF / trim memory. */
    fun destroyAll() {
        synchronized(lock) {
            sessions.keys.toList().forEach { destroy(it) }
        }
    }

    val count: Int get() = synchronized(lock) { sessions.size }
}
