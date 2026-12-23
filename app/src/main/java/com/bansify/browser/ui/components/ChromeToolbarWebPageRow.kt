package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.ToolbarShortcut

/**
 * Active webpage header row extracted from [ChromeToolbar] to keep each toolbar mode focused
 * and well below the 500-line target (`AGENTS.md` §11).
 *
 * Desktop layout: `Home -> Back -> Reload/Stop -> Forward -> [URL pill] -> Desktop Actions ->
 * Inline Extensions -> 3-dot`.
 */
@Composable
internal fun ChromeToolbarWebPageRow(
    state: ChromeToolbarState,
    settings: BrowserSettings,
    chrome: ChromeToolbarRowChrome,
    actions: ChromeToolbarActions,
    isDark: Boolean,
    urlPillBg: Color,
    urlPillBorderBrush: Brush,
    addressBarMenuExpanded: Boolean,
    onAddressBarMenuExpandedChange: (Boolean) -> Unit,
    overflowMenuContent: @Composable () -> Unit
) {
    val hostView = LocalView.current
    val activeTab = state.activeTab
    val isTabletTabStripVisible = state.isTabletTabStripVisible
    val desktopPlan = chrome.desktopPlan
    val headerFocusRequester = state.headerFocusRequester
    val navBtnSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 34.dp else 38.dp
    val navIconSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 16.dp else 18.dp
    val rowSpacing = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 4.dp else 6.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = chrome.barHeight)
            .graphicsLayer { translationX = chrome.activeTranslationX }
            .padding(horizontal = chrome.barPadding, vertical = if (isTabletTabStripVisible) 5.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        if (settings.homepageEnabled) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Purple,
                onClick = actions.onHomeClick,
                testTag = "toolbar_home_button",
                size = navBtnSize
            ) { tint ->
                Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = stringResource(R.string.cd_home),
                    tint = tint,
                    modifier = Modifier.size(navIconSize)
                )
            }
        }

        if (isTabletTabStripVisible && desktopPlan.showLeftNavControls) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Blue,
                onClick = actions.onBackClick,
                enabled = activeTab.canGoBack,
                testTag = "desktop_toolbar_back_button",
                size = navBtnSize
            ) { tint ->
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = tint,
                    modifier = Modifier.size(navIconSize)
                )
            }
            HomeFlowerToolbarButton(
                pastel = if (activeTab.isLoading) BansifyPastelPalette.Rose else BansifyPastelPalette.Mint,
                onClick = actions.onReloadOrStopClick,
                testTag = if (activeTab.isLoading) "desktop_toolbar_stop_button" else "desktop_toolbar_reload_button",
                size = navBtnSize
            ) { tint ->
                Icon(
                    imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                    contentDescription = stringResource(if (activeTab.isLoading) R.string.cd_stop else R.string.cd_reload),
                    tint = tint,
                    modifier = Modifier.size(navIconSize)
                )
            }
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Cyan,
                onClick = actions.onForwardClick,
                enabled = activeTab.canGoForward,
                testTag = "desktop_toolbar_forward_button",
                size = navBtnSize
            ) { tint ->
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = stringResource(R.string.cd_forward),
                    tint = tint,
                    modifier = Modifier.size(navIconSize)
                )
            }
        }

        val displayUrl = remember(activeTab.url, activeTab.title) {
            if (UrlUtils.isExtensionUrl(activeTab.url)) {
                val extName = ExtensionActionController.resolveDisplayNameForUrl(activeTab.url)
                extName
                    ?: activeTab.title.takeIf { it.isNotBlank() && it != "Extension" }
                    ?: "Extension"
            } else {
                activeTab.url
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .trimEnd('/')
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .then(if (headerFocusRequester != null) Modifier.focusRequester(headerFocusRequester) else Modifier)
                    .clip(RoundedCornerShape(22.dp))
                    .background(urlPillBg)
                    .border(1.1.dp, urlPillBorderBrush, RoundedCornerShape(22.dp))
                    .desktopHoverAndFocus(shape = RoundedCornerShape(22.dp))
                    .desktopRightClick(key = "url_rc_${activeTab.id}") {
                        onAddressBarMenuExpandedChange(true)
                    }
                    .chromeAddressBarGestures(
                        key = activeTab.id to state.isBottomPlacement,
                        onTap = actions.onOmniboxClick,
                        onLongPress = { onAddressBarMenuExpandedChange(true) },
                        onSwipeOpenAllTabs = actions.onTabSwitcherClick
                    )
                    .testTag("omnibox_bar")
                    .padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScallopSecurityBadge(
                    isIncognito = activeTab.isIncognito,
                    isSecure = activeTab.isSecure,
                    isDark = isDark,
                    onClick = actions.onPageInfoClick
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = displayUrl,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            AddressBarContextMenu(
                expanded = addressBarMenuExpanded,
                currentUrl = activeTab.url,
                isBottomPlacement = state.isBottomPlacement,
                onDismiss = { onAddressBarMenuExpandedChange(false) },
                onCopyUrl = actions.onCopyUrl,
                onPasteAndGo = actions.onPasteAndGo,
                onToggleAddressBarPosition = actions.onToggleAddressBarPosition,
                onEditUrl = actions.onEditUrlClick,
                onShareUrl = actions.onShareClick,
                onPageInfoClick = actions.onPageInfoClick
            )
        }

        if (isTabletTabStripVisible) {
            DesktopToolbarActionsRow(
                visibleActions = desktopPlan.visibleActions,
                isBookmarked = state.isBookmarked,
                isDesktopSite = activeTab.isDesktopSite,
                navBtnSize = navBtnSize,
                navIconSize = navIconSize,
                onToggleBookmarkClick = actions.onToggleBookmarkClick,
                onReaderModeClick = actions.onReaderModeClick,
                onShareClick = actions.onShareClick,
                onToggleDesktopSiteClick = actions.onToggleDesktopSiteClick,
                onPageInfoClick = actions.onPageInfoClick
            )

            DesktopInlineExtensionsRow(
                activeTabId = activeTab.id,
                maxInlineActions = desktopPlan.maxInlineExtensions,
                buttonSize = navBtnSize,
                onOpenExtensionsManager = actions.onOpenExtensionsManager,
                onShowSnackbar = actions.onShowSnackbar
            )
        } else if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
            ToolbarShortcutButton(
                shortcut = settings.toolbarShortcut,
                isBookmarked = state.isBookmarked,
                isIncognito = activeTab.isIncognito,
                onNewTabClick = actions.onNewTabClick,
                onShareClick = actions.onShareClick,
                onToggleBookmarkClick = actions.onToggleBookmarkClick
            )
        }

        if (!isTabletTabStripVisible) {
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    chrome.onTabButtonScreenOriginChange(coords.originOnScreen(hostView))
                }
            ) {
                HomeFlowerToolbarButton(
                    pastel = if (activeTab.isIncognito) BansifyPastelPalette.Blue else BansifyPastelPalette.Cyan,
                    onClick = actions.onTabSwitcherClick,
                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                        key = "web_tab_trigger_${activeTab.id}_${state.isBottomPlacement}",
                        openMenuOnImmediateDrag = false,
                        anchorOriginProvider = { chrome.tabButtonScreenOrigin },
                        onTap = actions.onTabSwitcherClick,
                        onImmediateVerticalSlide = actions.onTabSwitcherClick,
                        onOpenMenu = { chrome.onTabQuickMenuExpandedChange(true) },
                        resolveHitKey = { TabQuickMenuDragCoordinator.resolveHitKey(it) },
                        onHighlightKeyChange = { TabQuickMenuDragCoordinator.highlightedRowKey = it },
                        onSelectKey = { key -> TabQuickMenuDragCoordinator.triggerKey(key) }
                    ),
                    testTag = "tab_switcher_button",
                    size = 38.dp
                ) { tint -> ChromeTabCountBadge(count = state.tabCount, color = tint) }

                ChromeTabQuickMenuPopup(
                    expanded = chrome.tabQuickMenuExpanded,
                    onDismiss = {
                        chrome.onTabQuickMenuExpandedChange(false)
                        TabQuickMenuDragCoordinator.clear()
                    },
                    onCloseActiveTabClick = actions.onCloseActiveTabClick,
                    onNewTabClick = actions.onNewTabClick,
                    onNewIncognitoTabClick = actions.onNewIncognitoTabClick,
                    onAddTabToNewGroupClick = actions.onAddTabToNewGroupClick
                )
            }
        }

        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                chrome.onOverflowButtonRootOriginChange(coords.positionInRoot())
            }
        ) {
            HomeFlowerToolbarButton(
                pastel = if (activeTab.isIncognito) BansifyPastelPalette.Purple else BansifyPastelPalette.Peach,
                onClick = { chrome.onOverflowMenuChange(true) },
                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                    key = "web_overflow_trigger_${activeTab.id}_${state.isBottomPlacement}",
                    openMenuOnImmediateDrag = true,
                    anchorOriginProvider = { chrome.overflowButtonRootOrigin },
                    onTap = { chrome.onOverflowMenuChange(true) },
                    onOpenMenu = { chrome.onOverflowMenuChange(true) },
                    resolveHitKey = { OverflowMenuDragCoordinator.resolveHitKey(it) },
                    onHighlightKeyChange = { OverflowMenuDragCoordinator.highlightedRowKey = it },
                    onSelectKey = { key -> OverflowMenuDragCoordinator.triggerKey(key) }
                ),
                testTag = "overflow_menu_button",
                size = 38.dp
            ) { tint ->
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            overflowMenuContent()
        }
    }
}

@Composable
private fun DesktopToolbarActionsRow(
    visibleActions: List<DesktopAddressBarAction>,
    isBookmarked: Boolean,
    isDesktopSite: Boolean,
    navBtnSize: Dp,
    navIconSize: Dp,
    onToggleBookmarkClick: () -> Unit,
    onReaderModeClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleDesktopSiteClick: () -> Unit,
    onPageInfoClick: () -> Unit
) {
    visibleActions.forEach { action ->
        when (action) {
            DesktopAddressBarAction.BOOKMARK -> {
                HomeFlowerToolbarButton(
                    pastel = if (isBookmarked) BansifyPastelPalette.Rose else BansifyPastelPalette.Peach,
                    onClick = onToggleBookmarkClick,
                    activeHighlight = isBookmarked,
                    testTag = "desktop_toolbar_bookmark_button",
                    size = navBtnSize
                ) { tint ->
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = stringResource(R.string.cd_bookmark),
                        tint = tint,
                        modifier = Modifier.size(navIconSize)
                    )
                }
            }
            DesktopAddressBarAction.READER_MODE -> {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Peach,
                    onClick = onReaderModeClick,
                    testTag = "desktop_toolbar_reader_button",
                    size = navBtnSize
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.ChromeReaderMode,
                        contentDescription = stringResource(R.string.reading_mode_title),
                        tint = tint,
                        modifier = Modifier.size(navIconSize)
                    )
                }
            }
            DesktopAddressBarAction.SHARE -> {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Blue,
                    onClick = onShareClick,
                    testTag = "desktop_toolbar_share_button",
                    size = navBtnSize
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.share),
                        tint = tint,
                        modifier = Modifier.size(navIconSize)
                    )
                }
            }
            DesktopAddressBarAction.DESKTOP_SITE -> {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Cyan,
                    onClick = onToggleDesktopSiteClick,
                    activeHighlight = isDesktopSite,
                    testTag = "desktop_toolbar_desktop_site_button",
                    size = navBtnSize
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.DesktopWindows,
                        contentDescription = stringResource(R.string.desktop_site),
                        tint = tint,
                        modifier = Modifier.size(navIconSize)
                    )
                }
            }
            DesktopAddressBarAction.SITE_INFO -> {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Mint,
                    onClick = onPageInfoClick,
                    testTag = "desktop_toolbar_site_info_button",
                    size = navBtnSize
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_page_info),
                        tint = tint,
                        modifier = Modifier.size(navIconSize)
                    )
                }
            }
        }
    }
}
