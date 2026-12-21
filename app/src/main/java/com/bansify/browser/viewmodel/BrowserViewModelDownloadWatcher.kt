package com.bansify.browser.viewmodel

import android.app.DownloadManager
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface DmPollOutcome {
    data class Missing(val row: DownloadEntity) : DmPollOutcome
    data class Succeeded(val row: DownloadEntity, val bytes: Long, val resolvedUri: String) : DmPollOutcome
    data class Failed(val row: DownloadEntity, val bytes: Long) : DmPollOutcome
    data class Running(val rowId: Long, val progress: Float) : DmPollOutcome
}

internal fun BrowserViewModel.watchDownloads() {
    viewModelScope.launch {
        val finishedStatuses = mutableMapOf<Long, String>()
        val dmTrackedIds = mutableSetOf<Long>()
        val missingTicks = mutableMapOf<Long, Int>()
        repository.activeDownloadsFlow.collectLatest { active ->
            val dmActive = active.filter { it.managerId >= 0L }
            val currentIds = dmActive.map { it.id }.toSet()
            finishedStatuses.keys.retainAll(currentIds)
            missingTicks.keys.retainAll(currentIds)
            if (dmActive.isEmpty()) {
                if (dmTrackedIds.isNotEmpty()) {
                    val staleIds = dmTrackedIds.toSet()
                    dmTrackedIds.clear()
                    _downloadProgress.update { it - staleIds }
                }
                finishedStatuses.clear()
                missingTicks.clear()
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
                val outcomes = withContext(Dispatchers.IO) {
                    buildList<DmPollOutcome> {
                        dmActive.forEach { row ->
                            runCatching {
                                dm.query(DownloadManager.Query().setFilterById(row.managerId)).use { cursor ->
                                    if (cursor == null || !cursor.moveToFirst()) {
                                        add(DmPollOutcome.Missing(row))
                                        return@use
                                    }
                                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                    val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                                    val statusCode = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                                    when (statusCode) {
                                        DownloadManager.STATUS_SUCCESSFUL -> {
                                            val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                                            val localUriFallback = if (localUriIdx >= 0) cursor.getString(localUriIdx).orEmpty() else ""
                                            val resolvedUri = runCatching {
                                                dm.getUriForDownloadedFile(row.managerId)?.toString()
                                            }.getOrNull().orEmpty()
                                                .ifBlank { localUriFallback }
                                                .ifBlank { row.localPath }
                                            add(
                                                DmPollOutcome.Succeeded(
                                                    row = row,
                                                    bytes = if (total > 0) total else done,
                                                    resolvedUri = resolvedUri
                                                )
                                            )
                                        }
                                        DownloadManager.STATUS_FAILED -> {
                                            add(DmPollOutcome.Failed(row = row, bytes = done))
                                        }
                                        else -> {
                                            val p = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0.05f
                                            add(DmPollOutcome.Running(rowId = row.id, progress = p))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val progress = mutableMapOf<Long, Float>()
                val completedNow = mutableSetOf<Long>()
                outcomes.forEach { outcome ->
                    when (outcome) {
                        is DmPollOutcome.Missing -> {
                            val row = outcome.row
                            val misses = (missingTicks[row.id] ?: 0) + 1
                            missingTicks[row.id] = misses
                            if (misses >= 4) {
                                completedNow.add(row.id)
                                if (finishedStatuses[row.id] != "Failed") {
                                    finishedStatuses[row.id] = "Failed"
                                    viewModelScope.launch {
                                        repository.updateDownloadStatus(row.id, "Failed", row.sizeBytes, row.localPath)
                                    }
                                }
                            }
                        }
                        is DmPollOutcome.Succeeded -> {
                            val row = outcome.row
                            missingTicks.remove(row.id)
                            completedNow.add(row.id)
                            if (finishedStatuses[row.id] != "Completed") {
                                finishedStatuses[row.id] = "Completed"
                                BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
                                triggerDownloadSavedChip()
                                viewModelScope.launch {
                                    repository.updateDownloadStatus(
                                        row.id,
                                        "Completed",
                                        outcome.bytes,
                                        outcome.resolvedUri
                                    )
                                    showSnackbar(getString(R.string.snackbar_downloaded_fmt, row.fileName))
                                }
                            }
                        }
                        is DmPollOutcome.Failed -> {
                            val row = outcome.row
                            missingTicks.remove(row.id)
                            completedNow.add(row.id)
                            if (finishedStatuses[row.id] != "Failed") {
                                finishedStatuses[row.id] = "Failed"
                                BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                                viewModelScope.launch {
                                    repository.updateDownloadStatus(row.id, "Failed", outcome.bytes, row.localPath)
                                    showSnackbar(getString(R.string.snackbar_download_failed_fmt, row.fileName))
                                }
                            }
                        }
                        is DmPollOutcome.Running -> {
                            missingTicks.remove(outcome.rowId)
                            progress[outcome.rowId] = outcome.progress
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
