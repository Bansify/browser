package com.bansify.browser.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoSurface
import kotlin.math.roundToInt

@Composable
internal fun TabletTabStripItem(
    tab: BrowserTab,
    index: Int,
    visibleTabs: List<BrowserTab>,
    isSelected: Boolean,
    isClosing: Boolean = false,
    showRightDivider: Boolean = false,
    isDragging: Boolean,
    dragOffsetX: Float,
    tabSlotWidthPx: Float,
    isDark: Boolean,
    isSimpleTheme: Boolean,
    isIncognito: Boolean,
    activeDockSurface: Color,
    appFont: FontFamily,
    contextMenuExpanded: Boolean,
    memoryBreakdown: AppMemoryBreakdown,
    onContextMenuOpen: () -> Unit,
    onContextMenuDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onCloseTabsToRight: (String) -> Unit,
    onNewTabToRight: (String) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onReloadTab: (String) -> Unit,
    onBookmarkTab: (String) -> Unit,
    onCopyTabUrl: (String) -> Unit,
    onToggleDesktopSiteTab: (String) -> Unit,
    onHibernateTab: (String) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit,
    onOpenInSplitView: (String) -> Unit = {}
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

    val useChromeTabs = isSimpleTheme || isIncognito
    val tabShape = if (isSelected) {
        RoundedCornerShape(
            topStart = if (useChromeTabs) 10.dp else 14.dp,
            topEnd = if (useChromeTabs) 10.dp else 14.dp,
            bottomStart = 0.dp,
            bottomEnd = 0.dp
        )
    } else {
        RoundedCornerShape(
            topStart = if (useChromeTabs) 8.dp else 12.dp,
            topEnd = if (useChromeTabs) 8.dp else 12.dp,
            bottomStart = if (useChromeTabs) 8.dp else 8.dp,
            bottomEnd = if (useChromeTabs) 8.dp else 8.dp
        )
    }

    val tabBg = when {
        isSelected && useChromeTabs -> Color.Transparent // Drawn with smooth concave shoulders in drawBehind
        isSelected -> activeDockSurface
        isIncognito -> Color.Transparent
        isSimpleTheme -> Color.Transparent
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
        useChromeTabs -> Color.Transparent
        isSelected -> themeScheme.primary.copy(alpha = if (isDark) 0.30f else 0.18f)
        else -> accentTone.copy(alpha = if (isDark) 0.18f else 0.12f)
    }
    val dividerColor = if (isDark || isIncognito) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Black.copy(alpha = 0.18f)
    }

    val enterProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, tween(durationMillis = 155, easing = FastOutSlowInEasing))
    }
    val closeAlpha by animateFloatAsState(
        targetValue = if (isClosing) 0f else 1f,
        animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing),
        label = "tab_close_alpha"
    )
    val closeScale by animateFloatAsState(
        targetValue = if (isClosing) 0.88f else 1f,
        animationSpec = tween(durationMillis = 135, easing = FastOutSlowInEasing),
        label = "tab_close_scale"
    )
    val animatedHorizontalPad by animateDpAsState(
        targetValue = if (isSelected && useChromeTabs) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "tab_shoulder_pad"
    )

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 10f else if (isSelected) 3f else 1f)
            .graphicsLayer {
                val p = enterProgress.value
                alpha = p * closeAlpha
                val s = (0.94f + 0.06f * p) * closeScale
                scaleX = s
                scaleY = s
            }
            .offset {
                IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0)
            }
            .padding(horizontal = animatedHorizontalPad)
            .padding(bottom = if (isSelected || useChromeTabs) 0.dp else 3.dp)
            .animateContentSize(tween(durationMillis = 165, easing = FastOutSlowInEasing))
            .then(
                when {
                    isClosing -> Modifier.width(0.dp)
                    tab.isPinned -> Modifier.width(46.dp)
                    else -> Modifier.widthIn(min = 148.dp, max = 216.dp)
                }
            )
            .height(if (isSelected || useChromeTabs) 36.dp else 34.dp)
            .drawBehind {
                if (useChromeTabs && isSelected) {
                    val shoulder = 8.dp.toPx()
                    val topR = 10.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(-shoulder, h)
                        quadraticTo(0f, h, 0f, h - shoulder)
                        lineTo(0f, topR)
                        quadraticTo(0f, 0f, topR, 0f)
                        lineTo(w - topR, 0f)
                        quadraticTo(w, 0f, w, topR)
                        lineTo(w, h - shoulder)
                        quadraticTo(w, h, w + shoulder, h)
                        close()
                    }
                    drawPath(path = path, color = activeDockSurface)
                    if (groupColor != null) {
                        drawRect(
                            color = groupColor.copy(alpha = 0.9f),
                            topLeft = Offset(topR * 0.6f, 0f),
                            size = Size(w - topR * 1.2f, 2.5.dp.toPx())
                        )
                    }
                } else if (useChromeTabs) {
                    if (groupColor != null) {
                        drawRect(
                            color = groupColor.copy(alpha = 0.65f),
                            topLeft = Offset(8.dp.toPx(), 0f),
                            size = Size((size.width - 16.dp.toPx()).coerceAtLeast(0f), 2.dp.toPx())
                        )
                    }
                    if (showRightDivider) {
                        val divH = 16.dp.toPx()
                        val divTop = (size.height - divH) / 2f
                        drawRect(
                            color = dividerColor,
                            topLeft = Offset(size.width - 0.5.dp.toPx(), divTop),
                            size = Size(1.dp.toPx(), divH)
                        )
                    }
                } else {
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
            .then(
                if (!useChromeTabs) {
                    Modifier
                        .clip(tabShape)
                        .background(tabBg)
                        .border(
                            width = if (isSelected) 0.8.dp else 1.dp,
                            color = tabBorderColor,
                            shape = tabShape
                        )
                } else {
                    Modifier
                }
            )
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
            .padding(
                start = if (tab.isPinned) 8.dp else 10.dp,
                end = if (tab.isPinned) 8.dp else 6.dp
            )
            .testTag("tablet_strip_tab_${tab.id}"),
        contentAlignment = if (tab.isPinned) Alignment.Center else Alignment.CenterStart
    ) {
        if (tab.isPinned) {
            Box(contentAlignment = Alignment.Center) {
                if (tab.isIncognito && tab.isNewTab) {
                    IncognitoIcon(size = 16.dp, tint = tabTextColor)
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url,
                        favicon = tab.favicon,
                        size = 17.dp
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = "Pinned tab",
                    tint = if (isSelected) themeScheme.primary else tabTextColor.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-5).dp)
                        .size(10.dp)
                )
            }
        } else {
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
                        size = 16.dp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tab.title.ifBlank { defaultTitle },
                    fontFamily = appFont,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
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
                        .desktopHoverAndFocus(shape = CircleShape)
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
                        tint = tabTextColor.copy(alpha = if (isSelected) 0.85f else 0.65f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        val hasTabsToRight = visibleTabs.drop(index + 1).any { !it.isPinned }
        val hasOtherClosableTabs = visibleTabs.any { it.id != tab.id && !it.isPinned }
        TabletTabContextMenu(
            expanded = contextMenuExpanded,
            tab = tab,
            isSelected = isSelected,
            hasTabsToRight = hasTabsToRight,
            hasOtherClosableTabs = hasOtherClosableTabs,
            memoryBreakdown = memoryBreakdown,
            onDismiss = onContextMenuDismiss,
            onNewTabToRight = onNewTabToRight,
            onDuplicateTab = onDuplicateTab,
            onTogglePinTab = onTogglePinTab,
            onReloadTab = onReloadTab,
            onBookmarkTab = onBookmarkTab,
            onCopyTabUrl = onCopyTabUrl,
            onToggleDesktopSiteTab = onToggleDesktopSiteTab,
            onHibernateTab = onHibernateTab,
            onCloseTab = onCloseTab,
            onCloseOtherTabs = onCloseOtherTabs,
            onCloseTabsToRight = onCloseTabsToRight,
            canOpenInSplitView = visibleTabs.size > 1,
            onOpenInSplitView = onOpenInSplitView
        )
    }
}
