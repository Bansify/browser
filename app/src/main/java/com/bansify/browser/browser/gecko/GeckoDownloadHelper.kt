package com.bansify.browser.browser.gecko

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.URLUtil
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.WebResponse

/**
 * Handles GeckoView external responses (`ContentDelegate.onExternalResponse`) safely:
 * - Streams `response.body` directly into Downloads (MediaStore on API 29+, Downloads dir on API <29)
 *   with live chunked progress reporting and cancellation support so authenticated GeckoView sessions,
 *   POST downloads, one-time signed links, Incognito downloads, and `blob:` / `data:` downloads all
 *   work without leaking normal session cookies.
 * - Falls back to `DownloadManager` only when `response.body == null` for public `http(s)` URLs,
 *   keeping Incognito downloads isolated and honoring notification settings.
 */
object GeckoDownloadHelper {

    private const val TAG = "GeckoDownloadHelper"
    private const val STREAM_BUFFER_BYTES = 16 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 150L
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeStreamJobs = ConcurrentHashMap<Long, Job>()
    private val activeStreamInputs = ConcurrentHashMap<Long, InputStream>()

    init {
        com.bansify.browser.browser.StreamDownloadForegroundService.onCancelDownloadHandler = { id ->
            cancelStreamDownload(id)
        }
    }

    fun cancelStreamDownload(downloadId: Long): Boolean {
        val input = activeStreamInputs.remove(downloadId)
        if (input != null) {
            ioScope.launch { runCatching { input.close() } }
        }
        val job = activeStreamJobs.remove(downloadId) ?: return input != null
        job.cancel()
        return true
    }

    fun handleExternalResponse(
        context: Context,
        response: WebResponse,
        isIncognito: Boolean,
        isDesktopSite: Boolean = false,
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
        val contentDisposition = headers["content-disposition"] ?: headers["Content-Disposition"] ?: ""
        val rawMime = headers["content-type"] ?: headers["Content-Type"] ?: ""
        val mimeType = rawMime.substringBefore(';').trim().ifBlank { "application/octet-stream" }
        val contentLength = (headers["content-length"] ?: headers["Content-Length"])
            ?.trim()
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
        val suggestedName = UrlUtils.sanitizeDownloadFileName(
            URLUtil.guessFileName(
                url.ifBlank { "download.bin" },
                contentDisposition,
                mimeType
            )
        )

        val bodyStream = response.body
        val executeDownload: (String) -> Unit = { chosenFileName ->
            val safeName = UrlUtils.sanitizeDownloadFileName(chosenFileName)
            if (bodyStream != null) {
                streamBodyToDownloads(
                    context = context.applicationContext,
                    inputStream = bodyStream,
                    fileName = safeName,
                    url = url,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    notificationsEnabled = notificationsEnabled,
                    onDownloadRecorded = onDownloadRecorded,
                    onStreamStarted = onStreamStarted,
                    onStreamProgress = onStreamProgress,
                    onStreamFinished = onStreamFinished
                )
            } else {
                enqueueViaDownloadManager(
                    context = context.applicationContext,
                    url = url,
                    fileName = safeName,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    isIncognito = isIncognito,
                    isDesktopSite = isDesktopSite,
                    notificationsEnabled = notificationsEnabled,
                    onDownloadRecorded = onDownloadRecorded,
                    onDownloadFailed = onDownloadFailed
                )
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

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists() && index < 10_000) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    private fun computeStreamProgress(bytesWritten: Long, contentLength: Long): Float {
        return if (contentLength > 0L) {
            (bytesWritten.toFloat() / contentLength.toFloat()).coerceIn(0.02f, 0.99f)
        } else {
            // Smoothly advance indeterminate progress so live streaming activity is visible.
            (0.05f + 0.85f * (1f - 1f / (1f + bytesWritten.toFloat() / 512_000f))).coerceIn(0.05f, 0.90f)
        }
    }

    private fun queryMediaStoreDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else null
            }
        }.getOrNull()
    }

    private fun streamBodyToDownloads(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        url: String,
        mimeType: String,
        contentLength: Long,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onStreamStarted: (suspend (String, String, String, Long) -> Long)?,
        onStreamProgress: ((Long, Float) -> Unit)?,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)?
    ) {
        ioScope.launch {
            var downloadRowId = -1L
            var fgsTrackingId = System.currentTimeMillis()
            var bytesWritten = 0L
            var savedPathOrUri = ""
            var finalFileName = fileName
            var pendingMediaStoreUri: Uri? = null
            var fallbackDestFile: File? = null
            val indeterminate = contentLength <= 0L
            var succeeded = false
            var cancelled = false
            try {
                if (onStreamStarted != null) {
                    downloadRowId = runCatching {
                        withContext(Dispatchers.Main) {
                            onStreamStarted(fileName, url, mimeType, contentLength)
                        }
                    }.getOrDefault(-1L)
                    if (downloadRowId > 0L) {
                        fgsTrackingId = downloadRowId
                        coroutineContext[Job]?.let { activeStreamJobs[downloadRowId] = it }
                    }
                }
                activeStreamInputs[fgsTrackingId] = inputStream
                com.bansify.browser.browser.StreamDownloadForegroundService.onDownloadStarted(
                    context = context,
                    downloadId = fgsTrackingId,
                    fileName = fileName,
                    indeterminate = indeterminate
                )

                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                var lastEmitMs = 0L
                var lastNotifMs = 0L

                suspend fun copyWithProgress(out: java.io.OutputStream) {
                    inputStream.use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            out.write(buffer, 0, read)
                            bytesWritten += read
                            val now = System.currentTimeMillis()
                            if (downloadRowId > 0L && onStreamProgress != null &&
                                now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS
                            ) {
                                lastEmitMs = now
                                val progress = computeStreamProgress(bytesWritten, contentLength)
                                onStreamProgress(downloadRowId, progress)
                            }
                            if (now - lastNotifMs >= 450L) {
                                lastNotifMs = now
                                val progress = computeStreamProgress(bytesWritten, contentLength)
                                com.bansify.browser.browser.StreamDownloadForegroundService.onDownloadProgress(
                                    context = context,
                                    downloadId = fgsTrackingId,
                                    fileName = finalFileName,
                                    progress = progress,
                                    indeterminate = indeterminate
                                )
                            }
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        pendingMediaStoreUri = uri
                        val outStream = resolver.openOutputStream(uri)
                            ?: throw java.io.IOException("Failed to open MediaStore output stream")
                        outStream.use { out -> copyWithProgress(out) }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        pendingMediaStoreUri = null
                        finalFileName = queryMediaStoreDisplayName(context, uri) ?: finalFileName
                        savedPathOrUri = uri.toString()
                    }
                }
                if (savedPathOrUri.isBlank()) {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.filesDir, "downloads")
                    if (!dir.exists()) dir.mkdirs()
                    val destFile = resolveUniqueFile(dir, fileName)
                    fallbackDestFile = destFile
                    finalFileName = destFile.name
                    FileOutputStream(destFile).use { out -> copyWithProgress(out) }
                    fallbackDestFile = null
                    savedPathOrUri = destFile.absolutePath
                }

                succeeded = true
                withContext(Dispatchers.Main) {
                    if (downloadRowId > 0L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, true, false, bytesWritten, savedPathOrUri)
                    } else {
                        onDownloadRecorded(
                            finalFileName,
                            url,
                            mimeType,
                            bytesWritten,
                            savedPathOrUri,
                            -1L
                        )
                    }
                }
            } catch (ce: CancellationException) {
                cancelled = true
                runCatching { inputStream.close() }
                pendingMediaStoreUri?.let { orphanUri ->
                    runCatching { context.contentResolver.delete(orphanUri, null, null) }
                }
                fallbackDestFile?.let { partialFile ->
                    runCatching { if (partialFile.exists()) partialFile.delete() }
                }
                if (downloadRowId > 0L && onStreamFinished != null) {
                    withContext(NonCancellable + Dispatchers.Main) {
                        onStreamFinished(downloadRowId, finalFileName, false, true, bytesWritten, "")
                    }
                }
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Failed streaming GeckoView download $fileName", t)
                runCatching { inputStream.close() }
                pendingMediaStoreUri?.let { orphanUri ->
                    runCatching { context.contentResolver.delete(orphanUri, null, null) }
                }
                fallbackDestFile?.let { partialFile ->
                    runCatching { if (partialFile.exists()) partialFile.delete() }
                }
                withContext(NonCancellable + Dispatchers.Main) {
                    if (downloadRowId > 0L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, false, false, bytesWritten, "")
                    } else {
                        runCatching {
                            android.widget.Toast.makeText(
                                context,
                                "Download failed: $fileName",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            } finally {
                activeStreamInputs.remove(fgsTrackingId)
                if (downloadRowId > 0L) {
                    activeStreamJobs.remove(downloadRowId)
                }
                com.bansify.browser.browser.StreamDownloadForegroundService.onDownloadFinished(
                    context = context,
                    downloadId = fgsTrackingId,
                    fileName = finalFileName,
                    success = succeeded,
                    cancelled = cancelled,
                    notificationsEnabled = notificationsEnabled
                )
            }
        }
    }

    private fun enqueueViaDownloadManager(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        @Suppress("UNUSED_PARAMETER") isIncognito: Boolean,
        isDesktopSite: Boolean,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onDownloadFailed: ((String, String, String, Long) -> Unit)?
    ) {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            onDownloadFailed?.invoke(fileName, url, mimeType, contentLength)
            return
        }
        var managerId = -1L
        runCatching {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktopSite))
                setTitle(fileName)
                setDescription("Downloading with Bansify Browser")
                setNotificationVisibility(
                    if (notificationsEnabled) {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    } else {
                        DownloadManager.Request.VISIBILITY_HIDDEN
                    }
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            managerId = dm.enqueue(request)
        }.onFailure { t ->
            Log.w(TAG, "Failed to enqueue GeckoView download for $url", t)
        }
        if (managerId >= 0L) {
            onDownloadRecorded(
                fileName,
                url,
                mimeType,
                contentLength,
                "",
                managerId
            )
        } else {
            if (onDownloadFailed != null) {
                onDownloadFailed(fileName, url, mimeType, contentLength)
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching {
                        android.widget.Toast.makeText(
                            context,
                            "Download failed: $fileName",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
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
