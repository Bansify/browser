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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab

/**
 * Home / New Tab header row extracted from [ChromeToolbar] to keep each toolbar mode focused
 * and well below the 500-line target (`AGENTS.md` §11).
 */
@Composable
internal fun ChromeToolbarNewTabRow(
    activeTab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettings,
    activeProfile: BrowserProfile?,
    toolbarBg: Color,
    barHeight: Dp,
    barPadding: Dp,
    activeTranslationX: Float,
    isBottomPlacement: Boolean,
    isTabletTabStripVisible: Boolean,
    desktopPlan: DesktopToolbarPlan,
    hasUnreadBrowserAlerts: Boolean,
    tabQuickMenuExpanded: Boolean,
    onTabQuickMenuExpandedChange: (Boolean) -> Unit,
    tabButtonScreenOrigin: Offset,
    onTabButtonScreenOriginChange: (Offset) -> Unit,
    overflowButtonRootOrigin: Offset,
    onOverflowButtonRootOriginChange: (Offset) -> Unit,
    onHomeClick: () -> Unit,
    onProfileSwitcherClick: () -> Unit,
    onProfileLongClick: () -> Unit,
    onOpenBrowserAlerts: () -> Unit,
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
    val hostView = androidx.compose.ui.platform.LocalView.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = barHeight)
            .graphicsLayer { translationX = activeTranslationX }
            .padding(horizontal = barPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (settings.homepageEnabled) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Purple,
                onClick = onHomeClick,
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

        Spacer(modifier = Modifier.weight(1f))

        if (!activeTab.isIncognito) {
            HomeFlowerToolbarButton(
                pastel = BansifyPastelPalette.Peach,
                onClick = onProfileSwitcherClick,
                onLongClick = onProfileLongClick,
                testTag = "toolbar_profile_switcher_button",
                size = 44.dp
            ) { tint ->
                Icon(
                    imageVector = Icons.Outlined.ManageAccounts,
                    contentDescription = activeProfile?.name ?: "Browser profile",
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Mint,
                    onClick = onOpenBrowserAlerts,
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
                if (hasUnreadBrowserAlerts) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(
                                1.5.dp,
                                toolbarBg.takeIf { it != Color.Transparent } ?: expressiveCanvasColor(),
                                CircleShape
                            )
                            .testTag("toolbar_browser_notifications_red_dot")
                    )
                }
            }
        }

        if (isTabletTabStripVisible) {
            DesktopInlineExtensionsRow(
                activeTabId = activeTab.id,
                maxInlineActions = desktopPlan.maxInlineExtensions,
                buttonSize = 40.dp,
                onOpenExtensionsManager = onOpenExtensionsManager,
                onShowSnackbar = onShowSnackbar
            )
        }

        if (!isTabletTabStripVisible) {
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    onTabButtonScreenOriginChange(coords.originOnScreen(hostView))
                }
            ) {
                HomeFlowerToolbarButton(
                    pastel = BansifyPastelPalette.Cyan,
                    onClick = onTabSwitcherClick,
                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                        key = "ntp_tab_trigger_$isBottomPlacement",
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
                    size = 44.dp
                ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint, size = 20.dp) }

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
                pastel = BansifyPastelPalette.Peach,
                onClick = { onOverflowMenuChange(true) },
                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                    key = "ntp_overflow_trigger_$isBottomPlacement",
                    openMenuOnImmediateDrag = true,
                    anchorOriginProvider = { overflowButtonRootOrigin },
                    onTap = { onOverflowMenuChange(true) },
                    onOpenMenu = { onOverflowMenuChange(true) },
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
