package com.bansify.browser.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoDownloadHelper
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Downloads: enqueue, callbacks, cancel, retry ------------------------

private val incognitoStreamDownloadIds = java.util.concurrent.atomic.AtomicLong(-10_000L)

fun BrowserViewModel.onDownloadRecorded(
    fileName: String,
    url: String,
    mimeType: String,
    sizeBytes: Long,
    localPath: String,
    managerId: Long = -1L,
    isIncognito: Boolean = false
) {
    if (managerId < 0L && localPath.isBlank()) {
        onDownloadFailed(fileName, url, mimeType, sizeBytes, isIncognito = isIncognito)
        return
    }
    viewModelScope.launch {
        if (isIncognito) {
            BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(getString(R.string.snackbar_saved_fmt, fileName))
            return@launch
        }
        val status = if (managerId >= 0L) "Downloading" else "Completed"
        val rowId = repository.insertDownload(
            DownloadEntity(
                fileName = fileName,
                url = url,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                status = status,
                localPath = localPath,
                managerId = managerId
            )
        )
        if (managerId >= 0L) {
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

fun BrowserViewModel.onDownloadFailed(
    fileName: String,
    url: String,
    mimeType: String,
    sizeBytes: Long,
    isIncognito: Boolean = false
) {
    viewModelScope.launch {
        if (!isIncognito) {
            repository.insertDownload(
                DownloadEntity(
                    fileName = fileName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                    status = "Failed",
                    localPath = "",
                    managerId = -1L
                )
            )
        }
        BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
        showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
    }
}

suspend fun BrowserViewModel.onStreamDownloadStarted(
    fileName: String,
    url: String,
    mimeType: String,
    totalBytes: Long,
    isIncognito: Boolean = false
): Long {
    if (isIncognito) {
        val ephemeralId = incognitoStreamDownloadIds.decrementAndGet()
        BansifyFeedback.event(SoundEvent.DOWNLOAD_START)
        _downloadProgress.update { it + (ephemeralId to 0.02f) }
        showSnackbar(getString(R.string.snackbar_downloading_fmt, fileName))
        return ephemeralId
    }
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
    localPath: String,
    isIncognito: Boolean = false
) {
    _downloadProgress.update { it - downloadId }
    if (cancelled) return
    val privateDownload = isIncognito || downloadId <= -10_000L
    viewModelScope.launch {
        if (privateDownload) {
            if (success) {
                BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
                triggerDownloadSavedChip()
                showSnackbar(getString(R.string.snackbar_saved_fmt, fileName))
            } else {
                BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
            }
            return@launch
        }
        if (success) {
            repository.updateDownloadCompleted(downloadId, fileName, "Completed", sizeBytes, localPath)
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

fun BrowserViewModel.cancelDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id)
        GeckoDownloadHelper.cancelStreamDownload(id)
        if (row != null) {
            if (row.localPath.endsWith(".part")) {
                runCatching { java.io.File(row.localPath).delete() }
            }
            if (row.managerId >= 0) runCatching { downloadManager?.remove(row.managerId) }
        }
        repository.deleteDownload(id)
        _downloadProgress.update { it - id }
        showSnackbar(getString(R.string.snackbar_download_cancelled))
    }
}

fun BrowserViewModel.pauseDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        if (row.status != "Downloading") return@launch
        val pausedResumable = GeckoDownloadHelper.pauseStreamDownload(id)
        if (!pausedResumable) {
            if (row.managerId >= 0L) {
                runCatching { downloadManager?.remove(row.managerId) }
            } else {
                GeckoDownloadHelper.cancelStreamDownload(id)
            }
            repository.updateDownloadStatus(id, "Paused", row.sizeBytes, row.localPath)
        }
        showSnackbar(getString(R.string.snackbar_download_paused))
    }
}

fun BrowserViewModel.resumeDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val currentSettings = settings.value
        if ((!row.url.startsWith("http://", ignoreCase = true) &&
                !row.url.startsWith("https://", ignoreCase = true)) ||
            (currentSettings.geckoHttpsOnlyMode && row.url.startsWith("http://", ignoreCase = true))
        ) {
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
            return@launch
        }
        val tab = activeTab.value
        val userAgent = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
        repository.updateDownloadManagerId(row.id, -2L, "Downloading")
        _downloadProgress.update { it + (row.id to (_downloadProgress.value[row.id] ?: 0.04f)) }
        GeckoDownloadHelper.resumeDownload(
            context = getApplication(),
            downloadId = row.id,
            url = row.url,
            fileName = row.fileName,
            mimeType = row.mimeType.ifBlank { "application/octet-stream" },
            existingPartPath = row.localPath,
            isDesktopSite = tab.isDesktopSite,
            userAgentOverride = userAgent,
            httpsOnly = currentSettings.geckoHttpsOnlyMode,
            notificationsEnabled = currentSettings.downloadNotificationsEnabled,
            onProgress = { dlId, progress, _ ->
                onStreamDownloadProgress(dlId, progress)
            },
            onPaused = { dlId, bytes, partPath ->
                viewModelScope.launch {
                    repository.updateDownloadStatus(dlId, "Paused", bytes, partPath)
                }
            },
            onCompleted = { dlId, finalName, bytes, savedPath ->
                onStreamDownloadFinished(dlId, finalName, true, false, bytes, savedPath, isIncognito = false)
            },
            onFailed = { dlId, bytes, partPath ->
                viewModelScope.launch {
                    repository.updateDownloadStatus(dlId, "Failed", bytes, partPath)
                }
                _downloadProgress.update { it - dlId }
                BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                showSnackbar(getString(R.string.snackbar_download_failed_fmt, row.fileName))
            }
        )
    }
}

fun BrowserViewModel.retryDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val currentSettings = settings.value
        if ((!row.url.startsWith("http://", ignoreCase = true) &&
                !row.url.startsWith("https://", ignoreCase = true)) ||
            (currentSettings.geckoHttpsOnlyMode && row.url.startsWith("http://", ignoreCase = true))
        ) {
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
            return@launch
        }
        val uniqueFileName = GeckoDownloadHelper
            .resolveUniquePublicDownloadName(row.fileName)
        val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
        } else {
            DownloadManager.Request.VISIBILITY_HIDDEN
        }
        val tab = activeTab.value
        val userAgent = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
        val newId = runCatching {
            downloadManager?.enqueue(
                DownloadManager.Request(Uri.parse(row.url)).apply {
                    setMimeType(row.mimeType.ifBlank { "application/octet-stream" })
                    addRequestHeader("User-Agent", userAgent)
                    setTitle(uniqueFileName)
                    setDescription(getString(R.string.download_manager_description))
                    setNotificationVisibility(notifyVisibility)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uniqueFileName)
                }
            )
        }.getOrNull()
        if (newId != null && newId >= 0L) {
            repository.updateDownloadManagerId(id, newId, "Downloading")
            _downloadProgress.update { it + (id to 0.02f) }
            showSnackbar(getString(R.string.snackbar_retrying_fmt, uniqueFileName))
        } else {
            GeckoDownloadHelper.enqueueDirectStreamDownload(
                context = getApplication(),
                url = row.url,
                fileName = uniqueFileName,
                mimeType = row.mimeType.ifBlank { "application/octet-stream" },
                isDesktopSite = tab.isDesktopSite,
                userAgentOverride = userAgent,
                httpsOnly = currentSettings.geckoHttpsOnlyMode,
                notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                onDownloadRecorded = { name, _, _, size, path, _ ->
                    onStreamDownloadFinished(row.id, name, true, false, size, path, isIncognito = false)
                },
                onDownloadFailed = { name, _, _, _ ->
                    viewModelScope.launch {
                        repository.updateDownloadStatus(row.id, "Failed", row.sizeBytes, row.localPath)
                    }
                    _downloadProgress.update { it - row.id }
                    BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                    showSnackbar(getString(R.string.snackbar_download_failed_fmt, name))
                },
                onStreamStarted = { name, _, _, _ ->
                    repository.updateDownloadManagerId(row.id, -2L, "Downloading")
                    BansifyFeedback.event(SoundEvent.DOWNLOAD_START)
                    _downloadProgress.update { it + (row.id to 0.02f) }
                    showSnackbar(getString(R.string.snackbar_retrying_fmt, name))
                    row.id
                },
                onStreamProgress = { dlId, progress ->
                    onStreamDownloadProgress(dlId, progress)
                },
                onStreamFinished = { dlId, name, success, cancelled, size, path ->
                    onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = false)
                }
            )
        }
    }
}

fun BrowserViewModel.enqueueDirectDownload(
    url: String,
    suggestedFileName: String,
    mimeType: String = "application/octet-stream",
    isIncognito: Boolean = false
) {
    val currentSettings = settings.value
    if ((!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)) ||
        (currentSettings.geckoHttpsOnlyMode && url.startsWith("http://", ignoreCase = true))
    ) {
        showSnackbar(getString(R.string.snackbar_download_restart_failed))
        return
    }
    val tab = activeTab.value
    val effectiveUa = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
    val startDownload: (String) -> Unit = { chosenName ->
        val safeFileName = UrlUtils.sanitizeDownloadFileName(chosenName)
        if (isIncognito) {
            GeckoDownloadHelper.enqueueIncognitoDirectDownload(
                context = getApplication(),
                url = url,
                fileName = safeFileName,
                mimeType = mimeType,
                isDesktopSite = tab.isDesktopSite,
                userAgentOverride = effectiveUa,
                httpsOnly = currentSettings.geckoHttpsOnlyMode,
                notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                onDownloadRecorded = { name, dlUrl, dlMime, size, path, managerId ->
                    onDownloadRecorded(
                        fileName = name,
                        url = dlUrl,
                        mimeType = dlMime,
                        sizeBytes = size,
                        localPath = path,
                        managerId = managerId,
                        isIncognito = true
                    )
                },
                onDownloadFailed = { name, dlUrl, dlMime, size ->
                    onDownloadFailed(name, dlUrl, dlMime, size, isIncognito = true)
                },
                onStreamStarted = { name, dlUrl, dlMime, total ->
                    onStreamDownloadStarted(name, dlUrl, dlMime, total, isIncognito = true)
                },
                onStreamProgress = { dlId, progress ->
                    onStreamDownloadProgress(dlId, progress)
                },
                onStreamFinished = { dlId, name, success, cancelled, size, path ->
                    onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = true)
                }
            )
        } else {
            val uniqueFileName = GeckoDownloadHelper
                .resolveUniquePublicDownloadName(safeFileName)
            val dm = downloadManager
            val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            } else {
                DownloadManager.Request.VISIBILITY_HIDDEN
            }
            val managerId = runCatching {
                dm?.enqueue(
                    DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(mimeType.ifBlank { "application/octet-stream" })
                        addRequestHeader("User-Agent", effectiveUa)
                        setTitle(uniqueFileName)
                        setDescription(getString(R.string.download_manager_description))
                        setNotificationVisibility(notifyVisibility)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uniqueFileName)
                    }
                ) ?: -1L
            }.getOrDefault(-1L)
            if (managerId < 0L) {
                GeckoDownloadHelper.enqueueDirectStreamDownload(
                    context = getApplication(),
                    url = url,
                    fileName = uniqueFileName,
                    mimeType = mimeType,
                    isDesktopSite = tab.isDesktopSite,
                    userAgentOverride = effectiveUa,
                    httpsOnly = currentSettings.geckoHttpsOnlyMode,
                    notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                    onDownloadRecorded = { name, dlUrl, dlMime, size, path, dlManagerId ->
                        onDownloadRecorded(
                            fileName = name,
                            url = dlUrl,
                            mimeType = dlMime,
                            sizeBytes = size,
                            localPath = path,
                            managerId = dlManagerId,
                            isIncognito = false
                        )
                    },
                    onDownloadFailed = { name, dlUrl, dlMime, size ->
                        onDownloadFailed(name, dlUrl, dlMime, size, isIncognito = false)
                    },
                    onStreamStarted = { name, dlUrl, dlMime, total ->
                        onStreamDownloadStarted(name, dlUrl, dlMime, total, isIncognito = false)
                    },
                    onStreamProgress = { dlId, progress ->
                        onStreamDownloadProgress(dlId, progress)
                    },
                    onStreamFinished = { dlId, name, success, cancelled, size, path ->
                        onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = false)
                    }
                )
            } else {
                onDownloadRecorded(
                    fileName = uniqueFileName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = 0L,
                    localPath = "",
                    managerId = managerId,
                    isIncognito = false
                )
            }
        }
    }

    if (currentSettings.askWhereToSaveDownloads) {
        requestDownloadConfirmation(
            PendingDownloadConfirmRequest(
                suggestedFileName = UrlUtils.sanitizeDownloadFileName(suggestedFileName),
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
