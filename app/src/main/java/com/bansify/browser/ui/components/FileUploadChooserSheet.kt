package com.bansify.browser.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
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
 * Material 3 source chooser for HTML `<input type="file">` prompts.
 * Respects `accept` types strictly, uses `FileProvider` for camera capture, `PickVisualMedia`
 * for photos/videos (zero broad storage permissions), stages transient URIs so GeckoView never
 * loses read access, supports multi-select previews, clipboard image paste, and recent items.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileUploadChooserSheet(prompt: PendingPrompt.FilePicker) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val acceptSpec = remember(prompt.id) { FilePickerHelper.normalizeAcceptTypes(prompt.mimeTypes) }
    val recentUploads = remember(prompt.id) { FilePickerHelper.getRecentUploads(acceptSpec) }
    val clipboardImageUri = remember(prompt.id) { FilePickerHelper.findClipboardImageUri(context, acceptSpec) }
    val stagedFiles = remember(prompt.id) { mutableStateListOf<FilePickerHelper.StagedUploadFile>() }
    var isStaging by remember(prompt.id) { mutableStateOf(false) }
    var statusMessage by remember(prompt.id) { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember(prompt.id) { mutableStateOf<Uri?>(null) }
    var pendingCameraIsVideo by remember(prompt.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Dismiss cleanly if the originating tab/session died before the user picked a file.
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
                        FilePickerHelper.recordRecentUpload(
                            FilePickerHelper.RecentUploadItem(
                                uriString = item.uri.toString(),
                                displayName = item.displayName,
                                mimeType = item.mimeType,
                                sizeBytes = item.sizeBytes,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            isStaging = false
            if (staged.isEmpty()) {
                statusMessage = "Could not read selected file. Try another source."
                return@launch
            }
            if (!prompt.allowMultiple) {
                prompt.confirm(context, listOf(staged.first().uri))
            } else {
                staged.forEach { file ->
                    if (stagedFiles.none { it.uri == file.uri }) {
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
                statusMessage = "Camera capture is unavailable on this device."
                return
            }
        pendingCaptureUri = captureUri
        runCatching {
            context.grantUriPermission(context.packageName, captureUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isVideo) {
                captureVideoLauncher.launch(captureUri)
            } else {
                takePictureLauncher.launch(captureUri)
            }
        }.onFailure {
            pendingCaptureUri = null
            statusMessage = "No camera app available."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera(pendingCameraIsVideo)
        } else {
            statusMessage = "Camera permission denied. Allow it in Settings or choose another source."
        }
    }

    fun requestCamera(isVideo: Boolean) {
        pendingCameraIsVideo = isVideo
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchCamera(isVideo)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchPhotosVideos() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val visualType = when (acceptSpec.visualMediaMode) {
            FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> ActivityResultContracts.PickVisualMedia.ImageOnly
            FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> ActivityResultContracts.PickVisualMedia.VideoOnly
            else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
        }
        runCatching {
            if (prompt.allowMultiple) {
                multiPhotoLauncher.launch(PickVisualMediaRequest(visualType))
            } else {
                singlePhotoLauncher.launch(PickVisualMediaRequest(visualType))
            }
        }.onFailure {
            // Legacy fallback when system Photo Picker is unavailable.
            val fallbackMime = when (acceptSpec.visualMediaMode) {
                FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> "image/*"
                FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> "video/*"
                else -> "image/*"
            }
            runCatching { getContentFallbackLauncher.launch(fallbackMime) }
                .onFailure { statusMessage = "No photo picker available on this device." }
        }
    }

    fun launchDocuments() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val mimes = acceptSpec.documentMimeTypes
        runCatching {
            if (prompt.allowMultiple) {
                multiDocLauncher.launch(mimes)
            } else {
                singleDocLauncher.launch(mimes)
            }
        }.onFailure {
            statusMessage = "No file manager available for ${acceptSpec.summaryLabel}."
        }
    }

    ModalBottomSheet(
        onDismissRequest = { prompt.dismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (prompt.allowMultiple) "Upload files" else prompt.title.ifBlank { "Upload file" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append(acceptSpec.summaryLabel)
                            if (prompt.allowMultiple) append(" • Select one or more")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { prompt.dismiss() },
                    modifier = Modifier.testTag("file_upload_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel upload"
                    )
                }
            }

            if (isStaging) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Preparing file…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Source rows filtered strictly by accept attribute.
            if (acceptSpec.showCameraPhoto) {
                UploadSourceRow(
                    icon = Icons.Outlined.CameraAlt,
                    title = "Take photo",
                    subtitle = "Use camera",
                    testTag = "file_upload_camera_photo",
                    onClick = { requestCamera(isVideo = false) }
                )
            }
            if (acceptSpec.showCameraVideo) {
                UploadSourceRow(
                    icon = Icons.Outlined.Videocam,
                    title = "Record video",
                    subtitle = "Use camera",
                    testTag = "file_upload_camera_video",
                    onClick = { requestCamera(isVideo = true) }
                )
            }
            if (acceptSpec.showPhotosVideos) {
                UploadSourceRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "Photos & videos",
                    subtitle = if (acceptSpec.visualMediaMode == FilePickerHelper.VisualMediaMode.IMAGE_ONLY) {
                        "Pick from gallery"
                    } else {
                        "Pick media from gallery"
                    },
                    testTag = "file_upload_photos_videos",
                    onClick = { launchPhotosVideos() }
                )
            }
            if (acceptSpec.showFiles) {
                UploadSourceRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Files",
                    subtitle = acceptSpec.summaryLabel,
                    testTag = "file_upload_files",
                    onClick = { launchDocuments() }
                )
            }
            if (clipboardImageUri != null) {
                UploadSourceRow(
                    icon = Icons.Outlined.ContentPaste,
                    title = "Paste image",
                    subtitle = "From clipboard",
                    testTag = "file_upload_paste_clipboard",
                    onClick = { handleIncomingUris(listOf(clipboardImageUri)) }
                )
            }

            if (recentUploads.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Recent",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(recentUploads, key = { it.uriString }) { recent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    handleIncomingUris(listOf(Uri.parse(recent.uriString)))
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = recent.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeLabel = FilePickerHelper.formatFileSize(recent.sizeBytes)
                                if (sizeLabel.isNotBlank()) {
                                    Text(
                                        text = sizeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (prompt.allowMultiple && stagedFiles.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Selected (${stagedFiles.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(stagedFiles, key = { it.uri.toString() }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeText = FilePickerHelper.formatFileSize(item.sizeBytes)
                                if (sizeText.isNotBlank()) {
                                    Text(
                                        text = sizeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { stagedFiles.remove(item) }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove ${item.displayName}",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { prompt.dismiss() },
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            prompt.confirm(context, stagedFiles.map { it.uri })
                        },
                        enabled = !isStaging,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("file_upload_attach_button")
                    ) {
                        Text("Attach (${stagedFiles.size})")
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadSourceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
