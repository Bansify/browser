package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.ui.theme.SecureGreen
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

/**
 * Ephemeral in-app "Preview page" bottom sheet triggered by long-pressing a link.
 * Creates an isolated temporary [GeckoSession] that closes automatically on dismiss
 * so zero RAM leaks into the user's open tabs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkPreviewSheet(
    url: String,
    isIncognito: Boolean,
    onDismiss: () -> Unit,
    onOpenInNewTab: (url: String, isIncognito: Boolean) -> Unit,
    onCopyLink: (url: String) -> Unit,
    onShareLink: (title: String, url: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pageTitle by remember(url) { mutableStateOf(UrlUtils.extractDisplayHost(url).ifBlank { url }) }
    var currentUrl by remember(url) { mutableStateOf(url) }
    var loadProgress by remember(url) { mutableIntStateOf(15) }
    var isLoading by remember(url) { mutableStateOf(true) }

    val previewSession = remember(url, isIncognito) {
        val runtime = GeckoRuntimeProvider.get(context)
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(isIncognito)
            .useTrackingProtection(true)
            .build()
        GeckoSession(settings).apply {
            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) pageTitle = title
                }
            }
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    location: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean
                ) {
                    if (!location.isNullOrBlank()) currentUrl = location
                }
            }
            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    loadProgress = progress
                    isLoading = progress in 1..99
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    isLoading = false
                    loadProgress = 100
                }
            }
            if (runtime != null) {
                open(runtime)
                loadUri(url)
            } else {
                isLoading = false
            }
        }
    }

    DisposableEffect(previewSession) {
        onDispose {
            runCatching { previewSession.stop() }
            runCatching { previewSession.close() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .testTag("link_preview_sheet")
        ) {
            // Header bar with security lock, title, host, and quick actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = if (currentUrl.startsWith("https://")) "Secure preview" else "HTTP preview",
                    tint = if (currentUrl.startsWith("https://")) SecureGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pageTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = UrlUtils.extractDisplayHost(currentUrl).ifBlank { currentUrl },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onCopyLink(currentUrl) },
                    modifier = Modifier.testTag("link_preview_copy")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy preview link",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onShareLink(pageTitle, currentUrl) },
                    modifier = Modifier.testTag("link_preview_share")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share preview link",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        onOpenInNewTab(currentUrl, isIncognito)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("link_preview_open_tab")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open in new tab",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("link_preview_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close preview",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                )
            }

            // Live GeckoView preview surface (kept completely free of alpha/scale transforms)
            if (previewSession.isOpen) {
                AndroidView(
                    factory = { ctx ->
                        GeckoView(ctx).apply {
                            setSession(previewSession)
                        }
                    },
                    update = { view ->
                        if (view.session !== previewSession) {
                            view.setSession(previewSession)
                        }
                    },
                    onRelease = { view ->
                        runCatching { view.releaseSession() }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Preview unavailable",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Bottom action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("link_preview_bottom_close")
                ) {
                    Text("Close")
                }
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = {
                        onOpenInNewTab(currentUrl, isIncognito)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("link_preview_bottom_open")
                ) {
                    Text("Open full tab")
                }
            }
        }
    }
}
