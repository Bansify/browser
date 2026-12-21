package com.bansify.browser.ui.components

import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

internal data class ParsedOfflineArchive(
    val title: String,
    val htmlContent: String,
    val paragraphs: List<String>,
    val errorMessage: String? = null
)

@Composable
internal fun InAppOfflineArchiveReaderView(
    localPath: String
) {
    val context = LocalContext.current
    var parsedArchive by remember(localPath) { mutableStateOf<ParsedOfflineArchive?>(null) }
    var useVisualGecko by remember(localPath) { mutableStateOf(true) }

    LaunchedEffect(localPath) {
        parsedArchive = withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = if (localPath.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(localPath))?.use { it.readBytes() }
                } else {
                    val file = File(localPath.removePrefix("file://"))
                    if (file.exists()) file.readBytes() else null
                } ?: return@runCatching ParsedOfflineArchive(
                    title = "",
                    htmlContent = "",
                    paragraphs = emptyList(),
                    errorMessage = "Unable to open offline archive file."
                )

                val extractedHtml = extractHtmlFromArchiveBytes(rawBytes)
                val title = Regex("(?is)<title[^>]*>(.*?)</title>")
                    .find(extractedHtml)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim() }
                    .orEmpty()

                val cleanHtml = extractedHtml
                    .replace(Regex("(?is)<(script|style|noscript|svg)[^>]*>.*?</\\1>"), " ")
                val plainText = HtmlCompat.fromHtml(cleanHtml, HtmlCompat.FROM_HTML_MODE_LEGACY)
                    .toString()
                    .replace("\uFFFC", "")
                val paragraphs = plainText
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .let { lines ->
                        if (lines.isNotEmpty()) lines else listOf("This offline archive contains no readable text content.")
                    }

                ParsedOfflineArchive(
                    title = title,
                    htmlContent = ensureUtf8MetaInHtml(extractedHtml),
                    paragraphs = paragraphs
                )
            }.getOrElse { err ->
                ParsedOfflineArchive(
                    title = "",
                    htmlContent = "",
                    paragraphs = emptyList(),
                    errorMessage = err.message ?: "Unable to read offline archive."
                )
            }
        }
    }

    val state = parsedArchive
    when {
        state == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.errorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = state.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        else -> {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = BansifyTokens.surfaceContainer(),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = useVisualGecko,
                            onClick = {
                                BansifyFeedback.click()
                                useVisualGecko = true
                            },
                            label = { Text("Full Page") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_archive_toggle_visual")
                        )
                        FilterChip(
                            selected = !useVisualGecko,
                            onClick = {
                                BansifyFeedback.click()
                                useVisualGecko = false
                            },
                            label = { Text("Reader") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_archive_toggle_reader")
                        )
                    }
                }
                if (useVisualGecko) {
                    OfflineSandboxGeckoHtmlView(
                        htmlContent = state.htmlContent,
                        onFallbackToReader = { useVisualGecko = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("offline_archive_reader_list"),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (state.title.isNotBlank()) {
                                item(key = "archive_title") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = BansifyTokens.surfaceContainer(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = state.title,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            }
                            items(state.paragraphs) { paragraph ->
                                Text(
                                    text = paragraph,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineSandboxGeckoHtmlView(
    htmlContent: String,
    onFallbackToReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val runtime = remember {
        runCatching { GeckoRuntimeProvider.get(context.applicationContext) }
            .getOrNull()
    }
    if (runtime == null) {
        LaunchedEffect(Unit) { onFallbackToReader() }
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val session = remember(htmlContent) {
        val sSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(true)
            .allowJavascript(false)
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .build()
        GeckoSession(sSettings).apply {
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny>? {
                    val uri = request.uri.trim()
                    val allowed = uri.startsWith("data:", ignoreCase = true) ||
                        uri.startsWith("about:", ignoreCase = true) ||
                        uri.startsWith("blob:", ignoreCase = true)
                    return GeckoResult.fromValue(
                        if (allowed) AllowOrDeny.ALLOW else AllowOrDeny.DENY
                    )
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String
                ): GeckoResult<GeckoSession>? {
                    return GeckoResult.fromValue(null)
                }
            }
            open(runtime)
            setActive(true)
            load(
                GeckoSession.Loader()
                    .data(htmlContent.toByteArray(Charsets.UTF_8), "text/html")
            )
        }
    }

    DisposableEffect(session) {
        onDispose {
            runCatching { session.setActive(false) }
            runCatching { if (session.isOpen) session.close() }
        }
    }

    AndroidView(
        factory = { ctx ->
            GeckoView(ctx).apply {
                setSession(session)
            }
        },
        update = { gv ->
            if (gv.session !== session && session.isOpen) {
                gv.setSession(session)
            }
        },
        onRelease = { gv ->
            runCatching {
                if (gv.session === session) gv.releaseSession()
            }
        },
        modifier = modifier.testTag("offline_archive_gecko_view")
    )
}

private fun ensureUtf8MetaInHtml(html: String): String {
    if (html.isBlank()) return html
    if (Regex("(?is)<meta\\s+[^>]*charset\\s*=").containsMatchIn(html.take(4096))) {
        return html.replace(
            Regex("(?is)(<meta\\s+[^>]*charset\\s*=\\s*[\"']?)([A-Za-z0-9._-]+)"),
            "$1utf-8"
        )
    }
    val headMatch = Regex("(?is)<head[^>]*>").find(html)
    return if (headMatch != null) {
        val idx = headMatch.range.last + 1
        html.substring(0, idx) + "<meta charset=\"utf-8\">" + html.substring(idx)
    } else {
        "<meta charset=\"utf-8\">\n$html"
    }
}

private fun detectCharsetFromHtmlPrefix(bytes: ByteArray): Charset? {
    val sampleLen = minOf(bytes.size, 4096)
    val asciiPrefix = String(bytes, 0, sampleLen, Charsets.ISO_8859_1)
    val metaCharset = Regex("(?is)<meta[^>]+charset\\s*=\\s*[\"']?([A-Za-z0-9._-]+)[\"']?").find(asciiPrefix)
        ?.groupValues?.getOrNull(1)
        ?: Regex("(?is)content\\s*=\\s*[\"'][^\"']*charset=([A-Za-z0-9._-]+)").find(asciiPrefix)
            ?.groupValues?.getOrNull(1)
        ?: Regex("(?is)<\\?xml[^>]+encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']").find(asciiPrefix)
            ?.groupValues?.getOrNull(1)
    return metaCharset?.trim()?.let { name ->
        runCatching { Charset.forName(name) }.getOrNull()
    }
}

private fun decodeBytesWithCharset(bytes: ByteArray, explicitCharset: String? = null): String {
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2) {
        if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
    }
    val explicit = explicitCharset?.trim()?.takeIf { it.isNotBlank() }?.let {
        runCatching { Charset.forName(it) }.getOrNull()
    }
    val resolvedCharset = explicit ?: detectCharsetFromHtmlPrefix(bytes) ?: Charsets.UTF_8
    return String(bytes, resolvedCharset)
}

private fun extractHtmlFromArchiveBytes(rawBytes: ByteArray): String {
    val asciiHeaderSample = String(rawBytes, 0, minOf(rawBytes.size, 8192), Charsets.ISO_8859_1)
    val boundaryMatch = Regex("(?im)^Content-Type:\\s*multipart/[^;\\r\\n]+;[^\\r\\n]*boundary=\"?([^\"\\r\\n;]+)\"?")
        .find(asciiHeaderSample)
    if (boundaryMatch == null) {
        return decodeBytesWithCharset(rawBytes)
    }
    val latinText = String(rawBytes, Charsets.ISO_8859_1)
    val boundary = "--" + boundaryMatch.groupValues[1]
    val parts = latinText.split(boundary)
    val htmlPart = parts.firstOrNull { part ->
        part.contains("Content-Type: text/html", ignoreCase = true)
    } ?: return decodeBytesWithCharset(rawBytes)

    val normalized = htmlPart.replace("\r\n", "\n")
    val splitIndex = normalized.indexOf("\n\n")
    if (splitIndex < 0) return decodeBytesWithCharset(rawBytes)
    val headers = normalized.substring(0, splitIndex)
    val body = normalized.substring(splitIndex + 2)
    val partCharset = Regex("(?im)^Content-Type:[^\\r\\n]*charset=\"?([^\"\\r\\n;]+)\"?")
        .find(headers)
        ?.groupValues?.getOrNull(1)

    return when {
        headers.contains("Content-Transfer-Encoding: base64", ignoreCase = true) -> {
            runCatching {
                val decoded = Base64.decode(body.replace("\\s".toRegex(), ""), Base64.DEFAULT)
                decodeBytesWithCharset(decoded, partCharset)
            }.getOrDefault(body)
        }
        headers.contains("Content-Transfer-Encoding: quoted-printable", ignoreCase = true) -> {
            val qpBytes = decodeQuotedPrintableToBytes(body)
            decodeBytesWithCharset(qpBytes, partCharset)
        }
        else -> {
            decodeBytesWithCharset(body.toByteArray(Charsets.ISO_8859_1), partCharset)
        }
    }
}

private fun decodeQuotedPrintableToBytes(input: String): ByteArray {
    val unfolded = input.replace("=\n", "")
    val bytes = ByteArrayOutputStream(unfolded.length)
    var i = 0
    while (i < unfolded.length) {
        val c = unfolded[i]
        if (c == '=' && i + 2 < unfolded.length) {
            val hex = unfolded.substring(i + 1, i + 3)
            val parsed = hex.toIntOrNull(16)
            if (parsed != null) {
                bytes.write(parsed)
                i += 3
                continue
            }
        }
        bytes.write(unfolded.substring(i, i + 1).toByteArray(Charsets.ISO_8859_1))
        i++
    }
    return bytes.toByteArray()
}
