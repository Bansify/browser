package com.bansify.browser.browser.gecko

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import android.webkit.URLUtil
import com.bansify.browser.browser.DownloadFileHelper
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.StreamDownloadForegroundService
import com.bansify.browser.browser.UrlUtils
import org.mozilla.geckoview.WebResponse

/**
 * Handles GeckoView external responses (`ContentDelegate.onExternalResponse`) safely.
 * Streamed HTTP/MediaStore copying lives in [GeckoDownloadStreamWriter].
 */
object GeckoDownloadHelper {

    private const val TAG = "GeckoDownloadHelper"

    init {
        StreamDownloadForegroundService.onCancelDownloadHandler = { id ->
            cancelStreamDownload(id)
        }
    }

    fun cancelStreamDownload(downloadId: Long): Boolean {
        val resumable = GeckoResumableDownloadHelper.cancelDownload(downloadId)
        val streamed = GeckoDownloadStreamWriter.cancelStreamDownload(downloadId)
        return resumable || streamed
    }

    fun pauseStreamDownload(downloadId: Long): Boolean =
        GeckoResumableDownloadHelper.pauseDownload(downloadId)

    fun resumeDownload(
        context: Context,
        downloadId: Long,
        url: String,
        fileName: String,
        mimeType: String,
        existingPartPath: String,
        isDesktopSite: Boolean,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false,
        notificationsEnabled: Boolean = true,
        onProgress: (Long, Float, Long) -> Unit,
        onPaused: (Long, Long, String) -> Unit,
        onCompleted: (Long, String, Long, String) -> Unit,
        onFailed: (Long, Long, String) -> Unit
    ) {
        GeckoResumableDownloadHelper.startOrResume(
            context = context,
            downloadId = downloadId,
            url = url,
            fileName = fileName,
            mimeType = mimeType,
            existingPartPath = existingPartPath,
            isDesktopSite = isDesktopSite,
            userAgentOverride = userAgentOverride,
            httpsOnly = httpsOnly,
            notificationsEnabled = notificationsEnabled,
            onProgress = onProgress,
            onPaused = onPaused,
            onCompleted = onCompleted,
            onFailed = onFailed
        )
    }

    fun handleExternalResponse(
        context: Context,
        response: WebResponse,
        isIncognito: Boolean,
        isDesktopSite: Boolean = false,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false,
        notificationsEnabled: Boolean,
        askBeforeSaving: Boolean,
        onRequestConfirm: ((PendingGeckoDownload) -> Unit)?,
        onDownloadRecorded: (
            fileName: String,
            url: String,
            mimeType: String,
            sizeBytes: Long,
            localPath: String,
            managerId: Long
        ) -> Unit,
        onDownloadFailed: ((
            fileName: String,
            url: String,
            mimeType: String,
            sizeBytes: Long
        ) -> Unit)? = null,
        onStreamStarted: (suspend (fileName: String, url: String, mimeType: String, totalBytes: Long) -> Long)? = null,
        onStreamProgress: ((downloadId: Long, progress: Float) -> Unit)? = null,
        onStreamFinished: ((downloadId: Long, fileName: String, success: Boolean, cancelled: Boolean, sizeBytes: Long, localPath: String) -> Unit)? = null
    ) {
        val url = response.uri.orEmpty()
        val headers = response.headers
        val contentDisposition = headerIgnoreCase(headers, "content-disposition") ?: ""
        val rawMime = headerIgnoreCase(headers, "content-type") ?: ""
        val rawCleanMime = rawMime.substringBefore(';').trim()
        val initialMime = rawCleanMime.ifBlank { "application/octet-stream" }
        val contentLength = headerIgnoreCase(headers, "content-length")
            ?.trim()
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
        val refererHeader = headerIgnoreCase(headers, "referer")?.trim()?.takeIf { it.isNotBlank() }
        val cookieHeader = headerIgnoreCase(headers, "cookie")?.trim()?.takeIf { it.isNotBlank() }
        val suggestedName = UrlUtils.sanitizeDownloadFileName(
            URLUtil.guessFileName(
                url.ifBlank { "download.bin" },
                contentDisposition,
                initialMime
            )
        )
        val mimeType = DownloadFileHelper.resolveStorageMimeType(suggestedName, rawCleanMime)

        val bodyStream = response.body
        val executeDownload: (String) -> Unit = { chosenFileName ->
            val safeName = UrlUtils.sanitizeDownloadFileName(chosenFileName)
            val chosenMime = DownloadFileHelper.resolveStorageMimeType(safeName, rawCleanMime)
            when {
                bodyStream != null -> {
                    GeckoDownloadStreamWriter.streamBodyToDownloads(
                        context = context.applicationContext,
                        inputStream = bodyStream,
                        fileName = safeName,
                        url = url,
                        mimeType = chosenMime,
                        contentLength = contentLength,
                        notificationsEnabled = notificationsEnabled,
                        onDownloadRecorded = onDownloadRecorded,
                        onDownloadFailed = onDownloadFailed,
                        onStreamStarted = onStreamStarted,
                        onStreamProgress = onStreamProgress,
                        onStreamFinished = onStreamFinished
                    )
                }
                isIncognito -> {
                    GeckoDownloadStreamWriter.streamIncognitoUrlToDownloads(
                        context = context.applicationContext,
                        url = url,
                        fileName = safeName,
                        mimeType = chosenMime,
                        contentLength = contentLength,
                        isDesktopSite = isDesktopSite,
                        userAgentOverride = userAgentOverride,
                        httpsOnly = httpsOnly,
                        referer = refererHeader,
                        cookie = cookieHeader,
                        notificationsEnabled = notificationsEnabled,
                        onDownloadRecorded = onDownloadRecorded,
                        onDownloadFailed = onDownloadFailed,
                        onStreamStarted = onStreamStarted,
                        onStreamProgress = onStreamProgress,
                        onStreamFinished = onStreamFinished
                    )
                }
                else -> {
                    enqueueViaDownloadManager(
                        context = context.applicationContext,
                        url = url,
                        fileName = safeName,
                        mimeType = chosenMime,
                        contentLength = contentLength,
                        isDesktopSite = isDesktopSite,
                        userAgentOverride = userAgentOverride,
                        httpsOnly = httpsOnly,
                        referer = refererHeader,
                        cookie = cookieHeader,
                        notificationsEnabled = notificationsEnabled,
                        onDownloadRecorded = onDownloadRecorded,
                        onDownloadFailed = onDownloadFailed,
                        onStreamStarted = onStreamStarted,
                        onStreamProgress = onStreamProgress,
                        onStreamFinished = onStreamFinished
                    )
                }
            }
        }

        if (askBeforeSaving && onRequestConfirm != null) {
            onRequestConfirm(
                PendingGeckoDownload(
                    suggestedFileName = suggestedName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = contentLength,
                    onConfirm = { finalName -> executeDownload(finalName) },
                    onCancel = { runCatching { bodyStream?.close() } }
                )
            )
        } else {
            executeDownload(suggestedName)
        }
    }

    fun resolveUniquePublicDownloadName(fileName: String): String {
        val safeName = UrlUtils.sanitizeDownloadFileName(fileName)
        @Suppress("DEPRECATION")
        val publicDir = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }.getOrNull() ?: return safeName
        return GeckoDownloadStreamWriter.resolveUniqueFile(publicDir, safeName).name
    }

    private fun headerIgnoreCase(headers: Map<String, String>, key: String): String? {
        headers[key]?.let { return it }
        return headers.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
    }

    fun enqueueIncognitoDirectDownload(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        isDesktopSite: Boolean = false,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onDownloadFailed: ((String, String, String, Long) -> Unit)? = null,
        onStreamStarted: (suspend (String, String, String, Long) -> Long)? = null,
        onStreamProgress: ((Long, Float) -> Unit)? = null,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)? = null
    ) {
        val safeName = UrlUtils.sanitizeDownloadFileName(fileName)
        GeckoDownloadStreamWriter.streamIncognitoUrlToDownloads(
            context = context.applicationContext,
            url = url,
            fileName = safeName,
            mimeType = DownloadFileHelper.resolveStorageMimeType(safeName, mimeType),
            contentLength = 0L,
            isDesktopSite = isDesktopSite,
            userAgentOverride = userAgentOverride,
            httpsOnly = httpsOnly,
            referer = null,
            cookie = null,
            notificationsEnabled = notificationsEnabled,
            onDownloadRecorded = onDownloadRecorded,
            onDownloadFailed = onDownloadFailed,
            onStreamStarted = onStreamStarted,
            onStreamProgress = onStreamProgress,
            onStreamFinished = onStreamFinished
        )
    }

    fun enqueueDirectStreamDownload(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        isDesktopSite: Boolean = false,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false,
        referer: String? = null,
        cookie: String? = null,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onDownloadFailed: ((String, String, String, Long) -> Unit)? = null,
        onStreamStarted: (suspend (String, String, String, Long) -> Long)? = null,
        onStreamProgress: ((Long, Float) -> Unit)? = null,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)? = null
    ) {
        val safeName = UrlUtils.sanitizeDownloadFileName(fileName)
        GeckoDownloadStreamWriter.streamIncognitoUrlToDownloads(
            context = context.applicationContext,
            url = url,
            fileName = safeName,
            mimeType = DownloadFileHelper.resolveStorageMimeType(safeName, mimeType),
            contentLength = 0L,
            isDesktopSite = isDesktopSite,
            userAgentOverride = userAgentOverride,
            httpsOnly = httpsOnly,
            referer = referer,
            cookie = cookie,
            notificationsEnabled = notificationsEnabled,
            onDownloadRecorded = onDownloadRecorded,
            onDownloadFailed = onDownloadFailed,
            onStreamStarted = onStreamStarted,
            onStreamProgress = onStreamProgress,
            onStreamFinished = onStreamFinished
        )
    }

    private fun enqueueViaDownloadManager(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        isDesktopSite: Boolean,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false,
        referer: String?,
        cookie: String?,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onDownloadFailed: ((String, String, String, Long) -> Unit)?,
        onStreamStarted: (suspend (String, String, String, Long) -> Long)? = null,
        onStreamProgress: ((Long, Float) -> Unit)? = null,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)? = null
    ) {
        if ((!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)) ||
            (httpsOnly && url.startsWith("http://", ignoreCase = true))
        ) {
            onDownloadFailed?.invoke(fileName, url, mimeType, contentLength)
            return
        }
        val uniqueName = resolveUniquePublicDownloadName(fileName)
        val storageMime = DownloadFileHelper.resolveStorageMimeType(uniqueName, mimeType)
        var managerId = -1L
        runCatching {
            val ua = userAgentOverride?.takeIf { it.isNotBlank() }
                ?: GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktopSite)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(storageMime)
                addRequestHeader("User-Agent", ua)
                if (!referer.isNullOrBlank()) addRequestHeader("Referer", referer)
                if (!cookie.isNullOrBlank()) addRequestHeader("Cookie", cookie)
                setTitle(uniqueName)
                setDescription("Downloading with Bansify Browser")
                setNotificationVisibility(
                    if (notificationsEnabled) {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    } else {
                        DownloadManager.Request.VISIBILITY_HIDDEN
                    }
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uniqueName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            managerId = dm.enqueue(request)
        }.onFailure { t ->
            Log.w(TAG, "Failed to enqueue GeckoView download for $url", t)
        }
        if (managerId >= 0L) {
            onDownloadRecorded(uniqueName, url, storageMime, contentLength, "", managerId)
        } else {
            GeckoDownloadStreamWriter.streamIncognitoUrlToDownloads(
                context = context,
                url = url,
                fileName = uniqueName,
                mimeType = storageMime,
                contentLength = contentLength,
                isDesktopSite = isDesktopSite,
                userAgentOverride = userAgentOverride,
                httpsOnly = httpsOnly,
                referer = referer,
                cookie = cookie,
                notificationsEnabled = notificationsEnabled,
                onDownloadRecorded = onDownloadRecorded,
                onDownloadFailed = onDownloadFailed,
                onStreamStarted = onStreamStarted,
                onStreamProgress = onStreamProgress,
                onStreamFinished = onStreamFinished
            )
        }
    }
}

data class PendingGeckoDownload(
    val suggestedFileName: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long,
    val onConfirm: (String) -> Unit,
    val onCancel: () -> Unit
)
