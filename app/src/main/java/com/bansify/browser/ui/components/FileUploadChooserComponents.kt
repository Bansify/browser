package com.bansify.browser.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.FilePickerHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class UploadSourceAction(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
internal fun RecentUploadsCarouselSection(
    recentUploads: List<FilePickerHelper.RecentUploadItem>,
    stagedFiles: List<FilePickerHelper.StagedUploadFile>,
    allowMultiple: Boolean,
    onClearRecent: () -> Unit,
    onToggleRemoveStaged: (String) -> Unit,
    onSelectRecentUri: (Uri) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Recent",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${recentUploads.size}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.outline
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = onClearRecent,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.testTag("file_upload_clear_recent")
            ) {
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(recentUploads, key = { it.localPath.ifBlank { it.uriString } }) { recent ->
                val isSelected = stagedFiles.any {
                    recent.localPath.isNotBlank() && it.localPath == recent.localPath
                }
                RecentUploadThumbCard(
                    item = recent,
                    selected = isSelected,
                    onClick = {
                        val targetUri = if (recent.localPath.isNotBlank()) {
                            Uri.fromFile(File(recent.localPath))
                        } else {
                            Uri.parse(recent.uriString)
                        }
                        if (allowMultiple && isSelected) {
                            onToggleRemoveStaged(recent.localPath)
                        } else {
                            onSelectRecentUri(targetUri)
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun MultiSelectAttachedSection(
    stagedFiles: List<FilePickerHelper.StagedUploadFile>,
    isStaging: Boolean,
    onRemoveStaged: (FilePickerHelper.StagedUploadFile) -> Unit,
    onCancel: () -> Unit,
    onAttach: () -> Unit
) {
    Column(
        modifier = Modifier.padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(stagedFiles, key = { it.localPath }) { staged ->
                StagedFileChip(
                    item = staged,
                    onRemove = { onRemoveStaged(staged) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = onAttach,
                enabled = !isStaging,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("file_upload_attach_button")
            ) {
                Text("Attach (${stagedFiles.size})")
            }
        }
    }
}

@Composable
internal fun HorizontalSourceTile(
    action: UploadSourceAction,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 80.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = action.onClick)
            .border(
                width = 0.75.dp,
                color = colors.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp)
            )
            .testTag(action.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(action.containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    tint = action.contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun RecentUploadThumbCard(
    item: FilePickerHelper.RecentUploadItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isImage = remember(item.mimeType, item.displayName) {
        FilePickerHelper.isLikelyImage(item.mimeType, item.displayName)
    }
    val isVideo = remember(item.mimeType, item.displayName) {
        FilePickerHelper.isLikelyVideo(item.mimeType, item.displayName)
    }
    val badge = remember(item.mimeType, item.displayName) {
        FilePickerHelper.fileBadgeLabel(item.mimeType, item.displayName)
    }
    val thumb: Bitmap? by produceState<Bitmap?>(initialValue = null, item.localPath, isImage) {
        value = if (isImage && item.localPath.isNotBlank()) {
            withContext(Dispatchers.IO) { FilePickerHelper.loadThumbnailBitmap(item.localPath, 160) }
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    when {
                        thumb != null -> colors.surfaceContainerHighest
                        isVideo -> colors.tertiaryContainer
                        badge == "PDF" -> colors.errorContainer
                        else -> colors.secondaryContainer
                    }
                )
                .border(
                    width = if (selected) 2.dp else 0.75.dp,
                    color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(13.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = thumb
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isImage -> Icons.Outlined.Image
                            isVideo -> Icons.Outlined.Videocam
                            else -> Icons.Outlined.Description
                        },
                        contentDescription = item.displayName,
                        tint = when {
                            isVideo -> colors.onTertiaryContainer
                            badge == "PDF" -> colors.onErrorContainer
                            else -> colors.onSecondaryContainer
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isVideo -> colors.onTertiaryContainer
                            badge == "PDF" -> colors.onErrorContainer
                            else -> colors.onSecondaryContainer
                        },
                        maxLines = 1
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        val sizeText = FilePickerHelper.formatFileSize(item.sizeBytes)
        if (sizeText.isNotBlank()) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun StagedFileChip(
    item: FilePickerHelper.StagedUploadFile,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier.border(
            width = 0.75.dp,
            color = colors.primary.copy(alpha = 0.35f),
            shape = RoundedCornerShape(14.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(104.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeText = FilePickerHelper.formatFileSize(item.sizeBytes)
                if (sizeText.isNotBlank()) {
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove ${item.displayName}",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
