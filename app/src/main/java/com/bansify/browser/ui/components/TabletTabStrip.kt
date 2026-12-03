package com.bansify.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import kotlin.math.roundToInt

/**
 * Chrome-style horizontal top tab strip rendered on tablet and foldable windows (`screenWidthDp >= 600`).
 * Displays each open tab in the current mode (Normal or Incognito) with its favicon, group accent dot,
 * title, close button, drag-to-reorder gesture, "+" new tab button at the end, and a grid button to
 * manage tab groups.
 */
@Composable
fun TabletTabStrip(
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTabClick: () -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit,
    onOpenTabGroupsGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val tabSlotWidthPx = with(density) { 188.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tablet_tab_strip")
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleTabs.forEachIndexed { index, tab ->
                    val isSelected = tab.id == activeTab.id
                    val isDragging = draggingTabId == tab.id
                    val defaultTitle = if (tab.isIncognito) {
                        stringResource(R.string.new_incognito_tab)
                    } else {
                        stringResource(R.string.new_tab)
                    }
                    val groupColor = tab.groupColor?.let { Color(it) }

                    Surface(
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = when {
                            groupColor != null -> BorderStroke(1.5.dp, groupColor)
                            isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            else -> null
                        },
                        shadowElevation = if (isDragging) 6.dp else if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .zIndex(if (isDragging) 10f else if (isSelected) 2f else 1f)
                            .offset {
                                IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0)
                            }
                            .widthIn(min = 140.dp, max = 210.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                            .clickable { onSelectTab(tab.id) }
                            .pointerInput(tab.id, visibleTabs.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingTabId = tab.id
                                        dragOffsetX = 0f
                                    },
                                    onDragCancel = {
                                        draggingTabId = null
                                        dragOffsetX = 0f
                                    },
                                    onDragEnd = {
                                        draggingTabId = null
                                        dragOffsetX = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount.x
                                        val currentIdx = visibleTabs.indexOfFirst { it.id == tab.id }
                                        if (currentIdx >= 0 && tabSlotWidthPx > 0f) {
                                            if (dragOffsetX > tabSlotWidthPx * 0.65f && currentIdx < visibleTabs.lastIndex) {
                                                val targetId = visibleTabs[currentIdx + 1].id
                                                onReorderTab(tab.id, targetId)
                                                dragOffsetX -= tabSlotWidthPx
                                            } else if (dragOffsetX < -tabSlotWidthPx * 0.65f && currentIdx > 0) {
                                                val targetId = visibleTabs[currentIdx - 1].id
                                                onReorderTab(tab.id, targetId)
                                                dragOffsetX += tabSlotWidthPx
                                            }
                                        }
                                    }
                                )
                            }
                            .testTag("tablet_strip_tab_${tab.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(start = 10.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (groupColor != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(groupColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            if (tab.isIncognito && tab.isNewTab) {
                                IncognitoIcon(
                                    size = 16.dp,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                SiteAvatar(
                                    title = tab.title,
                                    url = tab.url,
                                    favicon = tab.favicon,
                                    size = 18.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tab.title.ifBlank { defaultTitle },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tablet_strip_close_${tab.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_close_tab),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // "+" button right after the last tab in the strip
            IconButton(
                onClick = onNewTabClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tablet_strip_new_tab_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_tab),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Tab Groups / Grid overview button at the trailing end of the strip
            IconButton(
                onClick = onOpenTabGroupsGrid,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tablet_strip_grid_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.GridView,
                    contentDescription = stringResource(R.string.cd_tabs),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
