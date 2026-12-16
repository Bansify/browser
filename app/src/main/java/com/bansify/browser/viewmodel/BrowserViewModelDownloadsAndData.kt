package com.bansify.browser.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.browser.saveCurrentPageArchive
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SnackbarEvent
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.TimeRange
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Downloads: live progress, cancel, retry, open, share ----------------

fun BrowserViewModel.onDownloadRecorded(
    fileName: String,
    url: String,
    mimeType: String,
    sizeBytes: Long,
    localPath: String,
    managerId: Long = -1L
) {
    viewModelScope.launch {
        val rowId = repository.insertDownload(
            DownloadEntity(
                fileName = fileName,
                url = url,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                status = if (managerId >= 0) "Downloading" else "Completed",
                localPath = localPath,
                managerId = managerId
            )
        )
        if (managerId >= 0) {
            BansifyFeedback.event(SoundEvent.DOWNLOAD_START)
            _downloadProgress.update { it + (rowId to 0.02f) }
            showSnackbar(
                message = getString(R.string.snackbar_downloading_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        } else {
            BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(
                message = getString(R.string.snackbar_saved_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        }
    }
}

suspend fun BrowserViewModel.onStreamDownloadStarted(
    fileName: String,
    url: String,
    mimeType: String,
    totalBytes: Long
): Long {
    val rowId = repository.insertDownload(
        DownloadEntity(
            fileName = fileName,
            url = url,
            mimeType = mimeType,
            sizeBytes = totalBytes,
            category = UrlUtils.inferDownloadCategory(fileName, mimeType),
            status = "Downloading",
            localPath = "",
            managerId = -2L
        )
    )
    BansifyFeedback.event(SoundEvent.DOWNLOAD_START)
    _downloadProgress.update { it + (rowId to 0.02f) }
    showSnackbar(
        message = getString(R.string.snackbar_downloading_fmt, fileName),
        actionLabel = getString(R.string.action_view),
        onAction = { openOverlay(BrowserOverlay.Downloads) }
    )
    return rowId
}

fun BrowserViewModel.onStreamDownloadProgress(downloadId: Long, progress: Float) {
    _downloadProgress.update { current ->
        if (downloadId in current) current + (downloadId to progress.coerceIn(0.02f, 0.99f)) else current
    }
}

fun BrowserViewModel.onStreamDownloadFinished(
    downloadId: Long,
    fileName: String,
    success: Boolean,
    cancelled: Boolean,
    sizeBytes: Long,
    localPath: String
) {
    _downloadProgress.update { it - downloadId }
    if (cancelled) return
    viewModelScope.launch {
        if (success) {
            repository.updateDownloadStatus(downloadId, "Completed", sizeBytes, localPath)
            BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(
                message = getString(R.string.snackbar_saved_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        } else {
            repository.updateDownloadStatus(downloadId, "Failed", sizeBytes, localPath)
            BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
            showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
        }
    }
}

internal fun BrowserViewModel.triggerDownloadSavedChip() {
    savedChipDismissJob?.cancel()
    savedChipDismissJob = viewModelScope.launch {
        _downloadChipSavedVisible.value = true
        delay(3000)
        _downloadChipSavedVisible.value = false
    }
}

internal val BrowserViewModel.downloadManager: DownloadManager?
    get() = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

internal fun BrowserViewModel.watchDownloads() {
    viewModelScope.launch {
        val finishedStatuses = mutableMapOf<Long, String>()
        val dmTrackedIds = mutableSetOf<Long>()
        repository.activeDownloadsFlow.collectLatest { active ->
            val currentIds = active.map { it.id }.toSet()
            finishedStatuses.keys.retainAll(currentIds)
            if (active.isEmpty()) {
                if (dmTrackedIds.isNotEmpty()) {
                    val staleIds = dmTrackedIds.toSet()
                    dmTrackedIds.clear()
                    _downloadProgress.update { it - staleIds }
                }
                finishedStatuses.clear()
                return@collectLatest
            }
            val dm = downloadManager ?: return@collectLatest
            val removedIds = dmTrackedIds - currentIds
            if (removedIds.isNotEmpty()) {
                dmTrackedIds.removeAll(removedIds)
                _downloadProgress.update { it - removedIds }
            }
            dmTrackedIds.addAll(currentIds)

            while (currentCoroutineContext().isActive) {
                val progress = mutableMapOf<Long, Float>()
                val completedNow = mutableSetOf<Long>()
                active.forEach { row ->
                    runCatching {
                        dm.query(DownloadManager.Query().setFilterById(row.managerId)).use { cursor ->
                            if (cursor == null || !cursor.moveToFirst()) return@use
                            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                            val statusCode = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            when (statusCode) {
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    completedNow.add(row.id)
                                    if (finishedStatuses[row.id] != "Completed") {
                                        finishedStatuses[row.id] = "Completed"
                                        BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
                                        triggerDownloadSavedChip()
                                        val resolvedUri = runCatching {
                                            dm.getUriForDownloadedFile(row.managerId)?.toString()
                                        }.getOrNull().orEmpty().ifBlank { row.localPath }
                                        viewModelScope.launch {
                                            repository.updateDownloadStatus(
                                                row.id,
                                                "Completed",
                                                if (total > 0) total else done,
                                                resolvedUri
                                            )
                                            showSnackbar(getString(R.string.snackbar_downloaded_fmt, row.fileName))
                                        }
                                    }
                                }
                                DownloadManager.STATUS_FAILED -> {
                                    completedNow.add(row.id)
                                    if (finishedStatuses[row.id] != "Failed") {
                                        finishedStatuses[row.id] = "Failed"
                                        BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                                        viewModelScope.launch {
                                            repository.updateDownloadStatus(row.id, "Failed", done, row.localPath)
                                            showSnackbar(getString(R.string.snackbar_download_failed_fmt, row.fileName))
                                        }
                                    }
                                }
                                else -> {
                                    progress[row.id] = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0.05f
                                }
                            }
                        }
                    }
                }
                _downloadProgress.update { current ->
                    (current - completedNow) + progress
                }
                delay(500)
            }
        }
    }
}

fun BrowserViewModel.cancelDownload(id: Long) {
    viewModelScope.launch {
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoDownloadHelper.cancelStreamDownload(id)
        }
        val row = repository.getDownloadById(id) ?: return@launch
        if (row.managerId >= 0) runCatching { downloadManager?.remove(row.managerId) }
        repository.deleteDownload(id)
        _downloadProgress.update { it - id }
        showSnackbar(getString(R.string.snackbar_download_cancelled))
    }
}

fun BrowserViewModel.retryDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        if (!row.url.startsWith("http://", ignoreCase = true) &&
            !row.url.startsWith("https://", ignoreCase = true)
        ) {
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
            return@launch
        }
        val dm = downloadManager ?: return@launch
        val safeFileName = WebViewPool.sanitizeDownloadFileName(row.fileName)
        val notifyVisibility = if (settings.value.downloadNotificationsEnabled) {
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
        } else {
            DownloadManager.Request.VISIBILITY_HIDDEN
        }
        val newId = runCatching {
            dm.enqueue(
                DownloadManager.Request(Uri.parse(row.url)).apply {
                    setMimeType(row.mimeType)
                    setTitle(safeFileName)
                    setDescription(getString(R.string.download_manager_description))
                    setNotificationVisibility(notifyVisibility)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
                }
            )
        }.getOrNull()
        if (newId == null) {
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
            return@launch
        }
        repository.updateDownloadManagerId(id, newId, "Downloading")
        _downloadProgress.update { it + (id to 0.02f) }
        showSnackbar(getString(R.string.snackbar_retrying_fmt, row.fileName))
    }
}

fun BrowserViewModel.enqueueDirectDownload(
    url: String,
    suggestedFileName: String,
    mimeType: String = "application/octet-stream",
    isIncognito: Boolean = false
) {
    if (!url.startsWith("http://", ignoreCase = true) &&
        !url.startsWith("https://", ignoreCase = true)
    ) {
        showSnackbar(getString(R.string.snackbar_download_restart_failed))
        return
    }
    val currentSettings = settings.value
    val startDownload: (String) -> Unit = { chosenName ->
        val safeFileName = WebViewPool.sanitizeDownloadFileName(chosenName)
        val dm = downloadManager
        val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
        } else {
            DownloadManager.Request.VISIBILITY_HIDDEN
        }
        val managerId = runCatching {
            dm?.enqueue(
                DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    if (!isIncognito) {
                        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                        if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                    }
                    setTitle(safeFileName)
                    setDescription(getString(R.string.download_manager_description))
                    setNotificationVisibility(notifyVisibility)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
                }
            ) ?: -1L
        }.getOrDefault(-1L)
        if (managerId < 0L) {
            BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
        } else {
            onDownloadRecorded(
                fileName = safeFileName,
                url = url,
                mimeType = mimeType,
                sizeBytes = 0L,
                localPath = "",
                managerId = managerId
            )
        }
    }

    if (currentSettings.askWhereToSaveDownloads) {
        requestDownloadConfirmation(
            PendingDownloadConfirmRequest(
                suggestedFileName = WebViewPool.sanitizeDownloadFileName(suggestedFileName),
                url = url,
                mimeType = mimeType,
                sizeBytes = 0L,
                onConfirm = startDownload,
                onCancel = {}
            )
        )
    } else {
        startDownload(suggestedFileName)
    }
}

private fun BrowserViewModel.resolveDownloadedFileUri(row: DownloadEntity): Uri? {
    val app = getApplication<Application>()
    if (row.localPath.startsWith("content://")) {
        return runCatching { Uri.parse(row.localPath) }.getOrNull()
    }
    if (row.managerId >= 0) {
        val dmUri = runCatching { downloadManager?.getUriForDownloadedFile(row.managerId) }.getOrNull()
        if (dmUri != null) return dmUri
    }
    val file = File(row.localPath)
    return if (row.localPath.isNotBlank() && file.exists()) {
        runCatching { FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file) }.getOrNull()
    } else null
}

fun BrowserViewModel.openDownloadedFile(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val lowerName = row.fileName.lowercase()
        val lowerMime = row.mimeType.lowercase()
        val isPdfFile = lowerMime == "application/pdf" || lowerName.endsWith(".pdf")
        val isOfflineWebArchive = lowerMime == "multipart/related" ||
            lowerMime == "text/html" ||
            lowerName.endsWith(".mht") ||
            lowerName.endsWith(".mhtml") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".htm")

        if (isPdfFile || isOfflineWebArchive) {
            val localFile = File(row.localPath)
            val resolvedPath = when {
                row.localPath.isNotBlank() && localFile.exists() -> localFile.absolutePath
                row.localPath.startsWith("content://") -> row.localPath
                row.managerId >= 0 -> runCatching {
                    downloadManager?.getUriForDownloadedFile(row.managerId)?.toString()
                }.getOrNull().orEmpty()
                else -> ""
            }
            if (resolvedPath.isNotBlank()) {
                closeOverlay()
                openInAppDocument(
                    com.bansify.browser.data.InAppDocumentItem(
                        title = row.fileName,
                        localPath = resolvedPath,
                        mimeType = row.mimeType,
                        sourceUrl = row.url
                    )
                )
                return@launch
            }
        }

        val uri = resolveDownloadedFileUri(row)
        if (uri == null) {
            showSnackbar(getString(R.string.snackbar_file_missing))
            return@launch
        }
        val app = getApplication<Application>()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, row.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure { showSnackbar(getString(R.string.snackbar_no_app_for_file)) }
    }
}

fun BrowserViewModel.saveOfflinePageForActiveTab(webViewPool: WebViewPool) {
    val tab = activeTab.value
    if (tab.isNewTab) return
    val currentSettings = settings.value
    if (tab.effectiveEngine(currentSettings) != com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
        webViewPool.saveCurrentPageArchive(
            tabId = tab.id,
            title = tab.title,
            url = tab.url
        )
        return
    }
    // GeckoView offline HTML snapshot fallback
    val targetUrl = tab.url.trim()
    if (!targetUrl.startsWith("http://", ignoreCase = true) &&
        !targetUrl.startsWith("https://", ignoreCase = true)
    ) {
        showSnackbar("Could not save offline page snapshot")
        return
    }
    val allowCookies = !tab.isIncognito && currentSettings.cookiesEnabled
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val app = getApplication<Application>()
            val baseStem = (tab.title.ifBlank { UrlUtils.extractDisplayHost(targetUrl).ifBlank { "page" } })
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('_', '.')
                .take(40)
                .ifBlank { "page" }
            val dir = File(
                app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir,
                "saved_pages"
            )
            if (!dir.exists()) dir.mkdirs()
            var destFile = File(dir, "$baseStem.html")
            var suffix = 1
            while (destFile.exists() && suffix < 1000) {
                destFile = File(dir, "${baseStem}_$suffix.html")
                suffix++
            }
            val conn = (java.net.URL(targetUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                if (allowCookies) {
                    val cookies = runCatching { CookieManager.getInstance().getCookie(targetUrl) }.getOrNull()
                    if (!cookies.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookies)
                    }
                }
            }
            val maxBytes = 10 * 1024 * 1024 // 10 MB ceiling to prevent OOM
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (contentType.isNotBlank() &&
                    !contentType.contains("html") &&
                    !contentType.startsWith("text/") &&
                    !contentType.contains("xml")
                ) {
                    error("Unsupported offline snapshot content type")
                }
                val buf = ByteArray(16 * 1024)
                var total = 0L
                conn.inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > maxBytes) {
                                error("Page exceeds 10 MB offline snapshot limit")
                            }
                            output.write(buf, 0, n)
                        }
                    }
                }
            } catch (t: Throwable) {
                runCatching { destFile.delete() }
                throw t
            } finally {
                conn.disconnect()
            }
            onDownloadRecorded(
                fileName = destFile.name,
                url = targetUrl,
                mimeType = "text/html",
                sizeBytes = destFile.length(),
                localPath = destFile.absolutePath,
                managerId = -1L
            )
        }.onFailure {
            showSnackbar("Could not save offline page snapshot")
        }
    }
}

fun BrowserViewModel.shareDownloadedFile(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val app = getApplication<Application>()
        val uri = resolveDownloadedFileUri(row)
        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = row.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, row.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, row.url)
            }
        }
        runCatching {
            app.startActivity(
                Intent.createChooser(intent, getString(R.string.share))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { showSnackbar(getString(R.string.snackbar_nothing_to_share)) }
    }
}

// --- Overlays & UI States ---

fun BrowserViewModel.openOverlay(overlay: BrowserOverlay) {
    if (overlay is BrowserOverlay.TabSwitcher) {
        val currentId = _activeTabId.value
        val currentTab = _tabs.value.firstOrNull { it.id == currentId }
        if (currentTab != null && !currentTab.isNewTab) {
            if (currentTab.effectiveEngine(settings.value) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(currentId) { bmp ->
                    onThumbnailCaptured(currentId, bmp)
                }
            } else {
                WebViewPool.active?.captureThumbnail(currentId)
            }
        }
    }
    _overlay.value = overlay
}

fun BrowserViewModel.closeOverlay() {
    _overlay.value = BrowserOverlay.None
}

fun BrowserViewModel.navigateSettingsSubScreen(subScreen: SettingsSubScreen) {
    _overlay.value = BrowserOverlay.Settings(subScreen)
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
            SettingsSubScreen.BUG_REPORT -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT)
            }
            SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            SettingsSubScreen.DEV_JS_CONSOLE,
            SettingsSubScreen.DEV_PAGE_SOURCE,
            SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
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

fun BrowserViewModel.showJsDialog(dialog: JsDialogState?) { _jsDialog.value = dialog }

fun BrowserViewModel.showSnackbar(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    _snackbarEvents.tryEmit(SnackbarEvent(message, actionLabel, onAction))
}

// --- Bookmarks, History, Downloads, Shortcuts, Settings & Clear Browsing Data ---

fun BrowserViewModel.toggleBookmarkForActiveTab() {
    val tab = activeTab.value
    if (tab.isNewTab) return
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(tab.url).ifBlank { tab.url.trim() }
        val existing = repository.getBookmarkByUrl(normalizedUrl)
        if (existing != null) {
            repository.deleteBookmark(existing.id)
            syncEngine.recordBookmarkDeleted(existing.url, accountId)
            if (existing.url != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(normalizedUrl, accountId)
            }
            BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
            showSnackbar(getString(R.string.snackbar_bookmark_removed))
        } else {
            val id = repository.addBookmark(tab.title, normalizedUrl)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId)
            val inserted = BookmarkEntity(id = id, title = tab.title, url = normalizedUrl)
            BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(
                message = getString(R.string.snackbar_bookmarked),
                actionLabel = getString(R.string.edit),
                onAction = { _editingBookmark.value = inserted }
            )
        }
    }
}

fun BrowserViewModel.startEditingBookmark(bookmark: BookmarkEntity?) { _editingBookmark.value = bookmark }

fun BrowserViewModel.saveBookmark(id: Long, title: String, url: String, folder: String) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(url).ifBlank { url.trim() }
        if (id == 0L) {
            repository.addBookmark(title, normalizedUrl, folder)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId)
            BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(getString(R.string.snackbar_bookmark_added))
        } else {
            val previous = bookmarks.value.firstOrNull { it.id == id }
            repository.updateBookmark(BookmarkEntity(id = id, title = title, url = normalizedUrl, folder = folder))
            if (previous != null && UrlUtils.normalizeBookmarkUrl(previous.url) != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(previous.url, accountId)
            }
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId)
            showSnackbar(getString(R.string.snackbar_bookmark_updated))
        }
        _editingBookmark.value = null
    }
}

fun BrowserViewModel.deleteBookmark(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val existing = bookmarks.value.firstOrNull { it.id == id }
        repository.deleteBookmark(id)
        if (existing != null) syncEngine.recordBookmarkDeleted(existing.url, accountId)
        BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
        showSnackbar(getString(R.string.snackbar_bookmark_deleted))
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
        if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            com.bansify.browser.browser.gecko.GeckoDownloadHelper.cancelStreamDownload(id)
        }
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
        repository.addShortcut(
            title = title.ifBlank { UrlUtils.extractDisplayHost(normalized) },
            url = normalized,
            accentColor = UrlUtils.colorForDomain(normalized)
        )
        syncEngine.clearPendingShortcutDeletion(normalized, accountId)
        showSnackbar(getString(R.string.snackbar_shortcut_added))
    }
}

fun BrowserViewModel.updateShortcut(shortcut: ShortcutEntity) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val previous = shortcuts.value.firstOrNull { it.id == shortcut.id }
        repository.updateShortcut(shortcut)
        if (previous != null && previous.url.trim().lowercase().trimEnd('/') != shortcut.url.trim().lowercase().trimEnd('/')) {
            syncEngine.recordShortcutDeleted(previous.url, accountId)
        }
        syncEngine.clearPendingShortcutDeletion(shortcut.url, accountId)
        showSnackbar(getString(R.string.snackbar_shortcut_updated))
    }
}

fun BrowserViewModel.deleteShortcut(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val existing = shortcuts.value.firstOrNull { it.id == id }
        repository.deleteShortcut(id)
        if (existing != null) {
            syncEngine.recordShortcutDeleted(existing.url, accountId)
        }
        showSnackbar(getString(R.string.snackbar_shortcut_removed))
    }
}

fun BrowserViewModel.updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
    val previous = settings.value
    val preview = transform(previous)
    if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW && preview.browserEngine != previous.browserEngine) {
        com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(preview.browserEngine)
    }
    if (preview.onboardingCompleted != previous.onboardingCompleted) {
        _onboardingOverride.value = preview.onboardingCompleted
    }
    if (preview.clearDataOnExitEnabled != previous.clearDataOnExitEnabled ||
        preview.clearOnExitHistory != previous.clearOnExitHistory ||
        preview.clearOnExitCookies != previous.clearOnExitCookies ||
        preview.clearOnExitCache != previous.clearOnExitCache ||
        preview.clearOnExitTabs != previous.clearOnExitTabs
    ) {
        com.bansify.browser.browser.ExitDataCleaner.syncWithSettings(getApplication(), preview)
    }
    if (preview.defaultDesktopSite != previous.defaultDesktopSite) {
        _tabs.update { tabs ->
            tabs.map { it.copy(isDesktopSite = preview.defaultDesktopSite) }
        }
        persistNormalTabs()
    }
    viewModelScope.launch { repository.updateSettings(transform) }
}

fun BrowserViewModel.onExitDataCleared(clearHistory: Boolean, clearTabs: Boolean) {
    if (clearHistory) {
        _recentSearches.value = emptyList()
    }
    if (clearTabs) {
        val freshTab = com.bansify.browser.data.BrowserTab(
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(freshTab)
        _activeTabId.value = freshTab.id
        _recentlyClosedTabs.value = emptyList()
    }
}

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
 * Fast, bounded, off-main-thread cookie expiration helper scoped strictly to [hosts].
 * Avoids the O(N^4) Cartesian setCookie explosion on the Main Thread while expiring both
 * host-only and `.domain` cookies across root and optional bounded path prefixes.
 */
private fun clearCookiesForHostsOnIo(
    hosts: Set<String>,
    extraPathsByHost: Map<String, Set<String>> = emptyMap()
) {
    if (hosts.isEmpty()) return
    val cookieManager = CookieManager.getInstance()
    hosts.forEach { rawHost ->
        val host = rawHost.trim().lowercase().trimEnd('.')
        if (host.isBlank()) return@forEach
        val baseDomain = host.removePrefix("www.")
        val targetHosts = buildSet {
            add(host)
            if (baseDomain != host && baseDomain.contains('.')) add(baseDomain)
        }
        val paths = buildSet {
            add("/")
            extraPathsByHost[host]?.take(3)?.forEach { p ->
                if (p.startsWith("/")) add(p)
            }
        }
        val discoveredNames = linkedSetOf<String>()
        for (target in targetHosts) {
            for (path in paths) {
                val raw = runCatching { cookieManager.getCookie("https://$target$path") }.getOrNull().orEmpty()
                if (raw.isNotBlank()) {
                    raw.split(';').forEach { pair ->
                        val name = pair.substringBefore('=', "").trim()
                        if (name.isNotEmpty()) discoveredNames.add(name)
                    }
                }
            }
        }
        if (discoveredNames.isEmpty()) return@forEach
        for (target in targetHosts) {
            val probeUrl = "https://$target/"
            val domainVariants = listOf("", "; Domain=$target", "; Domain=.$target")
            for (name in discoveredNames) {
                for (path in paths) {
                    for (domainPart in domainVariants) {
                        cookieManager.setCookie(
                            probeUrl,
                            "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=$path$domainPart; Secure"
                        )
                        cookieManager.setCookie(
                            probeUrl,
                            "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=$path$domainPart"
                        )
                    }
                }
            }
        }
    }
    runCatching { cookieManager.flush() }
}

/**
 * Bulk clear across sites for the selected [timeRange].
 * When [timeRange] is partial (e.g. Last 15 min / 1 hour / 24 hours / 7 days), cookies and site
 * storage are cleared only for origins/hosts visited during that window rather than wiping every
 * saved login from all time.
 */
fun BrowserViewModel.clearBrowsingData(
    timeRange: TimeRange,
    clearHistory: Boolean,
    clearCookies: Boolean,
    clearCache: Boolean,
    clearSiteData: Boolean,
    closeOpenTabs: Boolean,
    onClearWebViewCache: () -> Unit
) {
    viewModelScope.launch {
        val isAllTime = timeRange == TimeRange.ALL_TIME
        val cutoff = if (isAllTime) 0L else System.currentTimeMillis() - timeRange.durationMillis

        // Collect URLs visited within the selected time window BEFORE deleting history.
        val rangedUrls = if (!isAllTime && (clearCookies || clearSiteData)) {
            val fromHistory = runCatching { repository.getHistoryUrlsSince(cutoff) }.getOrDefault(emptyList())
            val fromRecentTabs = _tabs.value
                .filter { !it.isIncognito && !it.isNewTab && it.lastAccessedAt >= cutoff }
                .map { it.url }
            (fromHistory + fromRecentTabs).distinct()
        } else {
            emptyList()
        }

        if (clearHistory) {
            repository.clearHistory(timeRange)
            _recentSearches.value = emptyList()
        }

        if (isAllTime) {
            if (clearCookies) {
                withContext(Dispatchers.IO) {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                }
            }
            if (clearCache) {
                onClearWebViewCache()
                WebViewPool.active?.clearAllCaches()
            }
            if (clearSiteData) WebStorage.getInstance().deleteAllData()
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW && (clearCookies || clearCache || clearSiteData)) {
                com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                    clearCookies = clearCookies,
                    clearCache = clearCache,
                    clearSiteData = clearSiteData
                )
            }
        } else {
            val hosts = rangedUrls.mapNotNull { runCatching { Uri.parse(it).host?.lowercase() }.getOrNull() }
                .filter { it.isNotBlank() }
                .toSet()
            val origins = rangedUrls.mapNotNull { url ->
                PasswordCrypto.extractOrigin(url).takeIf { it.isNotBlank() }
            }.toSet()

            if (clearCookies && hosts.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    clearCookiesForHostsOnIo(hosts)
                }
            }
            if (clearSiteData && origins.isNotEmpty()) {
                origins.forEach { origin ->
                    runCatching { WebStorage.getInstance().deleteOrigin(origin) }
                }
            }
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW && (clearCookies || clearSiteData) && hosts.isNotEmpty()) {
                hosts.forEach { host ->
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearSiteDataForHost(host)
                }
            }
            if (clearCache) {
                onClearWebViewCache()
                WebViewPool.active?.clearAllCaches()
                if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                        clearCookies = false,
                        clearCache = true,
                        clearSiteData = false
                    )
                }
            }
        }

        if (closeOpenTabs) closeAllTabs(incognitoOnly = false)
        _overlay.value = BrowserOverlay.None
        showSnackbar(getString(R.string.snackbar_cleared_browsing_data))
    }
}

/**
 * Host- and path-scoped cookie & site storage clear for the active tab's site only.
 * Runs off the Main Thread so it never causes UI freezes/ANRs, and never wipes global caches
 * or cookies belonging to other domains.
 */
fun BrowserViewModel.clearSiteDataForActiveSite(onAfterClear: () -> Unit) {
    val activeUrl = activeTab.value.url
    val origin = PasswordCrypto.extractOrigin(activeUrl)
    val parsedUri = runCatching { Uri.parse(activeUrl) }.getOrNull()
    val host = parsedUri?.host?.lowercase().orEmpty()
    val rawPath = parsedUri?.path.orEmpty()
    _showPageInfoSheet.value = false

    viewModelScope.launch {
        if (host.isNotBlank()) {
            val boundedPaths = buildSet {
                add("/")
                val segments = rawPath.split('/').filter { it.isNotEmpty() }.take(3)
                var acc = ""
                for (seg in segments) {
                    acc += "/$seg"
                    add(acc)
                }
            }
            withContext(Dispatchers.IO) {
                clearCookiesForHostsOnIo(
                    hosts = setOf(host),
                    extraPathsByHost = mapOf(host to boundedPaths)
                )
            }
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoRuntimeProvider.clearSiteDataForHost(host)
            }
        }
        if (origin.isNotBlank()) runCatching { WebStorage.getInstance().deleteOrigin(origin) }
        onAfterClear()
        showSnackbar(getString(R.string.snackbar_cookies_site_data_cleared))
    }
}
