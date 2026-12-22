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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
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
import com.bansify.browser.data.BrowserTab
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
    activeTab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettings,
    isBookmarked: Boolean,
    isDark: Boolean,
    urlPillBg: Color,
    urlPillBorderBrush: Brush,
    barHeight: Dp,
    barPadding: Dp,
    activeTranslationX: Float,
    isBottomPlacement: Boolean,
    isTabletTabStripVisible: Boolean,
    headerFocusRequester: FocusRequester? = null,
    desktopPlan: DesktopToolbarPlan,
    addressBarMenuExpanded: Boolean,
    onAddressBarMenuExpandedChange: (Boolean) -> Unit,
    tabQuickMenuExpanded: Boolean,
    onTabQuickMenuExpandedChange: (Boolean) -> Unit,
    tabButtonScreenOrigin: Offset,
    onTabButtonScreenOriginChange: (Offset) -> Unit,
    overflowButtonRootOrigin: Offset,
    onOverflowButtonRootOriginChange: (Offset) -> Unit,
    onHomeClick: () -> Unit,
    onBackClick: () -> Unit,
    onReloadOrStopClick: () -> Unit,
    onForwardClick: () -> Unit,
    onOmniboxClick: () -> Unit,
    onPageInfoClick: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onPasteAndGo: (String) -> Unit,
    onToggleAddressBarPosition: () -> Unit,
    onEditUrlClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit,
    onReaderModeClick: () -> Unit,
    onToggleDesktopSiteClick: () -> Unit,
    onOpenExtensionsManager: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onTabSwitcherClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onAddTabToNewGroupClick: () -> Unit,
    onOverflowMenuChange: (Boolean) -> Unit,
    overflowMenuContent: @Composable () -> Unit
) {
    val hostView = LocalView.current
    val navBtnSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 34.dp else 38.dp
    val navIconSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 16.dp else 18.dp
    val rowSpacing = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 4.dp else 6.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = barHeight)
            .graphicsLayer { translationX = activeTranslationX }
            .padding(horizontal = barPadding, vertical = if (isTabletTabStripVisible) 5.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        if (settings.homepageEnabled) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Purple,
                onClick = onHomeClick,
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
                onClick = onBackClick,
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
                onClick = onReloadOrStopClick,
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
                onClick = onForwardClick,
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
                        key = activeTab.id to isBottomPlacement,
                        onTap = onOmniboxClick,
                        onLongPress = { onAddressBarMenuExpandedChange(true) },
                        onSwipeOpenAllTabs = onTabSwitcherClick
                    )
                    .testTag("omnibox_bar")
                    .padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScallopSecurityBadge(
                    isIncognito = activeTab.isIncognito,
                    isSecure = activeTab.isSecure,
                    isDark = isDark,
                    onClick = onPageInfoClick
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
                isBottomPlacement = isBottomPlacement,
                onDismiss = { onAddressBarMenuExpandedChange(false) },
                onCopyUrl = onCopyUrl,
                onPasteAndGo = onPasteAndGo,
                onToggleAddressBarPosition = onToggleAddressBarPosition,
                onEditUrl = onEditUrlClick,
                onShareUrl = onShareClick,
                onPageInfoClick = onPageInfoClick
            )
        }

        if (isTabletTabStripVisible) {
            DesktopToolbarActionsRow(
                visibleActions = desktopPlan.visibleActions,
                isBookmarked = isBookmarked,
                isDesktopSite = activeTab.isDesktopSite,
                navBtnSize = navBtnSize,
                navIconSize = navIconSize,
                onToggleBookmarkClick = onToggleBookmarkClick,
                onReaderModeClick = onReaderModeClick,
                onShareClick = onShareClick,
                onToggleDesktopSiteClick = onToggleDesktopSiteClick,
                onPageInfoClick = onPageInfoClick
            )

            DesktopInlineExtensionsRow(
                activeTabId = activeTab.id,
                maxInlineActions = desktopPlan.maxInlineExtensions,
                buttonSize = navBtnSize,
                onOpenExtensionsManager = onOpenExtensionsManager,
                onShowSnackbar = onShowSnackbar
            )
        } else if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
            ToolbarShortcutButton(
                shortcut = settings.toolbarShortcut,
                isBookmarked = isBookmarked,
                isIncognito = activeTab.isIncognito,
                onNewTabClick = onNewTabClick,
                onShareClick = onShareClick,
                onToggleBookmarkClick = onToggleBookmarkClick
            )
        }

        if (!isTabletTabStripVisible) {
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    onTabButtonScreenOriginChange(coords.originOnScreen(hostView))
                }
            ) {
                HomeFlowerToolbarButton(
                    pastel = if (activeTab.isIncognito) BansifyPastelPalette.Blue else BansifyPastelPalette.Cyan,
                    onClick = onTabSwitcherClick,
                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                        key = "web_tab_trigger_${activeTab.id}_$isBottomPlacement",
                        openMenuOnImmediateDrag = false,
                        anchorOriginProvider = { tabButtonScreenOrigin },
                        onTap = onTabSwitcherClick,
                        onImmediateVerticalSlide = onTabSwitcherClick,
                        onOpenMenu = { onTabQuickMenuExpandedChange(true) },
                        resolveHitKey = { TabQuickMenuDragCoordinator.resolveHitKey(it) },
                        onHighlightKeyChange = { TabQuickMenuDragCoordinator.highlightedRowKey = it },
                        onSelectKey = { key -> TabQuickMenuDragCoordinator.triggerKey(key) }
                    ),
                    testTag = "tab_switcher_button",
                    size = 38.dp
                ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint) }

                ChromeTabQuickMenuPopup(
                    expanded = tabQuickMenuExpanded,
                    onDismiss = {
                        onTabQuickMenuExpandedChange(false)
                        TabQuickMenuDragCoordinator.clear()
                    },
                    onCloseActiveTabClick = onCloseActiveTabClick,
                    onNewTabClick = onNewTabClick,
                    onNewIncognitoTabClick = onNewIncognitoTabClick,
                    onAddTabToNewGroupClick = onAddTabToNewGroupClick
                )
            }
        }

        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                onOverflowButtonRootOriginChange(coords.positionInRoot())
            }
        ) {
            HomeFlowerToolbarButton(
                pastel = if (activeTab.isIncognito) BansifyPastelPalette.Purple else BansifyPastelPalette.Peach,
                onClick = { onOverflowMenuChange(true) },
                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                    key = "web_overflow_trigger_${activeTab.id}_$isBottomPlacement",
                    openMenuOnImmediateDrag = true,
                    anchorOriginProvider = { overflowButtonRootOrigin },
                    onTap = { onOverflowMenuChange(true) },
                    onOpenMenu = { onOverflowMenuChange(true) },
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
