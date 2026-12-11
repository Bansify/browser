package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.screens.settings.drawSearchBarFluidArt
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

/**
 * Bansify Expressive Browser Toolbar with full Chrome gestures:
 * - Address bar: horizontal swipe to switch tabs, vertical swipe to open all tabs, long-press for context menu.
 * - Tab switcher button: hold or drag without click to open popup (`Close tab`, `New tab`, `New Incognito tab`,
 *   `Add tab to new group`) and drag-to-select items live.
 * - 3-dot button: drag without click to open overflow menu and drag-to-select rows live.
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
    onOpenMailClick: () -> Unit = {},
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
    onProfileSwitcherClick: () -> Unit = onAccountClick,
    onProfileLongClick: () -> Unit = {},
    onAddTabToNewGroupClick: () -> Unit = {},
    onSwipeSwitchTab: (direction: Int) -> Unit = {},
    onCopyUrl: (String) -> Unit = {},
    onPasteAndGo: (String) -> Unit = {},
    onToggleAddressBarPosition: () -> Unit = {},
    onEditUrlClick: () -> Unit = onOmniboxClick,
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    overflowMenuContent: @Composable () -> Unit
) {
    var tabQuickMenuExpanded by remember { mutableStateOf(false) }
    var tabDragHighlightIndex by remember { mutableStateOf<Int?>(null) }
    var addressBarMenuExpanded by remember { mutableStateOf(false) }
    var pillDragOffsetX by remember { mutableFloatStateOf(0f) }
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = com.bansify.browser.ui.theme.LocalIsSimpleTheme.current

    val toolbarBg = when {
        inScrollableHome -> Color.Transparent
        activeTab.isIncognito -> com.bansify.browser.ui.theme.IncognitoSurface
        isSimple -> MaterialTheme.colorScheme.surface
        isBottomPlacement -> if (isDark) BansifyTokens.DarkSurfaceContainerLow else BansifyTokens.LightSurfaceContainerLow
        else -> expressiveCanvasColor()
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible || inScrollableHome -> Modifier
        else -> Modifier.statusBarsPadding()
    }

    val urlPillBg = if (isSimple) MaterialTheme.colorScheme.surfaceContainerHigh else if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val simpleOutlineVariant = MaterialTheme.colorScheme.outlineVariant
    val urlPillBorderBrush = remember(isDark, isSimple, activeTab.isIncognito, simpleOutlineVariant) {
        if (isSimple) {
            androidx.compose.ui.graphics.SolidColor(simpleOutlineVariant)
        } else {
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
    }

    val showExpressiveWebBackdrop = !activeTab.isNewTab && !inScrollableHome && !findInPage.isActive && !isSimple

    val handleTabDragSelect: (Int) -> Unit = { idx ->
        tabQuickMenuExpanded = false
        tabDragHighlightIndex = null
        when (idx) {
            0 -> onCloseActiveTabClick()
            1 -> onNewTabClick()
            2 -> onNewIncognitoTabClick()
            3 -> onAddTabToNewGroupClick()
        }
    }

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
                // Clean, balanced Bansify Home Header Row:
                // Left: 44.dp 12-petal flower Home button + compact Shield status pill
                // Right: 44.dp circular Profile avatar + 44.dp flower Tabs button + 44.dp flower 3-dot Menu button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 16.dp),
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

                    // Left side (exchanged with Browser Profile icon): Simple 44.dp circular Bansify Account profile picture
                    if (!activeTab.isIncognito) {
                        val avatarCircleBg = when {
                            isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
                            isDark -> BansifyTokens.DarkContainerHighest
                            else -> BansifyPastelPalette.Blue.container.copy(alpha = 0.86f)
                        }
                        val avatarCircleBorder = when {
                            isSimple -> MaterialTheme.colorScheme.outlineVariant
                            isDark -> BansifyPastelPalette.Blue.container.copy(alpha = 0.30f)
                            else -> BansifyPastelPalette.Blue.onContainer.copy(alpha = 0.16f)
                        }
                        val avatarIconTint = when {
                            isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                            isDark -> BansifyPastelPalette.Blue.container
                            else -> BansifyPastelPalette.Blue.onContainer
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(avatarCircleBg, CircleShape)
                                .border(1.1.dp, avatarCircleBorder, CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        BansifyFeedback.click()
                                        onAccountClick()
                                    },
                                    onLongClick = {
                                        BansifyFeedback.selection()
                                        onProfileLongClick()
                                    }
                                )
                                .testTag("ntp_account_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (accountState.isSignedIn) {
                                BansifyAvatar(
                                    avatarUrl = accountState.avatarUrl,
                                    avatarUpdatedAt = accountState.avatarUpdatedAt,
                                    initial = accountState.initialLetter,
                                    background = Color(accountState.avatarColorHex),
                                    size = 44.dp,
                                    fontSize = 15.sp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.AccountCircle,
                                    contentDescription = stringResource(R.string.cd_bansify_account),
                                    tint = avatarIconTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    AnimatedVisibility(visible = downloadChipState !is ToolbarDownloadChipState.Hidden) {
                        ToolbarDownloadChip(state = downloadChipState, onClick = onDownloadChipClick)
                    }

                    // Right side (exchanged with Bansify Account icon): Browser Profile Switcher 44.dp flower button
                    if (!activeTab.isIncognito) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Peach,
                            onClick = onProfileSwitcherClick,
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
                    }

                    if (!isTabletTabStripVisible) {
                        Box {
                            HomeFlowerToolbarButton(
                                pastel = BansifyPastelPalette.Cyan,
                                onClick = onTabSwitcherClick,
                                onLongClick = { tabQuickMenuExpanded = true },
                                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                    key = "ntp_tab_trigger_$isBottomPlacement",
                                    itemCount = 4,
                                    isBottomPlacement = isBottomPlacement,
                                    onTap = onTabSwitcherClick,
                                    onOpenMenu = { tabQuickMenuExpanded = true },
                                    onDragHighlightChange = { tabDragHighlightIndex = it },
                                    onDragSelect = handleTabDragSelect
                                ),
                                testTag = "tab_switcher_button",
                                size = 44.dp
                            ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint, size = 20.dp) }

                            ChromeTabQuickMenuPopup(
                                expanded = tabQuickMenuExpanded,
                                highlightedIndex = tabDragHighlightIndex,
                                onDismiss = { tabQuickMenuExpanded = false; tabDragHighlightIndex = null },
                                onCloseActiveTabClick = onCloseActiveTabClick,
                                onNewTabClick = onNewTabClick,
                                onNewIncognitoTabClick = onNewIncognitoTabClick,
                                onAddTabToNewGroupClick = onAddTabToNewGroupClick
                            )
                        }
                    }

                    Box {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Peach,
                            onClick = { onOverflowMenuChange(true) },
                            gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                key = "ntp_overflow_trigger_$isBottomPlacement",
                                itemCount = 12,
                                isBottomPlacement = isBottomPlacement,
                                onTap = { onOverflowMenuChange(true) },
                                onOpenMenu = { onOverflowMenuChange(true) },
                                onDragHighlightChange = { OverflowMenuDragCoordinator.highlightedRowIndex = it },
                                onDragSelect = { idx -> OverflowMenuDragCoordinator.triggeredRowIndex = idx }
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
            } else {
                // Webpage Native Header: Compact height (48.dp at bottom, 56.dp at top)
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

                    // Spacious Pill URL Bar with Chrome horizontal/vertical swipe gestures & long-press menu
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .graphicsLayer {
                                    translationX = (pillDragOffsetX * 0.38f).coerceIn(-48f, 48f)
                                }
                                .clip(RoundedCornerShape(21.dp))
                                .background(urlPillBg)
                                .border(1.1.dp, urlPillBorderBrush, RoundedCornerShape(21.dp))
                                .chromeAddressBarGestures(
                                    key = activeTab.id to isBottomPlacement,
                                    onTap = onOmniboxClick,
                                    onLongPress = { addressBarMenuExpanded = true },
                                    onHorizontalDragOffset = { pillDragOffsetX = it },
                                    onSwipeTab = onSwipeSwitchTab,
                                    onSwipeOpenAllTabs = onTabSwitcherClick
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

                        AddressBarContextMenu(
                            expanded = addressBarMenuExpanded,
                            currentUrl = activeTab.url,
                            isBottomPlacement = isBottomPlacement,
                            onDismiss = { addressBarMenuExpanded = false },
                            onCopyUrl = onCopyUrl,
                            onPasteAndGo = onPasteAndGo,
                            onToggleAddressBarPosition = onToggleAddressBarPosition,
                            onEditUrl = onEditUrlClick,
                            onShareUrl = onShareClick,
                            onPageInfoClick = onPageInfoClick
                        )
                    }

                    AnimatedVisibility(visible = downloadChipState !is ToolbarDownloadChipState.Hidden) {
                        ToolbarDownloadChip(state = downloadChipState, onClick = onDownloadChipClick)
                    }

                    val installedExtensions by com.bansify.browser.browser.gecko.ExtensionManager.extensions.collectAsState()
                    val isGeckoTab = activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW
                    if (isGeckoTab || installedExtensions.isNotEmpty()) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Purple,
                            onClick = onExtensionsClick,
                            testTag = "toolbar_extensions_button",
                            size = 38.dp
                        ) { tint ->
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Outlined.Extension,
                                contentDescription = "Extensions",
                                tint = tint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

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

                    if (!isTabletTabStripVisible) {
                        Box {
                            HomeFlowerToolbarButton(
                                pastel = if (activeTab.isIncognito) BansifyPastelPalette.Blue else BansifyPastelPalette.Cyan,
                                onClick = onTabSwitcherClick,
                                onLongClick = { tabQuickMenuExpanded = true },
                                gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                    key = "web_tab_trigger_${activeTab.id}_$isBottomPlacement",
                                    itemCount = 4,
                                    isBottomPlacement = isBottomPlacement,
                                    onTap = onTabSwitcherClick,
                                    onOpenMenu = { tabQuickMenuExpanded = true },
                                    onDragHighlightChange = { tabDragHighlightIndex = it },
                                    onDragSelect = handleTabDragSelect
                                ),
                                testTag = "tab_switcher_button",
                                size = 38.dp
                            ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint) }

                            ChromeTabQuickMenuPopup(
                                expanded = tabQuickMenuExpanded,
                                highlightedIndex = tabDragHighlightIndex,
                                onDismiss = { tabQuickMenuExpanded = false; tabDragHighlightIndex = null },
                                onCloseActiveTabClick = onCloseActiveTabClick,
                                onNewTabClick = onNewTabClick,
                                onNewIncognitoTabClick = onNewIncognitoTabClick,
                                onAddTabToNewGroupClick = onAddTabToNewGroupClick
                            )
                        }
                    }

                    Box {
                        HomeFlowerToolbarButton(
                            pastel = if (activeTab.isIncognito) BansifyPastelPalette.Purple else BansifyPastelPalette.Peach,
                            onClick = { onOverflowMenuChange(true) },
                            gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                key = "web_overflow_trigger_${activeTab.id}_$isBottomPlacement",
                                itemCount = 12,
                                isBottomPlacement = isBottomPlacement,
                                onTap = { onOverflowMenuChange(true) },
                                onOpenMenu = { onOverflowMenuChange(true) },
                                onDragHighlightChange = { OverflowMenuDragCoordinator.highlightedRowIndex = it },
                                onDragSelect = { idx -> OverflowMenuDragCoordinator.triggeredRowIndex = idx }
                            ),
                            testTag = "overflow_menu_button",
                            size = 38.dp
                        ) { tint ->
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options), tint = tint, modifier = Modifier.size(18.dp))
                        }
                        overflowMenuContent()
                    }
                }
            }

            if (!isBottomPlacement) ProgressOrDivider(activeTab)
        }
    }
}
