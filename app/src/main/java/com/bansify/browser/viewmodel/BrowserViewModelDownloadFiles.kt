package com.bansify.browser.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.DownloadEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun BrowserViewModel.resolveDownloadedFileUri(row: DownloadEntity): Uri? =
    com.bansify.browser.browser.DownloadFileHelper.resolveReadableDownload(
        context = getApplication(),
        downloadManager = downloadManager,
        row = row
    )?.uri

fun BrowserViewModel.openDownloadedFile(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val app = getApplication<Application>()
        val resolved = withContext(Dispatchers.IO) {
            com.bansify.browser.browser.DownloadFileHelper.resolveReadableDownload(
                context = app,
                downloadManager = downloadManager,
                row = row
            )
        }
        if (resolved == null) {
            showSnackbar(getString(R.string.snackbar_file_missing))
            return@launch
        }

        if (resolved.localPath.isNotBlank() && resolved.localPath != row.localPath) {
            withContext(Dispatchers.IO) {
                repository.updateDownloadStatus(
                    id = row.id,
                    status = "Completed",
                    sizeBytes = if (resolved.sizeBytes > 0L) resolved.sizeBytes else row.sizeBytes,
                    localPath = resolved.localPath
                )
            }
        }

        val effectiveMime = com.bansify.browser.browser.DownloadFileHelper.resolveEffectiveMimeType(
            fileName = row.fileName,
            rawMime = resolved.mediaType.ifBlank { row.mimeType }
        )
        val lowerName = row.fileName.lowercase()
        val isPdfFile = effectiveMime == "application/pdf" || lowerName.endsWith(".pdf")
        val isOfflineWebArchive = effectiveMime == "multipart/related" ||
            effectiveMime == "text/html" ||
            lowerName.endsWith(".mht") ||
            lowerName.endsWith(".mhtml") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".htm")

        if (isPdfFile || isOfflineWebArchive) {
            closeOverlay()
            openInAppDocument(
                com.bansify.browser.data.InAppDocumentItem(
                    title = row.fileName,
                    localPath = resolved.localPath,
                    mimeType = if (effectiveMime == "*/*") {
                        if (isPdfFile) "application/pdf" else "text/html"
                    } else {
                        effectiveMime
                    },
                    sourceUrl = row.url
                )
            )
            return@launch
        }

        val looksLikeMedia = effectiveMime.startsWith("video/") || effectiveMime.startsWith("audio/")
        if (looksLikeMedia) {
            val isHtmlWrapper = withContext(Dispatchers.IO) {
                com.bansify.browser.browser.DownloadFileHelper.isHtmlWrapperContent(app, resolved.uri)
            }
            if (isHtmlWrapper) {
                showSnackbar(getString(R.string.snackbar_download_html_wrapper))
                closeOverlay()
                openInAppDocument(
                    com.bansify.browser.data.InAppDocumentItem(
                        title = row.fileName,
                        localPath = resolved.localPath,
                        mimeType = "text/html",
                        sourceUrl = row.url
                    )
                )
                return@launch
            }
        }

        val opened = com.bansify.browser.browser.DownloadFileHelper.openUriWithFallback(
            context = app,
            uri = resolved.uri,
            effectiveMime = effectiveMime
        )
        if (!opened) {
            if (effectiveMime.startsWith("video/")) {
                closeOverlay()
                openNativeVideoPlayer(
                    com.bansify.browser.ui.components.DetectedWebVideo(
                        tabId = "",
                        videoUrl = resolved.uri.toString(),
                        title = row.fileName
                    )
                )
            } else {
                showSnackbar(getString(R.string.snackbar_no_app_for_file))
            }
        }
    }
}

fun BrowserViewModel.saveOfflinePageForActiveTab() {
    val tab = activeTab.value
    if (tab.isNewTab) return
    val targetUrl = tab.url.trim()
    if (!targetUrl.startsWith("http://", ignoreCase = true) &&
        !targetUrl.startsWith("https://", ignoreCase = true)
    ) {
        showSnackbar("Could not save offline page snapshot")
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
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
            val maxBytes = 10 * 1024 * 1024 // 10 MB ceiling to prevent OOM
            val domHtml = runCatching {
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.captureDomSnapshot(
                    tabId = tab.id,
                    targetUrl = targetUrl,
                    isIncognito = tab.isIncognito
                )
            }.getOrNull()

            if (!domHtml.isNullOrBlank()) {
                val domBytes = domHtml.toByteArray(Charsets.UTF_8)
                if (domBytes.size > maxBytes) {
                    error("Page exceeds 10 MB offline snapshot limit")
                }
                destFile.writeBytes(domBytes)
            } else {
                if (tab.isIncognito) {
                    error("Incognito offline page requires live DOM snapshot")
                }
                val httpsOnly = settings.value.geckoHttpsOnlyMode
                if (httpsOnly && targetUrl.startsWith("http://", ignoreCase = true)) {
                    error("Blocked cleartext HTTP offline save in HTTPS-Only mode")
                }
                val ua = com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
                var currentUrl = targetUrl
                var hops = 0
                var conn: java.net.HttpURLConnection
                while (true) {
                    conn = (java.net.URL(currentUrl).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("User-Agent", ua)
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        runCatching { conn.disconnect() }
                        if (location.isBlank() || hops >= 5) {
                            error("Too many redirects ($code)")
                        }
                        val nextUrl = java.net.URL(java.net.URL(currentUrl), location).toString()
                        if ((!nextUrl.startsWith("http://", ignoreCase = true) &&
                                !nextUrl.startsWith("https://", ignoreCase = true)) ||
                            (httpsOnly && nextUrl.startsWith("http://", ignoreCase = true))
                        ) {
                            error("Unsupported or insecure redirect scheme")
                        }
                        currentUrl = nextUrl
                        hops++
                        continue
                    }
                    if (code !in 200..299) {
                        runCatching { conn.disconnect() }
                        error("HTTP $code")
                    }
                    break
                }
                try {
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
            }
            onDownloadRecorded(
                fileName = destFile.name,
                url = targetUrl,
                mimeType = "text/html",
                sizeBytes = destFile.length(),
                localPath = destFile.absolutePath,
                managerId = -1L,
                isIncognito = tab.isIncognito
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
        val effectiveMime = com.bansify.browser.browser.DownloadFileHelper.resolveEffectiveMimeType(
            fileName = row.fileName,
            rawMime = row.mimeType
        )
        val uri = withContext(Dispatchers.IO) {
            resolveDownloadedFileUri(row)
        }
        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = effectiveMime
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
