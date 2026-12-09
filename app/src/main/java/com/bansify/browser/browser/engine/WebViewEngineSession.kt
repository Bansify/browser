package com.bansify.browser.browser.engine

import android.graphics.Bitmap
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure wrapper around [WebViewPool] implementing [EngineSession] (Phase 2.1).
 *
 * Delegates every operation directly to the existing [WebViewPool] instance with zero
 * duplicated logic so WebView tabs behave 100% identically.
 */
class WebViewEngineSession(
    override val tabId: String,
    private val webViewPool: WebViewPool,
    private val tabProvider: () -> BrowserTab?
) : EngineSession {

    override val engine: BrowserEngine = BrowserEngine.WEBVIEW

    private val _canGoBack = MutableStateFlow(false)
    override val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    override val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _url = MutableStateFlow("")
    override val url: StateFlow<String> = _url.asStateFlow()

    private val _title = MutableStateFlow("")
    override val title: StateFlow<String> = _title.asStateFlow()

    private val _progress = MutableStateFlow(0)
    override val progress: StateFlow<Int> = _progress.asStateFlow()

    private val _isSecure = MutableStateFlow(false)
    override val isSecure: StateFlow<Boolean> = _isSecure.asStateFlow()

    fun syncFromTab(tab: BrowserTab) {
        _canGoBack.value = tab.canGoBack
        _canGoForward.value = tab.canGoForward
        _isLoading.value = tab.isLoading
        _url.value = tab.url
        _title.value = tab.title
        _progress.value = tab.progress
        _isSecure.value = tab.isSecure
    }

    override fun loadUrl(url: String) {
        val tab = tabProvider()
        if (tab != null) {
            webViewPool.getOrCreateWebView(tab, webViewPool.currentSettings)
        }
        webViewPool.loadUrl(tabId, url, webViewPool.currentSettings)
    }

    override fun goBack(): Boolean = webViewPool.goBack(tabId)

    override fun goForward(): Boolean = webViewPool.goForward(tabId)

    override fun reload() = webViewPool.reload(tabId)

    override fun stopLoading() = webViewPool.stopLoading(tabId)

    override fun destroy() = webViewPool.destroyTab(tabId)

    override fun evaluateJs(script: String, callback: ((String) -> Unit)?) {
        val wv = webViewPool.getWebViewIfExists(tabId) ?: return
        wv.evaluateJavascript(script) { result ->
            callback?.invoke(result.orEmpty())
        }
    }

    override fun captureThumbnail(): Bitmap? {
        webViewPool.captureThumbnail(tabId)
        return tabProvider()?.thumbnail
    }

    override fun findInPage(query: String) = webViewPool.findInPage(tabId, query)

    override fun findNext(forward: Boolean) = webViewPool.findNext(tabId, forward)

    override fun clearFindMatches() = webViewPool.clearFindMatches(tabId)

    override fun setDesktopSite(enabled: Boolean) {
        val tab = tabProvider() ?: return
        webViewPool.setDesktopSite(tab, enabled)
    }

    override fun setFontSizePercent(percent: Int) {
        webViewPool.setPageZoomPercent(tabId, percent)
    }
}
