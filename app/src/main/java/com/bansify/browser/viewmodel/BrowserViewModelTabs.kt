package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Navigation & Core Tab Operations ---

fun BrowserViewModel.openUrlInActiveTab(rawInput: String) {
    val trimmed = rawInput.trim()
    val currentSettings = settings.value
    val tab = activeTab.value

    if (!tab.isIncognito &&
        currentSettings.saveSearchHistory &&
        trimmed.isNotEmpty() &&
        trimmed != BrowserTab.NEW_TAB_URL &&
        !GeckoEngineController.isGeckoDiagnosticUrl(trimmed) &&
        !UrlUtils.isInternalBrowserUrl(trimmed) &&
        !trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true) &&
        !trimmed.contains('.')
    ) {
        _recentSearches.update { prev ->
            listOf(trimmed) + prev.filterNot { it.equals(trimmed, ignoreCase = true) }
        }
    }

    val rawResolved = if (GeckoEngineController.isGeckoDiagnosticUrl(trimmed)) {
        GeckoEngineController.ABOUT_GECKO_URL
    } else {
        UrlUtils.resolveInputToUrl(
            rawInput = trimmed,
            searchEngine = currentSettings.searchEngine,
            httpsFirst = currentSettings.httpsFirstEnabled && !currentSettings.geckoHttpsOnlyMode,
            customTemplate = currentSettings.customSearchTemplate
        )
    }
    val resolved = if (currentSettings.stripTrackingParamsEnabled && !UrlUtils.isInternalBrowserUrl(rawResolved)) {
        UrlUtils.stripTrackingParameters(rawResolved)
    } else {
        rawResolved
    }
    val resolvedDesktopOverride = if (resolved != BrowserTab.NEW_TAB_URL && !UrlUtils.isInternalBrowserUrl(resolved)) {
        siteViewPreferencesStore.getOverrideForHost(resolved).desktopOverride
    } else {
        null
    }
    val targetDesktopSite = resolvedDesktopOverride ?: tab.isDesktopSite
    updateTab(tab.id) {
        it.copy(
            url = resolved,
            title = when {
                resolved == BrowserTab.NEW_TAB_URL -> getString(R.string.new_tab)
                GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
                else -> UrlUtils.extractDisplayHost(resolved)
            },
            isSecure = isSecureBrowserUrl(resolved),
            isDesktopSite = targetDesktopSite,
            isLoading = resolved != BrowserTab.NEW_TAB_URL,
            progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0,
            lastAccessedAt = System.currentTimeMillis()
        )
    }
    if (resolvedDesktopOverride != null && resolvedDesktopOverride != tab.isDesktopSite) {
        GeckoSessionRegistry.setDesktopSite(tab.id, resolvedDesktopOverride)
    }
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    if (_pageError.value?.tabId == tab.id) {
        _pageError.value = null
    }
    if (resolved != BrowserTab.NEW_TAB_URL) {
        emitLoadUrl(tab.id, resolved)
    }
    persistNormalTabs()
}

fun BrowserViewModel.navigateHome() {
    val leavingTab = activeTab.value
    if (!leavingTab.isNewTab) {
        GeckoSessionRegistry.captureThumbnailAsync(leavingTab.id) { bmp ->
            onThumbnailCaptured(leavingTab.id, bmp)
        }
    }
    val currentSettings = settings.value
    val target = if (currentSettings.useCustomHomepage && currentSettings.customHomepageUrl.isNotBlank()) {
        currentSettings.customHomepageUrl
    } else {
        BrowserTab.NEW_TAB_URL
    }
    openUrlInActiveTab(target)
}

fun BrowserViewModel.focusOrOpenUrlFromNotification(sourceUrl: String?) {
    val cleanUrl = sourceUrl?.trim().orEmpty()
    if (cleanUrl.isBlank()) {
        _overlay.value = BrowserOverlay.None
        return
    }
    val targetHost = UrlUtils.extractDisplayHost(cleanUrl)
    val openTabs = _tabs.value
    val exactMatch = openTabs.firstOrNull { tab ->
        !tab.isIncognito && tab.url.equals(cleanUrl, ignoreCase = true)
    } ?: openTabs.firstOrNull { tab ->
        tab.url.equals(cleanUrl, ignoreCase = true)
    }
    val hostMatch = exactMatch ?: openTabs.firstOrNull { tab ->
        !tab.isIncognito && targetHost.isNotBlank() &&
            UrlUtils.extractDisplayHost(tab.url).equals(targetHost, ignoreCase = true)
    } ?: openTabs.firstOrNull { tab ->
        targetHost.isNotBlank() &&
            UrlUtils.extractDisplayHost(tab.url).equals(targetHost, ignoreCase = true)
    }
    if (hostMatch != null) {
        selectTab(hostMatch.id)
    } else if (cleanUrl.startsWith("https://", ignoreCase = true) ||
        cleanUrl.startsWith("http://", ignoreCase = true)
    ) {
        createNewTab(url = cleanUrl, isIncognito = false)
    } else {
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.adoptPopupTab(
    tabId: String,
    isIncognito: Boolean,
    initialUrl: String = "about:blank",
    openerTabId: String? = null,
    initialTitle: String? = null,
    selectTab: Boolean = true
) {
    if (_tabs.value.any { it.id == tabId }) {
        if (selectTab) {
            _activeTabId.value = tabId
            _overlay.value = BrowserOverlay.None
        }
        return
    }
    val resolvedUrl = initialUrl.trim().ifBlank { "about:blank" }
    val popupTab = BrowserTab(
        id = tabId,
        url = resolvedUrl,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolvedUrl != "about:blank" -> UrlUtils.extractDisplayHost(resolvedUrl)
            else -> "Loading..."
        },
        isIncognito = isIncognito,
        isDesktopSite = effectiveDefaultDesktopSite(),
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolvedUrl) || resolvedUrl == "about:blank",
        isLoading = true,
        progress = 10
    )
    _tabs.update { it + popupTab }
    if (selectTab) {
        _activeTabId.value = tabId
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.closePopupTab(tabId: String) {
    if (_tabs.value.any { it.id == tabId }) {
        closeTab(tabId, allowUndo = false)
    }
}

fun BrowserViewModel.createNewTab(
    url: String = BrowserTab.NEW_TAB_URL,
    isIncognito: Boolean = false,
    initialTitle: String? = null,
    selectTab: Boolean = true,
    openerTabId: String? = null
) {
    val currentSettings = settings.value
    val resolved = when {
        url == BrowserTab.NEW_TAB_URL -> BrowserTab.NEW_TAB_URL
        GeckoEngineController.isGeckoDiagnosticUrl(url) -> GeckoEngineController.ABOUT_GECKO_URL
        else -> UrlUtils.resolveInputToUrl(
            url,
            currentSettings.searchEngine,
            currentSettings.httpsFirstEnabled && !currentSettings.geckoHttpsOnlyMode,
            currentSettings.customSearchTemplate
        )
    }
    val newTab = BrowserTab(
        url = resolved,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolved == BrowserTab.NEW_TAB_URL ->
                if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab)
            GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
            else -> UrlUtils.extractDisplayHost(resolved)
        },
        isIncognito = isIncognito,
        isDesktopSite = effectiveDefaultDesktopSite(currentSettings),
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolved),
        isLoading = resolved != BrowserTab.NEW_TAB_URL,
        progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0
    )
    _tabs.update { it + newTab }
    if (selectTab) {
        _activeTabId.value = newTab.id
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
    }
    BansifyFeedback.event(SoundEvent.TAB_OPEN, isIncognito = isIncognito)
    if (resolved != BrowserTab.NEW_TAB_URL) {
        emitLoadUrl(newTab.id, resolved)
    }
    persistNormalTabs()
}

fun BrowserViewModel.reorderTab(fromTabId: String, toTabId: String) {
    if (fromTabId == toTabId) return
    _tabs.update { current ->
        val fromIndex = current.indexOfFirst { it.id == fromTabId }
        val toIndex = current.indexOfFirst { it.id == toTabId }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
            current
        } else {
            val mutable = current.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            mutable
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.selectTab(tabId: String) {
    if (_tabs.value.any { it.id == tabId }) {
        val leaving = _activeTabId.value
        if (leaving != tabId) {
            val leavingTab = _tabs.value.firstOrNull { it.id == leaving }
            if (leavingTab != null && !leavingTab.isNewTab) {
                GeckoSessionRegistry.captureThumbnailAsync(leaving) { bmp ->
                    onThumbnailCaptured(leaving, bmp)
                }
            }
        }
        _activeTabId.value = tabId
        updateTab(tabId) { it.copy(lastAccessedAt = System.currentTimeMillis()) }
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
        persistNormalTabs()
    }
}

fun BrowserViewModel.pruneInactiveTabsIfEnabled() {
    val days = settings.value.autoCloseTabsDays
    if (days <= 0) return
    val cutoff = System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
    val activeId = _activeTabId.value
    val currentTabs = _tabs.value
    val stale = currentTabs.filter { tab ->
        !tab.isIncognito && !tab.isPinned && !tab.isNewTab && tab.id != activeId && tab.lastAccessedAt in 1L until cutoff
    }
    if (stale.isEmpty()) return
    val staleIds = stale.map { it.id }.toSet()
    stale.forEach { tab ->
        _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = tab.title, url = tab.url)) + list }
        cleanupClosedTabState(tab.id, isIncognito = false)
    }
    val remaining = currentTabs.filterNot { it.id in staleIds }
    _tabs.value = remaining.ifEmpty {
        listOf(BrowserTab(isIncognito = false, isDesktopSite = effectiveDefaultDesktopSite()))
    }
    if (_tabs.value.none { it.id == _activeTabId.value }) {
        _activeTabId.value = _tabs.value.last().id
    }
    persistNormalTabs()
    showSnackbar("Auto-closed ${stale.size} inactive tab${if (stale.size == 1) "" else "s"}")
}

fun BrowserViewModel.switchAdjacentTab(direction: Int) {
    val current = activeTab.value
    val sameModeTabs = _tabs.value.filter { it.isIncognito == current.isIncognito }
    if (sameModeTabs.size <= 1) return
    val currentIndex = sameModeTabs.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
    val nextIndex = (currentIndex + direction + sameModeTabs.size) % sameModeTabs.size
    val target = sameModeTabs[nextIndex]
    if (target.id != current.id) {
        BansifyFeedback.selection()
        selectTab(target.id)
    }
}

internal fun BrowserViewModel.cleanupClosedTabState(tabId: String, isIncognito: Boolean) {
    _passwordFieldOrigins.update { it - tabId }
    _detectedVideos.update { it - tabId }
    if (_activeNativeVideoPlayer.value?.tabId == tabId) _activeNativeVideoPlayer.value = null
    if (_pageError.value?.tabId == tabId) _pageError.value = null
    if (pendingPermissionQueue.isNotEmpty()) {
        val iter = pendingPermissionQueue.iterator()
        while (iter.hasNext()) {
            val queued = iter.next()
            if (queued.tabId == tabId) {
                iter.remove()
                runCatching { queued.onResult(false) }
            }
        }
    }
    _pendingPermission.value?.let { pending ->
        if (pending.tabId == tabId) {
            _pendingPermission.value = null
            runCatching { pending.onResult(false) }
            advancePendingPermissionQueue()
        }
    }
    if (pendingExternalAppQueue.isNotEmpty()) pendingExternalAppQueue.removeAll { it.tabId == tabId }
    _pendingExternalAppPrompt.value?.let { pending ->
        if (pending.tabId == tabId) {
            _pendingExternalAppPrompt.value =
                if (pendingExternalAppQueue.isNotEmpty()) pendingExternalAppQueue.removeFirst() else null
        }
    }
    tabSerializedStates.remove(tabId)
    if (!isIncognito) {
        viewModelScope.launch(Dispatchers.IO) { thumbnails.deletePrimaryKeepBackup(tabId) }
    }
    emitDestroyedTab(tabId)
}

fun BrowserViewModel.closeTab(tabId: String, allowUndo: Boolean = true) {
    val currentList = _tabs.value
    val target = currentList.firstOrNull { it.id == tabId } ?: return
    val remaining = currentList.filterNot { it.id == tabId }

    if (!target.isIncognito && !target.isNewTab) {
        _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = target.title, url = target.url)) + list }
    }
    cleanupClosedTabState(tabId, target.isIncognito)

    if (remaining.isEmpty()) {
        val replacement = BrowserTab(isIncognito = false, isDesktopSite = effectiveDefaultDesktopSite())
        _tabs.value = listOf(replacement)
        _activeTabId.value = replacement.id
    } else {
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            val opener = target.openerTabId?.let { openerId -> remaining.firstOrNull { it.id == openerId } }
            val sameMode = remaining.lastOrNull { it.isIncognito == target.isIncognito }
            _activeTabId.value = (opener ?: sameMode ?: remaining.last()).id
        }
    }

    if (allowUndo && !target.isNewTab && !target.isIncognito) {
        showSnackbar(
            message = getString(R.string.snackbar_closed_tab_fmt, target.title.take(28)),
            actionLabel = getString(R.string.undo),
            onAction = {
                val restoredTab = target.copy(
                    id = UUID.randomUUID().toString(),
                    thumbnail = target.thumbnail?.takeIf { !it.isRecycled },
                    isLoading = true,
                    progress = 10,
                    lastAccessedAt = System.currentTimeMillis()
                )
                _tabs.update { it + restoredTab }
                _activeTabId.value = restoredTab.id
                emitLoadUrl(restoredTab.id, restoredTab.url)
                if (restoredTab.thumbnail == null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val fallback = thumbnails.loadWithFallback(target.id, restoredTab.url)
                        if (fallback != null && !fallback.isRecycled) {
                            updateTab(restoredTab.id) { cur ->
                                if (cur.thumbnail == null) cur.copy(thumbnail = fallback) else cur
                            }
                        }
                    }
                }
                persistNormalTabs()
            }
        )
    }
    BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = target.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeOtherTabs(keepTabId: String) {
    val currentList = _tabs.value
    val keeper = currentList.firstOrNull { it.id == keepTabId } ?: return
    val toClose = currentList.filter {
        it.isIncognito == keeper.isIncognito && it.id != keepTabId && !it.isPinned
    }
    if (toClose.isEmpty()) return

    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = tab.title, url = tab.url)) + list }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }
    val closedIds = toClose.map { it.id }.toSet()
    _tabs.value = currentList.filterNot { it.id in closedIds }
    if (_activeTabId.value in closedIds) _activeTabId.value = keepTabId
    BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = keeper.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeAllTabs(incognitoOnly: Boolean) {
    val currentList = _tabs.value
    val toClose = currentList.filter { it.isIncognito == incognitoOnly }
    if (toClose.isNotEmpty()) BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = incognitoOnly)
    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = tab.title, url = tab.url)) + list }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }
    val remaining = currentList.filter { it.isIncognito != incognitoOnly }
    if (remaining.isEmpty()) {
        val fresh = BrowserTab(isIncognito = false, isDesktopSite = effectiveDefaultDesktopSite())
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        _overlay.value = BrowserOverlay.None
    } else {
        _tabs.value = remaining
        if (remaining.none { it.id == _activeTabId.value }) _activeTabId.value = remaining.last().id
    }
    showSnackbar(
        if (incognitoOnly) getString(R.string.snackbar_closed_all_incognito_tabs)
        else getString(R.string.snackbar_closed_all_tabs)
    )
    persistNormalTabs()
}

fun BrowserViewModel.toggleDesktopSiteForActiveTab(): Boolean {
    val tab = activeTab.value
    val newValue = !tab.isDesktopSite
    updateTab(tab.id) { it.copy(isDesktopSite = newValue, userAgentPreset = UserAgentPreset.DEFAULT) }
    persistNormalTabs()
    return newValue
}
