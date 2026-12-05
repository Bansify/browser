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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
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
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

private data class ExpressiveMenuRowModel(
    val icon: ImageVector? = null,
    val isIncognitoIcon: Boolean = false,
    val label: String,
    val pastel: BansifyPastelPair,
    val testTag: String,
    val enabled: Boolean = true,
    val showChevron: Boolean = false,
    val toggleChecked: Boolean? = null,
    val onClick: () -> Unit
)

/**
 * Bansify Expressive Floating 3-Dot Overflow Menu:
 * - Tonal Bansify canvas with ambient floral/fluid top wash matching Settings.
 * - Top bar of 5 12-petal scallop flower quick actions (Back, Forward, Bookmark, Download, Reload/Stop).
 * - Grouped M3 Expressive segmented card stacks with pastel icon badges and BansifyPillSwitch
 *   for Desktop site, preserving every browser feature, enabled state, and testTag.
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

    val menuCanvas = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val menuBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.20f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.10f)
    }
    val topBarSurface = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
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

    // Labels resolved upfront so each dynamic group builds exact segmented card shapes
    val newTabLabel = stringResource(R.string.new_tab)
    val newIncognitoLabel = stringResource(R.string.new_incognito_tab)
    val addTabGroupLabel = stringResource(R.string.menu_add_tab_to_group)
    val scanQrLabel = stringResource(R.string.menu_scan_qr_code)

    val historyLabel = stringResource(R.string.history)
    val deleteDataLabel = stringResource(R.string.delete_browsing_data)
    val siteSettingsLabel = stringResource(R.string.site_settings_title)

    val downloadsLabel = stringResource(R.string.downloads)
    val bookmarksLabel = stringResource(R.string.bookmarks)
    val readingListLabel = stringResource(R.string.reading_list_title)
    val recentTabsLabel = stringResource(R.string.recent_tabs)

    val shareLabel = stringResource(R.string.share)
    val findInPageLabel = stringResource(R.string.find_in_page)
    val printLabel = stringResource(R.string.menu_print)
    val allowAdsLabel = stringResource(R.string.menu_allow_ads_on_this_site)
    val translateLabel = stringResource(R.string.translate)
    val readingModeLabel = stringResource(R.string.reading_mode_title)
    val addToReadingListLabel = stringResource(R.string.menu_add_to_reading_list)
    val addToHomeScreenLabel = stringResource(R.string.add_to_home_screen)
    val desktopSiteLabel = stringResource(R.string.desktop_site)

    val settingsLabel = stringResource(R.string.settings)
    val helpAndFeedbackLabel = stringResource(R.string.help_and_feedback)

    val groupTabs = listOf(
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.AddBox,
            label = newTabLabel,
            pastel = BansifyPastelPalette.Blue,
            testTag = "menu_new_tab",
            onClick = {
                onDismiss()
                onNewTab()
            }
        ),
        ExpressiveMenuRowModel(
            isIncognitoIcon = true,
            label = newIncognitoLabel,
            pastel = BansifyPastelPalette.Purple,
            testTag = "menu_new_incognito_tab",
            onClick = {
                onDismiss()
                onNewIncognitoTab()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.DashboardCustomize,
            label = addTabGroupLabel,
            pastel = BansifyPastelPalette.Cyan,
            testTag = "menu_add_tab_group",
            onClick = {
                onDismiss()
                onAddTabToNewGroup()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.QrCodeScanner,
            label = scanQrLabel,
            pastel = BansifyPastelPalette.Mint,
            testTag = "menu_scan_qr",
            onClick = {
                onDismiss()
                onScanQrCode()
            }
        )
    )

    val groupActivity = buildList {
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.History,
                label = historyLabel,
                pastel = BansifyPastelPalette.Mint,
                testTag = "menu_history",
                onClick = {
                    onDismiss()
                    onHistory()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.DeleteOutline,
                label = deleteDataLabel,
                pastel = BansifyPastelPalette.Rose,
                testTag = "menu_delete_browsing_data",
                onClick = {
                    onDismiss()
                    onDeleteBrowsingData()
                }
            )
        )
        if (isWebPage) {
            add(
                ExpressiveMenuRowModel(
                    icon = Icons.Outlined.Tune,
                    label = siteSettingsLabel,
                    pastel = BansifyPastelPalette.Cyan,
                    testTag = "menu_site_controls",
                    onClick = {
                        onDismiss()
                        onSiteControls()
                    }
                )
            )
        }
    }

    val groupLibrary = listOf(
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.DownloadDone,
            label = downloadsLabel,
            pastel = BansifyPastelPalette.Blue,
            testTag = "menu_downloads",
            onClick = {
                onDismiss()
                onDownloads()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Default.Star,
            label = bookmarksLabel,
            pastel = BansifyPastelPalette.Peach,
            testTag = "menu_bookmarks",
            onClick = {
                onDismiss()
                onBookmarks()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.ChromeReaderMode,
            label = readingListLabel,
            pastel = BansifyPastelPalette.Purple,
            testTag = "menu_reading_list",
            onClick = {
                onDismiss()
                onReadingList()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.Devices,
            label = recentTabsLabel,
            pastel = BansifyPastelPalette.Cyan,
            testTag = "menu_recent_tabs",
            onClick = {
                onDismiss()
                onRecentTabs()
            }
        )
    )

    val groupPageActions = buildList {
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.Share,
                label = shareLabel,
                pastel = BansifyPastelPalette.Blue,
                testTag = "menu_share",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onShare()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.FindInPage,
                label = findInPageLabel,
                pastel = BansifyPastelPalette.Cyan,
                testTag = "menu_find_in_page",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onFindInPage()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.Print,
                label = printLabel,
                pastel = BansifyPastelPalette.Purple,
                testTag = "menu_print",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onPrint()
                }
            )
        )
        if (showAllowAds) {
            add(
                ExpressiveMenuRowModel(
                    icon = Icons.Outlined.Shield,
                    label = allowAdsLabel,
                    pastel = BansifyPastelPalette.Rose,
                    testTag = "menu_allow_ads",
                    onClick = {
                        onDismiss()
                        onAllowAdsOnThisSite()
                    }
                )
            )
        }
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.Translate,
                label = translateLabel,
                pastel = BansifyPastelPalette.Mint,
                testTag = "menu_translate",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onTranslate()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.ChromeReaderMode,
                label = readingModeLabel,
                pastel = BansifyPastelPalette.Peach,
                testTag = "menu_reading_mode",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onReadingMode()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.AddBox,
                label = addToReadingListLabel,
                pastel = BansifyPastelPalette.Blue,
                testTag = "menu_add_to_reading_list",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onAddToReadingList()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.AddToHomeScreen,
                label = addToHomeScreenLabel,
                pastel = BansifyPastelPalette.Purple,
                testTag = "menu_add_to_home_screen",
                enabled = isWebPage,
                onClick = {
                    onDismiss()
                    onAddToHomeScreen()
                }
            )
        )
        add(
            ExpressiveMenuRowModel(
                icon = Icons.Outlined.DesktopWindows,
                label = desktopSiteLabel,
                pastel = BansifyPastelPalette.Cyan,
                testTag = "menu_desktop_site",
                toggleChecked = activeTab.isDesktopSite,
                onClick = {
                    onDismiss()
                    onToggleDesktopSite()
                }
            )
        )
    }

    val groupApp = listOf(
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.Settings,
            label = settingsLabel,
            pastel = BansifyPastelPalette.Purple,
            testTag = "menu_settings",
            showChevron = true,
            onClick = {
                onDismiss()
                onSettings()
            }
        ),
        ExpressiveMenuRowModel(
            icon = Icons.Outlined.HelpOutline,
            label = helpAndFeedbackLabel,
            pastel = BansifyPastelPalette.Mint,
            testTag = "menu_help_about",
            showChevron = true,
            onClick = {
                onDismiss()
                onHelpAndFeedback()
            }
        )
    )

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.92f, transformOrigin = transformOrigin),
        exit = fadeOut(tween(100)) + scaleOut(tween(115), targetScale = 0.94f, transformOrigin = transformOrigin)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (isBottomPlacement) 24.dp else 8.dp,
                    end = 10.dp,
                    bottom = if (isBottomPlacement) 8.dp else 24.dp
                ),
            contentAlignment = if (isBottomPlacement) Alignment.BottomEnd else Alignment.TopEnd
        ) {
            val menuShape = RoundedCornerShape(28.dp)
            Surface(
                shape = menuShape,
                color = menuCanvas,
                shadowElevation = 20.dp,
                modifier = Modifier
                    .width(296.dp)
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
                        .drawBehind {
                            // Subtle top gradient wash + calm floral/fluid watermarks matching Settings
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = if (isDark) {
                                        listOf(
                                            BansifyTokens.DarkContainerHigh.copy(alpha = 0.85f),
                                            BansifyTokens.DarkSurfaceContainerLow.copy(alpha = 0.35f),
                                            Color.Transparent
                                        )
                                    } else {
                                        listOf(
                                            BansifyPastelPalette.Purple.container.copy(alpha = 0.44f),
                                            BansifyPastelPalette.Blue.container.copy(alpha = 0.16f),
                                            Color.Transparent
                                        )
                                    },
                                    startY = 0f,
                                    endY = 148.dp.toPx()
                                )
                            )
                            val bloomColor = if (isDark) {
                                BansifyPastelPalette.Purple.container.copy(alpha = 0.065f)
                            } else {
                                BansifyPastelPalette.Purple.container.copy(alpha = 0.42f)
                            }
                            val fluidColor = if (isDark) {
                                BansifyPastelPalette.Cyan.container.copy(alpha = 0.05f)
                            } else {
                                BansifyPastelPalette.Cyan.container.copy(alpha = 0.32f)
                            }
                            drawPath(
                                path = buildPolarFlowerPath(
                                    cx = size.width * 0.94f,
                                    cy = 34.dp.toPx(),
                                    baseRadius = 64.dp.toPx(),
                                    amplitude = 10.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.2f
                                ),
                                color = bloomColor
                            )
                            drawPath(
                                path = buildOrganicFluidBlobPath(
                                    cx = size.width * 0.04f,
                                    cy = size.height * 0.52f,
                                    baseRadius = 72.dp.toPx(),
                                    wobble1 = 14.dp.toPx(),
                                    wobble2 = 8.dp.toPx(),
                                    phaseRad = 0.8f
                                ),
                                color = fluidColor
                            )
                        }
                        .verticalScroll(scrollState)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top Quick Actions Bar — 5 12-petal scallop flower buttons
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = topBarSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isDark) {
                                    BansifyPastelPalette.Purple.container.copy(alpha = 0.14f)
                                } else {
                                    BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.08f)
                                },
                                shape = RoundedCornerShape(22.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MenuFlowerAction(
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

                            MenuFlowerAction(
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

                            MenuFlowerAction(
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

                            MenuFlowerAction(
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

                            MenuFlowerAction(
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
                    }

                    // Group 1: Tabs & QR
                    ExpressiveMenuSectionCardStack(
                        items = groupTabs,
                        groupPastel = BansifyPastelPalette.Blue,
                        artSeed = 11,
                        expressivePastel = expressivePastel
                    )

                    // Group 2: History, Delete Data, Site Controls
                    ExpressiveMenuSectionCardStack(
                        items = groupActivity,
                        groupPastel = BansifyPastelPalette.Mint,
                        artSeed = 22,
                        expressivePastel = expressivePastel
                    )

                    // Group 3: Downloads, Bookmarks, Reading list, Recent tabs
                    ExpressiveMenuSectionCardStack(
                        items = groupLibrary,
                        groupPastel = BansifyPastelPalette.Peach,
                        artSeed = 33,
                        expressivePastel = expressivePastel
                    )

                    // Group 4: Page & Browser Actions + Desktop site switch
                    ExpressiveMenuSectionCardStack(
                        items = groupPageActions,
                        groupPastel = BansifyPastelPalette.Cyan,
                        artSeed = 44,
                        expressivePastel = expressivePastel
                    )

                    // Group 5: Settings & Help
                    ExpressiveMenuSectionCardStack(
                        items = groupApp,
                        groupPastel = BansifyPastelPalette.Purple,
                        artSeed = 55,
                        expressivePastel = expressivePastel
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuFlowerAction(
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
        !enabled -> if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.42f) else BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.container
        else -> if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.68f)
    }
    val stroke = when {
        !enabled -> Color.Transparent
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.65f) else pastel.onContainer.copy(alpha = 0.34f)
        else -> if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.onContainer.copy(alpha = 0.14f)
    }
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        highlighted -> if (isDark) pastel.container else pastel.onContainer
        else -> if (isDark) pastel.container else pastel.onContainer
    }

    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = buildScallop12Path(size)
            drawPath(path = path, color = fill)
            if (stroke != Color.Transparent) {
                drawPath(path = path, color = stroke, style = Stroke(width = 1.1.dp.toPx()))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun ExpressiveMenuSectionCardStack(
    items: List<ExpressiveMenuRowModel>,
    groupPastel: BansifyPastelPair,
    artSeed: Int,
    expressivePastel: Boolean
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { index, item ->
            val badgeBg = when {
                !item.enabled -> if (isDark) {
                    BansifyTokens.DarkContainerHighest.copy(alpha = 0.45f)
                } else {
                    BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
                }
                expressivePastel -> if (isDark) {
                    item.pastel.container.copy(alpha = 0.20f)
                } else {
                    item.pastel.container
                }
                else -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
            }
            val badgeFg = when {
                !item.enabled -> onVariant.copy(alpha = 0.34f)
                expressivePastel -> if (isDark) item.pastel.container else item.pastel.onContainer
                else -> MaterialTheme.colorScheme.primary
            }

            ExpressiveGroupedCard(
                index = index,
                totalCount = items.size,
                pastel = groupPastel,
                artSeed = artSeed,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = item.enabled, onClick = item.onClick)
                        .testTag(item.testTag)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.isIncognitoIcon) {
                            IncognitoIcon(
                                size = 18.dp,
                                tint = badgeFg
                            )
                        } else if (item.icon != null) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (item.enabled) onSurface else onSurface.copy(alpha = 0.38f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (item.toggleChecked != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        BansifyPillSwitch(
                            checked = item.toggleChecked,
                            onCheckedChange = { item.onClick() }
                        )
                    } else if (item.showChevron) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = onVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
