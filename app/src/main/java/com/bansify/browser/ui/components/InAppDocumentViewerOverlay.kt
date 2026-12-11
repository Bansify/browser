package com.bansify.browser.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.bansify.browser.data.InAppDocumentItem
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Built-in Bansify PDF Viewer & Offline Page Archive Viewer (`.pdf`, `.mht`, `.mhtml`, `.html`).
 * Renders PDF documents natively in-browser via [PdfRenderer] with zoom controls and page count,
 * and renders saved offline web archives (`.mht` / `.html`) directly inside a sandboxed offline
 * reader without requiring external apps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppDocumentViewerOverlay(
    document: InAppDocumentItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }

    BackHandler { onClose() }

    fun shareDocument() {
        runCatching {
            val uri = if (document.localPath.startsWith("content://")) {
                Uri.parse(document.localPath)
            } else {
                val file = File(document.localPath)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = document.mimeType.ifBlank { if (document.isPdf) "application/pdf" else "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, document.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openExternally() {
        runCatching {
            val uri = if (document.localPath.startsWith("content://")) {
                Uri.parse(document.localPath)
            } else {
                val file = File(document.localPath)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, if (document.isPdf) "application/pdf" else document.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = {
            Surface(
                color = BansifyTokens.surfaceContainer(),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            BansifyFeedback.click()
                            onClose()
                        },
                        modifier = Modifier.testTag("in_app_doc_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = if (document.isPdf) Icons.Outlined.Description else Icons.Outlined.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = document.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (document.isPdf) "Bansify Built-in PDF Viewer" else "Offline Page Archive",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (document.isPdf) {
                        IconButton(
                            onClick = {
                                BansifyFeedback.click()
                                zoomFactor = (zoomFactor - 0.25f).coerceAtLeast(1.0f)
                            },
                            enabled = zoomFactor > 1.0f
                        ) {
                            Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out")
                        }
                        IconButton(
                            onClick = {
                                BansifyFeedback.click()
                                zoomFactor = (zoomFactor + 0.25f).coerceAtMost(2.5f)
                            },
                            enabled = zoomFactor < 2.5f
                        ) {
                            Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in")
                        }
                    }
                    IconButton(onClick = { BansifyFeedback.click(); shareDocument() }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = { BansifyFeedback.click(); openExternally() }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = "Open externally")
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("in_app_document_viewer_overlay")
        ) {
            if (document.isPdf) {
                InAppPdfRendererView(
                    localPath = document.localPath,
                    zoomFactor = zoomFactor
                )
            } else {
                InAppOfflineArchiveWebView(
                    localPath = document.localPath
                )
            }
        }
    }
}

private class SafePdfRendererHolder(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer
) {
    val lock = Any()
    @Volatile
    var closed: Boolean = false

    fun closeSafely() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

@Composable
private fun InAppPdfRendererView(
    localPath: String,
    zoomFactor: Float
) {
    val context = LocalContext.current
    var pageCount by remember(localPath) { mutableIntStateOf(0) }
    var errorMessage by remember(localPath) { mutableStateOf<String?>(null) }
    var rendererHolder by remember(localPath) {
        mutableStateOf<SafePdfRendererHolder?>(null)
    }

    LaunchedEffect(localPath) {
        errorMessage = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = if (localPath.startsWith("content://")) {
                    context.contentResolver.openFileDescriptor(Uri.parse(localPath), "r")
                } else {
                    ParcelFileDescriptor.open(File(localPath), ParcelFileDescriptor.MODE_READ_ONLY)
                } ?: throw IllegalStateException("Could not open PDF file descriptor")
                val pdfRenderer = PdfRenderer(pfd)
                SafePdfRendererHolder(pfd, pdfRenderer)
            }
        }
        opened.onSuccess { holder ->
            rendererHolder = holder
            pageCount = synchronized(holder.lock) {
                if (holder.closed) 0 else holder.renderer.pageCount
            }
        }.onFailure { t ->
            errorMessage = t.message ?: "Unable to render PDF document."
        }
    }

    DisposableEffect(rendererHolder) {
        val current = rendererHolder
        onDispose {
            current?.closeSafely()
        }
    }

    val activeHolder = rendererHolder
    when {
        errorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = errorMessage ?: "Failed to load PDF",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        activeHolder == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(pageCount, key = { it }) { pageIndex ->
                    PdfPageCard(
                        holder = activeHolder,
                        pageIndex = pageIndex,
                        totalPages = pageCount,
                        zoomFactor = zoomFactor
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    holder: SafePdfRendererHolder,
    pageIndex: Int,
    totalPages: Int,
    zoomFactor: Float
) {
    var bitmap by remember(holder, pageIndex, zoomFactor) { mutableStateOf<Bitmap?>(null) }
    var aspectRatio by remember(holder, pageIndex) { mutableFloatStateOf(0.707f) }

    LaunchedEffect(holder, pageIndex, zoomFactor) {
        val rendered = withContext(Dispatchers.Default) {
            synchronized(holder.lock) {
                if (holder.closed) return@synchronized null
                runCatching {
                    holder.renderer.openPage(pageIndex).use { page ->
                        val ratio = if (page.height > 0) {
                            page.width.toFloat() / page.height.toFloat()
                        } else {
                            0.707f
                        }
                        val targetWidth = (960 * zoomFactor).toInt().coerceIn(640, 1800)
                        val targetHeight = (targetWidth / ratio.coerceAtLeast(0.25f)).toInt().coerceIn(640, 2600)
                        // Render opaque PDF pages into RGB_565 to halve RAM usage per page.
                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        ratio to bmp
                    }
                }.getOrNull()
            }
        }
        if (rendered != null) {
            val previous = bitmap
            aspectRatio = rendered.first
            bitmap = rendered.second
            if (previous != null && previous !== rendered.second && !previous.isRecycled) {
                previous.recycle()
            }
        }
    }

    DisposableEffect(bitmap) {
        val current = bitmap
        onDispose {
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Page ${pageIndex + 1} of $totalPages",
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (zoomFactor > 1.0f) {
                Text(
                    text = "${(zoomFactor * 100).toInt()}%",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        val scrollState = rememberScrollState()
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(if (zoomFactor > 1.0f) Modifier.horizontalScroll(scrollState) else Modifier)
        ) {
            val zoomedWidth = maxWidth * zoomFactor.coerceIn(1.0f, 2.5f)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.width(zoomedWidth)
            ) {
                val bmp = bitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectRatio.coerceIn(0.3f, 3.0f))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppOfflineArchiveWebView(
    localPath: String
) {
    val isRawHtmlFile = localPath.endsWith(".html", ignoreCase = true) ||
        localPath.endsWith(".htm", ignoreCase = true)
    val allowedCanonicalPath = remember(localPath) {
        if (localPath.startsWith("content://")) {
            localPath
        } else {
            runCatching { File(localPath.removePrefix("file://")).canonicalPath }.getOrNull().orEmpty()
        }
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.onPause()
                    wv.clearHistory()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                webViewRef = this
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = false
                settings.blockNetworkLoads = true
                settings.allowFileAccess = !isRawHtmlFile && !localPath.startsWith("content://")
                settings.allowContentAccess = localPath.startsWith("content://")
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                webViewClient = object : WebViewClient() {
                    private fun emptyBlockedResponse(): android.webkit.WebResourceResponse =
                        android.webkit.WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            java.io.ByteArrayInputStream(ByteArray(0))
                        )

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): android.webkit.WebResourceResponse? {
                        val reqUri = request?.url ?: return null
                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                        // Strictly block outbound network requests and arbitrary local files.
                        if (scheme == "http" || scheme == "https") {
                            return emptyBlockedResponse()
                        }
                        if (scheme == "file") {
                            val reqCanonical = runCatching {
                                File(reqUri.path.orEmpty()).canonicalPath
                            }.getOrNull().orEmpty()
                            if (allowedCanonicalPath.isBlank() || reqCanonical != allowedCanonicalPath) {
                                return emptyBlockedResponse()
                            }
                        }
                        return null
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        // Offline reader stays locked on the opened document; block all navigations.
                        return true
                    }
                }
                val fileUrl = if (localPath.startsWith("file://") || localPath.startsWith("content://")) {
                    localPath
                } else {
                    Uri.fromFile(File(localPath)).toString()
                }
                if (isRawHtmlFile) {
                    val html = runCatching {
                        if (localPath.startsWith("content://")) {
                            ctx.contentResolver.openInputStream(Uri.parse(localPath))
                                ?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                        } else {
                            File(localPath.removePrefix("file://")).readText(Charsets.UTF_8)
                        }
                    }.getOrNull()
                    if (!html.isNullOrBlank()) {
                        loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
                    } else {
                        loadDataWithBaseURL(
                            "about:blank",
                            "<html><body><p>Unable to open offline HTML archive.</p></body></html>",
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                } else {
                    loadUrl(fileUrl)
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
