package com.bansify.browser.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.SearchEngine

/**
 * Download chip visibility/progress state rendered inside the browser toolbar.
 */
sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

/**
 * Read-only display state for [ChromeToolbar] and its extracted row composables.
 */
@Immutable
data class ChromeToolbarState(
    val activeTab: BrowserTab,
    val tabCount: Int,
    val isBookmarked: Boolean,
    val findInPage: FindInPageState,
    val isBottomPlacement: Boolean,
    val isTabletTabStripVisible: Boolean = false,
    val inScrollableHome: Boolean = false,
    val isTvMode: Boolean = false,
    val activeProfile: BrowserProfile? = null,
    val hasUnreadBrowserAlerts: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val downloadChipState: ToolbarDownloadChipState = ToolbarDownloadChipState.Hidden,
    val headerFocusRequester: FocusRequester? = null
)

/**
 * Horizontal header-swipe state and callbacks for Chrome-style adjacent tab peeking.
 */
@Immutable
data class ChromeToolbarSwipeState(
    val headerDragOffsetX: Float = 0f,
    val translateHeaderContent: Boolean = true,
    val prevTabPreview: BrowserTab? = null,
    val nextTabPreview: BrowserTab? = null,
    val onHeaderHorizontalDragOffset: (Float) -> Unit = {},
    val onHeaderHorizontalDragEnd: (totalDx: Float, velocityX: Float) -> Unit = { _, _ -> },
    val onSwipeSwitchTab: (direction: Int) -> Unit = {}
)

/**
 * Grouped user actions emitted by [ChromeToolbar], [ChromeToolbarNewTabRow], and
 * [ChromeToolbarWebPageRow] to eliminate massive parameter drilling.
 */
@Immutable
data class ChromeToolbarActions(
    val onHomeClick: () -> Unit,
    val onAccountClick: () -> Unit,
    val onOmniboxClick: () -> Unit,
    val onPageInfoClick: () -> Unit,
    val onTabSwitcherClick: () -> Unit,
    val onNewTabClick: () -> Unit,
    val onNewIncognitoTabClick: () -> Unit,
    val onCloseActiveTabClick: () -> Unit,
    val onShareClick: () -> Unit,
    val onToggleBookmarkClick: () -> Unit,
    val onFindQueryChange: (String) -> Unit,
    val onFindNext: (Boolean) -> Unit,
    val onCloseFindInPage: () -> Unit,
    val onVoiceSearchClick: () -> Unit = {},
    val onOpenMailClick: () -> Unit = {},
    val onDownloadChipClick: () -> Unit = {},
    val onShieldClick: () -> Unit = {},
    val onProfileSwitcherClick: () -> Unit = onAccountClick,
    val onProfileLongClick: () -> Unit = {},
    val onAddTabToNewGroupClick: () -> Unit = {},
    val onCopyUrl: (String) -> Unit = {},
    val onPasteAndGo: (String) -> Unit = {},
    val onToggleAddressBarPosition: () -> Unit = {},
    val onEditUrlClick: () -> Unit = onOmniboxClick,
    val onSelectSearchEngine: (SearchEngine) -> Unit = {},
    val onExtensionsClick: () -> Unit = {},
    val onOpenExtensionsManager: () -> Unit = onExtensionsClick,
    val onBackClick: () -> Unit = {},
    val onForwardClick: () -> Unit = {},
    val onReloadOrStopClick: () -> Unit = {},
    val onReaderModeClick: () -> Unit = {},
    val onToggleDesktopSiteClick: () -> Unit = {},
    val onShowSnackbar: (String) -> Unit = {},
    val onOpenBrowserAlerts: () -> Unit = {},
    val onAppLockClick: () -> Unit = {}
)

/**
 * Internal layout and menu-origin coordination bundle shared between [ChromeToolbar]
 * and its mode-specific row implementations.
 */
internal data class ChromeToolbarRowChrome(
    val toolbarBg: Color,
    val barHeight: Dp,
    val barPadding: Dp,
    val activeTranslationX: Float,
    val desktopPlan: DesktopToolbarPlan,
    val tabQuickMenuExpanded: Boolean,
    val onTabQuickMenuExpandedChange: (Boolean) -> Unit,
    val tabButtonScreenOrigin: Offset,
    val onTabButtonScreenOriginChange: (Offset) -> Unit,
    val overflowButtonRootOrigin: Offset,
    val onOverflowButtonRootOriginChange: (Offset) -> Unit,
    val onOverflowMenuChange: (Boolean) -> Unit
)
