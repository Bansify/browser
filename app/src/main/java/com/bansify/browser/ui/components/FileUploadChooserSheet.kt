package com.bansify.browser.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bansify.browser.browser.gecko.FilePickerHelper
import com.bansify.browser.browser.gecko.GeckoPromptBridge.PendingPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Compact, horizontal Material 3 source chooser for HTML `<input type="file">` prompts.
 * - Strict `accept` filtering (hides dead-end sources)
 * - Uses `FileProvider` for external camera capture, `PickVisualMedia` for gallery (zero broad storage perms)
 * - Stages chosen files into `cacheDir/upload_staging/<token>/<cleanName>` as `file://` URIs so
 *   GeckoView 133's `FilePrompt.getFile()` delivers them reliably to websites
 * - Persists a compact horizontal **Recent** strip (with live image thumbnails) across uploads/restarts
 *   on normal tabs (skipped in Incognito).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileUploadChooserSheet(prompt: PendingPrompt.FilePicker) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val acceptSpec = remember(prompt.id) { FilePickerHelper.normalizeAcceptTypes(prompt.mimeTypes) }
    var recentUploads by remember(prompt.id) {
        mutableStateOf(
            if (prompt.isPrivate) emptyList()
            else FilePickerHelper.getRecentUploads(acceptSpec, context)
        )
    }
    val clipboardImageUri = remember(prompt.id) { FilePickerHelper.findClipboardImageUri(context, acceptSpec) }
    val stagedFiles = remember(prompt.id) { mutableStateListOf<FilePickerHelper.StagedUploadFile>() }
    var isStaging by remember(prompt.id) { mutableStateOf(false) }
    var statusMessage by remember(prompt.id) { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember(prompt.id) { mutableStateOf<Uri?>(null) }
    var pendingCameraIsVideo by remember(prompt.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(prompt.id) {
        if (!prompt.isSessionAlive()) {
            prompt.dismiss()
        }
    }

    fun handleIncomingUris(rawUris: List<Uri>) {
        if (rawUris.isEmpty()) return
        if (!prompt.isSessionAlive()) {
            prompt.dismiss()
            return
        }
        val limited = FilePickerHelper.resolveSelection(rawUris, prompt.allowMultiple)
        isStaging = true
        statusMessage = null
        scope.launch {
            val staged = withContext(Dispatchers.IO) {
                limited.mapNotNull { uri ->
                    FilePickerHelper.stageUriForGeckoUpload(context, uri)?.also { item ->
                        if (!prompt.isPrivate) {
                            FilePickerHelper.recordRecentUpload(
                                context = context,
                                item = FilePickerHelper.RecentUploadItem(
                                    uriString = item.uri.toString(),
                                    displayName = item.displayName,
                                    mimeType = item.mimeType,
                                    sizeBytes = item.sizeBytes,
                                    timestamp = System.currentTimeMillis(),
                                    localPath = item.localPath
                                ),
                                persist = true
                            )
                        }
                    }
                }
            }
            isStaging = false
            if (staged.isEmpty()) {
                statusMessage = "Couldn't read that file. Try another source."
                return@launch
            }
            if (!prompt.isPrivate) {
                recentUploads = FilePickerHelper.getRecentUploads(acceptSpec, context)
            }
            if (!prompt.allowMultiple) {
                prompt.confirm(context, listOf(staged.first().uri))
            } else {
                staged.forEach { file ->
                    if (stagedFiles.none { it.localPath == file.localPath }) {
                        stagedFiles.add(file)
                    }
                }
            }
        }
    }

    val singleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handleIncomingUris(listOf(uri))
    }

    val multiDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val singlePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handleIncomingUris(listOf(uri))
    }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (ok && uri != null) {
            handleIncomingUris(listOf(uri))
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { ok ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (ok && uri != null) {
            handleIncomingUris(listOf(uri))
        }
    }

    fun launchCamera(isVideo: Boolean) {
        if (!FilePickerHelper.promptGuard.isLaunched(prompt.id)) {
            FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        }
        val captureUri = runCatching { FilePickerHelper.createCameraCaptureUri(context, isVideo) }
            .getOrElse {
                statusMessage = "Camera capture is unavailable."
                return
            }
        pendingCaptureUri = captureUri
        runCatching {
            context.grantUriPermission(context.packageName, captureUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isVideo) captureVideoLauncher.launch(captureUri)
            else takePictureLauncher.launch(captureUri)
        }.onFailure {
            pendingCaptureUri = null
            statusMessage = "No camera app available."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera(pendingCameraIsVideo)
        else statusMessage = "Camera permission denied. Choose another source."
    }

    fun requestCamera(isVideo: Boolean) {
        pendingCameraIsVideo = isVideo
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCamera(isVideo)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun launchPhotosVideos() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val visualType = when (acceptSpec.visualMediaMode) {
            FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> ActivityResultContracts.PickVisualMedia.ImageOnly
            FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> ActivityResultContracts.PickVisualMedia.VideoOnly
            else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
        }
        runCatching {
            if (prompt.allowMultiple) multiPhotoLauncher.launch(PickVisualMediaRequest(visualType))
            else singlePhotoLauncher.launch(PickVisualMediaRequest(visualType))
        }.onFailure {
            val fallbackMime = when (acceptSpec.visualMediaMode) {
                FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> "image/*"
                FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> "video/*"
                else -> "image/*"
            }
            runCatching { getContentFallbackLauncher.launch(fallbackMime) }
                .onFailure { statusMessage = "No photo picker available." }
        }
    }

    fun launchDocuments() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val mimes = acceptSpec.documentMimeTypes
        runCatching {
            if (prompt.allowMultiple) multiDocLauncher.launch(mimes)
            else singleDocLauncher.launch(mimes)
        }.onFailure {
            statusMessage = "No file manager available for ${acceptSpec.summaryLabel}."
        }
    }

    val colors = MaterialTheme.colorScheme
    val sourceActions = buildList {
        if (acceptSpec.showPhotosVideos) {
            add(
                UploadSourceAction(
                    key = "photos",
                    label = if (acceptSpec.visualMediaMode == FilePickerHelper.VisualMediaMode.VIDEO_ONLY) "Videos" else "Photos",
                    icon = Icons.Outlined.PhotoLibrary,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    testTag = "file_upload_photos_videos",
                    onClick = { launchPhotosVideos() }
                )
            )
        }
        if (acceptSpec.showCameraPhoto) {
            add(
                UploadSourceAction(
                    key = "camera_photo",
                    label = "Camera",
                    icon = Icons.Outlined.CameraAlt,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    testTag = "file_upload_camera_photo",
                    onClick = { requestCamera(isVideo = false) }
                )
            )
        }
        if (acceptSpec.showCameraVideo) {
            add(
                UploadSourceAction(
                    key = "camera_video",
                    label = "Video",
                    icon = Icons.Outlined.Videocam,
                    containerColor = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                    testTag = "file_upload_camera_video",
                    onClick = { requestCamera(isVideo = true) }
                )
            )
        }
        if (acceptSpec.showFiles) {
            add(
                UploadSourceAction(
                    key = "files",
                    label = "Files",
                    icon = Icons.Outlined.FolderOpen,
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                    testTag = "file_upload_files",
                    onClick = { launchDocuments() }
                )
            )
        }
        if (clipboardImageUri != null) {
            add(
                UploadSourceAction(
                    key = "paste",
                    label = "Paste",
                    icon = Icons.Outlined.ContentPaste,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    testTag = "file_upload_paste_clipboard",
                    onClick = { handleIncomingUris(listOf(clipboardImageUri)) }
                )
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = { prompt.dismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.outlineVariant)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact single-line header with filter pills + close icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (prompt.allowMultiple) "Upload files" else prompt.title.ifBlank { "Upload file" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceContainerHigh
                    ) {
                        Text(
                            text = acceptSpec.summaryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (prompt.allowMultiple) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primaryContainer
                        ) {
                            Text(
                                text = "Multi",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.onPrimaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { prompt.dismiss() },
                    modifier = Modifier.testTag("file_upload_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel upload",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isStaging) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Horizontal action tiles (tight, thumb-friendly, never tall)
            if (sourceActions.size <= 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    sourceActions.forEach { action ->
                        HorizontalSourceTile(
                            action = action,
                            enabled = !isStaging,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(sourceActions, key = { it.key }) { action ->
                        HorizontalSourceTile(
                            action = action,
                            enabled = !isStaging,
                            modifier = Modifier.width(82.dp)
                        )
                    }
                }
            }

            // Remembered recent uploads as a compact horizontal thumbnail carousel
            if (recentUploads.isNotEmpty()) {
                RecentUploadsCarouselSection(
                    recentUploads = recentUploads,
                    stagedFiles = stagedFiles,
                    allowMultiple = prompt.allowMultiple,
                    onClearRecent = {
                        FilePickerHelper.clearRecentUploads(context)
                        recentUploads = emptyList()
                    },
                    onToggleRemoveStaged = { path -> stagedFiles.removeAll { it.localPath == path } },
                    onSelectRecentUri = { targetUri -> handleIncomingUris(listOf(targetUri)) }
                )
            }

            // Compact horizontal multi-select preview bar + primary Attach CTA
            if (prompt.allowMultiple && stagedFiles.isNotEmpty()) {
                MultiSelectAttachedSection(
                    stagedFiles = stagedFiles,
                    isStaging = isStaging,
                    onRemoveStaged = { stagedFiles.remove(it) },
                    onCancel = { prompt.dismiss() },
                    onAttach = { prompt.confirm(context, stagedFiles.map { it.uri }) }
                )
            }
        }
    }
}
