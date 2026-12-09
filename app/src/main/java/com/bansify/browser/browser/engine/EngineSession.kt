package com.bansify.browser.browser.engine

import android.graphics.Bitmap
import com.bansify.browser.data.BrowserEngine
import kotlinx.coroutines.flow.StateFlow

/**
 * Engine-agnostic tab session interface (Phase 2.1).
 *
 * Strict Engine Separation:
 * - [WebViewEngineSession] wraps and delegates directly to the existing `WebViewPool` without
 *   copying or modifying any Chromium/Blink logic.
 * - [GeckoEngineSession] wraps and delegates to `GeckoSessionRegistry` inside the isolated
 *   `browser/gecko` package.
 */
interface EngineSession {

    val engine: BrowserEngine
    val tabId: String

    // --- Navigation ---
    fun loadUrl(url: String)
    fun goBack(): Boolean
    fun goForward(): Boolean
    fun reload()
    fun stopLoading()
    fun destroy()

    // --- Observable State ---
    val canGoBack: StateFlow<Boolean>
    val canGoForward: StateFlow<Boolean>
    val isLoading: StateFlow<Boolean>
    val url: StateFlow<String>
    val title: StateFlow<String>
    val progress: StateFlow<Int>
    val isSecure: StateFlow<Boolean>

    // --- Page Utilities ---
    fun evaluateJs(script: String, callback: ((String) -> Unit)? = null)
    fun captureThumbnail(): Bitmap?
    fun findInPage(query: String)
    fun findNext(forward: Boolean)
    fun clearFindMatches()
    fun setDesktopSite(enabled: Boolean)
    fun setFontSizePercent(percent: Int)
}
