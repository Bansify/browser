package com.bansify.browser.browser.engine

import android.content.Context
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import java.util.concurrent.ConcurrentHashMap

/**
 * Dual-engine session router (Phase 2.1 + 2.4).
 *
 * Routes each tab ID to either [WebViewEngineSession] (default) or [GeckoEngineSession]
 * based on `tab.effectiveEngine(settings)`.
 * Ensures switching engines or closing a tab cleans up the corresponding engine session.
 */
class EngineRouter(
    private val context: Context,
    private val webViewPool: WebViewPool,
    private val tabLookup: (String) -> BrowserTab?,
    private val settingsLookup: () -> BrowserSettings
) {

    private val sessions = ConcurrentHashMap<String, EngineSession>()

    /**
     * Resolves the active [EngineSession] for [tab] under [settings].
     * If the tab's effective engine changed since last access, the previous engine session
     * is cleanly destroyed before returning the new one.
     */
    fun sessionFor(tab: BrowserTab, settings: BrowserSettings = settingsLookup()): EngineSession {
        val desiredEngine = tab.effectiveEngine(settings)
        val existing = sessions[tab.id]
        if (existing != null && existing.engine == desiredEngine) {
            if (existing is WebViewEngineSession) {
                existing.syncFromTab(tab)
            }
            return existing
        }
        if (existing != null && existing.engine != desiredEngine) {
            existing.destroy()
            sessions.remove(tab.id)
        }
        val created: EngineSession = when (desiredEngine) {
            BrowserEngine.WEBVIEW -> WebViewEngineSession(
                tabId = tab.id,
                webViewPool = webViewPool,
                tabProvider = { tabLookup(tab.id) }
            ).also { it.syncFromTab(tab) }

            BrowserEngine.GECKOVIEW -> GeckoEngineSession(
                tabId = tab.id,
                context = context,
                tabProvider = { tabLookup(tab.id) },
                settingsProvider = settingsLookup
            )
        }
        sessions[tab.id] = created
        return created
    }

    fun sessionForTabId(tabId: String): EngineSession? {
        val tab = tabLookup(tabId) ?: return sessions[tabId]
        return sessionFor(tab, settingsLookup())
    }

    fun destroySession(tabId: String) {
        sessions.remove(tabId)?.destroy()
        webViewPool.destroyTab(tabId)
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            GeckoSessionRegistry.destroy(tabId)
        }
    }

    fun destroyAll() {
        sessions.keys.toList().forEach { tabId ->
            sessions.remove(tabId)?.destroy()
        }
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            GeckoSessionRegistry.destroyAll()
        }
    }
}
