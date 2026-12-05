package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark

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
    overflowMenuContent: @Composable () -> Unit
) {
    var tabQuickMenuExpanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkBrowserTheme.current

    val toolbarBg = when {
        inScrollableHome -> Color.Transparent
        activeTab.isNewTab -> MaterialTheme.colorScheme.background
        else -> if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible -> Modifier
        else -> Modifier.statusBarsPadding()
    }

    val webButtonBg = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val webButtonBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.16f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.09f)
    }
    val urlPillBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val urlPillBorder = if (isDark) {
        BansifyPastelPalette.Blue.container.copy(alpha = 0.18f)
    } else {
        BansifyPastelPalette.Blue.onContainer.copy(alpha = 0.11f)
    }

    Surface(
        color = toolbarBg,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = insetModifier) {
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

                    // Account Avatar in matching flower badge
                    if (!activeTab.isIncognito) {
                        HomeFlowerToolbarButton(
                            pastel = BansifyPastelPalette.Blue,
                            onClick = onAccountClick,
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
                // Webpage Native Header: Clean spacious URL bar (no Mic / no QR) + polished Bansify controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (settings.homepageEnabled) {
                        WebToolbarIconButton(
                            background = webButtonBg,
                            borderColor = webButtonBorder,
                            onClick = onHomeClick,
                            testTag = "toolbar_home_button"
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.cd_home),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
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

                    val securityBadgeBg = when {
                        activeTab.isIncognito -> if (isDark) BansifyPastelPalette.Purple.container.copy(alpha = 0.20f) else BansifyPastelPalette.Purple.container
                        !activeTab.isSecure -> MaterialTheme.colorScheme.errorContainer
                        else -> if (isDark) BansifyPastelPalette.Mint.container.copy(alpha = 0.18f) else BansifyPastelPalette.Mint.container
                    }
                    val securityBadgeTint = when {
                        activeTab.isIncognito -> if (isDark) BansifyPastelPalette.Purple.container else BansifyPastelPalette.Purple.onContainer
                        !activeTab.isSecure -> MaterialTheme.colorScheme.error
                        else -> if (isDark) BansifyPastelPalette.Mint.container else BansifyPastelPalette.Mint.onContainer
                    }

                    // Spacious Pill URL Bar without Mic or QR buttons so URL gets maximum room
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(21.dp))
                            .background(urlPillBg)
                            .border(1.dp, urlPillBorder, RoundedCornerShape(21.dp))
                            .combinedClickable(
                                onClick = onOmniboxClick,
                                onLongClick = onPageInfoClick
                            )
                            .testTag("omnibox_bar")
                            .padding(start = 7.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(securityBadgeBg)
                                .clickable(onClick = onPageInfoClick),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeTab.isIncognito) {
                                IncognitoIcon(
                                    size = 15.dp,
                                    tint = securityBadgeTint
                                )
                            } else if (!activeTab.isSecure) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = stringResource(R.string.cd_page_info),
                                    tint = securityBadgeTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = stringResource(R.string.cd_page_info),
                                    tint = securityBadgeTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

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

                    // Toolbar Shortcut icon (Default: '+' New Tab)
                    if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
                        when (settings.toolbarShortcut) {
                            ToolbarShortcut.NEW_TAB -> {
                                WebToolbarIconButton(
                                    background = webButtonBg,
                                    borderColor = webButtonBorder,
                                    onClick = onNewTabClick,
                                    testTag = "toolbar_shortcut_new_tab"
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.new_tab),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            ToolbarShortcut.SHARE -> {
                                WebToolbarIconButton(
                                    background = webButtonBg,
                                    borderColor = webButtonBorder,
                                    onClick = onShareClick,
                                    testTag = "toolbar_shortcut_share"
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = stringResource(R.string.share),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            ToolbarShortcut.BOOKMARK -> {
                                WebToolbarIconButton(
                                    background = if (isBookmarked) {
                                        if (isDark) BansifyPastelPalette.Rose.container.copy(alpha = 0.22f) else BansifyPastelPalette.Rose.container
                                    } else {
                                        webButtonBg
                                    },
                                    borderColor = webButtonBorder,
                                    onClick = onToggleBookmarkClick,
                                    testTag = "toolbar_shortcut_bookmark"
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                                        contentDescription = stringResource(R.string.cd_bookmark),
                                        tint = if (isBookmarked) {
                                            if (isDark) BansifyPastelPalette.Rose.container else BansifyPastelPalette.Rose.onContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            ToolbarShortcut.NONE -> Unit
                        }
                    }

                    // Tab Switcher Counter Box
                    if (!isTabletTabStripVisible) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(webButtonBg)
                                    .border(1.dp, webButtonBorder, CircleShape)
                                    .combinedClickable(
                                        onClick = onTabSwitcherClick,
                                        onLongClick = { tabQuickMenuExpanded = true }
                                    )
                                    .testTag("tab_switcher_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                ChromeTabCountBadge(
                                    count = tabCount,
                                    color = MaterialTheme.colorScheme.onSurface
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

                    // 3-Dot Overflow Menu Trigger
                    Box {
                        WebToolbarIconButton(
                            background = webButtonBg,
                            borderColor = webButtonBorder,
                            onClick = { onOverflowMenuChange(true) },
                            testTag = "overflow_menu_button"
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeFlowerToolbarButton(
    pastel: BansifyPastelPair,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    testTag: String,
    size: Dp = 44.dp,
    content: @Composable (tint: Color) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val fill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.80f)
    val stroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.14f)
    val tint = if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .then(
                when {
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(
                        onClick = {
                            BansifyFeedback.click()
                            onClick()
                        },
                        onLongClick = {
                            BansifyFeedback.selection()
                            onLongClick()
                        }
                    )
                    onClick != null -> Modifier.clickable {
                        BansifyFeedback.click()
                        onClick()
                    }
                    else -> Modifier
                }
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val flowerPath = buildScallop12Path(this.size)
            drawPath(path = flowerPath, color = fill)
            drawPath(
                path = flowerPath,
                color = stroke,
                style = Stroke(width = 1.15.dp.toPx())
            )
        }
        content(tint)
    }
}

@Composable
private fun WebToolbarIconButton(
    background: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun TabQuickDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.new_tab)) },
            onClick = {
                onDismiss()
                onNewTabClick()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.new_incognito_tab)) },
            onClick = {
                onDismiss()
                onNewIncognitoTabClick()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.close_tab)) },
            onClick = {
                onDismiss()
                onCloseActiveTabClick()
            }
        )
    }
}

@Composable
private fun ToolbarDownloadChip(
    state: ToolbarDownloadChipState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val greenColor = if (isDark) SecureGreenDark else SecureGreen

    when (state) {
        ToolbarDownloadChipState.Hidden -> Unit
        is ToolbarDownloadChipState.Active -> {
            val pct = (state.progress.coerceIn(0f, 1f) * 100).toInt()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClick)
                    .testTag("toolbar_download_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { state.progress.coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.cd_download_progress),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
        ToolbarDownloadChipState.Saved -> {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = greenColor.copy(alpha = 0.16f),
                modifier = modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClick)
                    .testTag("toolbar_download_chip_saved")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(R.string.download_chip_saved),
                        tint = greenColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.download_chip_saved),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = greenColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressOrDivider(activeTab: BrowserTab) {
    if (activeTab.isLoading && activeTab.progress in 1..99 && !activeTab.isNewTab) {
        LinearProgressIndicator(
            progress = { activeTab.progress / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    } else if (!activeTab.isNewTab) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        )
    }
}

@Composable
private fun FindInPageBar(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onFindNext(true) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("find_in_page_input"),
                decorationBox = { inner ->
                    if (state.query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.find_in_page),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
            )
        }

        AnimatedVisibility(visible = state.query.isNotEmpty()) {
            Text(
                text = "${state.activeMatchOrdinal}/${state.numberOfMatches}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        IconButton(
            onClick = { onFindNext(false) },
            enabled = state.numberOfMatches > 0
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(R.string.cd_previous_match),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = { onFindNext(true) },
            enabled = state.numberOfMatches > 0
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_next_match),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("find_in_page_close")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_close),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
