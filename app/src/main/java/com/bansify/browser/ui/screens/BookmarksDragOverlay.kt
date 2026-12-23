package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.screens.settings.BansifyTokens
import kotlin.math.roundToInt

internal fun resolveBookmarkDropTarget(
    draggedBookmarkId: Long,
    draggedCurrentFolder: String,
    pointerInRoot: Offset,
    rootDropBounds: Rect?,
    folderBounds: Map<String, Rect>,
    bookmarkBounds: Map<Long, Rect>
): BookmarkDropTarget? {
    if (draggedCurrentFolder != "Mobile bookmarks" &&
        rootDropBounds != null &&
        rootDropBounds.contains(pointerInRoot)
    ) {
        return BookmarkDropTarget.MoveToRoot
    }
    for ((folderKey, rect) in folderBounds) {
        if (folderKey != "All" &&
            folderKey != "Reading list" &&
            folderKey != draggedCurrentFolder &&
            rect.contains(pointerInRoot)
        ) {
            return BookmarkDropTarget.ExistingFolder(folderKey)
        }
    }
    for ((bookmarkId, rect) in bookmarkBounds) {
        if (bookmarkId != draggedBookmarkId && rect.contains(pointerInRoot)) {
            return BookmarkDropTarget.OntoBookmark(bookmarkId)
        }
    }
    return null
}

@Composable
internal fun BookmarksRootDropHeader(
    selectedFolder: String,
    filteredCount: Int,
    showMoveToRootBanner: Boolean,
    isRootDropHighlighted: Boolean,
    canRenameSelectedFolder: Boolean,
    onRootDropBoundsChanged: (Rect) -> Unit,
    onRenameClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onRootDropBoundsChanged(coords.boundsInRoot())
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (showMoveToRootBanner) {
                        Modifier
                            .background(
                                if (isRootDropHighlighted) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    BansifyTokens.surfaceContainer()
                                }
                            )
                            .border(
                                width = if (isRootDropHighlighted) 2.dp else 1.dp,
                                color = if (isRootDropHighlighted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    } else {
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    }
                )
                .testTag("bookmark_header_root_drop_zone"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showMoveToRootBanner) {
                    Icon(
                        imageVector = Icons.Outlined.DriveFileMove,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = when {
                        showMoveToRootBanner -> stringResource(R.string.bookmark_drop_move_to_root)
                        selectedFolder == "All" -> "Saved pages"
                        else -> "$selectedFolder ($filteredCount)"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!showMoveToRootBanner && canRenameSelectedFolder) {
                Text(
                    text = stringResource(R.string.edit),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onRenameClick)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun FloatingBookmarkDragPreviewCard(
    bookmark: BookmarkEntity,
    localOffset: Offset,
    activeDropTarget: BookmarkDropTarget?
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 10.dp,
        tonalElevation = 6.dp,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (localOffset.x - 120.dp.toPx()).roundToInt().coerceAtLeast(12),
                    y = (localOffset.y - 32.dp.toPx()).roundToInt().coerceAtLeast(8)
                )
            }
            .width(260.dp)
            .graphicsLayer {
                scaleX = 1.04f
                scaleY = 1.04f
            }
            .border(
                1.5.dp,
                MaterialTheme.colorScheme.primary,
                RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SiteAvatar(
                title = bookmark.title,
                url = bookmark.url,
                size = 28.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bookmark.title.ifBlank { bookmark.url },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (val drop = activeDropTarget) {
                        is BookmarkDropTarget.OntoBookmark ->
                            stringResource(R.string.bookmark_new_folder_default)
                        is BookmarkDropTarget.ExistingFolder ->
                            drop.folderName
                        BookmarkDropTarget.MoveToRoot ->
                            stringResource(R.string.bookmark_folder_mobile_bookmarks)
                        null ->
                            UrlUtils.extractShortDomain(bookmark.url)
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
