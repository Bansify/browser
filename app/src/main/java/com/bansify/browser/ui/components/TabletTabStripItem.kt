package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurface
import kotlin.math.roundToInt

@Composable
internal fun TabletTabStripItem(
    tab: BrowserTab,
    index: Int,
    visibleTabs: List<BrowserTab>,
    isSelected: Boolean,
    isDragging: Boolean,
    dragOffsetX: Float,
    tabSlotWidthPx: Float,
    isDark: Boolean,
    isSimpleTheme: Boolean,
    isIncognito: Boolean,
    activeDockSurface: Color,
    appFont: FontFamily,
    contextMenuExpanded: Boolean,
    onContextMenuOpen: () -> Unit,
    onContextMenuDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onNewTabClick: () -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit
) {
    val themeScheme = MaterialTheme.colorScheme
    val defaultTitle = if (tab.isIncognito) {
        stringResource(R.string.new_incognito_tab)
    } else {
        stringResource(R.string.new_tab)
    }

    val tabPastel = remember(tab.id, tab.url, index) {
        if (tab.isNewTab) bansifyPastelPair(index) else bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
    }
    val groupColor = tab.groupColor?.let { Color(it) }
    val accentTone = groupColor ?: if (isDark) tabPastel.container else tabPastel.onContainer

    // Active tab docks flush at the bottom (0.dp bottom corners) and matches toolbarSurface
    val tabShape = if (isSelected) {
        RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    } else {
        RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    }

    val tabBg = when {
        isSelected -> activeDockSurface
        isIncognito -> IncognitoSurface.copy(alpha = 0.72f)
        isSimpleTheme -> if (isDark) {
            lerp(themeScheme.surfaceContainer, themeScheme.primary, 0.04f)
        } else {
            lerp(themeScheme.surfaceContainerLow, themeScheme.primary, 0.03f)
        }
        isDark -> lerp(themeScheme.surfaceContainer, tabPastel.container, 0.12f)
        else -> lerp(themeScheme.surfaceContainerLowest, themeScheme.primaryContainer, 0.34f)
    }

    val tabTextColor = when {
        isIncognito && isSelected -> IncognitoOnSurface
        isIncognito -> IncognitoOnSurfaceVariant
        isSelected -> themeScheme.onSurface
        isSimpleTheme -> themeScheme.onSurfaceVariant
        isDark -> themeScheme.onSurfaceVariant
        else -> themeScheme.onSurface.copy(alpha = 0.80f)
    }
    val tabBorderColor = when {
        isIncognito && isSelected -> IncognitoPrimary.copy(alpha = 0.28f)
        isIncognito -> Color.White.copy(alpha = 0.09f)
        isSimpleTheme && isSelected -> themeScheme.primary.copy(alpha = if (isDark) 0.32f else 0.22f)
        isSimpleTheme -> themeScheme.outlineVariant.copy(alpha = if (isDark) 0.85f else 0.78f)
        isSelected -> themeScheme.primary.copy(alpha = if (isDark) 0.30f else 0.18f)
        else -> accentTone.copy(alpha = if (isDark) 0.18f else 0.12f)
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 10f else if (isSelected) 3f else 1f)
            .offset {
                IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0)
            }
            .padding(bottom = if (isSelected) 0.dp else 3.dp)
            .widthIn(min = 148.dp, max = 216.dp)
            .height(if (isSelected) 40.dp else 34.dp)
            .clip(tabShape)
            .background(tabBg)
            .border(
                width = if (isSelected) 0.8.dp else 1.dp,
                color = tabBorderColor,
                shape = tabShape
            )
            .drawBehind {
                if (isIncognito) {
                    if (isSelected || groupColor != null) {
                        drawRect(
                            color = (groupColor ?: IncognitoPrimary).copy(alpha = if (isSelected) 0.85f else 0.50f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, if (isSelected) 2.5.dp.toPx() else 2.dp.toPx())
                        )
                    }
                } else if (isSimpleTheme) {
                    val barColor = groupColor ?: if (isSelected) themeScheme.primary else null
                    if (barColor != null) {
                        drawRect(
                            color = barColor.copy(alpha = if (isSelected) 0.92f else 0.55f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, if (isSelected) 2.5.dp.toPx() else 2.dp.toPx())
                        )
                    }
                } else {
                    // Theme-aware expressive top accent strip + subtle corner flower
                    val topBarColor = groupColor ?: if (isSelected) themeScheme.primary else themeScheme.primaryContainer
                    drawRect(
                        color = topBarColor.copy(alpha = if (isSelected) (if (isDark) 0.82f else 0.95f) else 0.45f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, if (isSelected) 3.dp.toPx() else 2.dp.toPx())
                    )
                    drawPath(
                        path = buildPolarFlowerPath(
                            cx = size.width - 18.dp.toPx(),
                            cy = size.height * 0.52f,
                            baseRadius = 14.dp.toPx(),
                            amplitude = 2.4.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        ),
                        color = themeScheme.primaryContainer.copy(
                            alpha = if (isSelected) (if (isDark) 0.24f else 0.52f) else (if (isDark) 0.14f else 0.30f)
                        )
                    )
                }
            }
            .desktopHoverAndFocus(shape = tabShape)
            .desktopRightClick(key = "tab_rc_${tab.id}") {
                onContextMenuOpen()
            }
            .clickable {
                BansifyFeedback.selection()
                onSelectTab(tab.id)
            }
            .pointerInput(tab.id, visibleTabs.size) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDragCancel = { onDragEnd() },
                    onDragEnd = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nextOffset = dragOffsetX + dragAmount.x
                        onDragDelta(dragAmount.x)
                        val currentIdx = visibleTabs.indexOfFirst { it.id == tab.id }
                        if (currentIdx >= 0 && tabSlotWidthPx > 0f) {
                            if (nextOffset > tabSlotWidthPx * 0.65f && currentIdx < visibleTabs.lastIndex) {
                                val targetId = visibleTabs[currentIdx + 1].id
                                onReorderTab(tab.id, targetId)
                                onDragDelta(-tabSlotWidthPx)
                            } else if (nextOffset < -tabSlotWidthPx * 0.65f && currentIdx > 0) {
                                val targetId = visibleTabs[currentIdx - 1].id
                                onReorderTab(tab.id, targetId)
                                onDragDelta(tabSlotWidthPx)
                            }
                        }
                    }
                )
            }
            .padding(start = 10.dp, end = 6.dp)
            .testTag("tablet_strip_tab_${tab.id}"),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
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
                    tint = tabTextColor
                )
            } else {
                SiteAvatar(
                    title = tab.title,
                    url = tab.url,
                    favicon = tab.favicon,
                    size = 19.dp
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = tab.title.ifBlank { defaultTitle },
                fontFamily = appFont,
                fontSize = 12.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = tabTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        BansifyFeedback.click()
                        onCloseTab(tab.id)
                    }
                    .testTag("tablet_strip_close_${tab.id}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_close_tab),
                    tint = tabTextColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        DropdownMenu(
            expanded = contextMenuExpanded,
            onDismissRequest = onContextMenuDismiss,
            shape = RoundedCornerShape(16.dp),
            containerColor = themeScheme.surfaceContainerHigh,
            modifier = Modifier.width(200.dp)
        ) {
            TabStripSimpleMenuItem(
                icon = Icons.Default.Add,
                label = stringResource(R.string.new_tab),
                onClick = {
                    onContextMenuDismiss()
                    onNewTabClick()
                }
            )
            TabStripSimpleMenuItem(
                icon = Icons.Default.Close,
                label = stringResource(R.string.close_tab),
                onClick = {
                    onContextMenuDismiss()
                    onCloseTab(tab.id)
                }
            )
            if (visibleTabs.size > 1) {
                TabStripSimpleMenuItem(
                    icon = Icons.Outlined.CloseFullscreen,
                    label = "Close other tabs",
                    onClick = {
                        onContextMenuDismiss()
                        onCloseOtherTabs(tab.id)
                    }
                )
            }
        }
    }
}
