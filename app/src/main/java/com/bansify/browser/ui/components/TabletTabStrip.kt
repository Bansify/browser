package com.bansify.browser.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.SmoothWheelAccumulator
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Desktop & Tablet Chrome-style horizontal top tab strip (`screenWidthDp >= 600` or Desktop mode).
 *
 * The active tab docks flush at the bottom of the strip with smooth concave shoulder fillets
 * matching the exact toolbar surface directly underneath (zero cut-off seam). Inactive tabs sit
 * cleanly on the strip backdrop separated by subtle vertical hairlines, matching Desktop Chrome.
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
    memoryBreakdown: AppMemoryBreakdown = AppMemoryBreakdown(),
    onRefreshMemory: () -> Unit = {},
    onTogglePinTab: (String) -> Unit = {},
    onDuplicateTab: (String) -> Unit = {},
    onNewTabToRight: (String) -> Unit = {},
    onCloseTabsToRight: (String) -> Unit = {},
    onReloadTab: (String) -> Unit = {},
    onBookmarkTab: (String) -> Unit = {},
    onCopyTabUrl: (String) -> Unit = {},
    onToggleDesktopSiteTab: (String) -> Unit = {},
    onHibernateTab: (String) -> Unit = {},
    onFreeUpRamNow: () -> Unit = {},
    onOpenPerformanceSettings: () -> Unit = {},
    onOpenAboutMemory: () -> Unit = {},
    onOpenInSplitView: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        while (true) {
            onRefreshMemory()
            delay(5_000L)
        }
    }
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val isIncognito = activeTab.isIncognito
    val appFont = resolveFontFamily(LocalAppFontStyle.current)
    val themeScheme = MaterialTheme.colorScheme
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val activeIndex = remember(visibleTabs, activeTab.id) {
        visibleTabs.indexOfFirst { it.id == activeTab.id }
    }
    val scrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tabSlotWidthPx = with(density) { 196.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var tabDropdownExpanded by remember { mutableStateOf(false) }
    var contextMenuTabId by remember { mutableStateOf<String?>(null) }
    var closingTabIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val wheelAccumulator = remember { SmoothWheelAccumulator(dampingRate = 18f) }
    var wheelDrainActive by remember { mutableStateOf(false) }
    val requestAnimatedCloseTab: (String) -> Unit = remember(onCloseTab) {
        { tabId ->
            if (tabId !in closingTabIds) {
                closingTabIds = closingTabIds + tabId
                scrollScope.launch {
                    delay(145L)
                    onCloseTab(tabId)
                    closingTabIds = closingTabIds - tabId
                }
            }
        }
    }
    LaunchedEffect(wheelDrainActive) {
        if (!wheelDrainActive) return@LaunchedEffect
        var lastFrameNanos = 0L
        try {
            while (wheelAccumulator.isActive) {
                withFrameNanos { frameNanos ->
                    val dt = if (lastFrameNanos == 0L) 1f / 60f else (frameNanos - lastFrameNanos) / 1_000_000_000f
                    lastFrameNanos = frameNanos
                    val step = wheelAccumulator.step(dt)
                    if (abs(step) > 0.01f) {
                        scrollScope.launch { scrollState.scrollBy(step) }
                    }
                }
            }
        } finally {
            wheelDrainActive = false
        }
    }

    // Dock the active tab seamlessly into the exact toolbar surface rendered directly beneath
    val activeDockSurface = when {
        isIncognito && activeTab.isNewTab -> IncognitoBackground
        isIncognito -> IncognitoSurface
        isSimpleTheme -> if (isDark) themeScheme.surfaceContainer else themeScheme.surface
        activeTab.isNewTab -> expressiveCanvasColor()
        else -> expressiveCanvasColor()
    }
    val stripBackdrop = when {
        isIncognito -> IncognitoSurfaceContainerHigh
        isSimpleTheme -> if (isDark) themeScheme.background else themeScheme.surfaceContainerHigh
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
                .height(42.dp)
                .then(
                    if (!isSimpleTheme && !isIncognito) {
                        Modifier.drawBehind {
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
                .padding(start = 8.dp, end = 8.dp, top = 5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Scrollable row of Chrome-style connected tabs + "+" button right after the last tab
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
                                        wheelAccumulator.addImpulse(delta * 104f)
                                        if (!wheelDrainActive) {
                                            wheelDrainActive = true
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .animateContentSize(tween(durationMillis = 170, easing = FastOutSlowInEasing)),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (isSimpleTheme) 0.dp else 2.dp)
            ) {
                visibleTabs.forEachIndexed { index, tab ->
                    key(tab.id) {
                        val isSelected = tab.id == activeTab.id
                        val showRightDivider = !isSelected &&
                            index < visibleTabs.lastIndex &&
                            index + 1 != activeIndex
                        TabletTabStripItem(
                            tab = tab,
                            index = index,
                            visibleTabs = visibleTabs,
                            isSelected = isSelected,
                            isClosing = tab.id in closingTabIds,
                            showRightDivider = showRightDivider,
                            isDragging = draggingTabId == tab.id,
                            dragOffsetX = dragOffsetX,
                            tabSlotWidthPx = tabSlotWidthPx,
                            isDark = isDark,
                            isSimpleTheme = isSimpleTheme,
                            isIncognito = isIncognito,
                            activeDockSurface = activeDockSurface,
                            appFont = appFont,
                            contextMenuExpanded = contextMenuTabId == tab.id,
                            memoryBreakdown = memoryBreakdown,
                            onContextMenuOpen = {
                                onRefreshMemory()
                                contextMenuTabId = tab.id
                            },
                            onContextMenuDismiss = { contextMenuTabId = null },
                            onSelectTab = onSelectTab,
                            onCloseTab = requestAnimatedCloseTab,
                            onCloseOtherTabs = onCloseOtherTabs,
                            onCloseTabsToRight = onCloseTabsToRight,
                            onNewTabToRight = onNewTabToRight,
                            onDuplicateTab = onDuplicateTab,
                            onTogglePinTab = onTogglePinTab,
                            onReloadTab = onReloadTab,
                            onBookmarkTab = onBookmarkTab,
                            onCopyTabUrl = onCopyTabUrl,
                            onToggleDesktopSiteTab = onToggleDesktopSiteTab,
                            onHibernateTab = onHibernateTab,
                            onDragStart = {
                                draggingTabId = tab.id
                                dragOffsetX = 0f
                            },
                            onDragEnd = {
                                draggingTabId = null
                                dragOffsetX = 0f
                            },
                            onDragDelta = { dragOffsetX += it },
                            onReorderTab = onReorderTab,
                            onOpenInSplitView = onOpenInSplitView
                        )
                    }
                }

                // "+" button right after the last tab (clean Chrome circle in Simple mode)
                val addFill = when {
                    isIncognito -> Color.Transparent
                    isSimpleTheme -> Color.Transparent
                    else -> themeScheme.primaryContainer
                }
                val addStroke = when {
                    isIncognito -> Color.Transparent
                    isSimpleTheme -> Color.Transparent
                    else -> themeScheme.primary.copy(alpha = if (isDark) 0.34f else 0.18f)
                }
                val addTint = when {
                    isIncognito -> IncognitoOnSurface
                    isSimpleTheme -> themeScheme.onSurfaceVariant
                    else -> themeScheme.onPrimaryContainer
                }

                Box(
                    modifier = Modifier
                        .padding(start = 6.dp, bottom = 4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .desktopHoverAndFocus(shape = CircleShape)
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

            Spacer(modifier = Modifier.width(6.dp))

            // Live OS process RAM pill + breakdown popover
            TabStripMemoryIndicator(
                visibleTabs = visibleTabs,
                activeTabId = activeTab.id,
                memoryBreakdown = memoryBreakdown,
                isDark = isDark,
                isIncognito = isIncognito,
                appFont = appFont,
                onRefreshMemory = onRefreshMemory,
                onSelectTab = onSelectTab,
                onHibernateTab = onHibernateTab,
                onFreeUpRamNow = onFreeUpRamNow,
                onOpenPerformanceSettings = onOpenPerformanceSettings,
                onOpenAboutMemory = onOpenAboutMemory
            )

            Spacer(modifier = Modifier.width(5.dp))

            // Right-pinned Tab Switcher Grid + Count Pill Button
            val gridFill = when {
                isIncognito -> IncognitoSurface
                isSimpleTheme -> if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                else -> themeScheme.secondaryContainer
            }
            val gridStroke = when {
                isIncognito -> Color.White.copy(alpha = 0.14f)
                isSimpleTheme -> Color.Transparent
                else -> themeScheme.primary.copy(alpha = if (isDark) 0.28f else 0.16f)
            }
            val gridTint = when {
                isIncognito -> IncognitoOnSurface
                isSimpleTheme -> themeScheme.onSurfaceVariant
                else -> themeScheme.onSecondaryContainer
            }

            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .height(28.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(gridFill)
                    .then(
                        if (!isSimpleTheme) Modifier.border(1.dp, gridStroke, BansifyTokens.FullShape)
                        else Modifier
                    )
                    .desktopHoverAndFocus(shape = BansifyTokens.FullShape)
                    .clickable {
                        BansifyFeedback.click()
                        onOpenTabGroupsGrid()
                    }
                    .padding(horizontal = 9.dp)
                    .testTag("tablet_strip_grid_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GridView,
                    contentDescription = stringResource(R.string.cd_tabs),
                    tint = gridTint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = visibleTabs.size.toString(),
                    fontFamily = appFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = gridTint
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Far-right Chrome-style grouped Tab Strip Dropdown
            Box {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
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
