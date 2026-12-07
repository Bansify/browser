package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

/**
 * Bansify Expressive Browser Toolbar:
 * - On Home (NTP): 12-petal scallop flower controls matching Settings (Home, Account, Tab Count, 3-dot).
 *   When rendered inside the scrolling Home screen (`inScrollableHome = true`), it uses a transparent
 *   surface so it flows seamlessly with the Home page gradient and scrolls off-screen like Settings.
 * - On Webpage: Spacious pill URL bar (without Mic/QR clutter so URLs get maximum width) framed by
 *   refined tonal Bansify toolbar controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeToolbar(
    activeTab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    isBookmarked: Boolean,
    findInPage: FindInPageState,
    isBottomPlacement: Boolean,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onHomeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onOmniboxClick: () -> Unit,
    onVoiceSearchClick: () -> Unit = {},
    onQrScannerClick: () -> Unit = {},
    downloadChipState: ToolbarDownloadChipState = ToolbarDownloadChipState.Hidden,
    onDownloadChipClick: () -> Unit = {},
    onPageInfoClick: () -> Unit,
    onTabSwitcherClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFindInPage: () -> Unit,
    isTabletTabStripVisible: Boolean = false,
    adBlockedCount: Long = 0L,
    onShieldClick: () -> Unit = {},
    inScrollableHome: Boolean = false,
    activeProfile: com.bansify.browser.data.BrowserProfile? = null,
    onProfileLongClick: () -> Unit = {},
    overflowMenuContent: @Composable () -> Unit
) {
    var tabQuickMenuExpanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkBrowserTheme.current

    val toolbarBg = when {
        inScrollableHome -> Color.Transparent
        activeTab.isIncognito -> com.bansify.browser.ui.theme.IncognitoSurface
        isBottomPlacement -> if (isDark) BansifyTokens.DarkSurfaceContainerLow else BansifyTokens.LightSurfaceContainerLow
        else -> expressiveCanvasColor()
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible -> Modifier
        else -> Modifier.statusBarsPadding()
    }

    val urlPillBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val urlPillBorderBrush = remember(isDark, activeTab.isIncognito) {
        val alpha = if (isDark) 0.28f else 0.18f
        if (activeTab.isIncognito) {
            Brush.horizontalGradient(
                listOf(
                    BansifyPastelPalette.Purple.container.copy(alpha = alpha),
                    BansifyPastelPalette.Blue.container.copy(alpha = alpha)
                )
            )
        } else {
            val startColor = if (isDark) BansifyPastelPalette.Purple.container else BansifyPastelPalette.Purple.onContainer
            val endColor = if (isDark) BansifyPastelPalette.Cyan.container else BansifyPastelPalette.Cyan.onContainer
            Brush.horizontalGradient(
                listOf(startColor.copy(alpha = alpha), endColor.copy(alpha = alpha))
            )
        }
    }

    val showExpressiveWebBackdrop = !activeTab.isNewTab && !inScrollableHome && !findInPage.isActive

    Surface(
        color = toolbarBg,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showExpressiveWebBackdrop) {
                        Modifier.drawBehind {
                            drawWebToolbarExpressiveBackdrop(
                                isDark = isDark,
                                isIncognito = activeTab.isIncognito
                            )
                        }
                    } else Modifier
                )
                .then(insetModifier)
        ) {
            if (isBottomPlacement && !activeTab.isNewTab) {
                ProgressOrDivider(activeTab)
            }

            if (findInPage.isActive) {
                FindInPageBar(
                    state = findInPage,
                    onQueryChange = onFindQueryChange,
                    onFindNext = onFindNext,
                    onClose = onCloseFindInPage
                )
            } else if (activeTab.isNewTab) {
                // Home Screen Header Row with 12-petal scallop flower buttons matching Settings
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (settings.homepageEnabled) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Purple,
                            onClick = onHomeClick,
                            testTag = "toolbar_home_button"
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
                            testTag = "toolbar_incognito_badge"
                        ) { tint ->
                            IncognitoIcon(
                                size = 20.dp,
                                tint = tint
                            )
                        }
                    }

                    if (activeTab.isIncognito && settings.homepageEnabled) {
                        IncognitoIcon(
                            size = 20.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Compact Download Progress / Saved Chip
                    AnimatedVisibility(visible = downloadChipState !is ToolbarDownloadChipState.Hidden) {
                        ToolbarDownloadChip(
                            state = downloadChipState,
                            onClick = onDownloadChipClick
                        )
                    }

                    // Profile & Account Avatar in matching flower badge
                    if (!activeTab.isIncognito) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Blue,
                            onClick = onAccountClick,
                            onLongClick = onProfileLongClick,
                            testTag = "ntp_account_avatar"
                        ) { tint ->
                            if (accountState.isSignedIn) {
                                BansifyAvatar(
                                    avatarUrl = accountState.avatarUrl,
                                    avatarUpdatedAt = accountState.avatarUpdatedAt,
                                    initial = accountState.initialLetter,
                                    background = Color(accountState.avatarColorHex),
                                    size = 26.dp,
                                    fontSize = 12.5.sp
                                )
                            } else if (activeProfile != null && !activeProfile.isDefault) {
                                BansifyAvatar(
                                    avatarUrl = "",
                                    avatarUpdatedAt = "",
                                    initial = activeProfile.initial,
                                    background = Color(activeProfile.avatarColorHex),
                                    size = 26.dp,
                                    fontSize = 12.5.sp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.AccountCircle,
                                    contentDescription = stringResource(R.string.cd_bansify_account),
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    // Tabs Count in matching 12-petal flower button
                    if (!isTabletTabStripVisible) {
                        Box {
                            HomeFlowerToolbarButton(
                                pastel = BansifyPastelPalette.Cyan,
                                onClick = onTabSwitcherClick,
                                onLongClick = { tabQuickMenuExpanded = true },
                                testTag = "tab_switcher_button"
                            ) { tint ->
                                ChromeTabCountBadge(
                                    count = tabCount,
                                    color = tint
                                )
                            }

                            TabQuickDropdownMenu(
                                expanded = tabQuickMenuExpanded,
                                onDismiss = { tabQuickMenuExpanded = false },
                                onNewTabClick = onNewTabClick,
                                onNewIncognitoTabClick = onNewIncognitoTabClick,
                                onCloseActiveTabClick = onCloseActiveTabClick
                            )
                        }
                    }

                    // 3-Dot Overflow Menu Trigger in matching 12-petal flower button
                    Box {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Peach,
                            onClick = { onOverflowMenuChange(true) },
                            testTag = "overflow_menu_button"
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
            } else {
                // Webpage Native Header: Compact height (48.dp at bottom, 56.dp at top) with zero excess top padding
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isBottomPlacement) 48.dp else 56.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (settings.homepageEnabled) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Purple,
                            onClick = onHomeClick,
                            testTag = "toolbar_home_button",
                            size = 38.dp
                        ) { tint ->
                            Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.cd_home),
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    val displayUrl = remember(activeTab.url) {
                        activeTab.url
                            .removePrefix("https://")
                            .removePrefix("http://")
                            .removePrefix("www.")
                            .trimEnd('/')
                    }

                    // Spacious Pill URL Bar framed in Bansify pastel border + scallop security badge
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(21.dp))
                            .background(urlPillBg)
                            .border(1.1.dp, urlPillBorderBrush, RoundedCornerShape(21.dp))
                            .combinedClickable(
                                onClick = onOmniboxClick,
                                onLongClick = onPageInfoClick
                            )
                            .testTag("omnibox_bar")
                            .padding(start = 7.dp, end = 12.dp),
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
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Compact Download Progress / Saved Chip
                    AnimatedVisibility(visible = downloadChipState !is ToolbarDownloadChipState.Hidden) {
                        ToolbarDownloadChip(
                            state = downloadChipState,
                            onClick = onDownloadChipClick
                        )
                    }

                    // Toolbar Shortcut icon (Default: '+' New Tab) in Bansify flower style
                    if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
                        ToolbarShortcutButton(
                            shortcut = settings.toolbarShortcut,
                            isBookmarked = isBookmarked,
                            isIncognito = activeTab.isIncognito,
                            onNewTabClick = onNewTabClick,
                            onShareClick = onShareClick,
                            onToggleBookmarkClick = onToggleBookmarkClick
                        )
                    }

                    // Tab Switcher Counter in Bansify flower style
                    if (!isTabletTabStripVisible) {
                        Box {
                            HomeFlowerToolbarButton(
                                pastel = if (activeTab.isIncognito) BansifyPastelPalette.Blue else BansifyPastelPalette.Cyan,
                                onClick = onTabSwitcherClick,
                                onLongClick = { tabQuickMenuExpanded = true },
                                testTag = "tab_switcher_button",
                                size = 38.dp
                            ) { tint ->
                                ChromeTabCountBadge(
                                    count = tabCount,
                                    color = tint
                                )
                            }

                            TabQuickDropdownMenu(
                                expanded = tabQuickMenuExpanded,
                                onDismiss = { tabQuickMenuExpanded = false },
                                onNewTabClick = onNewTabClick,
                                onNewIncognitoTabClick = onNewIncognitoTabClick,
                                onCloseActiveTabClick = onCloseActiveTabClick
                            )
                        }
                    }

                    // 3-Dot Overflow Menu Trigger in Bansify flower style
                    Box {
                        HomeFlowerToolbarButton(
                            pastel = if (activeTab.isIncognito) BansifyPastelPalette.Purple else BansifyPastelPalette.Peach,
                            onClick = { onOverflowMenuChange(true) },
                            testTag = "overflow_menu_button",
                            size = 38.dp
                        ) { tint ->
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        overflowMenuContent()
                    }
                }
            }

            if (!isBottomPlacement) {
                ProgressOrDivider(activeTab)
            }
        }
    }
}
