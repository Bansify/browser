package com.bansify.browser.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.TabHygieneHelper
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.HomeWallpaperPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.ui.components.SplitPane
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel operations for Bansify delight & productivity features:
 * - Tab hygiene (close duplicates, close inactive tabs)
 * - Home wallpaper presets & custom Photo Picker import
 * - Link preview peek sheet
 * - Command palette (`Ctrl+K` / `Ctrl+Shift+A`)
 * - Tablet/Desktop Split View
 * - Safe opt-in Cookie Banner guard sync
 */

fun BrowserViewModel.setHomeWallpaperSheetVisible(visible: Boolean) {
    _showHomeWallpaperSheet.value = visible
}

fun BrowserViewModel.selectHomeWallpaperPreset(preset: HomeWallpaperPreset) {
    homeWallpaperStore.selectPreset(preset)
    BansifyFeedback.selection()
}

fun BrowserViewModel.setHomeWallpaperDimPercent(percent: Int) {
    homeWallpaperStore.setDimPercent(percent)
}

fun BrowserViewModel.resetHomeWallpaper() {
    homeWallpaperStore.reset()
    BansifyFeedback.selection()
    showSnackbar("Home wallpaper reset")
}

fun BrowserViewModel.importHomeWallpaperUri(uri: Uri) {
    viewModelScope.launch {
        val ok = homeWallpaperStore.importCustomWallpaper(uri)
        if (ok) {
            BansifyFeedback.selection()
            showSnackbar("Home wallpaper updated")
        } else {
            showSnackbar("Couldn't load that image")
        }
    }
}

fun BrowserViewModel.setCommandPaletteVisible(visible: Boolean) {
    _showCommandPalette.value = visible
}

fun BrowserViewModel.openLinkPreview(url: String) {
    if (url.isBlank()) return
    _previewLinkUrl.value = url
}

fun BrowserViewModel.closeLinkPreview() {
    _previewLinkUrl.value = null
}

fun BrowserViewModel.openTabInSplitView(targetTabId: String) {
    val activeId = _activeTabId.value
    if (targetTabId == activeId) {
        val other = _tabs.value.firstOrNull {
            it.id != activeId && it.isIncognito == activeTab.value.isIncognito
        }
        if (other != null) {
            _splitViewState.update { it.openWith(other.id, activeId) }
            BansifyFeedback.selection()
        } else {
            showSnackbar("Open another tab to use Split View")
        }
        return
    }
    _splitViewState.update { it.openWith(targetTabId, activeId) }
    BansifyFeedback.selection()
}

fun BrowserViewModel.focusSplitPane(pane: SplitPane) {
    _splitViewState.update { it.focus(pane) }
}

fun BrowserViewModel.dragSplitDivider(deltaFraction: Float) {
    _splitViewState.update { it.updateDivider(deltaFraction) }
}

fun BrowserViewModel.swapSplitPanes() {
    val split = _splitViewState.value
    val secondaryId = split.secondaryTabId ?: return
    val currentPrimary = _activeTabId.value
    _activeTabId.value = secondaryId
    _splitViewState.value = split.copy(secondaryTabId = currentPrimary)
    BansifyFeedback.selection()
}

fun BrowserViewModel.closeSplitView() {
    _splitViewState.update { it.exit() }
}

fun BrowserViewModel.closeDuplicateTabs(incognitoOnly: Boolean? = null): Int {
    val currentList = _tabs.value
    val activeId = _activeTabId.value
    val redundantIds = TabHygieneHelper.findDuplicateTabIds(
        tabs = currentList,
        activeTabId = activeId,
        incognitoOnly = incognitoOnly
    )
    if (redundantIds.isEmpty()) {
        showSnackbar("No duplicate tabs found")
        return 0
    }
    val redundantSet = redundantIds.toSet()
    val closingTabs = currentList.filter { it.id in redundantSet }
    closingTabs.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = tab.title, url = tab.url)) + list }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
        _splitViewState.update { it.resolveAfterTabClosed(tab.id) }
    }
    _tabs.value = currentList.filterNot { it.id in redundantSet }
    BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = incognitoOnly == true)
    persistNormalTabs()
    showSnackbar("Closed ${closingTabs.size} duplicate tab${if (closingTabs.size == 1) "" else "s"}")
    return closingTabs.size
}

fun BrowserViewModel.closeInactiveTabs(
    thresholdMs: Long = TabHygieneHelper.DEFAULT_INACTIVE_THRESHOLD_MS
): Int {
    val currentList = _tabs.value
    val partition = TabHygieneHelper.partitionInactiveTabs(
        tabs = currentList,
        activeTabId = _activeTabId.value,
        thresholdMs = thresholdMs
    )
    if (partition.inactiveTabs.isEmpty()) return 0
    val inactiveIds = partition.inactiveTabs.map { it.id }.toSet()
    partition.inactiveTabs.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list -> listOf(ClosedTab(title = tab.title, url = tab.url)) + list }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
        _splitViewState.update { it.resolveAfterTabClosed(tab.id) }
    }
    _tabs.value = partition.recentTabs
    BansifyFeedback.event(SoundEvent.TAB_CLOSE)
    persistNormalTabs()
    val count = inactiveIds.size
    showSnackbar("Closed $count inactive tab${if (count == 1) "" else "s"}")
    return count
}

fun BrowserViewModel.syncCookieBannerGuardState() {
    EngineCookieSyncBridge.updateCookieBannerGuard(
        enabled = settings.value.cookieBannerAutoReject,
        bypassedHosts = GeckoEngineController.bypassedHostsFlow.value
    )
}
