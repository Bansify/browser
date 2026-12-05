package com.bansify.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Sleek Unified 3-Dot Overflow Menu:
 * - Compact 248.dp width (matching Chrome's slim horizontal footprint).
 * - Single unified card with zero per-row Canvas overhead for instant, lag-free opening & scrolling.
 * - Top bar of 5 neatly sized 38.dp 12-petal scallop flower quick actions.
 * - Clean pastel icon badges, subtle hairline dividers, and compact pill switch for Desktop site.
 */
@Composable
fun ChromeOverflowMenu(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onSiteControls: () -> Unit,
    onDownloads: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingList: () -> Unit = {},
    onRecentTabs: () -> Unit,
    onShare: () -> Unit,
    onFindInPage: () -> Unit,
    onPrint: () -> Unit = {},
    onScanQrCode: () -> Unit = {},
    onAllowAdsOnThisSite: () -> Unit = {},
    showAllowAds: Boolean = false,
    onTranslate: () -> Unit,
    onReadingMode: () -> Unit,
    onAddToReadingList: () -> Unit = {},
    onAddToHomeScreen: () -> Unit,
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
    BackHandler(enabled = expanded) {
        onDismiss()
    }

    val isWebPage = !activeTab.isNewTab
    val isDark = LocalIsDarkBrowserTheme.current
    val expressivePastel = LocalExpressivePastelCards.current

    val menuSurface = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val menuBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.18f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.10f)
    }
    val dividerColor = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }
    val scrollState = rememberScrollState()

    LaunchedEffect(expanded) {
        if (expanded) {
            scrollState.scrollTo(0)
        }
    }

    val transformOrigin = if (isBottomPlacement) {
        TransformOrigin(1f, 1f)
    } else {
        TransformOrigin(1f, 0f)
    }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(115)) + scaleIn(tween(135), initialScale = 0.94f, transformOrigin = transformOrigin),
        exit = fadeOut(tween(90)) + scaleOut(tween(100), targetScale = 0.95f, transformOrigin = transformOrigin)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.28f else 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (isBottomPlacement) 24.dp else 6.dp,
                    end = 8.dp,
                    bottom = if (isBottomPlacement) 6.dp else 24.dp
                ),
            contentAlignment = if (isBottomPlacement) Alignment.BottomEnd else Alignment.TopEnd
        ) {
            val menuShape = RoundedCornerShape(24.dp)
            Surface(
                shape = menuShape,
                color = menuSurface,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .width(248.dp)
                    .border(1.dp, menuBorder, menuShape)
                    .clip(menuShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("chrome_overflow_menu")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .stepScrollSound()
                        .verticalScroll(scrollState)
                        .padding(vertical = 8.dp)
                ) {
                    // Compact Top Quick Actions Row (5 neat 38.dp 12-petal flower icons)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactMenuFlowerAction(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            enabled = activeTab.canGoBack || isWebPage,
                            pastel = BansifyPastelPalette.Blue,
                            highlighted = false,
                            testTag = "menu_back",
                            onClick = {
                                onDismiss()
                                onBack()
                            }
                        )

                        CompactMenuFlowerAction(
                            icon = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.cd_forward),
                            enabled = activeTab.canGoForward,
                            pastel = BansifyPastelPalette.Cyan,
                            highlighted = false,
                            testTag = "menu_forward",
                            onClick = {
                                onDismiss()
                                onForward()
                            }
                        )

                        CompactMenuFlowerAction(
                            icon = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_bookmark),
                            enabled = isWebPage,
                            pastel = BansifyPastelPalette.Rose,
                            highlighted = isBookmarked && isWebPage,
                            testTag = "menu_bookmark_star",
                            onClick = {
                                onDismiss()
                                onToggleBookmark()
                            }
                        )

                        CompactMenuFlowerAction(
                            icon = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.cd_download_page),
                            enabled = isWebPage,
                            pastel = BansifyPastelPalette.Mint,
                            highlighted = false,
                            testTag = "menu_download_page",
                            onClick = {
                                onDismiss()
                                onDownloadPage()
                            }
                        )

                        CompactMenuFlowerAction(
                            icon = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = stringResource(if (activeTab.isLoading) R.string.cd_stop else R.string.cd_reload),
                            enabled = isWebPage,
                            pastel = BansifyPastelPalette.Purple,
                            highlighted = activeTab.isLoading,
                            testTag = "menu_reload",
                            onClick = {
                                onDismiss()
                                onReloadOrStop()
                            }
                        )
                    }

                    MenuHairlineDivider(dividerColor)

                    // Tabs & QR
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddBox,
                        label = stringResource(R.string.new_tab),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        testTag = "menu_new_tab",
                        onClick = {
                            onDismiss()
                            onNewTab()
                        }
                    )
                    UnifiedMenuRow(
                        isIncognitoIcon = true,
                        label = stringResource(R.string.new_incognito_tab),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        testTag = "menu_new_incognito_tab",
                        onClick = {
                            onDismiss()
                            onNewIncognitoTab()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DashboardCustomize,
                        label = stringResource(R.string.menu_add_tab_to_group),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        testTag = "menu_add_tab_group",
                        onClick = {
                            onDismiss()
                            onAddTabToNewGroup()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.QrCodeScanner,
                        label = stringResource(R.string.menu_scan_qr_code),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        testTag = "menu_scan_qr",
                        onClick = {
                            onDismiss()
                            onScanQrCode()
                        }
                    )

                    MenuHairlineDivider(dividerColor)

                    // History, Data & Site Settings
                    UnifiedMenuRow(
                        icon = Icons.Outlined.History,
                        label = stringResource(R.string.history),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        testTag = "menu_history",
                        onClick = {
                            onDismiss()
                            onHistory()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(R.string.delete_browsing_data),
                        pastel = BansifyPastelPalette.Rose,
                        expressivePastel = expressivePastel,
                        testTag = "menu_delete_browsing_data",
                        onClick = {
                            onDismiss()
                            onDeleteBrowsingData()
                        }
                    )
                    if (isWebPage) {
                        UnifiedMenuRow(
                            icon = Icons.Outlined.Tune,
                            label = stringResource(R.string.site_settings_title),
                            pastel = BansifyPastelPalette.Cyan,
                            expressivePastel = expressivePastel,
                            testTag = "menu_site_controls",
                            onClick = {
                                onDismiss()
                                onSiteControls()
                            }
                        )
                    }

                    MenuHairlineDivider(dividerColor)

                    // Library
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DownloadDone,
                        label = stringResource(R.string.downloads),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        testTag = "menu_downloads",
                        onClick = {
                            onDismiss()
                            onDownloads()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Default.Star,
                        label = stringResource(R.string.bookmarks),
                        pastel = BansifyPastelPalette.Peach,
                        expressivePastel = expressivePastel,
                        testTag = "menu_bookmarks",
                        onClick = {
                            onDismiss()
                            onBookmarks()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.ChromeReaderMode,
                        label = stringResource(R.string.reading_list_title),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        testTag = "menu_reading_list",
                        onClick = {
                            onDismiss()
                            onReadingList()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Devices,
                        label = stringResource(R.string.recent_tabs),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        testTag = "menu_recent_tabs",
                        onClick = {
                            onDismiss()
                            onRecentTabs()
                        }
                    )

                    MenuHairlineDivider(dividerColor)

                    // Page Actions
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.share),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_share",
                        onClick = {
                            onDismiss()
                            onShare()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.FindInPage,
                        label = stringResource(R.string.find_in_page),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_find_in_page",
                        onClick = {
                            onDismiss()
                            onFindInPage()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Print,
                        label = stringResource(R.string.menu_print),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_print",
                        onClick = {
                            onDismiss()
                            onPrint()
                        }
                    )
                    if (showAllowAds) {
                        UnifiedMenuRow(
                            icon = Icons.Outlined.Shield,
                            label = stringResource(R.string.menu_allow_ads_on_this_site),
                            pastel = BansifyPastelPalette.Rose,
                            expressivePastel = expressivePastel,
                            testTag = "menu_allow_ads",
                            onClick = {
                                onDismiss()
                                onAllowAdsOnThisSite()
                            }
                        )
                    }
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Translate,
                        label = stringResource(R.string.translate),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_translate",
                        onClick = {
                            onDismiss()
                            onTranslate()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.ChromeReaderMode,
                        label = stringResource(R.string.reading_mode_title),
                        pastel = BansifyPastelPalette.Peach,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_reading_mode",
                        onClick = {
                            onDismiss()
                            onReadingMode()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddBox,
                        label = stringResource(R.string.menu_add_to_reading_list),
                        pastel = BansifyPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_add_to_reading_list",
                        onClick = {
                            onDismiss()
                            onAddToReadingList()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddToHomeScreen,
                        label = stringResource(R.string.add_to_home_screen),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_add_to_home_screen",
                        onClick = {
                            onDismiss()
                            onAddToHomeScreen()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DesktopWindows,
                        label = stringResource(R.string.desktop_site),
                        pastel = BansifyPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        toggleChecked = activeTab.isDesktopSite,
                        testTag = "menu_desktop_site",
                        onClick = {
                            onDismiss()
                            onToggleDesktopSite()
                        }
                    )

                    MenuHairlineDivider(dividerColor)

                    // App Settings & Help
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.settings),
                        pastel = BansifyPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        testTag = "menu_settings",
                        onClick = {
                            onDismiss()
                            onSettings()
                        }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.HelpOutline,
                        label = stringResource(R.string.help_and_feedback),
                        pastel = BansifyPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        testTag = "menu_help_about",
                        onClick = {
                            onDismiss()
                            onHelpAndFeedback()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMenuFlowerAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    pastel: BansifyPastelPair,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val fill = when {
        !enabled -> if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.40f) else BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.container
        else -> if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.72f)
    }
    val stroke = when {
        !enabled -> Color.Transparent
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.65f) else pastel.onContainer.copy(alpha = 0.32f)
        else -> if (isDark) pastel.container.copy(alpha = 0.22f) else pastel.onContainer.copy(alpha = 0.14f)
    }
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        else -> if (isDark) pastel.container else pastel.onContainer
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled) {
                BansifyFeedback.click()
                onClick()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = buildScallop12Path(size)
            drawPath(path = path, color = fill)
            if (stroke != Color.Transparent) {
                drawPath(path = path, color = stroke, style = Stroke(width = 1.dp.toPx()))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun MenuHairlineDivider(color: Color) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        thickness = 0.6.dp,
        color = color
    )
}

@Composable
private fun UnifiedMenuRow(
    icon: ImageVector? = null,
    isIncognitoIcon: Boolean = false,
    label: String,
    pastel: BansifyPastelPair,
    expressivePastel: Boolean,
    testTag: String,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    toggleChecked: Boolean? = null,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val badgeBg = when {
        !enabled -> if (isDark) {
            BansifyTokens.DarkContainerHighest.copy(alpha = 0.40f)
        } else {
            BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        }
        expressivePastel -> if (isDark) {
            pastel.container.copy(alpha = 0.18f)
        } else {
            pastel.container
        }
        else -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val badgeFg = when {
        !enabled -> onVariant.copy(alpha = 0.34f)
        expressivePastel -> if (isDark) pastel.container else pastel.onContainer
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(43.dp)
            .clickable(enabled = enabled) {
                BansifyFeedback.click()
                onClick()
            }
            .testTag(testTag)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            if (isIncognitoIcon) {
                IncognitoIcon(
                    size = 16.dp,
                    tint = badgeFg
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(11.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (enabled) onSurface else onSurface.copy(alpha = 0.38f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (toggleChecked != null) {
            Spacer(modifier = Modifier.width(6.dp))
            CompactMenuPillSwitch(
                checked = toggleChecked,
                onCheckedChange = { onClick() }
            )
        } else if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CompactMenuPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val trackColor = if (checked) {
        MaterialTheme.colorScheme.primary
    } else if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyTokens.LightContainerHighest
    }
    val thumbColor = if (checked) {
        MaterialTheme.colorScheme.onPrimary
    } else if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant
    } else {
        BansifyTokens.LightOnSurfaceVariant
    }

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(22.dp)
            .clip(BansifyTokens.FullShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}
