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
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoSurface
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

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
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeToolbar(
    activeTab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    isBookmarked: Boolean,
    findInPage: FindInPageState,
    isBottomPlacement: Boolean,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onHomeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onOmniboxClick: () -> Unit,
    onVoiceSearchClick: () -> Unit = {},
    onOpenMailClick: () -> Unit = {},
    downloadChipState: ToolbarDownloadChipState = ToolbarDownloadChipState.Hidden,
    onDownloadChipClick: () -> Unit = {},
    onPageInfoClick: () -> Unit,
    onTabSwitcherClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFindInPage: () -> Unit,
    isTabletTabStripVisible: Boolean = false,
    onShieldClick: () -> Unit = {},
    inScrollableHome: Boolean = false,
    activeProfile: BrowserProfile? = null,
    onProfileSwitcherClick: () -> Unit = onAccountClick,
    onProfileLongClick: () -> Unit = {},
    onAddTabToNewGroupClick: () -> Unit = {},
    onSwipeSwitchTab: (direction: Int) -> Unit = {},
    headerDragOffsetX: Float = 0f,
    translateHeaderContent: Boolean = true,
    prevTabPreview: BrowserTab? = null,
    nextTabPreview: BrowserTab? = null,
    onHeaderHorizontalDragOffset: (Float) -> Unit = {},
    onHeaderHorizontalDragEnd: (totalDx: Float, velocityX: Float) -> Unit = { _, _ -> },
    onCopyUrl: (String) -> Unit = {},
    onPasteAndGo: (String) -> Unit = {},
    onToggleAddressBarPosition: () -> Unit = {},
    onEditUrlClick: () -> Unit = onOmniboxClick,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    onOpenExtensionsManager: () -> Unit = onExtensionsClick,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onReloadOrStopClick: () -> Unit = {},
    onReaderModeClick: () -> Unit = {},
    onToggleDesktopSiteClick: () -> Unit = {},
    onShowSnackbar: (String) -> Unit = {},
    onOpenBrowserAlerts: () -> Unit = {},
    hasUnreadBrowserAlerts: Boolean = false,
    isTvMode: Boolean = false,
    headerFocusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    overflowMenuContent: @Composable () -> Unit
) {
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
                    onQueryChange = onFindQueryChange,
                    onFindNext = onFindNext,
                    onClose = onCloseFindInPage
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
                            onHorizontalDragOffset = onHeaderHorizontalDragOffset,
                            onHorizontalDragEnd = onHeaderHorizontalDragEnd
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

                    if (activeTab.isNewTab) {
                        ChromeToolbarNewTabRow(
                            activeTab = activeTab,
                            tabCount = tabCount,
                            settings = settings,
                            activeProfile = activeProfile,
                            toolbarBg = toolbarBg,
                            barHeight = barHeight,
                            barPadding = barPadding,
                            activeTranslationX = activeTranslationX,
                            isBottomPlacement = isBottomPlacement,
                            isTabletTabStripVisible = isTabletTabStripVisible,
                            isTvMode = isTvMode,
                            headerFocusRequester = headerFocusRequester,
                            onOmniboxClick = onOmniboxClick,
                            onVoiceSearchClick = onVoiceSearchClick,
                            desktopPlan = desktopPlan,
                            hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                            tabQuickMenuExpanded = tabQuickMenuExpanded,
                            onTabQuickMenuExpandedChange = { tabQuickMenuExpanded = it },
                            tabButtonScreenOrigin = tabButtonScreenOrigin,
                            onTabButtonScreenOriginChange = { tabButtonScreenOrigin = it },
                            overflowButtonRootOrigin = overflowButtonRootOrigin,
                            onOverflowButtonRootOriginChange = { overflowButtonRootOrigin = it },
                            onHomeClick = onHomeClick,
                            onProfileSwitcherClick = onProfileSwitcherClick,
                            onProfileLongClick = onProfileLongClick,
                            onOpenBrowserAlerts = onOpenBrowserAlerts,
                            onOpenExtensionsManager = onOpenExtensionsManager,
                            onShowSnackbar = onShowSnackbar,
                            onTabSwitcherClick = onTabSwitcherClick,
                            onCloseActiveTabClick = onCloseActiveTabClick,
                            onNewTabClick = onNewTabClick,
                            onNewIncognitoTabClick = onNewIncognitoTabClick,
                            onAddTabToNewGroupClick = onAddTabToNewGroupClick,
                            onOverflowMenuChange = onOverflowMenuChange,
                            overflowMenuContent = overflowMenuContent
                        )
                    } else {
                        ChromeToolbarWebPageRow(
                            activeTab = activeTab,
                            tabCount = tabCount,
                            settings = settings,
                            isBookmarked = isBookmarked,
                            isDark = isDark,
                            urlPillBg = urlPillBg,
                            urlPillBorderBrush = urlPillBorderBrush,
                            barHeight = barHeight,
                            barPadding = barPadding,
                            activeTranslationX = activeTranslationX,
                            isBottomPlacement = isBottomPlacement,
                            isTabletTabStripVisible = isTabletTabStripVisible,
                            headerFocusRequester = headerFocusRequester,
                            desktopPlan = desktopPlan,
                            addressBarMenuExpanded = addressBarMenuExpanded,
                            onAddressBarMenuExpandedChange = { addressBarMenuExpanded = it },
                            tabQuickMenuExpanded = tabQuickMenuExpanded,
                            onTabQuickMenuExpandedChange = { tabQuickMenuExpanded = it },
                            tabButtonScreenOrigin = tabButtonScreenOrigin,
                            onTabButtonScreenOriginChange = { tabButtonScreenOrigin = it },
                            overflowButtonRootOrigin = overflowButtonRootOrigin,
                            onOverflowButtonRootOriginChange = { overflowButtonRootOrigin = it },
                            onHomeClick = onHomeClick,
                            onBackClick = onBackClick,
                            onReloadOrStopClick = onReloadOrStopClick,
                            onForwardClick = onForwardClick,
                            onOmniboxClick = onOmniboxClick,
                            onPageInfoClick = onPageInfoClick,
                            onCopyUrl = onCopyUrl,
                            onPasteAndGo = onPasteAndGo,
                            onToggleAddressBarPosition = onToggleAddressBarPosition,
                            onEditUrlClick = onEditUrlClick,
                            onShareClick = onShareClick,
                            onToggleBookmarkClick = onToggleBookmarkClick,
                            onReaderModeClick = onReaderModeClick,
                            onToggleDesktopSiteClick = onToggleDesktopSiteClick,
                            onOpenExtensionsManager = onOpenExtensionsManager,
                            onShowSnackbar = onShowSnackbar,
                            onTabSwitcherClick = onTabSwitcherClick,
                            onCloseActiveTabClick = onCloseActiveTabClick,
                            onNewTabClick = onNewTabClick,
                            onNewIncognitoTabClick = onNewIncognitoTabClick,
                            onAddTabToNewGroupClick = onAddTabToNewGroupClick,
                            onOverflowMenuChange = onOverflowMenuChange,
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
                            tabCount = tabCount,
                            isBottomPlacement = isBottomPlacement,
                            isTabletTabStripVisible = isTabletTabStripVisible,
                            inlineExtensionCount = inlineExtCount,
                            availableWidthDp = availableWidthDp,
                            hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                            modifier = Modifier.graphicsLayer { translationX = peekTx }
                        )
                    }
                }
            }

            if (!isBottomPlacement) ProgressOrDivider(activeTab)
        }
    }
}
