package com.bansify.browser.browser.gecko

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.bansify.browser.data.PasswordCrypto
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/**
 * Native messaging bridge between Mozilla [GeckoRuntime] and the built-in system WebExtension
 * (`bansify-cookie-sync`) for live page zoom scaling and HTTPS credential detection/autofill.
 */
object EngineCookieSyncBridge {

    private const val TAG = "EngineCookieSyncBridge"
    const val BUILTIN_COOKIE_SYNC_ID = "cookie-sync@bansify.com"
    const val BUILTIN_COOKIE_SYNC_URI = "resource://android/assets/extensions/bansify-cookie-sync/"
    private const val NATIVE_APP_NAME = "bansifyCookieBridge"

    @Volatile
    private var boundRuntime: GeckoRuntime? = null

    @Volatile
    private var activePort: WebExtension.Port? = null

    @Volatile
    private var pageZoomPercent: Int = 100

    @Volatile
    private var websiteDarkMode: Boolean = false

    @Volatile
    private var forceDarkWebsites: Boolean = false

    val isPortConnected: Boolean
        get() = activePort != null

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var lastGeckoPasswordSubmitMs: Long = 0L

    /**
     * Installs and binds the built-in system bridge WebExtension on [runtime].
     * Safe to call multiple times; no-ops if already bound to the same [GeckoRuntime].
     */
    fun bind(runtime: GeckoRuntime) {
        if (boundRuntime === runtime && activePort != null) return
        boundRuntime = runtime
        runCatching {
            runtime.webExtensionController
                .ensureBuiltIn(BUILTIN_COOKIE_SYNC_URI, BUILTIN_COOKIE_SYNC_ID)
                .accept(
                    { extension ->
                        if (extension != null) {
                            attachMessageDelegate(extension)
                            Log.i(TAG, "Built-in native bridge bound (${extension.id})")
                        }
                    },
                    { t ->
                        Log.w(TAG, "Failed to ensureBuiltIn native bridge extension", t)
                    }
                )
        }.onFailure { t ->
            Log.w(TAG, "Error binding EngineCookieSyncBridge", t)
        }
    }

    private fun attachMessageDelegate(extension: WebExtension) {
        val messageDelegate = object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                activePort = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        handleExtensionMessage(message)
                    }

                    override fun onDisconnect(port: WebExtension.Port) {
                        if (activePort === port) {
                            activePort = null
                        }
                    }
                })
                pushPageZoomToPort(port)
                pushDarkModeToPort(port)
            }
        }
        extension.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
    }

    /**
     * Pushes the user's page zoom percentage (50% - 200%) to the built-in GeckoView extension
     * so all open and future GeckoView tabs scale smoothly in real time.
     */
    fun updatePageZoomPercent(zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(50, 200)
        pageZoomPercent = clamped
        activePort?.let { pushPageZoomToPort(it) }
    }

    /**
     * Pushes website dark mode & optional force-dark preference to the built-in GeckoView
     * extension so native dark-capable sites and optional light-page darkening stay synchronized.
     */
    fun updateDarkModeState(isDark: Boolean, forceDark: Boolean) {
        websiteDarkMode = isDark
        forceDarkWebsites = forceDark
        activePort?.let { pushDarkModeToPort(it) }
    }

    private fun pushPageZoomToPort(port: WebExtension.Port) {
        runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "update_zoom_percent")
                    put("zoomPercent", pageZoomPercent)
                }
            )
        }
    }

    private fun pushDarkModeToPort(port: WebExtension.Port) {
        runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "update_dark_mode")
                    put("isDark", websiteDarkMode)
                    put("forceDark", forceDarkWebsites)
                }
            )
        }
    }

    /**
     * Requests the built-in GeckoView content script to fill a saved credential on the matching
     * non-incognito HTTPS tab without using `javascript:` URIs.
     */
    fun fillCredentialInGecko(
        origin: String,
        username: String,
        plainPassword: String
    ): Boolean {
        if (!origin.startsWith("https://", ignoreCase = true)) return false
        val port = activePort ?: return false
        return runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "fill_gecko_credential")
                    put("origin", origin)
                    put("username", username)
                    put("password", plainPassword)
                }
            )
            true
        }.getOrDefault(false)
    }

    private fun handleExtensionMessage(message: Any) {
        val json = when (message) {
            is JSONObject -> message
            is String -> runCatching { JSONObject(message) }.getOrNull()
            else -> null
        } ?: return

        when (json.optString("type")) {
            "gecko_password_field" -> {
                val rawOrigin = json.optString("origin").trim()
                if (!rawOrigin.startsWith("https://", ignoreCase = true)) return
                val origin = PasswordCrypto.extractOrigin(rawOrigin)
                if (origin.isBlank()) return
                val hasField = json.optBoolean("hasPasswordField", false)
                val tabId = GeckoSessionRegistry.findNonIncognitoTabIdForOrigin(origin) ?: return
                mainHandler.post {
                    GeckoSessionRegistry.callbacks?.onPasswordFieldDetected(tabId, origin, hasField)
                }
            }
            "gecko_password_submitted" -> {
                val rawOrigin = json.optString("origin").trim()
                if (!rawOrigin.startsWith("https://", ignoreCase = true)) return
                val origin = PasswordCrypto.extractOrigin(rawOrigin)
                val username = json.optString("username").trim()
                val password = json.optString("password")
                if (origin.isBlank() || password.isBlank() || username.length > 256 || password.length > 512) return
                val now = System.currentTimeMillis()
                if (now - lastGeckoPasswordSubmitMs < 1_500L) return
                lastGeckoPasswordSubmitMs = now
                val tabId = GeckoSessionRegistry.findNonIncognitoTabIdForOrigin(origin) ?: return
                mainHandler.post {
                    GeckoSessionRegistry.callbacks?.onPasswordCaptureSubmitted(tabId, origin, username, password)
                }
            }
        }
    }
}
