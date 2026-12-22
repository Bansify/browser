package com.bansify.browser.browser.gecko

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.bansify.browser.browser.DownloadFileHelper
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.StreamDownloadForegroundService
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object GeckoDownloadStreamWriter {

    private const val TAG = "GeckoDownloadHelper"
    private const val STREAM_BUFFER_BYTES = 16 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 150L

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeStreamJobs = ConcurrentHashMap<Long, Job>()
    private val activeStreamInputs = ConcurrentHashMap<Long, InputStream>()
    private val fallbackStreamIds = AtomicLong(-1_000_000_000L)

    fun cancelStreamDownload(downloadId: Long): Boolean {
        val input = activeStreamInputs.remove(downloadId)
        if (input != null) {
            ioScope.launch { runCatching { input.close() } }
        }
        val job = activeStreamJobs.remove(downloadId) ?: return input != null
        job.cancel()
        return true
    }

    fun resolveUniqueFile(dir: File, fileName: String): File {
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

    fun streamIncognitoUrlToDownloads(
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
        onStreamStarted: (suspend (String, String, String, Long) -> Long)?,
        onStreamProgress: ((Long, Float) -> Unit)?,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)?
    ) {
        if ((!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)) ||
            (httpsOnly && url.startsWith("http://", ignoreCase = true))
        ) {
            onDownloadFailed?.invoke(fileName, url, mimeType, contentLength)
            return
        }
        ioScope.launch {
            var connection: HttpURLConnection? = null
            var downloadRowId = -1L
            var fgsTrackingId = fallbackStreamIds.decrementAndGet()
            var succeeded = false
            var cancelled = false
            var bytesWritten = 0L
            var finalFileName = fileName
            var activeStreamForCancel: InputStream? = null
            coroutineContext[Job]?.let { activeStreamJobs[fgsTrackingId] = it }

            try {
                val ua = userAgentOverride?.takeIf { it.isNotBlank() }
                    ?: GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktopSite)
                val initialHost = runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
                var currentUrl = url
                var hops = 0
                var conn: HttpURLConnection
                while (true) {
                    coroutineContext.ensureActive()
                    conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        useCaches = false
                        setRequestProperty("User-Agent", ua)
                        if (!referer.isNullOrBlank() && hops == 0) {
                            setRequestProperty("Referer", referer)
                        }
                        if (!cookie.isNullOrBlank()) {
                            val hopHost = runCatching { URI(currentUrl).host.orEmpty().lowercase() }.getOrDefault("")
                            if (hopHost.isNotBlank() && hopHost == initialHost) {
                                setRequestProperty("Cookie", cookie)
                            }
                        }
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        runCatching { conn.disconnect() }
                        if (location.isBlank() || hops >= 5) {
                            throw java.io.IOException("Too many or empty redirects ($code)")
                        }
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        if ((!nextUrl.startsWith("http://", ignoreCase = true) &&
                                !nextUrl.startsWith("https://", ignoreCase = true)) ||
                            (httpsOnly && nextUrl.startsWith("http://", ignoreCase = true))
                        ) {
                            throw java.io.IOException("Unsupported or insecure redirect scheme: $nextUrl")
                        }
                        currentUrl = nextUrl
                        hops++
                        continue
                    }
                    if (code !in 200..299) {
                        runCatching { conn.disconnect() }
                        throw java.io.IOException("HTTP $code downloading incognito resource")
                    }
                    break
                }
                connection = conn
                val resolvedLength = conn.contentLengthLong.takeIf { it > 0L } ?: contentLength
                val resolvedMime = DownloadFileHelper.resolveStorageMimeType(
                    fileName = finalFileName,
                    rawMime = conn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() } ?: mimeType
                )
                val stream = conn.inputStream
                activeStreamForCancel = stream

                if (onStreamStarted != null) {
                    downloadRowId = runCatching {
                        withContext(Dispatchers.Main) {
                            onStreamStarted(finalFileName, url, resolvedMime, resolvedLength)
                        }
                    }.getOrDefault(-1L)
                    if (downloadRowId != -1L && downloadRowId != 0L && downloadRowId != fgsTrackingId) {
                        activeStreamJobs.remove(fgsTrackingId)
                        fgsTrackingId = downloadRowId
                    }
                }
                coroutineContext[Job]?.let { activeStreamJobs[fgsTrackingId] = it }
                activeStreamInputs[fgsTrackingId] = stream
                StreamDownloadForegroundService.onDownloadStarted(
                    context = context,
                    downloadId = fgsTrackingId,
                    fileName = finalFileName,
                    indeterminate = resolvedLength <= 0L
                )

                val result = performStreamWrite(
                    context = context,
                    inputStream = stream,
                    initialFileName = finalFileName,
                    mimeType = resolvedMime,
                    contentLength = resolvedLength,
                    downloadRowId = downloadRowId,
                    fgsTrackingId = fgsTrackingId,
                    onStreamProgress = onStreamProgress
                )
                bytesWritten = result.bytesWritten
                finalFileName = result.finalFileName
                val savedPathOrUri = result.savedPathOrUri
                succeeded = true

                withContext(Dispatchers.Main) {
                    if (downloadRowId != -1L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, true, false, bytesWritten, savedPathOrUri)
                    } else {
                        onDownloadRecorded(finalFileName, url, resolvedMime, bytesWritten, savedPathOrUri, -1L)
                    }
                }
            } catch (ce: CancellationException) {
                cancelled = true
                runCatching { activeStreamForCancel?.close() }
                if (downloadRowId != -1L && onStreamFinished != null) {
                    withContext(NonCancellable + Dispatchers.Main) {
                        onStreamFinished(downloadRowId, finalFileName, false, true, bytesWritten, "")
                    }
                }
                throw ce
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                Log.w(TAG, "Failed isolated incognito download $finalFileName", t)
                runCatching { activeStreamForCancel?.close() }
                withContext(NonCancellable + Dispatchers.Main) {
                    if (downloadRowId != -1L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, false, false, bytesWritten, "")
                    } else if (onDownloadFailed != null) {
                        onDownloadFailed(finalFileName, url, mimeType, bytesWritten)
                    } else {
                        runCatching {
                            android.widget.Toast.makeText(
                                context,
                                "Download failed: $finalFileName",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            } finally {
                activeStreamInputs.remove(fgsTrackingId)
                activeStreamJobs.remove(fgsTrackingId)
                if (downloadRowId != -1L && downloadRowId != fgsTrackingId) {
                    activeStreamJobs.remove(downloadRowId)
                }
                runCatching { connection?.disconnect() }
                StreamDownloadForegroundService.onDownloadFinished(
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

    fun streamBodyToDownloads(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        url: String,
        mimeType: String,
        contentLength: Long,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit,
        onDownloadFailed: ((String, String, String, Long) -> Unit)?,
        onStreamStarted: (suspend (String, String, String, Long) -> Long)?,
        onStreamProgress: ((Long, Float) -> Unit)?,
        onStreamFinished: ((Long, String, Boolean, Boolean, Long, String) -> Unit)?
    ) {
        ioScope.launch {
            var downloadRowId = -1L
            var fgsTrackingId = fallbackStreamIds.decrementAndGet()
            var finalFileName = fileName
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
                    if (downloadRowId != -1L && downloadRowId != 0L) fgsTrackingId = downloadRowId
                }
                coroutineContext[Job]?.let { activeStreamJobs[fgsTrackingId] = it }
                activeStreamInputs[fgsTrackingId] = inputStream
                StreamDownloadForegroundService.onDownloadStarted(
                    context = context,
                    downloadId = fgsTrackingId,
                    fileName = fileName,
                    indeterminate = indeterminate
                )

                val result = performStreamWrite(
                    context = context,
                    inputStream = inputStream,
                    initialFileName = fileName,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    downloadRowId = downloadRowId,
                    fgsTrackingId = fgsTrackingId,
                    onStreamProgress = onStreamProgress
                )
                finalFileName = result.finalFileName
                succeeded = true
                withContext(Dispatchers.Main) {
                    if (downloadRowId != -1L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, true, false, result.bytesWritten, result.savedPathOrUri)
                    } else {
                        onDownloadRecorded(finalFileName, url, mimeType, result.bytesWritten, result.savedPathOrUri, -1L)
                    }
                }
            } catch (ce: CancellationException) {
                cancelled = true
                runCatching { inputStream.close() }
                if (downloadRowId != -1L && onStreamFinished != null) {
                    withContext(NonCancellable + Dispatchers.Main) {
                        onStreamFinished(downloadRowId, finalFileName, false, true, 0L, "")
                    }
                }
                throw ce
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                Log.w(TAG, "Failed streaming GeckoView download $fileName", t)
                runCatching { inputStream.close() }
                withContext(NonCancellable + Dispatchers.Main) {
                    if (downloadRowId != -1L && onStreamFinished != null) {
                        onStreamFinished(downloadRowId, finalFileName, false, false, 0L, "")
                    } else if (onDownloadFailed != null) {
                        onDownloadFailed(finalFileName, url, mimeType, contentLength)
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
                activeStreamJobs.remove(fgsTrackingId)
                if (downloadRowId != -1L && downloadRowId != fgsTrackingId) {
                    activeStreamJobs.remove(downloadRowId)
                }
                StreamDownloadForegroundService.onDownloadFinished(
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

    private data class StreamWriteResult(
        val bytesWritten: Long,
        val finalFileName: String,
        val savedPathOrUri: String
    )

    private suspend fun performStreamWrite(
        context: Context,
        inputStream: InputStream,
        initialFileName: String,
        mimeType: String,
        contentLength: Long,
        downloadRowId: Long,
        fgsTrackingId: Long,
        onStreamProgress: ((Long, Float) -> Unit)?
    ): StreamWriteResult {
        var bytesWritten = 0L
        var savedPathOrUri = ""
        var finalFileName = initialFileName
        var pendingMediaStoreUri: Uri? = null
        var fallbackDestFile: File? = null
        val indeterminate = contentLength <= 0L
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var lastEmitMs = 0L
        var lastNotifMs = 0L

        suspend fun copyWithProgress(out: OutputStream) {
            inputStream.use { input ->
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    out.write(buffer, 0, read)
                    bytesWritten += read
                    val now = System.currentTimeMillis()
                    if (downloadRowId != -1L && onStreamProgress != null &&
                        now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS
                    ) {
                        lastEmitMs = now
                        onStreamProgress(downloadRowId, computeStreamProgress(bytesWritten, contentLength))
                    }
                    if (now - lastNotifMs >= 450L) {
                        lastNotifMs = now
                        StreamDownloadForegroundService.onDownloadProgress(
                            context = context,
                            downloadId = fgsTrackingId,
                            fileName = finalFileName,
                            progress = computeStreamProgress(bytesWritten, contentLength),
                            indeterminate = indeterminate
                        )
                    }
                }
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val storageMime = DownloadFileHelper.resolveStorageMimeType(initialFileName, mimeType)
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, initialFileName)
                    put(MediaStore.Downloads.MIME_TYPE, storageMime)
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
                val destFile = resolveUniqueFile(dir, initialFileName)
                fallbackDestFile = destFile
                finalFileName = destFile.name
                FileOutputStream(destFile).use { out -> copyWithProgress(out) }
                fallbackDestFile = null
                savedPathOrUri = destFile.absolutePath
            }
            return StreamWriteResult(bytesWritten, finalFileName, savedPathOrUri)
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            pendingMediaStoreUri?.let { orphanUri ->
                runCatching { context.contentResolver.delete(orphanUri, null, null) }
            }
            fallbackDestFile?.let { partialFile ->
                runCatching { if (partialFile.exists()) partialFile.delete() }
            }
            throw t
        }
    }

    private fun computeStreamProgress(bytesWritten: Long, contentLength: Long): Float =
        if (contentLength > 0L) {
            (bytesWritten.toFloat() / contentLength.toFloat()).coerceIn(0.02f, 0.99f)
        } else {
            (0.05f + 0.85f * (1f - 1f / (1f + bytesWritten.toFloat() / 512_000f))).coerceIn(0.05f, 0.90f)
        }

    private fun queryMediaStoreDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()
}
