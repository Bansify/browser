package com.bansify.browser.ui.screens

import androidx.compose.runtime.Immutable
import com.bansify.browser.data.DiscoverFeedState
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity

/**
 * Shared Discover feed state & callbacks passed to both [ChromeHomeScreen] and [DesktopHomeScreen].
 */
@Immutable
data class HomeScreenDiscoverProps(
    val state: DiscoverFeedState = DiscoverFeedState(),
    val onHydrateCache: () -> Unit = {},
    val onVisible: () -> Unit = {},
    val onRefreshMore: (scrollBack: Boolean) -> Unit = {}
)

/**
 * Grouped user callbacks shared by [ChromeHomeScreen] and [DesktopHomeScreen]
 * to eliminate ~25-parameter prop drilling from [com.bansify.browser.ui.BrowserAppMainScaffold].
 */
@Immutable
data class HomeScreenActions(
    val onSearchClick: () -> Unit,
    val onVoiceSearchClick: () -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onAddShortcut: (title: String, url: String) -> Unit,
    val onUpdateShortcut: (ShortcutEntity) -> Unit,
    val onDeleteShortcut: (Long) -> Unit,
    val onReorderShortcuts: (List<ShortcutEntity>) -> Unit = {},
    val onToggleIncognitoBlockThirdParty: (Boolean) -> Unit,
    val onOpenDownloads: () -> Unit = {},
    val onOpenBookmarks: () -> Unit = {},
    val onOpenService: (ServiceId) -> Unit = {},
    val onOpenServiceSettings: () -> Unit = {},
    val onSelectSearchEngine: (SearchEngine) -> Unit = {},
    val onCustomizeHomeClick: () -> Unit = {},
    val onOpenBugReport: () -> Unit = {},
    val onOpenFeatureFeedback: () -> Unit = {},
    val onOpenBrowserAlerts: () -> Unit = {},
    val onOpenCommunity: () -> Unit = {},
    val onOpenHelpSupport: () -> Unit = {},
    val onOpenSettings: () -> Unit = {}
)
