package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Desktop/Chrome-style tab strip operations: pin/unpin, duplicate, new tab to right,
 * close tabs to right, reload/bookmark/desktop-mode per tab, and single-tab RAM sleep.
 */

fun BrowserViewModel.togglePinTab(tabId: String) {
    _tabs.update { current ->
        val idx = current.indexOfFirst { it.id == tabId }
        if (idx < 0) return@update current
        val target = current[idx]
        val nextPinned = !target.isPinned
        val updated = target.copy(isPinned = nextPinned)
        val without = current.toMutableList().apply { removeAt(idx) }
        val insertIndex = if (nextPinned) {
            val lastPinnedSameMode = without.indexOfLast { it.isIncognito == target.isIncognito && it.isPinned }
            if (lastPinnedSameMode >= 0) {
                lastPinnedSameMode + 1
            } else {
                val firstSameMode = without.indexOfFirst { it.isIncognito == target.isIncognito }
                if (firstSameMode >= 0) firstSameMode else without.size
            }
        } else {
            val lastPinnedSameMode = without.indexOfLast { it.isIncognito == target.isIncognito && it.isPinned }
            if (lastPinnedSameMode >= 0) lastPinnedSameMode + 1 else idx.coerceIn(0, without.size)
        }
        without.add(insertIndex.coerceIn(0, without.size), updated)
        without
    }
    BansifyFeedback.selection()
    persistNormalTabs()
}

fun BrowserViewModel.duplicateTab(tabId: String) {
    val current = _tabs.value
    val sourceIdx = current.indexOfFirst { it.id == tabId }
    if (sourceIdx < 0) return
    val source = current[sourceIdx]
    val clone = BrowserTab(
        url = source.url,
        title = source.title,
        isIncognito = source.isIncognito,
        isPinned = false,
        isDesktopSite = source.isDesktopSite,
        openerTabId = source.id,
        userAgentPreset = source.userAgentPreset,
        customUserAgent = source.customUserAgent,
        groupName = source.groupName,
        groupColor = source.groupColor,
        isSecure = source.isSecure,
        isLoading = !source.isNewTab,
        progress = if (source.isNewTab) 0 else 10
    )
    _tabs.update { list ->
        val mutable = list.toMutableList()
        val idx = mutable.indexOfFirst { it.id == tabId }
        val insertAt = if (idx >= 0) idx + 1 else mutable.size
        mutable.add(insertAt.coerceIn(0, mutable.size), clone)
        mutable
    }
    _activeTabId.value = clone.id
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    BansifyFeedback.event(SoundEvent.TAB_OPEN, isIncognito = clone.isIncognito)
    if (!clone.isNewTab) {
        emitLoadUrl(clone.id, clone.url)
    }
    persistNormalTabs()
}

fun BrowserViewModel.createNewTabToRight(anchorTabId: String) {
    val current = _tabs.value
    val anchor = current.firstOrNull { it.id == anchorTabId } ?: return
    val newTab = BrowserTab(
        isIncognito = anchor.isIncognito,
        isDesktopSite = effectiveDefaultDesktopSite(),
        openerTabId = anchor.id
    )
    _tabs.update { list ->
        val mutable = list.toMutableList()
        val idx = mutable.indexOfFirst { it.id == anchorTabId }
        val insertAt = if (idx >= 0) idx + 1 else mutable.size
        mutable.add(insertAt.coerceIn(0, mutable.size), newTab)
        mutable
    }
    _activeTabId.value = newTab.id
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    BansifyFeedback.event(SoundEvent.TAB_OPEN, isIncognito = newTab.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeTabsToRight(anchorTabId: String) {
    val currentList = _tabs.value
    val anchorIdx = currentList.indexOfFirst { it.id == anchorTabId }
    if (anchorIdx < 0) return
    val anchor = currentList[anchorIdx]
    val toClose = currentList.drop(anchorIdx + 1).filter {
        it.isIncognito == anchor.isIncognito && !it.isPinned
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
    if (_activeTabId.value in closedIds) {
        _activeTabId.value = anchorTabId
    }
    BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = anchor.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.reloadTabById(tabId: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    if (tab.isNewTab) return
    GeckoSessionRegistry.reload(tabId, fallbackUrl = tab.url)
}

fun BrowserViewModel.toggleDesktopSiteForTab(tabId: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    if (tab.isNewTab) return
    val next = !tab.isDesktopSite
    updateTab(tabId) { it.copy(isDesktopSite = next, userAgentPreset = UserAgentPreset.DEFAULT) }
    GeckoSessionRegistry.setDesktopSite(tabId, next)
    showSnackbar(if (next) "Switched to Desktop site" else "Switched to Mobile site")
    persistNormalTabs()
}

fun BrowserViewModel.toggleBookmarkForTab(tabId: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    if (tab.isNewTab) return
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(tab.url).ifBlank { tab.url.trim() }
        val existing = repository.getBookmarkByUrl(normalizedUrl)
        if (existing != null) {
            repository.deleteBookmark(existing.id)
            syncEngine.recordBookmarkDeleted(existing.url, accountId, profileId)
            BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
            showSnackbar(getString(R.string.snackbar_bookmark_removed))
        } else {
            val id = repository.addBookmark(tab.title, normalizedUrl)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            val inserted = BookmarkEntity(id = id, title = tab.title, url = normalizedUrl, profileId = profileId)
            BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(
                message = getString(R.string.snackbar_bookmarked),
                actionLabel = getString(R.string.edit),
                onAction = { _editingBookmark.value = inserted }
            )
        }
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.hibernateTab(tabId: String) {
    val freed = GeckoSessionRegistry.hibernateSingleTab(
        tabId = tabId,
        activeTabId = _activeTabId.value
    )
    if (freed) {
        refreshRamSnapshot()
        showSnackbar("Tab put to sleep to free RAM")
    }
}
