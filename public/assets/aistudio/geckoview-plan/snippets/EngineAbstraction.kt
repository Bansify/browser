package com.bansify.browser.browser.engine

import kotlinx.coroutines.flow.StateFlow
import android.graphics.Bitmap

/**
 * Engine-agnostic tab session (task 2.1).
 * WebView impl DELEGATES to existing WebViewPool — zero logic copy.
 * Gecko impl wraps GeckoSession.
 */
interface EngineSession {

    val engine: com.bansify.browser.data.BrowserEngine
    val tabId: String

    // --- navigation ---
    fun loadUrl(url: String)
    fun goBack(): Boolean
    fun goForward(): Boolean
    fun reload()
    fun stopLoading()
    fun destroy()

    // --- state (observe in UI) ---
    val canGoBack: StateFlow<Boolean>
    val canGoForward: StateFlow<Boolean>
    val isLoading: StateFlow<Boolean>
    val url: StateFlow<String>
    val title: StateFlow<String>
    val progress: StateFlow<Int>          // 0..100
    val isSecure: StateFlow<Boolean>

    // --- utilities ---
    fun evaluateJs(script: String, callback: ((String) -> Unit)? = null)
    fun captureBitmap(): Bitmap?
    fun find(query: String)
    fun findNext(forward: Boolean)
    fun clearFindMatches()
    fun setFontSizePercent(percent: Int)
}

/*
 * WebViewEngineSession (same file set, separate file):
 *   - holds reference to WebViewPool + tabId
 *   - every method = one-line delegate:
 *       override fun loadUrl(url: String) = webViewPool.loadUrlInTab(tabId, url)
 *   - StateFlows: mirror from existing tab state flows (or small adapters)
 *
 * GeckoEngineSession:
 *   - delegates to GeckoSessionRegistry.get(tabId)
 *   - null session → safe no-ops / false returns
 */
