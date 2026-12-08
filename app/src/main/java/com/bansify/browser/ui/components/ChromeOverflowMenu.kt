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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MailOutline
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
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Sleek Unified 3-Dot Overflow Menu:
 * - Compact 248.dp width (matching Chrome's slim horizontal footprint).
 * - Single unified card with zero per-row Canvas overhead for instant, lag-free opening & scrolling.
 * - Top bar of 5 neatly sized 38.dp 12-petal scallop flower quick actions.
 * - Clean pastel icon badges, subtle hairline dividers, and compact pill switch for Desktop site.
 */
@Composable
fun ChromeOverflowMenu(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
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
    activeEngine: com.bansify.browser.data.BrowserEngine = com.bansify.browser.data.BrowserEngine.WEBVIEW,
    onSelectEngine: (com.bansify.browser.data.BrowserEngine) -> Unit = {},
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

    val menuSurface = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val menuBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.18f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.10f)
    }
    val dividerColor = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.07f)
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
            2 -> onAddTabToNewGroup()
            3 -> onScanQrCode()
            4 -> onHistory()
            5 -> onDeleteBrowsingData()
            6 -> onDownloads()
            7 -> onBookmarks()
            8 -> onReadingList()
            9 -> onRecentTabs()
            10 -> onOpenMail()
            11 -> onSettings()
        }
    }

    val transformOrigin = if (isBottomPlacement) {
        TransformOrigin(1f, 1f)
    } else {
        TransformOrigin(1f, 0f)
    }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(115)) + scaleIn(tween(135), initialScale = 0.94f, transformOrigin = transformOrigin),
        exit = fadeOut(tween(90)) + scaleOut(tween(100), targetScale = 0.95f, transformOrigin = transformOrigin)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.28f else 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (isBottomPlacement) 24.dp else 6.dp,
                    end = 8.dp,
                    bottom = if (isBottomPlacement) 54.dp else 24.dp
                ),
            contentAlignment = if (isBottomPlacement) Alignment.BottomEnd else Alignment.TopEnd
        ) {
            val menuShape = RoundedCornerShape(24.dp)
            Surface(
                shape = menuShape,
                color = menuSurface,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .width(248.dp)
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
                        .fillMaxWidth()
                        .stepScrollSound()
                        .verticalScroll(scrollState)
                        .padding(vertical = 8.dp)
                ) {
                    // Compact Top Quick Actions Row (5 neat 38.dp 12-petal flower icons)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactMenuFlowerAction(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            enabled = activeTab.canGoBack || isWebPage,
                            pastel = BansifyPastelPalette.Blue,
                            highlighted = false,
                            testTag = "menu_back",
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
                            testTag = "menu_forward",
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
                            testTag = "menu_bookmark_star",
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
                            testTag = "menu_download_page",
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
                            testTag = "menu_reload",
                            onClick = {
                                onDismiss()
                                onReloadOrStop()
                            }
                        )
                    }

                    MenuHairlineDivider(dividerColor)

                    // Tabs & QR
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddBox,
                        label = stringResource(R.string.new_tab),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 0,
                        testTag = "menu_new_tab",
                        onClick = { onDismiss(); onNewTab() }
                    )
                    UnifiedMenuRow(
                        isIncognitoIcon = true,
                        label = stringResource(R.string.new_incognito_tab),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 1,
                        testTag = "menu_new_incognito_tab",
                        onClick = { onDismiss(); onNewIncognitoTab() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DashboardCustomize,
                        label = stringResource(R.string.menu_add_tab_to_group),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 2,
                        testTag = "menu_add_tab_group",
                        onClick = { onDismiss(); onAddTabToNewGroup() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.QrCodeScanner,
                        label = stringResource(R.string.menu_scan_qr_code),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 3,
                        testTag = "menu_scan_qr",
                        onClick = { onDismiss(); onScanQrCode() }
                    )

                    MenuHairlineDivider(dividerColor)

                    // History, Data & Site Settings
                    UnifiedMenuRow(
                        icon = Icons.Outlined.History,
                        label = stringResource(R.string.history),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 4,
                        testTag = "menu_history",
                        onClick = { onDismiss(); onHistory() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(R.string.delete_browsing_data),
                        pastel = BansifyPastelPalette.Rose,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 5,
                        testTag = "menu_delete_browsing_data",
                        onClick = { onDismiss(); onDeleteBrowsingData() }
                    )
                    if (isWebPage) {
                        UnifiedMenuRow(
                            icon = Icons.Outlined.Tune,
                            label = stringResource(R.string.site_settings_title),
                            pastel = BansifyPastelPalette.Cyan,
                            expressivePastel = expressivePastel,
                            testTag = "menu_site_controls",
                            onClick = { onDismiss(); onSiteControls() }
                        )
                    }

                    MenuHairlineDivider(dividerColor)

                    // Library
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DownloadDone,
                        label = stringResource(R.string.downloads),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 6,
                        testTag = "menu_downloads",
                        onClick = { onDismiss(); onDownloads() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Default.Star,
                        label = stringResource(R.string.bookmarks),
                        pastel = BansifyPastelPalette.Peach,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 7,
                        testTag = "menu_bookmarks",
                        onClick = { onDismiss(); onBookmarks() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.ChromeReaderMode,
                        label = stringResource(R.string.reading_list_title),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 8,
                        testTag = "menu_reading_list",
                        onClick = { onDismiss(); onReadingList() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Devices,
                        label = stringResource(R.string.recent_tabs),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        highlighted = dragHighlight == 9,
                        testTag = "menu_recent_tabs",
                        onClick = { onDismiss(); onRecentTabs() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.MailOutline,
                        label = stringResource(R.string.service_mail),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        highlighted = dragHighlight == 10,
                        testTag = "menu_bansify_mail",
                        onClick = { onDismiss(); onOpenMail() }
                    )

                    MenuHairlineDivider(dividerColor)

                    ChromeOverflowMenuPageAndAppRows(
                        isWebPage = isWebPage,
                        isDesktopSite = activeTab.isDesktopSite,
                        zoomPercent = zoomPercent,
                        showAllowAds = showAllowAds,
                        expressivePastel = expressivePastel,
                        dividerColor = dividerColor,
                        onDismiss = onDismiss,
                        onShare = onShare,
                        onFindInPage = onFindInPage,
                        onPrint = onPrint,
                        onAllowAdsOnThisSite = onAllowAdsOnThisSite,
                        onTranslate = onTranslate,
                        onReadingMode = onReadingMode,
                        onAddToReadingList = onAddToReadingList,
                        onAddToHomeScreen = onAddToHomeScreen,
                        onZoomChange = onZoomChange,
                        onToggleDesktopSite = onToggleDesktopSite,
                        activeEngine = activeEngine,
                        onSelectEngine = onSelectEngine,
                        onOpenEngineSettings = onOpenEngineSettings,
                        activeProfileName = activeProfileName,
                        onSwitchProfile = onSwitchProfile,
                        onDeveloperTools = onDeveloperTools,
                        onSettings = onSettings,
                        onHelpAndFeedback = onHelpAndFeedback
                    )
                }
            }
        }
    }
}
