package com.bansify.browser.viewmodel

import android.graphics.Bitmap
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Page Lifecycle Events, Security Resolution, Errors & Thumbnails ---

internal fun isSecureBrowserUrl(url: String): Boolean {
    return url.startsWith("https://", ignoreCase = true) ||
        GeckoEngineController.isGeckoDiagnosticUrl(url) ||
        UrlUtils.isExtensionUrl(url) ||
        url.startsWith("about:", ignoreCase = true)
}

fun BrowserViewModel.onPageError(tabId: String, url: String, message: String, isSslError: Boolean) {
    _tabs.update { tabs ->
        tabs.map { if (it.id == tabId) it.copy(isLoading = false, progress = 100) else it }
    }
    _pageError.value = PageError(
        tabId = tabId,
        url = url,
        message = message,
        isSslError = isSslError
    )
}

fun BrowserViewModel.dismissPageError() {
    _pageError.value = null
}

fun BrowserViewModel.onRendererGone(tabId: String, didCrash: Boolean) {
    if (_pageError.value?.tabId == tabId) _pageError.value = null
    val targetTab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val isActive = _activeTabId.value == tabId
    updateTab(tabId) {
        it.copy(
            isLoading = isActive && !it.isNewTab,
            progress = if (isActive && !it.isNewTab) 15 else 0
        )
    }
    if (isActive && !targetTab.isNewTab) {
        emitLoadUrl(targetTab.id, targetTab.url)
    }
    val now = System.currentTimeMillis()
    if (isActive || now - lastOomSnackbarMs > 2_500L) {
        lastOomSnackbarMs = now
        showSnackbar(
            message = if (didCrash) {
                getString(R.string.snackbar_tab_crashed)
            } else {
                getString(R.string.snackbar_tab_out_of_memory)
            }
        )
    }
}

@VisibleForTesting
internal fun resolveTabSecurityOnPageStart(
    @Suppress("UNUSED_PARAMETER") currentUrl: String,
    currentIsSecure: Boolean,
    nextUrl: String,
    isTransientBlank: Boolean
): Boolean {
    if (isTransientBlank) return currentIsSecure
    return isSecureBrowserUrl(nextUrl)
}

@VisibleForTesting
internal fun resolveTabSecurityOnLocationChange(
    currentUrl: String,
    currentIsSecure: Boolean,
    updatedUrl: String,
    reportedIsSecure: Boolean?,
    isTransientBlank: Boolean
): Boolean = when {
    isTransientBlank -> currentIsSecure
    reportedIsSecure != null -> reportedIsSecure
    currentIsSecure &&
        updatedUrl.startsWith("https://", ignoreCase = true) &&
        PasswordCrypto.extractOrigin(updatedUrl) == PasswordCrypto.extractOrigin(currentUrl) -> true
    else -> isSecureBrowserUrl(updatedUrl)
}

fun BrowserViewModel.onWebPageStarted(tabId: String, url: String) {
    val trimmedUrl = url.trim()
    _detectedVideos.update { it - tabId }
    if (trimmedUrl.isNotBlank() && !trimmedUrl.equals("about:blank", ignoreCase = true)) {
        _translationStates.update { it - tabId }
    }
    if (_pageError.value?.tabId == tabId) {
        _pageError.value = null
    }
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = nextUrl,
            isSecure = resolveTabSecurityOnPageStart(
                currentUrl = current.url,
                currentIsSecure = current.isSecure,
                nextUrl = nextUrl,
                isTransientBlank = isTransientBlank
            ),
            isLoading = true,
            progress = 15
        )
    }
}

fun BrowserViewModel.onWebPageFinished(
    tabId: String,
    url: String,
    title: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isSecure: Boolean = isSecureBrowserUrl(url)
) {
    val trimmedUrl = url.trim()
    val isTransientBlank = trimmedUrl.isBlank() ||
        trimmedUrl.equals("about:blank", ignoreCase = true) ||
        trimmedUrl == BrowserTab.NEW_TAB_URL
    val tab = _tabs.value.firstOrNull { it.id == tabId }
    updateTab(tabId) { current ->
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        val nextTitle = when {
            !isTransientBlank && title.isNotBlank() && !title.equals("about:blank", ignoreCase = true) -> title
            !isTransientBlank && UrlUtils.isExtensionUrl(nextUrl) && current.title.isNotBlank() && current.title != "Extension" ->
                current.title
            !isTransientBlank -> UrlUtils.extractDisplayHost(nextUrl)
            else -> current.title
        }
        val explicitDesktop = if (!isTransientBlank && !UrlUtils.isInternalBrowserUrl(nextUrl)) {
            siteViewPreferencesStore.getOverrideForHost(nextUrl).desktopOverride
        } else {
            null
        }
        current.copy(
            url = nextUrl,
            title = nextTitle,
            isSecure = if (isTransientBlank) current.isSecure else isSecure,
            isDesktopSite = explicitDesktop ?: current.isDesktopSite,
            isLoading = false,
            progress = 100,
            canGoBack = canGoBack,
            canGoForward = canGoForward
        )
    }
    if (!isTransientBlank && tab != null && !UrlUtils.isInternalBrowserUrl(trimmedUrl)) {
        val explicitDesktop = siteViewPreferencesStore.getOverrideForHost(trimmedUrl).desktopOverride
        if (explicitDesktop != null && explicitDesktop != tab.isDesktopSite) {
            GeckoSessionRegistry.setDesktopSite(tabId, explicitDesktop)
        }
    }
    if (!isTransientBlank && tab != null) {
        BansifyFeedback.event(SoundEvent.PAGE_LOADED, isIncognito = tab.isIncognito)
        // Automatically capture settled preview snapshots for the active webpage so the Tab Switcher
        // and Home Quick Tabs sidebar always have a fresh thumbnail ready.
        if (_activeTabId.value == tabId && !UrlUtils.isInternalBrowserUrl(trimmedUrl)) {
            viewModelScope.launch {
                delay(550L)
                if (_activeTabId.value == tabId) {
                    val persistEarly = _tabs.value.firstOrNull { it.id == tabId }?.thumbnail == null
                    GeckoSessionRegistry.captureThumbnailAsync(tabId) { bmp ->
                        onThumbnailCaptured(tabId, bmp, persistToDisk = persistEarly)
                    }
                }
                delay(1350L)
                if (_activeTabId.value == tabId) {
                    GeckoSessionRegistry.captureThumbnailAsync(tabId) { bmp ->
                        onThumbnailCaptured(tabId, bmp, persistToDisk = true)
                    }
                }
            }
        }
    }
    val isEligibleVisitedUrl = !isTransientBlank &&
        !ExitDataCleaner.isExiting &&
        tab != null &&
        !tab.isIncognito &&
        !UrlUtils.isInternalBrowserUrl(trimmedUrl) &&
        !trimmedUrl.startsWith("data:", ignoreCase = true)
    if (isEligibleVisitedUrl) {
        if (sessionVisitedUrls.size > 2000) {
            val cutoff = System.currentTimeMillis() - (24L * 60L * 60L * 1000L)
            sessionVisitedUrls.entries.removeIf { it.value < cutoff }
        }
        sessionVisitedUrls[trimmedUrl] = System.currentTimeMillis()
        usageInsightsStore.recordPageVisit(trimmedUrl, isIncognito = false)
    }
    if (isEligibleVisitedUrl && settings.value.saveBrowsingHistory) {
        viewModelScope.launch {
            if (ExitDataCleaner.isExiting) return@launch
            repository.recordHistory(title, trimmedUrl)
        }
    }
    if (!isTransientBlank && tab != null && !tab.isIncognito) {
        persistNormalTabs()
    }
}

fun BrowserViewModel.onWebProgressChanged(tabId: String, progress: Int) {
    updateTab(tabId) {
        it.copy(progress = progress, isLoading = progress in 1..99)
    }
}

fun BrowserViewModel.onWebTitleReceived(tabId: String, title: String) {
    updateTab(tabId) { it.copy(title = title) }
}

fun BrowserViewModel.onWebFaviconReceived(tabId: String, icon: Bitmap?) {
    if (icon != null) {
        updateTab(tabId) { it.copy(favicon = icon) }
    }
}

internal const val MAX_IN_MEMORY_THUMBNAILS = 16

fun BrowserViewModel.onThumbnailCaptured(
    tabId: String,
    bitmap: Bitmap,
    persistToDisk: Boolean = true
) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val activeId = _activeTabId.value
    _tabs.update { list ->
        val updated = list.map { if (it.id == tabId) it.copy(thumbnail = bitmap) else it }
        val keepIds = updated
            .filter { it.thumbnail != null }
            .sortedByDescending {
                when (it.id) {
                    tabId, activeId -> Long.MAX_VALUE
                    else -> it.lastAccessedAt
                }
            }
            .take(MAX_IN_MEMORY_THUMBNAILS)
            .map { it.id }
            .toSet()
        updated.map { item ->
            if (item.thumbnail != null && item.id !in keepIds) item.copy(thumbnail = null) else item
        }
    }
    if (persistToDisk && !tab.isIncognito) {
        val currentUrl = tab.url
        viewModelScope.launch(Dispatchers.IO) { thumbnails.save(tabId, bitmap, currentUrl) }
    }
}

fun BrowserViewModel.onGeckoLocationChanged(
    tabId: String,
    url: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isSecure: Boolean? = null
) {
    val trimmedUrl = url.trim()
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val updatedUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = updatedUrl,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            isSecure = resolveTabSecurityOnLocationChange(
                currentUrl = current.url,
                currentIsSecure = current.isSecure,
                updatedUrl = updatedUrl,
                reportedIsSecure = isSecure,
                isTransientBlank = isTransientBlank
            )
        )
    }
}

fun BrowserViewModel.onGeckoSecurityChanged(tabId: String, isSecure: Boolean) {
    updateTab(tabId) { current ->
        if (current.isNewTab) current else current.copy(isSecure = isSecure)
    }
}
