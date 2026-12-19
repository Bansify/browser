package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.IncognitoSurfaceContainerHigh
import com.bansify.browser.ui.theme.LocalAppFontStyle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveFontFamily
import kotlin.math.roundToInt

/**
 * Desktop & Tablet Chrome-style horizontal top tab strip (`screenWidthDp >= 600` or Desktop mode).
 *
 * Designed so the active tab docks flush at the bottom of the strip (`bottomStart = 0.dp, bottomEnd = 0.dp`)
 * and shares the exact background color of the toolbar below it (zero cut-off seam), while each tab
 * is infused with Bansify's colorful Material 3 Expressive pastel palette, subtle floral & fluid
 * watermarks, real website favicons, and a clean 12-lobe scallop flower "+" button right after the tabs.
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
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val isIncognito = activeTab.isIncognito
    val appFont = resolveFontFamily(LocalAppFontStyle.current)
    val themeScheme = MaterialTheme.colorScheme
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val tabSlotWidthPx = with(density) { 196.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    // Dock the active tab seamlessly into the exact surface rendered directly beneath the strip
    val activeDockSurface = when {
        isIncognito && activeTab.isNewTab -> IncognitoBackground
        isIncognito -> IncognitoSurface
        activeTab.isNewTab -> expressiveCanvasColor()
        isSimpleTheme -> if (isDark) themeScheme.surfaceContainerLow else themeScheme.surface
        else -> expressiveCanvasColor()
    }
    val stripBackdrop = when {
        isIncognito -> IncognitoSurfaceContainerHigh
        isSimpleTheme -> lerp(
            if (isDark) themeScheme.surfaceContainerLowest else themeScheme.surfaceContainerHigh,
            themeScheme.primary,
            if (isDark) 0.08f else 0.06f
        )
        else -> lerp(
            themeScheme.surfaceContainerHigh,
            themeScheme.primary,
            if (isDark) 0.14f else 0.09f
        )
    }

    Surface(
        color = stripBackdrop,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tablet_tab_strip")
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(46.dp)
                .then(
                    if (!isSimpleTheme && !isIncognito) {
                        Modifier.drawBehind {
                            // Subtle ambient fluid wave tinted with the active theme primary
                            drawPath(
                                path = buildWaveRibbonPath(
                                    width = size.width,
                                    height = size.height,
                                    startXRatio = 0.55f,
                                    crestRatio = 0.26f
                                ),
                                color = themeScheme.primaryContainer.copy(alpha = if (isDark) 0.22f else 0.45f)
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(start = 8.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Scrollable row of tabs + "+" button right after the last tab (authentic Desktop Chrome layout)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.Bottom,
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
                            .clickable {
                                BansifyFeedback.selection()
                                onSelectTab(tab.id)
                            }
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
                    }
                }

                // "+" button right after the last tab
                val addFill = when {
                    isIncognito -> IncognitoSurface
                    isSimpleTheme -> themeScheme.surfaceContainerHigh
                    else -> themeScheme.primaryContainer
                }
                val addStroke = when {
                    isIncognito -> Color.White.copy(alpha = 0.14f)
                    isSimpleTheme -> themeScheme.outlineVariant
                    else -> themeScheme.primary.copy(alpha = if (isDark) 0.34f else 0.18f)
                }
                val addTint = when {
                    isIncognito -> IncognitoOnSurface
                    isSimpleTheme -> themeScheme.primary
                    else -> themeScheme.onPrimaryContainer
                }

                Box(
                    modifier = Modifier
                        .padding(start = 2.dp, bottom = 3.dp)
                        .size(34.dp)
                        .then(
                            if (isSimpleTheme || isIncognito) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(addFill, RoundedCornerShape(10.dp))
                                    .border(1.dp, addStroke, RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable {
                            BansifyFeedback.click()
                            onNewTabClick()
                        }
                        .testTag("tablet_strip_new_tab_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimpleTheme && !isIncognito) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = addFill)
                            drawPath(path = flower, color = addStroke, style = Stroke(width = 1.1.dp.toPx()))
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.new_tab),
                        tint = addTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right-pinned Tab Switcher Grid + Count Pill Button
            val gridFill = when {
                isIncognito -> IncognitoSurface
                isSimpleTheme -> themeScheme.surfaceContainerHigh
                else -> themeScheme.secondaryContainer
            }
            val gridStroke = when {
                isIncognito -> Color.White.copy(alpha = 0.14f)
                isSimpleTheme -> themeScheme.outlineVariant
                else -> themeScheme.primary.copy(alpha = if (isDark) 0.28f else 0.16f)
            }
            val gridTint = when {
                isIncognito -> IncognitoOnSurface
                isSimpleTheme -> themeScheme.primary
                else -> themeScheme.onSecondaryContainer
            }

            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .height(32.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(gridFill)
                    .border(1.dp, gridStroke, BansifyTokens.FullShape)
                    .clickable {
                        BansifyFeedback.click()
                        onOpenTabGroupsGrid()
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("tablet_strip_grid_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GridView,
                    contentDescription = stringResource(R.string.cd_tabs),
                    tint = gridTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = visibleTabs.size.toString(),
                    fontFamily = appFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = gridTint
                )
            }
        }
    }
}
