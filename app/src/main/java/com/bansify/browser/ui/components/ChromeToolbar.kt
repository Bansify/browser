package com.bansify.browser.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Bansify Expressive Browser Toolbar with full Chrome gestures:
 * - Entire header (home or webpage): horizontal swipe moves the whole header and peeks adjacent tab pages.
 * - Address bar: tap for Omnibox, vertical swipe for Tab Switcher, long-press for context menu.
 * - Tab switcher button: tap or immediate vertical slide opens Tab Switcher; hold opens quick options popup
 *   (`Close tab`, `New tab`, `New Incognito tab`, `Add tab to new group`) with exact screen-space hit-testing.
 * - 3-dot button: hold or drag down opens overflow menu with exact boundsInRoot hit-testing (leaving menu clears selection).
 *
 * Delegates row rendering to [ChromeToolbarNewTabRow] and [ChromeToolbarWebPageRow].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeToolbar(
    state: ChromeToolbarState,
    settings: BrowserSettings,
    @Suppress("UNUSED_PARAMETER") accountState: BansifyAccountState,
    actions: ChromeToolbarActions,
    swipeState: ChromeToolbarSwipeState = ChromeToolbarSwipeState(),
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    overflowMenuContent: @Composable () -> Unit
) {
    val activeTab = state.activeTab
    val isBottomPlacement = state.isBottomPlacement
    val inScrollableHome = state.inScrollableHome
    val isTabletTabStripVisible = state.isTabletTabStripVisible
    val findInPage = state.findInPage
    val prevTabPreview = swipeState.prevTabPreview
    val nextTabPreview = swipeState.nextTabPreview
    val headerDragOffsetX = swipeState.headerDragOffsetX
    val translateHeaderContent = swipeState.translateHeaderContent

    var tabQuickMenuExpanded by remember { mutableStateOf(false) }
    var addressBarMenuExpanded by remember { mutableStateOf(false) }
    var headerWidthPx by remember { mutableFloatStateOf(0f) }
    var tabButtonScreenOrigin by remember { mutableStateOf(Offset.Zero) }
    var overflowButtonRootOrigin by remember { mutableStateOf(Offset.Zero) }

    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    val toolbarBg = when {
        inScrollableHome -> Color.Transparent
        activeTab.isIncognito -> if (activeTab.isNewTab) IncognitoBackground else IncognitoSurface
        activeTab.isNewTab -> expressiveCanvasColor()
        isSimple -> if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
        isBottomPlacement -> if (isDark) BansifyTokens.DarkSurfaceContainerLow else BansifyTokens.LightSurfaceContainerLow
        else -> expressiveCanvasColor()
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible || inScrollableHome -> Modifier
        else -> Modifier.statusBarsPadding()
    }

    val urlPillBg = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        isSimple -> MaterialTheme.colorScheme.surfaceContainerLow
        isDark -> BansifyTokens.DarkContainerHigh
        else -> BansifyTokens.LightContainer
    }
    val simpleOutlineVariant = MaterialTheme.colorScheme.outlineVariant
    val simplePrimaryTint = MaterialTheme.colorScheme.primary
    val urlPillBorderBrush = remember(isDark, isSimple, activeTab.isIncognito, simpleOutlineVariant, simplePrimaryTint) {
        if (isSimple) {
            Brush.horizontalGradient(
                listOf(
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f),
                    simplePrimaryTint.copy(alpha = if (isDark) 0.28f else 0.22f),
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f)
                )
            )
        } else {
            val alpha = if (isDark) 0.28f else 0.18f
            if (activeTab.isIncognito) {
                Brush.horizontalGradient(
                    listOf(
                        BansifyPastelPalette.Purple.container.copy(alpha = alpha),
                        BansifyPastelPalette.Blue.container.copy(alpha = alpha)
                    )
                )
            } else {
                val startColor = if (isDark) BansifyPastelPalette.Purple.container else BansifyPastelPalette.Purple.onContainer
                val endColor = if (isDark) BansifyPastelPalette.Cyan.container else BansifyPastelPalette.Cyan.onContainer
                Brush.horizontalGradient(
                    listOf(startColor.copy(alpha = alpha), endColor.copy(alpha = alpha))
                )
            }
        }
    }

    val showExpressiveWebBackdrop = !activeTab.isNewTab && !inScrollableHome && !findInPage.isActive && !isSimple
    val isAnyMenuOpen = overflowMenuExpanded || tabQuickMenuExpanded || addressBarMenuExpanded
    val canSwipeTabs = !findInPage.isActive && !isAnyMenuOpen && (prevTabPreview != null || nextTabPreview != null)
    val incomingHeaderTab = when {
        headerDragOffsetX > 0f -> prevTabPreview
        headerDragOffsetX < 0f -> nextTabPreview
        else -> null
    }
    val activeTranslationX = if (translateHeaderContent) headerDragOffsetX else 0f

    Surface(
        color = toolbarBg,
        tonalElevation = if (isSimple && !inScrollableHome && !activeTab.isNewTab) 1.dp else 0.dp,
        shadowElevation = if (isSimple && !inScrollableHome && !activeTab.isNewTab) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showExpressiveWebBackdrop) {
                        Modifier.drawBehind {
                            drawWebToolbarExpressiveBackdrop(
                                isDark = isDark,
                                isIncognito = activeTab.isIncognito
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .then(insetModifier)
        ) {
            if (isBottomPlacement) {
                if (!activeTab.isNewTab) {
                    ProgressOrDivider(activeTab)
                } else if (settings.searchBarPosition != SearchBarPosition.BOTTOM) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }

            if (findInPage.isActive) {
                FindInPageBar(
                    state = findInPage,
                    onQueryChange = actions.onFindQueryChange,
                    onFindNext = actions.onFindNext,
                    onClose = actions.onCloseFindInPage
                )
            } else {
                val barHeight = when {
                    activeTab.isNewTab && isBottomPlacement -> 56.dp
                    activeTab.isNewTab -> 60.dp
                    isBottomPlacement -> 48.dp
                    else -> 56.dp
                }
                val barPadding = if (activeTab.isNewTab) 16.dp else 10.dp

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (translateHeaderContent) Modifier.clipToBounds() else Modifier)
                        .onSizeChanged { headerWidthPx = it.width.toFloat() }
                        .chromeHeaderHorizontalSwipe(
                            key = "header_swipe_${activeTab.id}_${isBottomPlacement}_${prevTabPreview?.id}_${nextTabPreview?.id}",
                            enabled = canSwipeTabs,
                            onHorizontalDragOffset = swipeState.onHeaderHorizontalDragOffset,
                            onHorizontalDragEnd = swipeState.onHeaderHorizontalDragEnd
                        )
                ) {
                    val availableWidthDp = maxWidth.value.toInt()
                    val installedExtsForCount by ExtensionManager.extensions.collectAsState()
                    val extSnapshotsForCount by ExtensionActionController.actionSnapshots.collectAsState()
                    val inlineExtCount = remember(installedExtsForCount, extSnapshotsForCount) {
                        installedExtsForCount.count { ext ->
                            ext.metaData.enabled != false && extSnapshotsForCount[ext.id]?.hasAction == true
                        }
                    }
                    val desktopPlan = remember(availableWidthDp, activeTab.isNewTab, activeTab.isIncognito, inlineExtCount) {
                        resolveDesktopToolbarPlan(
                            widthDp = availableWidthDp,
                            isWebPage = !activeTab.isNewTab,
                            isIncognito = activeTab.isIncognito,
                            inlineExtensionCount = inlineExtCount
                        )
                    }

                    val rowChrome = ChromeToolbarRowChrome(
                        toolbarBg = toolbarBg,
                        barHeight = barHeight,
                        barPadding = barPadding,
                        activeTranslationX = activeTranslationX,
                        desktopPlan = desktopPlan,
                        tabQuickMenuExpanded = tabQuickMenuExpanded,
                        onTabQuickMenuExpandedChange = { tabQuickMenuExpanded = it },
                        tabButtonScreenOrigin = tabButtonScreenOrigin,
                        onTabButtonScreenOriginChange = { tabButtonScreenOrigin = it },
                        overflowButtonRootOrigin = overflowButtonRootOrigin,
                        onOverflowButtonRootOriginChange = { overflowButtonRootOrigin = it },
                        onOverflowMenuChange = onOverflowMenuChange
                    )

                    if (activeTab.isNewTab) {
                        ChromeToolbarNewTabRow(
                            state = state,
                            settings = settings,
                            chrome = rowChrome,
                            actions = actions,
                            overflowMenuContent = overflowMenuContent
                        )
                    } else {
                        ChromeToolbarWebPageRow(
                            state = state,
                            settings = settings,
                            chrome = rowChrome,
                            actions = actions,
                            isDark = isDark,
                            urlPillBg = urlPillBg,
                            urlPillBorderBrush = urlPillBorderBrush,
                            addressBarMenuExpanded = addressBarMenuExpanded,
                            onAddressBarMenuExpandedChange = { addressBarMenuExpanded = it },
                            overflowMenuContent = overflowMenuContent
                        )
                    }

                    if (incomingHeaderTab != null && headerWidthPx > 0f && translateHeaderContent) {
                        val peekTx = if (headerDragOffsetX > 0f) {
                            headerDragOffsetX - headerWidthPx
                        } else {
                            headerDragOffsetX + headerWidthPx
                        }
                        AdjacentHeaderPeekStrip(
                            tab = incomingHeaderTab,
                            height = barHeight,
                            horizontalPadding = barPadding,
                            settings = settings,
                            tabCount = state.tabCount,
                            isBottomPlacement = isBottomPlacement,
                            isTabletTabStripVisible = isTabletTabStripVisible,
                            inlineExtensionCount = inlineExtCount,
                            availableWidthDp = availableWidthDp,
                            hasUnreadBrowserAlerts = state.hasUnreadBrowserAlerts,
                            modifier = Modifier.graphicsLayer { translationX = peekTx }
                        )
                    }
                }
            }

            if (!isBottomPlacement) ProgressOrDivider(activeTab)
        }
    }
}
