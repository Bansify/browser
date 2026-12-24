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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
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

/**
 * Supports HTTP Range pause/resume downloads into a local `.part` file and promotes the
 * completed file into MediaStore Downloads on Android 10+ (or app downloads dir below API 29).
 */
internal object GeckoResumableDownloadHelper {

    private const val TAG = "GeckoResumableDownload"
    private const val BUFFER_BYTES = 16 * 1024
    private const val PROGRESS_INTERVAL_MS = 150L
    private const val MAX_REDIRECTS = 5

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeInputs = ConcurrentHashMap<Long, InputStream>()
    private val pauseRequested = ConcurrentHashMap.newKeySet<Long>()

    fun pauseDownload(downloadId: Long): Boolean {
        val job = activeJobs[downloadId] ?: return false
        pauseRequested.add(downloadId)
        activeInputs.remove(downloadId)?.let { input ->
            ioScope.launch { runCatching { input.close() } }
        }
        job.cancel()
        return true
    }

    fun cancelDownload(downloadId: Long, partPath: String? = null): Boolean {
        pauseRequested.remove(downloadId)
        val input = activeInputs.remove(downloadId)
        if (input != null) {
            ioScope.launch { runCatching { input.close() } }
        }
        val job = activeJobs.remove(downloadId)
        job?.cancel()
        if (!partPath.isNullOrBlank() && partPath.endsWith(".part")) {
            ioScope.launch { runCatching { File(partPath).delete() } }
        }
        return job != null || input != null
    }

    fun resolvePartialFile(context: Context, downloadId: Long, fileName: String): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val partDir = File(baseDir, "partial")
        if (!partDir.exists()) partDir.mkdirs()
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48).ifBlank { "file" }
        return File(partDir, "${downloadId}_${safeName}.part")
    }

    fun parseTotalSizeFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return 0L
        val totalPart = header.substringAfter('/', missingDelimiterValue = "").trim()
        return totalPart.toLongOrNull()?.takeIf { it > 0L } ?: 0L
    }

    fun startOrResume(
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
        if ((!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)) ||
            (httpsOnly && url.startsWith("http://", ignoreCase = true))
        ) {
            onFailed(downloadId, 0L, existingPartPath)
            return
        }
        pauseRequested.remove(downloadId)
        activeJobs.remove(downloadId)?.cancel()

        val partFile = if (existingPartPath.endsWith(".part") && File(existingPartPath).exists()) {
            File(existingPartPath)
        } else {
            resolvePartialFile(context, downloadId, fileName)
        }

        val job = ioScope.launch {
            var conn: HttpURLConnection? = null
            var bytesWritten = if (partFile.exists()) partFile.length() else 0L
            var totalBytes = 0L
            var completed = false
            var cancelled = false
            var wasPaused = false
            try {
                val ua = userAgentOverride?.takeIf { it.isNotBlank() }
                    ?: GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktopSite)
                var currentUrl = url
                var hops = 0
                var resumeOffset = bytesWritten
                var responseCode: Int

                while (true) {
                    coroutineContext.ensureActive()
                    conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        useCaches = false
                        setRequestProperty("User-Agent", ua)
                        if (resumeOffset > 0L) {
                            setRequestProperty("Range", "bytes=$resumeOffset-")
                        }
                    }
                    responseCode = conn.responseCode
                    if (responseCode in 300..399) {
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        runCatching { conn?.disconnect() }
                        if (location.isBlank() || hops >= MAX_REDIRECTS) {
                            throw java.io.IOException("Too many redirects ($responseCode)")
                        }
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        if ((!nextUrl.startsWith("http://", ignoreCase = true) &&
                                !nextUrl.startsWith("https://", ignoreCase = true)) ||
                            (httpsOnly && nextUrl.startsWith("http://", ignoreCase = true))
                        ) {
                            throw java.io.IOException("Unsupported or insecure redirect")
                        }
                        currentUrl = nextUrl
                        hops++
                        continue
                    }
                    break
                }

                if (responseCode == 416 && partFile.exists() && partFile.length() > 0L) {
                    // Range already satisfied — promote local partial file directly
                    val saved = promoteToDownloads(context, partFile, fileName, mimeType)
                    completed = true
                    withContext(Dispatchers.Main) {
                        onCompleted(downloadId, saved.first, saved.second, saved.third)
                    }
                    return@launch
                }

                if (responseCode !in listOf(200, 206)) {
                    throw java.io.IOException("HTTP $responseCode")
                }

                val appendMode = responseCode == 206 && resumeOffset > 0L
                if (!appendMode) {
                    bytesWritten = 0L
                    if (partFile.exists()) runCatching { partFile.delete() }
                }
                val contentRangeTotal = parseTotalSizeFromContentRange(conn?.getHeaderField("Content-Range"))
                val reportedLen = conn?.contentLengthLong?.takeIf { it > 0L } ?: 0L
                totalBytes = when {
                    contentRangeTotal > 0L -> contentRangeTotal
                    appendMode && reportedLen > 0L -> resumeOffset + reportedLen
                    else -> reportedLen
                }

                StreamDownloadForegroundService.onDownloadStarted(
                    context = context,
                    downloadId = downloadId,
                    fileName = fileName,
                    indeterminate = totalBytes <= 0L
                )

                val input = conn!!.inputStream
                activeInputs[downloadId] = input
                val buffer = ByteArray(BUFFER_BYTES)
                var lastEmit = 0L
                var lastNotif = 0L

                input.use { inStream ->
                    FileOutputStream(partFile, appendMode).use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            if (pauseRequested.contains(downloadId)) {
                                throw CancellationException("Download paused by user")
                            }
                            val read = inStream.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            out.write(buffer, 0, read)
                            bytesWritten += read
                            val now = System.currentTimeMillis()
                            val progress = computeProgress(bytesWritten, totalBytes)
                            if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                                lastEmit = now
                                withContext(Dispatchers.Main) {
                                    onProgress(downloadId, progress, bytesWritten)
                                }
                            }
                            if (now - lastNotif >= 450L) {
                                lastNotif = now
                                StreamDownloadForegroundService.onDownloadProgress(
                                    context = context,
                                    downloadId = downloadId,
                                    fileName = fileName,
                                    progress = progress,
                                    indeterminate = totalBytes <= 0L
                                )
                            }
                        }
                        out.flush()
                    }
                }

                val saved = promoteToDownloads(context, partFile, fileName, mimeType)
                completed = true
                withContext(Dispatchers.Main) {
                    onCompleted(downloadId, saved.first, saved.second, saved.third)
                }
            } catch (ce: CancellationException) {
                cancelled = true
                wasPaused = pauseRequested.remove(downloadId)
                if (wasPaused) {
                    val savedBytes = if (partFile.exists()) partFile.length() else bytesWritten
                    withContext(NonCancellable + Dispatchers.Main) {
                        onPaused(downloadId, savedBytes, partFile.absolutePath)
                    }
                } else {
                    runCatching { partFile.delete() }
                }
                throw ce
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                if (pauseRequested.remove(downloadId)) {
                    cancelled = true
                    wasPaused = true
                    val savedBytes = if (partFile.exists()) partFile.length() else bytesWritten
                    withContext(NonCancellable + Dispatchers.Main) {
                        onPaused(downloadId, savedBytes, partFile.absolutePath)
                    }
                } else {
                    Log.w(TAG, "Resumable download failed for $fileName", t)
                    val savedBytes = if (partFile.exists()) partFile.length() else bytesWritten
                    withContext(NonCancellable + Dispatchers.Main) {
                        onFailed(downloadId, savedBytes, if (partFile.exists()) partFile.absolutePath else "")
                    }
                }
            } finally {
                activeInputs.remove(downloadId)
                activeJobs.remove(downloadId)
                pauseRequested.remove(downloadId)
                runCatching { conn?.disconnect() }
                StreamDownloadForegroundService.onDownloadFinished(
                    context = context,
                    downloadId = downloadId,
                    fileName = fileName,
                    success = completed,
                    cancelled = cancelled || wasPaused,
                    notificationsEnabled = notificationsEnabled && !wasPaused
                )
            }
        }
        activeJobs[downloadId] = job
    }

    private fun promoteToDownloads(
        context: Context,
        partFile: File,
        fileName: String,
        mimeType: String
    ): Triple<String, Long, String> {
        val totalSize = partFile.length()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val storageMime = DownloadFileHelper.resolveStorageMimeType(fileName, mimeType)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, storageMime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri: Uri? = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(partFile).use { input -> input.copyTo(out, BUFFER_BYTES) }
                    } ?: throw java.io.IOException("Could not open MediaStore stream")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    runCatching { partFile.delete() }
                    return Triple(fileName, totalSize, uri.toString())
                } catch (t: Throwable) {
                    if (t is VirtualMachineError) throw t
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            }
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        val dest = GeckoDownloadStreamWriter.resolveUniqueFile(dir, fileName)
        if (!partFile.renameTo(dest)) {
            FileInputStream(partFile).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out, BUFFER_BYTES) }
            }
            runCatching { partFile.delete() }
        }
        return Triple(dest.name, dest.length(), dest.absolutePath)
    }

    private fun computeProgress(bytesWritten: Long, totalBytes: Long): Float =
        if (totalBytes > 0L) {
            (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.99f)
        } else {
            (0.05f + 0.85f * (1f - 1f / (1f + bytesWritten.toFloat() / 512_000f))).coerceIn(0.05f, 0.90f)
        }
}
