package com.bansify.browser.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoDownloadHelper
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SnackbarEvent
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.TimeRange
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.ui.tv.shouldDefaultToDesktopSite
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Overlays & UI States ---

fun BrowserViewModel.openOverlay(overlay: BrowserOverlay) {
    if (overlay is BrowserOverlay.TabSwitcher) {
        val currentId = _activeTabId.value
        val currentTab = _tabs.value.firstOrNull { it.id == currentId }
        if (currentTab != null && !currentTab.isNewTab) {
            GeckoSessionRegistry.captureThumbnailAsync(currentId) { bmp ->
                onThumbnailCaptured(currentId, bmp)
            }
        }
    }
    _overlay.value = overlay
    if (overlay is BrowserOverlay.Settings && overlay.subScreen == SettingsSubScreen.BANSIFY_ACCOUNT) {
        scheduleAutoSync(debounceMs = 500L, minIntervalMs = 45_000L)
    }
}

fun BrowserViewModel.closeOverlay() {
    _overlay.value = BrowserOverlay.None
}

fun BrowserViewModel.navigateSettingsSubScreen(subScreen: SettingsSubScreen) {
    _overlay.value = BrowserOverlay.Settings(subScreen)
    if (subScreen == SettingsSubScreen.BANSIFY_ACCOUNT) {
        scheduleAutoSync(debounceMs = 500L, minIntervalMs = 45_000L)
    }
}

fun BrowserViewModel.navigateSettingsBack() {
    val current = _overlay.value
    if (current is BrowserOverlay.Settings) {
        if (current.closeOnBack) {
            _overlay.value = BrowserOverlay.None
            return
        }
        when (current.subScreen) {
            SettingsSubScreen.MAIN -> _overlay.value = BrowserOverlay.None
            SettingsSubScreen.SAFE_BROWSING,
            SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.PRIVACY_SECURITY)
            }
            SettingsSubScreen.THEME,
            SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.APPEARANCE)
            }
            SettingsSubScreen.FEEDBACK,
            SettingsSubScreen.BUG_REPORT,
            SettingsSubScreen.MY_REPORTS -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT)
            }
            SettingsSubScreen.COMMUNITY_CREDITS -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.ABOUT)
            }
            SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            SettingsSubScreen.DEV_JS_CONSOLE,
            SettingsSubScreen.DEV_PAGE_SOURCE,
            SettingsSubScreen.DEV_DEVICE_INFO,
            SettingsSubScreen.DEV_USER_AGENT,
            SettingsSubScreen.DEV_SITE_DATA,
            SettingsSubScreen.DEV_ERROR_LOG -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS)
            }
            else -> _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
        }
    } else {
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.setPageInfoVisible(visible: Boolean) { _showPageInfoSheet.value = visible }

fun BrowserViewModel.setFindInPageActive(active: Boolean) {
    _findInPage.value = if (active) FindInPageState(isActive = true) else FindInPageState()
}

fun BrowserViewModel.updateFindQuery(query: String) { _findInPage.update { it.copy(query = query) } }

fun BrowserViewModel.updateFindResults(activeOrdinal: Int, total: Int) {
    _findInPage.update { it.copy(activeMatchOrdinal = activeOrdinal, numberOfMatches = total) }
}

fun BrowserViewModel.showSnackbar(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    durationLong: Boolean = false,
    onDismiss: (() -> Unit)? = null
) {
    _snackbarEvents.tryEmit(
        SnackbarEvent(
            message = message,
            actionLabel = actionLabel,
            durationLong = durationLong,
            onAction = onAction,
            onDismiss = onDismiss
        )
    )
}

// --- Bookmarks, History, Downloads, Shortcuts, Settings & Clear Browsing Data ---

fun BrowserViewModel.toggleBookmarkForActiveTab() {
    val tab = activeTab.value
    if (tab.isNewTab) return
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(tab.url).ifBlank { tab.url.trim() }
        val existing = repository.getBookmarkByUrl(normalizedUrl)
        if (existing != null) {
            repository.deleteBookmark(existing.id)
            syncEngine.recordBookmarkDeleted(existing.url, accountId, profileId)
            if (existing.url != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(normalizedUrl, accountId, profileId)
            }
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

fun BrowserViewModel.startEditingBookmark(bookmark: BookmarkEntity?) { _editingBookmark.value = bookmark }

fun BrowserViewModel.saveBookmark(id: Long, title: String, url: String, folder: String) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(url).ifBlank { url.trim() }
        if (id == 0L) {
            repository.addBookmark(title, normalizedUrl, folder)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(getString(R.string.snackbar_bookmark_added))
        } else {
            val previous = bookmarks.value.firstOrNull { it.id == id }
            val resolvedProfileId = previous?.profileId?.ifBlank { profileId } ?: profileId
            repository.updateBookmark(
                BookmarkEntity(
                    id = id,
                    title = title,
                    url = normalizedUrl,
                    folder = folder,
                    createdAt = previous?.createdAt ?: System.currentTimeMillis(),
                    profileId = resolvedProfileId
                )
            )
            if (previous != null && UrlUtils.normalizeBookmarkUrl(previous.url) != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(previous.url, accountId, profileId)
            }
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            showSnackbar(getString(R.string.snackbar_bookmark_updated))
        }
        _editingBookmark.value = null
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteBookmark(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val existing = bookmarks.value.firstOrNull { it.id == id }
        repository.deleteBookmark(id)
        if (existing != null) syncEngine.recordBookmarkDeleted(existing.url, accountId, profileId)
        BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
        showSnackbar(getString(R.string.snackbar_bookmark_deleted))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.moveBookmarkToFolder(bookmarkId: Long, targetFolder: String) {
    val cleanFolder = targetFolder.trim().ifBlank { "Mobile bookmarks" }
    viewModelScope.launch {
        repository.moveBookmarkToFolder(bookmarkId, cleanFolder)
        BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
        showSnackbar(getString(R.string.snackbar_bookmark_moved_to_folder_fmt, cleanFolder))
    }
}

fun BrowserViewModel.createFolderFromBookmarks(
    firstBookmarkId: Long,
    secondBookmarkId: Long,
    folderName: String
) {
    val cleanFolder = folderName.trim().ifBlank { getString(R.string.bookmark_new_folder_default) }
    viewModelScope.launch {
        repository.createFolderFromBookmarks(firstBookmarkId, secondBookmarkId, cleanFolder)
        BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
        showSnackbar(getString(R.string.snackbar_bookmark_folder_created_fmt, cleanFolder))
    }
}

fun BrowserViewModel.renameBookmarkFolder(oldFolder: String, newFolder: String) {
    val cleanOld = oldFolder.trim()
    val cleanNew = newFolder.trim()
    if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld == cleanNew) return
    viewModelScope.launch {
        repository.renameBookmarkFolder(cleanOld, cleanNew)
        showSnackbar(getString(R.string.snackbar_bookmark_folder_renamed_fmt, cleanNew))
    }
}

fun BrowserViewModel.deleteHistoryItem(id: Long) {
    viewModelScope.launch { repository.deleteHistoryItem(id) }
}

fun BrowserViewModel.deleteDownload(id: Long) {
    viewModelScope.launch {
        GeckoDownloadHelper.cancelStreamDownload(id)
        val row = repository.getDownloadById(id)
        if (row != null && row.status == "Downloading" && row.managerId >= 0) {
            runCatching { downloadManager?.remove(row.managerId) }
        }
        repository.deleteDownload(id)
        _downloadProgress.update { it - id }
        showSnackbar(getString(R.string.snackbar_download_removed))
    }
}

fun BrowserViewModel.addShortcut(title: String, url: String) {
    val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        repository.addShortcut(
            title = title.ifBlank { UrlUtils.extractDisplayHost(normalized) },
            url = normalized,
            accentColor = UrlUtils.colorForDomain(normalized)
        )
        syncEngine.clearPendingShortcutDeletion(normalized, accountId, profileId)
        showSnackbar(getString(R.string.snackbar_shortcut_added))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.updateShortcut(shortcut: ShortcutEntity) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val previous = shortcuts.value.firstOrNull { it.id == shortcut.id }
        repository.updateShortcut(shortcut)
        if (previous != null && previous.url.trim().lowercase().trimEnd('/') != shortcut.url.trim().lowercase().trimEnd('/')) {
            syncEngine.recordShortcutDeleted(previous.url, accountId, profileId)
        }
        syncEngine.clearPendingShortcutDeletion(shortcut.url, accountId, profileId)
        showSnackbar(getString(R.string.snackbar_shortcut_updated))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteShortcut(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val existing = shortcuts.value.firstOrNull { it.id == id }
        repository.deleteShortcut(id)
        if (existing != null) {
            syncEngine.recordShortcutDeleted(existing.url, accountId, profileId)
        }
        showSnackbar(getString(R.string.snackbar_shortcut_removed))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.reorderShortcuts(ordered: List<ShortcutEntity>) {
    if (ordered.isEmpty()) return
    viewModelScope.launch {
        repository.reorderShortcuts(ordered)
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
    val previous = settings.value
    val preview = transform(previous)
    if (preview.onboardingCompleted != previous.onboardingCompleted) {
        _onboardingOverride.value = preview.onboardingCompleted
    }
    if (preview.clearDataOnExitEnabled != previous.clearDataOnExitEnabled ||
        preview.clearOnExitHistory != previous.clearOnExitHistory ||
        preview.clearOnExitCookies != previous.clearOnExitCookies ||
        preview.clearOnExitCache != previous.clearOnExitCache ||
        preview.clearOnExitTabs != previous.clearOnExitTabs
    ) {
        ExitDataCleaner.syncWithSettings(getApplication(), preview)
    }
    val nextDesktopDefault = effectiveDefaultDesktopSite(preview)
    val prevDesktopDefault = effectiveDefaultDesktopSite(previous)
    if (nextDesktopDefault != prevDesktopDefault) {
        _tabs.update { tabs ->
            tabs.map { it.copy(isDesktopSite = nextDesktopDefault) }
        }
        persistNormalTabs()
    }
    viewModelScope.launch { repository.updateSettings(transform) }
    scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 25_000L)
}

fun BrowserViewModel.onExitDataCleared(clearHistory: Boolean, clearTabs: Boolean) {
    if (clearHistory) {
        _recentSearches.value = emptyList()
        sessionVisitedUrls.clear()
    }
    if (clearTabs) {
        tabSerializedStates.clear()
        GeckoSessionRegistry.clearAllSerializedStates()
        val freshTab = BrowserTab(
            isDesktopSite = effectiveDefaultDesktopSite()
        )
        _tabs.value = listOf(freshTab)
        _activeTabId.value = freshTab.id
        _recentlyClosedTabs.value = emptyList()
    }
}

internal fun BrowserViewModel.effectiveDefaultDesktopSite(
    s: BrowserSettings = settings.value
): Boolean = shouldDefaultToDesktopSite(s, isTvFormFactorActive)

fun BrowserViewModel.completeOnboarding() {
    _onboardingOverride.value = true
    viewModelScope.launch { repository.updateSettings { it.copy(onboardingCompleted = true) } }
}

fun BrowserViewModel.replayOnboarding() {
    _onboardingOverride.value = false
    _overlay.value = BrowserOverlay.None
    viewModelScope.launch { repository.updateSettings { it.copy(onboardingCompleted = false) } }
}

fun BrowserViewModel.toggleIncognitoBlockThirdPartyCookies(block: Boolean) {
    updateSettings {
        it.copy(
            thirdPartyCookiePolicy = if (block) ThirdPartyCookiePolicy.BLOCK_INCOGNITO else ThirdPartyCookiePolicy.ALLOW
        )
    }
}

/**
 * Bulk clear across sites for the selected [timeRange].
 * When [timeRange] is partial (e.g. Last 15 min / 1 hour / 24 hours / 7 days), cookies and site
 * storage are cleared only for hosts visited during that window rather than wiping every
 * saved login from all time.
 */
fun BrowserViewModel.clearBrowsingData(
    timeRange: TimeRange,
    clearHistory: Boolean,
    clearCookies: Boolean,
    clearCache: Boolean,
    clearSiteData: Boolean,
    closeOpenTabs: Boolean
) {
    viewModelScope.launch {
        val isAllTime = timeRange == TimeRange.ALL_TIME
        val cutoff = if (isAllTime) 0L else System.currentTimeMillis() - timeRange.durationMillis

        // Collect URLs visited within the selected time window BEFORE deleting history.
        val rangedUrls = if (!isAllTime && (clearCookies || clearSiteData)) {
            val fromHistory = runCatching { repository.getHistoryUrlsSince(cutoff) }.getOrDefault(emptyList())
            val fromSession = sessionVisitedUrls.entries
                .filter { it.value >= cutoff }
                .map { it.key }
            val fromRecentTabs = _tabs.value
                .filter { !it.isIncognito && !it.isNewTab && it.lastAccessedAt >= cutoff }
                .map { it.url }
            (fromHistory + fromSession + fromRecentTabs).distinct()
        } else {
            emptyList()
        }

        if (clearHistory) {
            repository.clearHistory(timeRange)
            _recentSearches.value = emptyList()
            if (isAllTime) {
                sessionVisitedUrls.clear()
            } else {
                sessionVisitedUrls.entries.removeIf { it.value >= cutoff }
            }
        }

        if (isAllTime) {
            if (clearCookies || clearCache || clearSiteData) {
                GeckoRuntimeProvider.clearBrowsingData(
                    clearCookies = clearCookies,
                    clearCache = clearCache,
                    clearSiteData = clearSiteData
                )
            }
        } else {
            val hosts = rangedUrls.mapNotNull { runCatching { Uri.parse(it).host?.lowercase() }.getOrNull() }
                .filter { it.isNotBlank() }
                .toSet()

            if ((clearCookies || clearSiteData) && hosts.isNotEmpty()) {
                hosts.forEach { host ->
                    GeckoRuntimeProvider.clearSiteDataForHost(host)
                }
            }
            if (clearCache) {
                GeckoRuntimeProvider.clearBrowsingData(
                    clearCookies = false,
                    clearCache = true,
                    clearSiteData = false
                )
            }
        }

        if (closeOpenTabs) closeAllTabs(incognitoOnly = false)
        _overlay.value = BrowserOverlay.None
        showSnackbar(getString(R.string.snackbar_cleared_browsing_data))
    }
}

/**
 * Host-scoped cookie & site storage clear for the active tab's site only.
 */
fun BrowserViewModel.clearSiteDataForActiveSite(onAfterClear: () -> Unit) {
    val activeUrl = activeTab.value.url
    val parsedUri = runCatching { Uri.parse(activeUrl) }.getOrNull()
    val host = parsedUri?.host?.lowercase().orEmpty()
    _showPageInfoSheet.value = false

    viewModelScope.launch {
        if (host.isNotBlank()) {
            GeckoRuntimeProvider.clearSiteDataForHost(host)
        }
        onAfterClear()
        showSnackbar(getString(R.string.snackbar_cookies_site_data_cleared))
    }
}
