package com.bansify.browser.browser.engine

import android.content.Context
import android.graphics.Bitmap
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * [EngineSession] implementation backed by Mozilla [GeckoSessionRegistry] (Phase 2.1 + 2.2).
 *
 * Delegates all navigation, state flows, and lifecycle operations to [GeckoSessionRegistry]
 * without touching any WebView classes.
 */
class GeckoEngineSession(
    override val tabId: String,
    private val context: Context,
    private val tabProvider: () -> BrowserTab?,
    private val settingsProvider: () -> BrowserSettings
) : EngineSession {

    override val engine: BrowserEngine = BrowserEngine.GECKOVIEW

    private val fallbackBooleanFlow = MutableStateFlow(false)
    private val fallbackStringFlow = MutableStateFlow("")
    private val fallbackIntFlow = MutableStateFlow(0)

    private fun ensureManagedSession(): GeckoSessionRegistry.ManagedGeckoSession? {
        val existing = GeckoSessionRegistry.getManaged(tabId)
        if (existing != null) return existing
        val tab = tabProvider() ?: return null
        return GeckoSessionRegistry.getOrCreate(context, tab, settingsProvider())
    }

    override val canGoBack: StateFlow<Boolean>
        get() = GeckoSessionRegistry.getManaged(tabId)?.canGoBack ?: fallbackBooleanFlow

    override val canGoForward: StateFlow<Boolean>
        get() = GeckoSessionRegistry.getManaged(tabId)?.canGoForward ?: fallbackBooleanFlow

    override val isLoading: StateFlow<Boolean>
        get() = GeckoSessionRegistry.getManaged(tabId)?.isLoading ?: fallbackBooleanFlow

    override val url: StateFlow<String>
        get() = GeckoSessionRegistry.getManaged(tabId)?.url ?: fallbackStringFlow

    override val title: StateFlow<String>
        get() = GeckoSessionRegistry.getManaged(tabId)?.title ?: fallbackStringFlow

    override val progress: StateFlow<Int>
        get() = GeckoSessionRegistry.getManaged(tabId)?.progress ?: fallbackIntFlow

    override val isSecure: StateFlow<Boolean>
        get() = GeckoSessionRegistry.getManaged(tabId)?.isSecure ?: fallbackBooleanFlow

    override fun loadUrl(url: String) {
        ensureManagedSession()
        GeckoSessionRegistry.loadUrl(tabId, url, settingsProvider())
    }

    override fun goBack(): Boolean = GeckoSessionRegistry.goBack(tabId)

    override fun goForward(): Boolean = GeckoSessionRegistry.goForward(tabId)

    override fun reload() = GeckoSessionRegistry.reload(tabId)

    override fun stopLoading() = GeckoSessionRegistry.stopLoading(tabId)

    override fun destroy() = GeckoSessionRegistry.destroy(tabId)

    override fun evaluateJs(script: String, callback: ((String) -> Unit)?) {
        val trimmed = script.trim()
        if (trimmed.isEmpty()) return
        val jsUri = if (trimmed.startsWith("javascript:", ignoreCase = true)) {
            trimmed
        } else {
            "javascript:$trimmed"
        }
        GeckoSessionRegistry.loadUrl(tabId, jsUri, settingsProvider())
        callback?.invoke("")
    }

    override fun captureThumbnail(): Bitmap? = GeckoSessionRegistry.captureThumbnail(tabId)

    override fun findInPage(query: String) {
        GeckoSessionRegistry.findInPage(tabId, query)
    }

    override fun findNext(forward: Boolean) {
        GeckoSessionRegistry.findNext(tabId, forward)
    }

    override fun clearFindMatches() {
        GeckoSessionRegistry.clearFindMatches(tabId)
    }

    override fun setDesktopSite(enabled: Boolean) {
        GeckoSessionRegistry.setDesktopSite(tabId, enabled)
    }

    override fun setFontSizePercent(percent: Int) {
        val rt = GeckoRuntimeProvider.currentOrNull ?: return
        runCatching {
            rt.settings.fontSizeFactor = (percent.coerceIn(50, 200) / 100f)
        }
    }
}
