package com.bansify.browser.ui.components

import androidx.compose.runtime.Composable
import com.bansify.browser.data.BrowserTab

/**
 * Delegates to [ChromeOverflowMenu] so all 3-dot menu invocations render Chrome's
 * authentic floating right-aligned overflow menu instead of a full-screen bottom sheet.
 */
@Composable
fun ChromeMenuPanel(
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
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit,
) {
    ChromeOverflowMenu(
        expanded = expanded,
        activeTab = activeTab,
        isBookmarked = isBookmarked,
        isBottomPlacement = isBottomPlacement,
        onDismiss = onDismiss,
        onBack = onBack,
        onForward = onForward,
        onToggleBookmark = onToggleBookmark,
        onDownloadPage = onDownloadPage,
        onReloadOrStop = onReloadOrStop,
        onNewTab = onNewTab,
        onNewIncognitoTab = onNewIncognitoTab,
        onAddTabToNewGroup = onAddTabToNewGroup,
        onHistory = onHistory,
        onDeleteBrowsingData = onDeleteBrowsingData,
        onSiteControls = onSiteControls,
        onDownloads = onDownloads,
        onBookmarks = onBookmarks,
        onReadingList = onReadingList,
        onRecentTabs = onRecentTabs,
        onOpenMail = onOpenMail,
        onShare = onShare,
        onFindInPage = onFindInPage,
        onPrint = onPrint,
        onScanQrCode = onScanQrCode,
        onAllowAdsOnThisSite = onAllowAdsOnThisSite,
        showAllowAds = showAllowAds,
        onTranslate = onTranslate,
        onReadingMode = onReadingMode,
        onAddToReadingList = onAddToReadingList,
        onAddToHomeScreen = onAddToHomeScreen,
        onToggleDesktopSite = onToggleDesktopSite,
        onSettings = onSettings,
        onHelpAndFeedback = onHelpAndFeedback
    )
}
