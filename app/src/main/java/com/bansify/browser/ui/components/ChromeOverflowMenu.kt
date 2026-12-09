package com.bansify.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Expressive Single-Panel Full-Height 3-Dot Overflow Menu:
 * - Single clean scrollable panel (no two-panel pager or slide dots).
 * - Full vertical height with equal top & bottom margin (`8.dp` top, `8.dp` bottom).
 * - Compact Chrome-like horizontal width (`248.dp`).
 * - Lightweight static grouped cards for lag-free 60fps scrolling.
 * - Bansify Services are omitted from the menu since they live directly on the Home Page dock.
 * - Website `Developer tools` shortcut is only shown when `showDeveloperToolsInMenu == true` (off by default).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ChromeOverflowMenu(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
    showDeveloperToolsInMenu: Boolean = false,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onSiteControls: () -> Unit,
    onDownloads: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingList: () -> Unit = {},
    onRecentTabs: () -> Unit,
    onOpenMail: () -> Unit = {},
    onOpenDrive: () -> Unit = {},
    onOpenAccounts: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onShare: () -> Unit,
    onFindInPage: () -> Unit,
    onPrint: () -> Unit = {},
    onScanQrCode: () -> Unit = {},
    onAllowAdsOnThisSite: () -> Unit = {},
    showAllowAds: Boolean = false,
    onTranslate: () -> Unit,
    onReadingMode: () -> Unit,
    onAddToReadingList: () -> Unit = {},
    onAddToHomeScreen: () -> Unit,
    zoomPercent: Int = 100,
    onZoomChange: (Int) -> Unit = {},
    onToggleDesktopSite: () -> Unit,
    activeEngine: BrowserEngine = BrowserEngine.WEBVIEW,
    onSelectEngine: (BrowserEngine) -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    activeProfileName: String = "Personal",
    onSwitchProfile: () -> Unit = {},
    onDeveloperTools: () -> Unit = {},
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
    BackHandler(enabled = expanded) {
        onDismiss()
    }

    val isWebPage = !activeTab.isNewTab
    val isDark = LocalIsDarkBrowserTheme.current
    val expressivePastel = LocalExpressivePastelCards.current

    val menuCanvasBg = expressiveCanvasColor()
    val cardContainer = expressiveCardColor()
    val menuBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.24f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.14f)
    }
    val scrollState = rememberScrollState()

    val dragHighlight = OverflowMenuDragCoordinator.highlightedRowIndex
    val dragTrigger = OverflowMenuDragCoordinator.triggeredRowIndex

    LaunchedEffect(expanded) {
        if (expanded) {
            scrollState.scrollTo(0)
        } else {
            OverflowMenuDragCoordinator.highlightedRowIndex = null
            OverflowMenuDragCoordinator.triggeredRowIndex = null
        }
    }

    LaunchedEffect(dragTrigger) {
        val index = dragTrigger ?: return@LaunchedEffect
        OverflowMenuDragCoordinator.triggeredRowIndex = null
        OverflowMenuDragCoordinator.highlightedRowIndex = null
        onDismiss()
        when (index) {
            0 -> onNewTab()
            1 -> onNewIncognitoTab()
            2 -> onBookmarks()
            3 -> onHistory()
            4 -> onDownloads()
            5 -> onShare()
            6 -> onFindInPage()
            7 -> onToggleDesktopSite()
            8 -> onReloadOrStop()
            else -> onSettings()
        }
    }

    val transformOrigin = if (isBottomPlacement) {
        TransformOrigin(1f, 1f)
    } else {
        TransformOrigin(1f, 0f)
    }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(110)) + scaleIn(tween(125), initialScale = 0.95f, transformOrigin = transformOrigin),
        exit = fadeOut(tween(85)) + scaleOut(tween(95), targetScale = 0.96f, transformOrigin = transformOrigin)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.32f else 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 8.dp, end = 8.dp),
            contentAlignment = if (isBottomPlacement) Alignment.BottomEnd else Alignment.TopEnd
        ) {
            val menuShape = RoundedCornerShape(24.dp)
            Surface(
                shape = menuShape,
                color = menuCanvasBg,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .width(248.dp)
                    .fillMaxHeight()
                    .border(1.dp, menuBorder, menuShape)
                    .clip(menuShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("chrome_overflow_menu")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .stepScrollSound()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("overflow_menu_panel_1"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top 5 Flower Quick Actions Card
                    MenuTopQuickActionsCard(
                        activeTab = activeTab,
                        isWebPage = isWebPage,
                        isBookmarked = isBookmarked,
                        cardContainer = cardContainer,
                        tagSuffix = "",
                        onDismiss = onDismiss,
                        onBack = onBack,
                        onForward = onForward,
                        onToggleBookmark = onToggleBookmark,
                        onDownloadPage = onDownloadPage,
                        onReloadOrStop = onReloadOrStop
                    )

                    // Group 1: Tabs (New tab, New incognito tab, Add tab to group, Recent tabs)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MenuGroupedItemBox(
                            index = 0,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.AddBox,
                                label = stringResource(R.string.new_tab),
                                pastel = BansifyPastelPalette.Blue,
                                expressivePastel = expressivePastel,
                                highlighted = dragHighlight == 0,
                                testTag = "menu_new_tab",
                                onClick = { onDismiss(); onNewTab() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 1,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                isIncognitoIcon = true,
                                label = stringResource(R.string.new_incognito_tab),
                                pastel = BansifyPastelPalette.Purple,
                                expressivePastel = expressivePastel,
                                highlighted = dragHighlight == 1,
                                testTag = "menu_new_incognito_tab",
                                onClick = { onDismiss(); onNewIncognitoTab() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 2,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.DashboardCustomize,
                                label = stringResource(R.string.menu_add_tab_to_group),
                                pastel = BansifyPastelPalette.Cyan,
                                expressivePastel = expressivePastel,
                                testTag = "menu_add_tab_group",
                                onClick = { onDismiss(); onAddTabToNewGroup() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 3,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Devices,
                                label = stringResource(R.string.recent_tabs),
                                pastel = BansifyPastelPalette.Cyan,
                                expressivePastel = expressivePastel,
                                testTag = "menu_recent_tabs",
                                onClick = { onDismiss(); onRecentTabs() }
                            )
                        }
                    }

                    // Group 2: Library (Bookmarks, Reading list, History, Downloads)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MenuGroupedItemBox(
                            index = 0,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Default.Star,
                                label = stringResource(R.string.bookmarks),
                                pastel = BansifyPastelPalette.Peach,
                                expressivePastel = expressivePastel,
                                highlighted = dragHighlight == 2,
                                testTag = "menu_bookmarks",
                                onClick = { onDismiss(); onBookmarks() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 1,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.ChromeReaderMode,
                                label = stringResource(R.string.reading_list_title),
                                pastel = BansifyPastelPalette.Purple,
                                expressivePastel = expressivePastel,
                                testTag = "menu_reading_list",
                                onClick = { onDismiss(); onReadingList() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 2,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.History,
                                label = stringResource(R.string.history),
                                pastel = BansifyPastelPalette.Mint,
                                expressivePastel = expressivePastel,
                                highlighted = dragHighlight == 3,
                                testTag = "menu_history",
                                onClick = { onDismiss(); onHistory() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = 3,
                            totalCount = 4,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.DownloadDone,
                                label = stringResource(R.string.downloads),
                                pastel = BansifyPastelPalette.Blue,
                                expressivePastel = expressivePastel,
                                highlighted = dragHighlight == 4,
                                testTag = "menu_downloads",
                                onClick = { onDismiss(); onDownloads() }
                            )
                        }
                    }

                    // Group 3: Page Actions & Tools
                    val pageToolsTotal = 10 + (if (showAllowAds) 1 else 0) + (if (isWebPage) 1 else 0)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        var toolIdx = 0
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Share,
                                label = stringResource(R.string.share),
                                pastel = BansifyPastelPalette.Blue,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                highlighted = dragHighlight == 5,
                                testTag = "menu_share",
                                onClick = { onDismiss(); onShare() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.FindInPage,
                                label = stringResource(R.string.find_in_page),
                                pastel = BansifyPastelPalette.Cyan,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                highlighted = dragHighlight == 6,
                                testTag = "menu_find_in_page",
                                onClick = { onDismiss(); onFindInPage() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Translate,
                                label = stringResource(R.string.translate),
                                pastel = BansifyPastelPalette.Mint,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                testTag = "menu_translate",
                                onClick = { onDismiss(); onTranslate() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.ChromeReaderMode,
                                label = stringResource(R.string.reading_mode_title),
                                pastel = BansifyPastelPalette.Peach,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                testTag = "menu_reading_mode",
                                onClick = { onDismiss(); onReadingMode() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.AddBox,
                                label = stringResource(R.string.menu_add_to_reading_list),
                                pastel = BansifyPastelPalette.Blue,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                testTag = "menu_add_to_reading_list",
                                onClick = { onDismiss(); onAddToReadingList() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.DesktopWindows,
                                label = stringResource(R.string.desktop_site),
                                pastel = BansifyPastelPalette.Cyan,
                                expressivePastel = expressivePastel,
                                toggleChecked = activeTab.isDesktopSite,
                                highlighted = dragHighlight == 7,
                                testTag = "menu_desktop_site",
                                onClick = { onDismiss(); onToggleDesktopSite() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuZoomRow(
                                zoomPercent = zoomPercent,
                                pastel = BansifyPastelPalette.Mint,
                                expressivePastel = expressivePastel,
                                onZoomChange = onZoomChange
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                                label = stringResource(R.string.add_to_home_screen),
                                pastel = BansifyPastelPalette.Purple,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                testTag = "menu_add_to_home_screen",
                                onClick = { onDismiss(); onAddToHomeScreen() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Print,
                                label = stringResource(R.string.menu_print),
                                pastel = BansifyPastelPalette.Purple,
                                expressivePastel = expressivePastel,
                                enabled = isWebPage,
                                testTag = "menu_print",
                                onClick = { onDismiss(); onPrint() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = toolIdx++,
                            totalCount = pageToolsTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.QrCodeScanner,
                                label = stringResource(R.string.menu_scan_qr_code),
                                pastel = BansifyPastelPalette.Mint,
                                expressivePastel = expressivePastel,
                                testTag = "menu_scan_qr",
                                onClick = { onDismiss(); onScanQrCode() }
                            )
                        }
                        if (showAllowAds) {
                            MenuGroupedItemBox(
                                index = toolIdx++,
                                totalCount = pageToolsTotal,
                                containerColor = cardContainer
                            ) {
                                UnifiedMenuRow(
                                    icon = Icons.Outlined.Shield,
                                    label = stringResource(R.string.menu_allow_ads_on_this_site),
                                    pastel = BansifyPastelPalette.Rose,
                                    expressivePastel = expressivePastel,
                                    testTag = "menu_allow_ads",
                                    onClick = { onDismiss(); onAllowAdsOnThisSite() }
                                )
                            }
                        }
                        if (isWebPage) {
                            MenuGroupedItemBox(
                                index = toolIdx,
                                totalCount = pageToolsTotal,
                                containerColor = cardContainer
                            ) {
                                UnifiedMenuRow(
                                    icon = Icons.Outlined.Tune,
                                    label = stringResource(R.string.site_settings_title),
                                    pastel = BansifyPastelPalette.Cyan,
                                    expressivePastel = expressivePastel,
                                    testTag = "menu_site_controls",
                                    onClick = { onDismiss(); onSiteControls() }
                                )
                            }
                        }
                    }

                    // Group 4: Engine, Privacy, optional Website Developer Tools & Settings
                    val systemTotal = 4 + (if (showDeveloperToolsInMenu) 1 else 0)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        var sysIdx = 0
                        MenuGroupedItemBox(
                            index = sysIdx++,
                            totalCount = systemTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Memory,
                                label = "Engine: ${activeEngine.badgeLabel}",
                                pastel = if (activeEngine == BrowserEngine.GECKOVIEW) BansifyPastelPalette.Peach else BansifyPastelPalette.Cyan,
                                expressivePastel = expressivePastel,
                                toggleChecked = activeEngine == BrowserEngine.GECKOVIEW,
                                testTag = "menu_switch_engine",
                                onClick = {
                                    val next = if (activeEngine == BrowserEngine.WEBVIEW) BrowserEngine.GECKOVIEW else BrowserEngine.WEBVIEW
                                    onSelectEngine(next)
                                    onDismiss()
                                }
                            )
                        }
                        MenuGroupedItemBox(
                            index = sysIdx++,
                            totalCount = systemTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.DeleteOutline,
                                label = stringResource(R.string.delete_browsing_data),
                                pastel = BansifyPastelPalette.Rose,
                                expressivePastel = expressivePastel,
                                testTag = "menu_delete_browsing_data",
                                onClick = { onDismiss(); onDeleteBrowsingData() }
                            )
                        }
                        if (showDeveloperToolsInMenu) {
                            MenuGroupedItemBox(
                                index = sysIdx++,
                                totalCount = systemTotal,
                                containerColor = cardContainer
                            ) {
                                UnifiedMenuRow(
                                    icon = Icons.Outlined.Code,
                                    label = "Developer tools",
                                    pastel = BansifyPastelPalette.Peach,
                                    expressivePastel = expressivePastel,
                                    showChevron = true,
                                    testTag = "menu_developer_tools",
                                    onClick = { onDismiss(); onDeveloperTools() }
                                )
                            }
                        }
                        MenuGroupedItemBox(
                            index = sysIdx++,
                            totalCount = systemTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                label = stringResource(R.string.help_and_feedback),
                                pastel = BansifyPastelPalette.Mint,
                                expressivePastel = expressivePastel,
                                showChevron = true,
                                testTag = "menu_help_about",
                                onClick = { onDismiss(); onHelpAndFeedback() }
                            )
                        }
                        MenuGroupedItemBox(
                            index = sysIdx,
                            totalCount = systemTotal,
                            containerColor = cardContainer
                        ) {
                            UnifiedMenuRow(
                                icon = Icons.Outlined.Settings,
                                label = stringResource(R.string.settings),
                                pastel = BansifyPastelPalette.Purple,
                                expressivePastel = expressivePastel,
                                showChevron = true,
                                highlighted = dragHighlight == 11,
                                testTag = "menu_settings",
                                onClick = { onDismiss(); onSettings() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuTopQuickActionsCard(
    activeTab: BrowserTab,
    isWebPage: Boolean,
    isBookmarked: Boolean,
    cardContainer: Color,
    tagSuffix: String,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit
) {
    MenuGroupedItemBox(
        index = 0,
        totalCount = 1,
        containerColor = cardContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactMenuFlowerAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                enabled = activeTab.canGoBack || isWebPage,
                pastel = BansifyPastelPalette.Blue,
                highlighted = false,
                testTag = "menu_back$tagSuffix",
                onClick = {
                    onDismiss()
                    onBack()
                }
            )

            CompactMenuFlowerAction(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = stringResource(R.string.cd_forward),
                enabled = activeTab.canGoForward,
                pastel = BansifyPastelPalette.Cyan,
                highlighted = false,
                testTag = "menu_forward$tagSuffix",
                onClick = {
                    onDismiss()
                    onForward()
                }
            )

            CompactMenuFlowerAction(
                icon = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                contentDescription = stringResource(R.string.cd_bookmark),
                enabled = isWebPage,
                pastel = BansifyPastelPalette.Rose,
                highlighted = isBookmarked && isWebPage,
                testTag = "menu_bookmark_star$tagSuffix",
                onClick = {
                    onDismiss()
                    onToggleBookmark()
                }
            )

            CompactMenuFlowerAction(
                icon = Icons.Outlined.Download,
                contentDescription = stringResource(R.string.cd_download_page),
                enabled = isWebPage,
                pastel = BansifyPastelPalette.Mint,
                highlighted = false,
                testTag = "menu_download_page$tagSuffix",
                onClick = {
                    onDismiss()
                    onDownloadPage()
                }
            )

            CompactMenuFlowerAction(
                icon = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                contentDescription = stringResource(if (activeTab.isLoading) R.string.cd_stop else R.string.cd_reload),
                enabled = isWebPage,
                pastel = BansifyPastelPalette.Purple,
                highlighted = activeTab.isLoading,
                testTag = "menu_reload$tagSuffix",
                onClick = {
                    onDismiss()
                    onReloadOrStop()
                }
            )
        }
    }
}
