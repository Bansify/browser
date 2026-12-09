package com.bansify.browser.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class BrowserRepository(
    private val dao: BrowserDao,
    private val preferences: BrowserPreferences
) {
    val settings: Flow<BrowserSettings> = preferences.settingsFlow
    val bookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()
    val history: Flow<List<HistoryEntity>> = dao.getAllHistory()
    val downloads: Flow<List<DownloadEntity>> = dao.getAllDownloads()
    val shortcuts: Flow<List<ShortcutEntity>> = dao.getAllShortcuts()
    val credentials: Flow<List<CredentialEntity>> = dao.getAllCredentials()
    val readingList: Flow<List<ReadingListEntity>> = dao.getAllReadingList()

    suspend fun ensureDefaultShortcuts() {
        val alreadySeeded = preferences.shortcutsSeededFlow.first()
        if (!alreadySeeded && dao.getShortcutCount() == 0) {
            dao.insertShortcuts(
                listOf(
                    ShortcutEntity(
                        title = "Wikipedia",
                        url = "https://www.wikipedia.org",
                        accentColor = 0xFF3366CC,
                        sortOrder = 0
                    ),
                    ShortcutEntity(
                        title = "YouTube",
                        url = "https://m.youtube.com",
                        accentColor = 0xFFEA4335,
                        sortOrder = 1
                    ),
                    ShortcutEntity(
                        title = "GitHub",
                        url = "https://github.com",
                        accentColor = 0xFF24292F,
                        sortOrder = 2
                    ),
                    ShortcutEntity(
                        title = "Reddit",
                        url = "https://www.reddit.com",
                        accentColor = 0xFFFF4500,
                        sortOrder = 3
                    ),
                    ShortcutEntity(
                        title = "News",
                        url = "https://news.google.com",
                        accentColor = 0xFF1A73E8,
                        sortOrder = 4
                    ),
                    ShortcutEntity(
                        title = "MDN Docs",
                        url = "https://developer.mozilla.org",
                        accentColor = 0xFF0060DF,
                        sortOrder = 5
                    ),
                    ShortcutEntity(
                        title = "Weather",
                        url = "https://www.weather.com",
                        accentColor = 0xFF0B8043,
                        sortOrder = 6
                    )
                )
            )
            preferences.markShortcutsSeeded()
        }
    }

    suspend fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        preferences.updateSettings(transform)
    }

    // Bookmarks
    suspend fun getBookmarkByUrl(url: String): BookmarkEntity? {
        val normalized = com.bansify.browser.browser.UrlUtils.normalizeBookmarkUrl(url)
        dao.getBookmarkByUrl(normalized)?.let { return it }
        dao.getBookmarkByUrl(url)?.let { return it }
        return bookmarks.first().firstOrNull {
            com.bansify.browser.browser.UrlUtils.normalizeBookmarkUrl(it.url) == normalized
        }
    }

    suspend fun addBookmark(title: String, url: String, folder: String = "Mobile bookmarks"): Long {
        val normalized = com.bansify.browser.browser.UrlUtils.normalizeBookmarkUrl(url).ifBlank { url.trim() }
        return dao.insertBookmark(
            BookmarkEntity(title = title.ifBlank { normalized }, url = normalized, folder = folder)
        )
    }

    suspend fun updateBookmark(bookmark: BookmarkEntity) = dao.updateBookmark(
        bookmark.copy(url = com.bansify.browser.browser.UrlUtils.normalizeBookmarkUrl(bookmark.url).ifBlank { bookmark.url.trim() })
    )

    suspend fun deleteBookmark(id: Long) = dao.deleteBookmarkById(id)

    suspend fun deleteBookmarkByUrl(url: String) {
        val normalized = com.bansify.browser.browser.UrlUtils.normalizeBookmarkUrl(url)
        dao.deleteBookmarkByUrl(url)
        if (normalized != url) {
            dao.deleteBookmarkByUrl(normalized)
        }
    }

    suspend fun moveBookmarkToFolder(bookmarkId: Long, targetFolder: String) {
        val cleanFolder = targetFolder.trim().ifBlank { "Mobile bookmarks" }
        val target = bookmarks.first().firstOrNull { it.id == bookmarkId } ?: return
        if (target.folder == cleanFolder) return
        updateBookmark(target.copy(folder = cleanFolder))
    }

    suspend fun createFolderFromBookmarks(
        firstBookmarkId: Long,
        secondBookmarkId: Long,
        folderName: String
    ) {
        val cleanFolder = folderName.trim().ifBlank { "New folder" }
        val all = bookmarks.first()
        val first = all.firstOrNull { it.id == firstBookmarkId }
        val second = all.firstOrNull { it.id == secondBookmarkId }
        if (first != null) {
            updateBookmark(first.copy(folder = cleanFolder))
        }
        if (second != null && second.id != first?.id) {
            updateBookmark(second.copy(folder = cleanFolder))
        }
    }

    suspend fun renameBookmarkFolder(oldFolder: String, newFolder: String) {
        val cleanOld = oldFolder.trim().ifBlank { "Mobile bookmarks" }
        val cleanNew = newFolder.trim().ifBlank { "Mobile bookmarks" }
        if (cleanOld == cleanNew) return
        val matching = bookmarks.first().filter {
            it.folder.ifBlank { "Mobile bookmarks" } == cleanOld
        }
        matching.forEach { bm ->
            updateBookmark(bm.copy(folder = cleanNew))
        }
    }

    // History — one row per URL (latest visit wins) and a hard cap so the table cannot grow forever.
    suspend fun recordHistory(title: String, url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank() ||
            trimmed == BrowserTab.NEW_TAB_URL ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("bansify://", ignoreCase = true) ||
            trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("blob:", ignoreCase = true) ||
            trimmed.startsWith("javascript:", ignoreCase = true)
        ) {
            return
        }
        dao.deleteHistoryByUrl(trimmed)
        dao.insertHistory(
            HistoryEntity(
                title = title.ifBlank { trimmed },
                url = trimmed,
                visitedAt = System.currentTimeMillis()
            )
        )
        dao.pruneHistoryTo(keep = 500)
    }

    suspend fun deleteHistoryItem(id: Long) = dao.deleteHistoryById(id)

    suspend fun clearHistory(timeRange: TimeRange) {
        if (timeRange == TimeRange.ALL_TIME) {
            dao.clearAllHistory()
        } else {
            val cutoff = System.currentTimeMillis() - timeRange.durationMillis
            dao.deleteHistorySince(cutoff)
        }
    }

    // Downloads
    suspend fun insertDownload(download: DownloadEntity): Long = dao.insertDownload(download)

    suspend fun updateDownloadStatus(id: Long, status: String, sizeBytes: Long, localPath: String) {
        dao.updateDownloadStatus(id, status, sizeBytes, localPath)
    }

    suspend fun getDownloadById(id: Long): DownloadEntity? = dao.getDownloadById(id)

    suspend fun getActiveDownloads(): List<DownloadEntity> = dao.getActiveDownloads()

    suspend fun updateDownloadManagerId(id: Long, managerId: Long, status: String) {
        dao.updateDownloadManagerId(id, managerId, status)
    }

    suspend fun deleteDownload(id: Long) = dao.deleteDownloadById(id)

    suspend fun clearAllDownloads() = dao.clearAllDownloads()

    // Shortcuts
    suspend fun addShortcut(title: String, url: String, accentColor: Long) {
        val nextOrder = dao.getShortcutCount()
        dao.insertShortcut(
            ShortcutEntity(
                title = title,
                url = url,
                accentColor = accentColor,
                sortOrder = nextOrder
            )
        )
    }

    suspend fun updateShortcut(shortcut: ShortcutEntity) = dao.updateShortcut(shortcut)

    suspend fun deleteShortcut(id: Long) = dao.deleteShortcutById(id)

    // Saved Tabs (including Tab Groups & sortOrder)
    suspend fun loadSavedTabs(): List<SavedTabEntity> = dao.getSavedTabsOnce()

    suspend fun persistOpenTabs(tabs: List<BrowserTab>) {
        val normalTabs = tabs.filter { !it.isIncognito }.mapIndexed { index, it ->
            SavedTabEntity(
                tabId = it.id,
                url = it.url,
                title = it.title,
                isDesktopSite = it.isDesktopSite,
                lastAccessedAt = it.lastAccessedAt,
                groupName = it.groupName,
                groupColor = it.groupColor,
                sortOrder = index
            )
        }
        dao.replaceSavedTabs(normalTabs)
    }

    // Credentials (Local Password Manager)
    suspend fun getCredentialsForOrigin(origin: String): List<CredentialEntity> =
        dao.getCredentialsForOrigin(origin)

    suspend fun getCredentialByOriginAndUsername(origin: String, username: String): CredentialEntity? =
        dao.getCredentialByOriginAndUsername(origin, username)

    suspend fun insertCredential(credential: CredentialEntity): Long =
        dao.insertCredential(credential)

    suspend fun updateCredential(credential: CredentialEntity) =
        dao.updateCredential(credential)

    suspend fun deleteCredential(id: Long) =
        dao.deleteCredentialById(id)

    suspend fun deleteAllCredentials() =
        dao.deleteAllCredentials()

    // Reading List
    suspend fun getReadingListByUrl(url: String): ReadingListEntity? =
        dao.getReadingListByUrl(url)

    suspend fun getReadingListById(id: Long): ReadingListEntity? =
        dao.getReadingListById(id)

    suspend fun insertReadingListItem(item: ReadingListEntity): Long =
        dao.insertReadingListItem(item)

    suspend fun updateReadingListItem(item: ReadingListEntity) =
        dao.updateReadingListItem(item)

    suspend fun setReadingListItemRead(id: Long, isRead: Boolean) =
        dao.setReadingListItemRead(id, isRead)

    suspend fun deleteReadingListItem(id: Long) =
        dao.deleteReadingListById(id)
}
