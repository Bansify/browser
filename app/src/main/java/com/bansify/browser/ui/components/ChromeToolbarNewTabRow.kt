package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.ui.tv.tvFocusRing

/**
 * Home / New Tab header row extracted from [ChromeToolbar] to keep each toolbar mode focused
 * and well below the 500-line target (`AGENTS.md` §11).
 */
@Composable
internal fun ChromeToolbarNewTabRow(
    state: ChromeToolbarState,
    settings: BrowserSettings,
    chrome: ChromeToolbarRowChrome,
    actions: ChromeToolbarActions,
    overflowMenuContent: @Composable () -> Unit
) {
    val hostView = LocalView.current
    val activeTab = state.activeTab
    val headerFocusRequester = state.headerFocusRequester
    val separateHomeHeaderIcons = !state.isTvMode &&
        !state.isTabletTabStripVisible &&
        settings.searchBarPosition == SearchBarPosition.BOTTOM

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = chrome.barHeight)
            .graphicsLayer { translationX = chrome.activeTranslationX }
            .padding(horizontal = chrome.barPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (separateHomeHeaderIcons) {
            if (!activeTab.isIncognito) {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Peach,
                    onClick = actions.onProfileSwitcherClick,
                    onLongClick = actions.onProfileLongClick,
                    testTag = "toolbar_profile_switcher_button",
                    size = 44.dp
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.ManageAccounts,
                        contentDescription = state.activeProfile?.name ?: "Browser profile",
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    HomeFlowerToolbarButton(
                        pastel = BansifyPastelPalette.Mint,
                        onClick = actions.onOpenBrowserAlerts,
                        testTag = "toolbar_browser_notifications_button",
                        size = 44.dp
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = stringResource(R.string.cd_browser_alerts),
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (state.hasUnreadBrowserAlerts) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                                .border(
                                    1.5.dp,
                                    chrome.toolbarBg.takeIf { it != Color.Transparent } ?: expressiveCanvasColor(),
                                    CircleShape
                                )
                                .testTag("toolbar_browser_notifications_red_dot")
                        )
                    }
                }
            } else {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Purple,
                    onClick = null,
                    testTag = "toolbar_incognito_badge",
                    size = 44.dp
                ) { tint ->
                    IncognitoIcon(size = 20.dp, tint = tint)
                }
            }
        } else if (settings.homepageEnabled) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Purple,
                onClick = actions.onHomeClick,
                testTag = "toolbar_home_button",
                size = 44.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = stringResource(R.string.cd_home),
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (activeTab.isIncognito) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Purple,
                onClick = null,
                testTag = "toolbar_incognito_badge",
                size = 44.dp
            ) { tint ->
                IncognitoIcon(size = 20.dp, tint = tint)
            }
        }

        if (state.isTvMode) {
            val pillShape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(if (headerFocusRequester != null) Modifier.focusRequester(headerFocusRequester) else Modifier)
                    .tvFocusRing(shape = pillShape)
                    .clip(pillShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), pillShape)
                    .clickable(onClick = actions.onOmniboxClick)
                    .testTag("tv_header_search_pill")
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (activeTab.isIncognito) R.string.home_search_incognito
                        else R.string.search_or_type_url
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = actions.onVoiceSearchClick,
                    modifier = Modifier.testTag("tv_header_voice_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Mic,
                        contentDescription = stringResource(R.string.cd_voice_search),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (!activeTab.isIncognito && !separateHomeHeaderIcons) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Peach,
                onClick = actions.onProfileSwitcherClick,
                onLongClick = actions.onProfileLongClick,
                testTag = "toolbar_profile_switcher_button",
                size = 44.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Outlined.ManageAccounts,
                    contentDescription = state.activeProfile?.name ?: "Browser profile",
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Mint,
                    onClick = actions.onOpenBrowserAlerts,
                    testTag = "toolbar_browser_notifications_button",
                    size = 44.dp
                ) { tint ->
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = stringResource(R.string.cd_browser_alerts),
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (state.hasUnreadBrowserAlerts) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(
                                1.5.dp,
                                chrome.toolbarBg.takeIf { it != Color.Transparent } ?: expressiveCanvasColor(),
                                CircleShape
                            )
                            .testTag("toolbar_browser_notifications_red_dot")
                    )
                }
            }
        }

        if (state.isTabletTabStripVisible) {
            DesktopInlineExtensionsRow(
                activeTabId = activeTab.id,
                maxInlineActions = chrome.desktopPlan.maxInlineExtensions,
                buttonSize = 40.dp,
                onOpenExtensionsManager = actions.onOpenExtensionsManager,
                onShowSnackbar = actions.onShowSnackbar
            )
        }

        if (!state.isTabletTabStripVisible) {
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    chrome.onTabButtonScreenOriginChange(coords.originOnScreen(hostView))
                }
            ) {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Cyan,
                    onClick = actions.onTabSwitcherClick,
                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                        key = "ntp_tab_trigger_${state.isBottomPlacement}",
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
                    size = 44.dp
                ) { tint -> ChromeTabCountBadge(count = state.tabCount, color = tint, size = 20.dp) }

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
                pastel = BansifyPastelPalette.Peach,
                onClick = { chrome.onOverflowMenuChange(true) },
                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                    key = "ntp_overflow_trigger_${state.isBottomPlacement}",
                    openMenuOnImmediateDrag = true,
                    anchorOriginProvider = { chrome.overflowButtonRootOrigin },
                    onTap = { chrome.onOverflowMenuChange(true) },
                    onOpenMenu = { chrome.onOverflowMenuChange(true) },
                    resolveHitKey = { OverflowMenuDragCoordinator.resolveHitKey(it) },
                    onHighlightKeyChange = { OverflowMenuDragCoordinator.highlightedRowKey = it },
                    onSelectKey = { key -> OverflowMenuDragCoordinator.triggerKey(key) }
                ),
                testTag = "overflow_menu_button",
                size = 44.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            overflowMenuContent()
        }
    }
}
