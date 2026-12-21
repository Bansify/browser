package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.IncognitoSurfaceContainerHigh
import com.bansify.browser.ui.theme.LocalAppFontStyle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveFontFamily
import kotlin.math.abs
import kotlinx.coroutines.launch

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
    onCloseOtherTabs: (String) -> Unit = {},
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
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tabSlotWidthPx = with(density) { 196.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var tabDropdownExpanded by remember { mutableStateOf(false) }
    var contextMenuTabId by remember { mutableStateOf<String?>(null) }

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
                    .horizontalScroll(scrollState)
                    .pointerInput(scrollState) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Scroll) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val delta = if (abs(change.scrollDelta.x) > abs(change.scrollDelta.y)) {
                                        change.scrollDelta.x
                                    } else {
                                        change.scrollDelta.y
                                    }
                                    if (abs(delta) > 0.001f) {
                                        change.consume()
                                        scrollScope.launch {
                                            scrollState.animateScrollBy(delta * 120f)
                                        }
                                    }
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleTabs.forEachIndexed { index, tab ->
                    TabletTabStripItem(
                        tab = tab,
                        index = index,
                        visibleTabs = visibleTabs,
                        isSelected = tab.id == activeTab.id,
                        isDragging = draggingTabId == tab.id,
                        dragOffsetX = dragOffsetX,
                        tabSlotWidthPx = tabSlotWidthPx,
                        isDark = isDark,
                        isSimpleTheme = isSimpleTheme,
                        isIncognito = isIncognito,
                        activeDockSurface = activeDockSurface,
                        appFont = appFont,
                        contextMenuExpanded = contextMenuTabId == tab.id,
                        onContextMenuOpen = { contextMenuTabId = tab.id },
                        onContextMenuDismiss = { contextMenuTabId = null },
                        onSelectTab = onSelectTab,
                        onCloseTab = onCloseTab,
                        onCloseOtherTabs = onCloseOtherTabs,
                        onNewTabClick = onNewTabClick,
                        onDragStart = {
                            draggingTabId = tab.id
                            dragOffsetX = 0f
                        },
                        onDragEnd = {
                            draggingTabId = null
                            dragOffsetX = 0f
                        },
                        onDragDelta = { dragOffsetX += it },
                        onReorderTab = onReorderTab
                    )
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

            Spacer(modifier = Modifier.width(6.dp))

            // Far-right Chrome-style grouped Tab Strip Dropdown
            Box {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(gridFill)
                        .border(1.dp, gridStroke, CircleShape)
                        .desktopHoverAndFocus(shape = CircleShape)
                        .clickable {
                            BansifyFeedback.click()
                            tabDropdownExpanded = !tabDropdownExpanded
                        }
                        .testTag("tablet_strip_dropdown_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "All open tabs",
                        tint = gridTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                TabStripAllTabsDropdown(
                    expanded = tabDropdownExpanded,
                    tabs = tabs,
                    activeTab = activeTab,
                    onDismiss = { tabDropdownExpanded = false },
                    onSelectTab = { tabId ->
                        tabDropdownExpanded = false
                        onSelectTab(tabId)
                    },
                    onCloseTab = onCloseTab,
                    onCloseOtherTabs = { keepId ->
                        tabDropdownExpanded = false
                        onCloseOtherTabs(keepId)
                    },
                    onReorderTab = onReorderTab,
                    onNewTabClick = {
                        tabDropdownExpanded = false
                        onNewTabClick()
                    }
                )
            }
        }
    }
}
