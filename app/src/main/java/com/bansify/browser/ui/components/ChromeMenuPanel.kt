package com.bansify.browser.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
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
        onOpenDrive = onOpenDrive,
        onOpenAccounts = onOpenAccounts,
        onOpenNotes = onOpenNotes,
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

@Composable
internal fun MenuTopQuickActionsCard(
    activeTab: BrowserTab,
    isWebPage: Boolean,
    isBookmarked: Boolean,
    @Suppress("UNUSED_PARAMETER") cardContainer: Color,
    tagSuffix: String,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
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
        }

        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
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
        }

        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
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
        }

        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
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
        }

        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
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
