package com.bansify.browser.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.bansify.browser.R
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.computeShortcutSwapTarget
import com.bansify.browser.ui.components.desktopHoverAndFocus
import com.bansify.browser.ui.components.desktopRightClick
import com.bansify.browser.ui.components.reorderListItems
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt

/**
 * Quick Shortcuts Part 1 — Home Shortcuts Dock Card:
 * - External heading ("Home Shortcuts" + "Add Shortcut") lives cleanly outside above this card.
 * - Houses 1 horizontal row (**6 items per page**) flowing onto swipeable pages via [HorizontalPager]
 *   with centered animated dots when > 6 shortcuts exist, matching [HomeBookmarksDockCard].
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeShortcutsDockCard(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit = {},
    onReorderShortcuts: (List<ShortcutEntity>) -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val cardContainer = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.78f else 0.9f)
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val activeDotColor = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val inactiveDotColor = if (isSimple) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    } else if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        BansifyTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 6
    val pages: List<List<ShortcutEntity>> = remember(shortcuts) {
        shortcuts.chunked(columnsPerRow)
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size.coerceAtLeast(1) })
    LaunchedEffect(pages.size) {
        val safeMax = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > safeMax) {
            pagerState.scrollToPage(safeMax)
        }
    }

    Surface(
        shape = dockShape,
        color = cardContainer,
        shadowElevation = if (isSimple && !isDark) 2.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val waveColor = if (isDark) {
                            BansifyTokens.CardBlue.copy(alpha = 0.07f)
                        } else {
                            BansifyTokens.CardBlue.copy(alpha = 0.38f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.35f,
                                crestRatio = 0.30f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("ntp_most_visited_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("ntp_most_visited_row"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                pages.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(61.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                BansifyFeedback.click()
                                onAddClick()
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("ntp_shortcuts_empty_row"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.home_add_shortcut_action),
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.home_shortcuts_empty),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                pages.size == 1 -> {
                    ShortcutSingleRowPage(
                        pageItems = pages.first(),
                        columnsPerRow = columnsPerRow,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl,
                        onEditShortcut = onEditShortcut,
                        onDeleteShortcut = onDeleteShortcut,
                        onReorderPageItems = { reorderedPage ->
                            onReorderShortcuts(reorderedPage)
                        }
                    )
                }

                else -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(61.dp)
                            .testTag("ntp_shortcuts_pager"),
                        verticalAlignment = Alignment.CenterVertically
                    ) { pageIndex ->
                        val pageStart = pageIndex * columnsPerRow
                        val pageItems = pages[pageIndex]
                        ShortcutSingleRowPage(
                            pageItems = pageItems,
                            columnsPerRow = columnsPerRow,
                            labelColor = labelColor,
                            onOpenUrl = onOpenUrl,
                            onEditShortcut = onEditShortcut,
                            onDeleteShortcut = onDeleteShortcut,
                            onReorderPageItems = { reorderedPage ->
                                val updated = shortcuts.toMutableList()
                                reorderedPage.forEachIndexed { idx, item ->
                                    val globalIdx = pageStart + idx
                                    if (globalIdx in updated.indices) {
                                        updated[globalIdx] = item
                                    }
                                }
                                onReorderShortcuts(updated)
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .testTag("ntp_shortcuts_pager_dots")
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pages.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (isSelected) 20.dp else 7.dp,
                                label = "shortcut_page_dot_width"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) activeDotColor else inactiveDotColor)
                                    .testTag("ntp_shortcut_page_dot_$index")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutSingleRowPage(
    pageItems: List<ShortcutEntity>,
    columnsPerRow: Int,
    labelColor: Color,
    onOpenUrl: (String) -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit = {},
    onReorderPageItems: (List<ShortcutEntity>) -> Unit = {}
) {
    var localItems by remember(pageItems) { mutableStateOf(pageItems) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragMoved by remember { mutableStateOf(false) }
    var contextMenuShortcutId by remember { mutableStateOf<Long?>(null) }
    val slotWidthPx = if (columnsPerRow > 0 && rowWidthPx > 0f) rowWidthPx / columnsPerRow else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(61.dp)
            .onSizeChanged { rowWidthPx = it.width.toFloat() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        localItems.forEachIndexed { _, shortcut ->
            val rawLabel = shortcut.title.ifBlank { shortcut.url.hostLabel() }
            val shortLabel = rawLabel.firstWordLabel()
            val isDragging = draggingId == shortcut.id
            val tileShape = RoundedCornerShape(14.dp)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(61.dp)
                    .zIndex(if (isDragging) 2f else 0f)
                    .offset {
                        IntOffset(x = if (isDragging) dragOffsetX.roundToInt() else 0, y = 0)
                    }
                    .graphicsLayer {
                        val scale = if (isDragging) 1.08f else 1f
                        scaleX = scale
                        scaleY = scale
                        shadowElevation = if (isDragging) 8f else 0f
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(tileShape)
                        .desktopHoverAndFocus(shape = tileShape)
                        .desktopRightClick(key = "shortcut_rc_${shortcut.id}") {
                            contextMenuShortcutId = shortcut.id
                        }
                        .pointerInput(shortcut.id, localItems.size, slotWidthPx) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    BansifyFeedback.selection()
                                    draggingId = shortcut.id
                                    dragOffsetX = 0f
                                    dragMoved = false
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX += dragAmount.x
                                    val currentIdx = localItems.indexOfFirst { it.id == shortcut.id }
                                    if (currentIdx >= 0 && slotWidthPx > 1f) {
                                        val targetIdx = computeShortcutSwapTarget(
                                            currentIndex = currentIdx,
                                            dragOffsetPx = dragOffsetX,
                                            slotWidthPx = slotWidthPx,
                                            itemCount = localItems.size
                                        )
                                        if (targetIdx != currentIdx) {
                                            val reordered = reorderListItems(localItems, currentIdx, targetIdx)
                                            localItems = reordered
                                            dragOffsetX -= (targetIdx - currentIdx) * slotWidthPx
                                            dragMoved = true
                                            BansifyFeedback.dialTick()
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val moved = dragMoved
                                    val finalItems = localItems
                                    draggingId = null
                                    dragOffsetX = 0f
                                    dragMoved = false
                                    if (moved) {
                                        onReorderPageItems(finalItems)
                                    } else {
                                        onEditShortcut(shortcut)
                                    }
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffsetX = 0f
                                    dragMoved = false
                                    localItems = pageItems
                                }
                            )
                        }
                        .combinedClickable(
                            onClick = {
                                BansifyFeedback.click()
                                onOpenUrl(shortcut.url)
                            },
                            onLongClick = { onEditShortcut(shortcut) }
                        )
                        .padding(vertical = 2.dp)
                        .testTag("ntp_shortcut_tile_${shortcut.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SiteAvatar(
                        title = rawLabel,
                        url = shortcut.url,
                        accentColor = shortcut.accentColor,
                        size = 40.dp
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = shortLabel,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                DropdownMenu(
                    expanded = contextMenuShortcutId == shortcut.id,
                    onDismissRequest = { contextMenuShortcutId = null }
                ) {
                    DropdownMenuItem(
                        text = { Text("Open") },
                        leadingIcon = { Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            contextMenuShortcutId = null
                            onOpenUrl(shortcut.url)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            contextMenuShortcutId = null
                            onEditShortcut(shortcut)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            contextMenuShortcutId = null
                            onDeleteShortcut(shortcut.id)
                        }
                    )
                }
            }
        }

        val emptySlots = (columnsPerRow - localItems.size).coerceAtLeast(0)
        repeat(emptySlots) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
