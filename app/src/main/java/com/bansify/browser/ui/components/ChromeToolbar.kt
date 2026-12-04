package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.QrCodeScanner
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark

sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

/**
 * Bansify Expressive Browser Toolbar:
 * - On NTP: [Circular Home Button] [Mint Shield "X blocked" Pill] ... [Download Chip] [Circular Account Avatar] [Circular Tab Counter] [Circular 3-dot]
 * - On Webpage: [Circular Home Button] [Expressive Pill URL Bar with Lock/Tune, Mic & QR] [Download Chip] [+ / Shortcut] [Circular Tab Counter] [Circular 3-dot]
 * - Supports both Top and Bottom address bar placement cleanly with system insets.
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
    overflowMenuContent: @Composable () -> Unit
) {
    var tabQuickMenuExpanded by remember { mutableStateOf(false) }

    val toolbarBg = if (activeTab.isNewTab) {
        MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.surface
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible -> Modifier
        else -> Modifier.statusBarsPadding()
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
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (settings.homepageEnabled) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable(onClick = onHomeClick)
                                .testTag("toolbar_home_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.cd_home),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else if (activeTab.isNewTab && activeTab.isIncognito) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            IncognitoIcon(
                                size = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // On Webpage: Clean Pill Omnibox with Lock/Warning, domain, Mic & QR
                    if (!activeTab.isNewTab) {
                        val displayUrl = remember(activeTab.url) {
                            activeTab.url
                                .removePrefix("https://")
                                .removePrefix("http://")
                                .removePrefix("www.")
                                .trimEnd('/')
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .combinedClickable(
                                    onClick = onOmniboxClick,
                                    onLongClick = onPageInfoClick
                                )
                                .testTag("omnibox_bar")
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeTab.isIncognito) {
                                IncognitoIcon(
                                    size = 17.dp,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else if (!activeTab.isSecure) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = stringResource(R.string.cd_page_info),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable(onClick = onPageInfoClick)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = stringResource(R.string.cd_page_info),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable(onClick = onPageInfoClick)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            Text(
                                text = displayUrl,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = onVoiceSearchClick,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("toolbar_omnibox_mic_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = stringResource(R.string.cd_voice_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onQrScannerClick,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("toolbar_omnibox_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = stringResource(R.string.cd_scan_qr),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        // On New Tab Page: Live Mint Privacy Shield Pill ("X blocked")
                        if (!activeTab.isIncognito && settings.adBlockEnabled) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = BansifyTokens.CardMint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onShieldClick)
                                    .testTag("ntp_shield_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(BansifyTokens.OnCardMint)
                                    )
                                    Text(
                                        text = "$adBlockedCount blocked",
                                        color = BansifyTokens.OnCardMint,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else if (activeTab.isIncognito) {
                            IncognitoIcon(
                                size = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        if (!activeTab.isIncognito) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable(onClick = onAccountClick)
                                    .testTag("ntp_account_avatar"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (accountState.isSignedIn) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(accountState.avatarColorHex)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = accountState.initialLetter,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountCircle,
                                        contentDescription = stringResource(R.string.cd_bansify_account),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact Download Progress / Saved Chip in the toolbar area
                    AnimatedVisibility(visible = downloadChipState !is ToolbarDownloadChipState.Hidden) {
                        ToolbarDownloadChip(
                            state = downloadChipState,
                            onClick = onDownloadChipClick
                        )
                    }

                    // Toolbar Shortcut icon (Default: '+' New Tab)
                    if (!activeTab.isNewTab && settings.toolbarShortcut != ToolbarShortcut.NONE) {
                        when (settings.toolbarShortcut) {
                            ToolbarShortcut.NEW_TAB -> {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(onClick = onNewTabClick)
                                        .testTag("toolbar_shortcut_new_tab"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.new_tab),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            ToolbarShortcut.SHARE -> {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(onClick = onShareClick)
                                        .testTag("toolbar_shortcut_share"),
                                    contentAlignment = Alignment.Center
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
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(onClick = onToggleBookmarkClick)
                                        .testTag("toolbar_shortcut_bookmark"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                                        contentDescription = stringResource(R.string.cd_bookmark),
                                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            ToolbarShortcut.NONE -> Unit
                        }
                    }

                    // Tab Switcher Counter Box (replaced by top horizontal tab strip on 600dp+ tablet/foldable)
                    if (!isTabletTabStripVisible) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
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

                            DropdownMenu(
                                expanded = tabQuickMenuExpanded,
                                onDismissRequest = { tabQuickMenuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.new_tab)) },
                                    onClick = {
                                        tabQuickMenuExpanded = false
                                        onNewTabClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.new_incognito_tab)) },
                                    onClick = {
                                        tabQuickMenuExpanded = false
                                        onNewIncognitoTabClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.close_tab)) },
                                    onClick = {
                                        tabQuickMenuExpanded = false
                                        onCloseActiveTabClick()
                                    }
                                )
                            }
                        }
                    }

                    // 3-Dot Overflow Menu Trigger
                    Box {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { onOverflowMenuChange(true) }
                                .testTag("overflow_menu_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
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
