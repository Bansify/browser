package com.bansify.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Html
import com.bansify.browser.R
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.WebAppManifestInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Provides feature parity for Mozilla GeckoView tabs:
 * - Reading Mode & Reading List offline article extraction
 * - PWA / Add to Home Screen manifest inspection
 * - Native GeckoView PDF-backed Android PrintManager printing (`GeckoSession.saveAsPdf()`)
 */
object GeckoPageHelper {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun fetchHtmlSync(url: String): String? {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", GeckoEngineController.buildGeckoUserAgent(isDesktop = false))
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buf = CharArray(256 * 1024)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun decodeHtml(raw: String): String {
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun extractReadableArticle(
        tab: BrowserTab,
        onResult: (title: String, paragraphs: List<String>) -> Unit
    ) {
        val url = tab.url
        ioScope.launch {
            val html = fetchHtmlSync(url).orEmpty()
            val cleaned = html
                .replace(Regex("(?is)<(script|style|noscript|svg|nav|footer|header|aside)[^>]*>.*?</\\1>"), " ")
            val extractedTitle = Regex("(?is)<title[^>]*>(.*?)</title>")
                .find(html)
                ?.groupValues
                ?.getOrNull(1)
                ?.let { decodeHtml(it) }
                ?.takeIf { it.isNotBlank() }
                ?: tab.title.ifBlank { UrlUtils.extractDisplayHost(url) }

            val blockRegex = Regex("(?is)<(h1|h2|h3|p|li|blockquote)[^>]*>(.*?)</\\1>")
            val paragraphs = blockRegex.findAll(cleaned)
                .map { decodeHtml(it.groupValues[2]) }
                .filter { it.length >= 24 }
                .distinct()
                .take(80)
                .toList()
                .ifEmpty {
                    val fallbackText = decodeHtml(cleaned)
                    if (fallbackText.isNotBlank()) listOf(fallbackText.take(2000)) else emptyList()
                }

            mainHandler.post { onResult(extractedTitle, paragraphs) }
        }
    }

    fun inspectWebAppManifest(
        tab: BrowserTab,
        onResult: (WebAppManifestInfo) -> Unit
    ) {
        val pageUrl = tab.url
        val fallbackLabel = tab.title.ifBlank { UrlUtils.extractShortDomain(pageUrl).ifBlank { "Web shortcut" } }
        val fallback = WebAppManifestInfo(
            name = fallbackLabel,
            shortName = fallbackLabel.take(24),
            startUrl = pageUrl,
            iconBitmap = tab.favicon,
            hasManifest = false
        )
        ioScope.launch {
            val resolved = runCatching {
                val html = fetchHtmlSync(pageUrl).orEmpty()
                val manifestTag = Regex("(?is)<link[^>]*rel\\s*=\\s*[\"']manifest[\"'][^>]*>")
                    .find(html)
                    ?.value
                    .orEmpty()
                val href = Regex("(?is)href\\s*=\\s*[\"']([^\"']+)[\"']")
                    .find(manifestTag)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.trim()
                if (href.isNullOrBlank()) return@runCatching fallback

                val manifestUrl = URL(URL(pageUrl), href).toString()
                val rawManifest = fetchHtmlSync(manifestUrl) ?: return@runCatching fallback
                val json = JSONObject(rawManifest)
                val fullName = json.optString("name").ifBlank { json.optString("short_name") }.ifBlank { fallbackLabel }
                val shortName = json.optString("short_name").ifBlank { fullName }.take(24)
                val startRaw = json.optString("start_url").ifBlank { pageUrl }
                val startUrl = runCatching { URL(URL(manifestUrl), startRaw).toString() }.getOrDefault(pageUrl)
                val themeColor = json.optString("theme_color").takeIf { it.isNotBlank() }
                WebAppManifestInfo(
                    name = fullName.take(30),
                    shortName = shortName,
                    startUrl = startUrl,
                    iconBitmap = tab.favicon,
                    themeColor = themeColor,
                    hasManifest = true
                )
            }.getOrDefault(fallback)

            mainHandler.post { onResult(resolved) }
        }
    }

    /**
     * Prints the active GeckoView tab natively using [org.mozilla.geckoview.GeckoSession.saveAsPdf]
     * streamed through Android's [PrintManager] without spawning any secondary engine.
     */
    fun printPage(
        context: Context,
        tab: BrowserTab,
        onError: (String) -> Unit
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null || tab.isNewTab || tab.url.isBlank()) {
            onError(context.getString(R.string.snackbar_nothing_to_print))
            return
        }
        val session = GeckoSessionRegistry.getSession(tab.id)
        if (session == null || !session.isOpen) {
            onError(context.getString(R.string.snackbar_printing_unavailable))
            return
        }
        val jobName = tab.title.ifBlank { context.getString(R.string.app_name) }
        val pdfFileName = UrlUtils.sanitizeDownloadFileName("$jobName.pdf")

        mainHandler.post {
            runCatching {
                session.saveAsPdf().accept(
                    { pdfStream ->
                        if (pdfStream == null) {
                            mainHandler.post {
                                onError(context.getString(R.string.snackbar_printing_unavailable))
                            }
                            return@accept
                        }
                        ioScope.launch {
                            val tempPdf = runCatching {
                                val printDir = File(context.cacheDir, "gecko_print").apply { mkdirs() }
                                val outFile = File(printDir, "print_${System.currentTimeMillis()}.pdf")
                                pdfStream.use { input ->
                                    FileOutputStream(outFile).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                                outFile
                            }.getOrNull()

                            mainHandler.post {
                                if (tempPdf == null || !tempPdf.exists() || tempPdf.length() <= 0L) {
                                    runCatching { tempPdf?.delete() }
                                    onError(context.getString(R.string.snackbar_printing_unavailable))
                                    return@post
                                }
                                val adapter = object : PrintDocumentAdapter() {
                                    override fun onLayout(
                                        oldAttributes: PrintAttributes?,
                                        newAttributes: PrintAttributes,
                                        cancellationSignal: CancellationSignal?,
                                        callback: LayoutResultCallback,
                                        extras: Bundle?
                                    ) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback.onLayoutCancelled()
                                            return
                                        }
                                        val info = PrintDocumentInfo.Builder(pdfFileName)
                                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                            .build()
                                        callback.onLayoutFinished(info, true)
                                    }

                                    override fun onWrite(
                                        pages: Array<out PageRange>,
                                        destination: ParcelFileDescriptor,
                                        cancellationSignal: CancellationSignal?,
                                        callback: WriteResultCallback
                                    ) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback.onWriteCancelled()
                                            return
                                        }
                                        runCatching {
                                            FileInputStream(tempPdf).use { input ->
                                                FileOutputStream(destination.fileDescriptor).use { output ->
                                                    input.copyTo(output)
                                                }
                                            }
                                            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                                        }.onFailure { err ->
                                            callback.onWriteFailed(err.message ?: "Unable to write print PDF")
                                        }
                                    }

                                    override fun onFinish() {
                                        runCatching { tempPdf.delete() }
                                    }
                                }
                                runCatching {
                                    printManager.print(
                                        jobName,
                                        adapter,
                                        PrintAttributes.Builder().build()
                                    )
                                }.onFailure {
                                    runCatching { tempPdf.delete() }
                                    onError(context.getString(R.string.snackbar_printing_unavailable))
                                }
                            }
                        }
                    },
                    { _ ->
                        mainHandler.post {
                            onError(context.getString(R.string.snackbar_printing_unavailable))
                        }
                    }
                )
            }.onFailure {
                onError(context.getString(R.string.snackbar_printing_unavailable))
            }
        }
    }

    /**
     * Quick heuristic for whether a URL looks like a readable article/blog/wiki page suitable for
     * offering the "Simplified view" Reading Mode banner.
     */
    fun isLikelyReadableArticleUrl(url: String): Boolean {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        if (host.isBlank() || path.length < 8) return false
        if (host.contains("google.") && (path.startsWith("/search") || path == "/")) return false
        if (host.contains("youtube.") || host.contains("instagram.") || host.contains("whatsapp.")) return false
        val segments = path.split('/').filter { it.isNotBlank() }
        return segments.size >= 2 || path.contains('-') || host.contains("wikipedia.org") || host.contains("medium.com")
    }
}
