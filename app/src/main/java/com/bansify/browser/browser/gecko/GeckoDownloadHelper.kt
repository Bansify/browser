package com.bansify.browser.browser.gecko

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.CookieManager
import android.webkit.URLUtil
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.WebViewPool
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.mozilla.geckoview.WebResponse

/**
 * Handles GeckoView external responses (`ContentDelegate.onExternalResponse`) safely:
 * - Streams `response.body` directly into Downloads (MediaStore on API 29+, Downloads dir on API <29)
 *   so authenticated GeckoView sessions, POST downloads, one-time signed links, Incognito downloads,
 *   and `blob:` / `data:` downloads all work without leaking normal WebView cookies!
 * - Falls back to `DownloadManager` only when `response.body == null` for public `http(s)` URLs,
 *   omitting normal WebView cookies when `isIncognito == true` and honoring notification settings.
 */
object GeckoDownloadHelper {

    private const val TAG = "GeckoDownloadHelper"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun handleExternalResponse(
        context: Context,
        response: WebResponse,
        isIncognito: Boolean,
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
        ) -> Unit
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
        val suggestedName = WebViewPool.sanitizeDownloadFileName(
            URLUtil.guessFileName(
                url.ifBlank { "download.bin" },
                contentDisposition,
                mimeType
            )
        )

        val bodyStream = response.body
        val executeDownload: (String) -> Unit = { chosenFileName ->
            val safeName = WebViewPool.sanitizeDownloadFileName(chosenFileName)
            if (bodyStream != null) {
                streamBodyToDownloads(
                    context = context.applicationContext,
                    inputStream = bodyStream,
                    fileName = safeName,
                    url = url,
                    mimeType = mimeType,
                    onDownloadRecorded = onDownloadRecorded
                )
            } else {
                enqueueViaDownloadManager(
                    context = context.applicationContext,
                    url = url,
                    fileName = safeName,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    isIncognito = isIncognito,
                    notificationsEnabled = notificationsEnabled,
                    onDownloadRecorded = onDownloadRecorded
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

    private fun streamBodyToDownloads(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        url: String,
        mimeType: String,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit
    ) {
        ioScope.launch {
            var bytesWritten = 0L
            var savedPathOrUri = ""
            try {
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
                        resolver.openOutputStream(uri)?.use { out ->
                            inputStream.use { input ->
                                bytesWritten = input.copyTo(out)
                            }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        savedPathOrUri = uri.toString()
                    }
                }
                if (savedPathOrUri.isBlank()) {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                    if (!dir.exists()) dir.mkdirs()
                    val destFile = File(dir, fileName)
                    FileOutputStream(destFile).use { out ->
                        inputStream.use { input ->
                            bytesWritten = input.copyTo(out)
                        }
                    }
                    savedPathOrUri = destFile.absolutePath
                }
                onDownloadRecorded(
                    fileName,
                    url,
                    mimeType,
                    bytesWritten,
                    savedPathOrUri,
                    -1L
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Failed streaming GeckoView download $fileName", t)
                runCatching { inputStream.close() }
            }
        }
    }

    private fun enqueueViaDownloadManager(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        isIncognito: Boolean,
        notificationsEnabled: Boolean,
        onDownloadRecorded: (String, String, String, Long, String, Long) -> Unit
    ) {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        var managerId = -1L
        runCatching {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                if (!isIncognito) {
                    val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                    if (!cookies.isNullOrBlank()) addRequestHeader("cookie", cookies)
                }
                addRequestHeader("User-Agent", GeckoEngineController.buildGeckoUserAgent(isDesktop = false))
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
        onDownloadRecorded(
            fileName,
            url,
            mimeType,
            contentLength,
            "",
            managerId
        )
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
