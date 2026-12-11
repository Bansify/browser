package com.bansify.browser.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Ultra-lightweight Settings-style segmented card wrapper for menu items with zero per-frame
 * `drawBehind` path allocation, ensuring 60fps scrolling and instant pager swipes.
 */
@Composable
internal fun MenuGroupedItemBox(
    index: Int,
    totalCount: Int,
    containerColor: Color,
    content: @Composable () -> Unit
) {
    val shape = remember(index, totalCount) {
        val outer = 20.dp
        val inner = 5.dp
        when {
            totalCount <= 1 -> androidx.compose.foundation.shape.RoundedCornerShape(outer)
            index == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = outer,
                topEnd = outer,
                bottomStart = inner,
                bottomEnd = inner
            )
            index == totalCount - 1 -> androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = inner,
                topEnd = inner,
                bottomStart = outer,
                bottomEnd = outer
            )
            else -> androidx.compose.foundation.shape.RoundedCornerShape(inner)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor, shape)
    ) {
        content()
    }
}

@Composable
internal fun ChromeOverflowMenuPanel2Rows(
    isWebPage: Boolean,
    zoomPercent: Int,
    showAllowAds: Boolean,
    expressivePastel: Boolean,
    cardContainer: Color,
    onDismiss: () -> Unit,
    onReadingList: () -> Unit,
    onAddToReadingList: () -> Unit,
    onReadingMode: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onRecentTabs: () -> Unit,
    onTranslate: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    onPrint: () -> Unit,
    onScanQrCode: () -> Unit,
    onDownloadPage: () -> Unit,
    onZoomChange: (Int) -> Unit,
    onAllowAdsOnThisSite: () -> Unit,
    onSiteControls: () -> Unit,
    activeEngine: BrowserEngine = BrowserEngine.WEBVIEW,
    onSelectEngine: (BrowserEngine) -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    activeProfileName: String = "Personal",
    onSwitchProfile: () -> Unit = {},
    onDeleteBrowsingData: () -> Unit,
    onDeveloperTools: () -> Unit = {},
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
    // Section 1: Reading & tabs (grouped Settings-style cards)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MenuSectionHeader(title = stringResource(R.string.menu_section_reading_and_tabs))
        MenuGroupedItemBox(
            index = 0,
            totalCount = 5,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.ChromeReaderMode,
                label = stringResource(R.string.reading_list_title),
                pastel = BansifyPastelPalette.Purple,
                expressivePastel = expressivePastel,
                testTag = "menu_reading_list",
                onClick = { onDismiss(); onReadingList() }
            )
        }
        MenuGroupedItemBox(
            index = 1,
            totalCount = 5,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.AddBox,
                label = stringResource(R.string.menu_add_to_reading_list),
                pastel = BansifyPastelPalette.Blue,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_add_to_reading_list",
                onClick = { onDismiss(); onAddToReadingList() }
            )
        }
        MenuGroupedItemBox(
            index = 2,
            totalCount = 5,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.ChromeReaderMode,
                label = stringResource(R.string.reading_mode_title),
                pastel = BansifyPastelPalette.Peach,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_reading_mode",
                onClick = { onDismiss(); onReadingMode() }
            )
        }
        MenuGroupedItemBox(
            index = 3,
            totalCount = 5,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.DashboardCustomize,
                label = stringResource(R.string.menu_add_tab_to_group),
                pastel = BansifyPastelPalette.Cyan,
                expressivePastel = expressivePastel,
                testTag = "menu_add_tab_group",
                onClick = { onDismiss(); onAddTabToNewGroup() }
            )
        }
        MenuGroupedItemBox(
            index = 4,
            totalCount = 5,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Devices,
                label = stringResource(R.string.recent_tabs),
                pastel = BansifyPastelPalette.Cyan,
                expressivePastel = expressivePastel,
                testTag = "menu_recent_tabs",
                onClick = { onDismiss(); onRecentTabs() }
            )
        }
    }

    // Section 2: Page tools (grouped Settings-style cards)
    val pageToolsTotal = 6 + (if (showAllowAds) 1 else 0) + (if (isWebPage) 1 else 0)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MenuSectionHeader(title = stringResource(R.string.menu_section_page_tools))
        var toolIdx = 0

        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Translate,
                label = stringResource(R.string.translate),
                pastel = BansifyPastelPalette.Mint,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_translate",
                onClick = { onDismiss(); onTranslate() }
            )
        }
        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.AddToHomeScreen,
                label = stringResource(R.string.add_to_home_screen),
                pastel = BansifyPastelPalette.Purple,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_add_to_home_screen",
                onClick = { onDismiss(); onAddToHomeScreen() }
            )
        }
        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Print,
                label = stringResource(R.string.menu_print),
                pastel = BansifyPastelPalette.Purple,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_print",
                onClick = { onDismiss(); onPrint() }
            )
        }
        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.QrCodeScanner,
                label = stringResource(R.string.menu_scan_qr_code),
                pastel = BansifyPastelPalette.Mint,
                expressivePastel = expressivePastel,
                testTag = "menu_scan_qr",
                onClick = { onDismiss(); onScanQrCode() }
            )
        }
        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Download,
                label = stringResource(R.string.menu_save_page),
                pastel = BansifyPastelPalette.Blue,
                expressivePastel = expressivePastel,
                enabled = isWebPage,
                testTag = "menu_save_page",
                onClick = { onDismiss(); onDownloadPage() }
            )
        }
        MenuGroupedItemBox(
            index = toolIdx++,
            totalCount = pageToolsTotal,
            containerColor = cardContainer
        ) {
            UnifiedMenuZoomRow(
                zoomPercent = zoomPercent,
                pastel = BansifyPastelPalette.Mint,
                expressivePastel = expressivePastel,
                onZoomChange = onZoomChange
            )
        }
        if (showAllowAds) {
            MenuGroupedItemBox(
                index = toolIdx++,
                totalCount = pageToolsTotal,
                containerColor = cardContainer
            ) {
                UnifiedMenuRow(
                    icon = Icons.Outlined.Shield,
                    label = stringResource(R.string.menu_allow_ads_on_this_site),
                    pastel = BansifyPastelPalette.Rose,
                    expressivePastel = expressivePastel,
                    testTag = "menu_allow_ads",
                    onClick = { onDismiss(); onAllowAdsOnThisSite() }
                )
            }
        }
        if (isWebPage) {
            MenuGroupedItemBox(
                index = toolIdx,
                totalCount = pageToolsTotal,
                containerColor = cardContainer
            ) {
                UnifiedMenuRow(
                    icon = Icons.Outlined.Tune,
                    label = stringResource(R.string.site_settings_title),
                    pastel = BansifyPastelPalette.Cyan,
                    expressivePastel = expressivePastel,
                    testTag = "menu_site_controls",
                    onClick = { onDismiss(); onSiteControls() }
                )
            }
        }
    }

    // Section 3: Workspace & system (grouped Settings-style cards + Settings at bottom)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MenuSectionHeader(title = stringResource(R.string.menu_section_workspace_and_system))
        MenuGroupedItemBox(
            index = 0,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Memory,
                label = "Engine: ${activeEngine.badgeLabel}",
                pastel = if (activeEngine == BrowserEngine.GECKOVIEW) BansifyPastelPalette.Peach else BansifyPastelPalette.Cyan,
                expressivePastel = expressivePastel,
                toggleChecked = activeEngine == BrowserEngine.GECKOVIEW,
                testTag = "menu_switch_engine",
                onClick = {
                    val next = if (activeEngine == BrowserEngine.WEBVIEW) BrowserEngine.GECKOVIEW else BrowserEngine.WEBVIEW
                    onSelectEngine(next)
                    onDismiss()
                }
            )
        }
        MenuGroupedItemBox(
            index = 1,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.ManageAccounts,
                label = "Profile: $activeProfileName",
                pastel = BansifyPastelPalette.Blue,
                expressivePastel = expressivePastel,
                showChevron = true,
                testTag = "menu_switch_profile",
                onClick = { onDismiss(); onSwitchProfile() }
            )
        }
        MenuGroupedItemBox(
            index = 2,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.DeleteOutline,
                label = stringResource(R.string.delete_browsing_data),
                pastel = BansifyPastelPalette.Rose,
                expressivePastel = expressivePastel,
                testTag = "menu_delete_browsing_data",
                onClick = { onDismiss(); onDeleteBrowsingData() }
            )
        }
        MenuGroupedItemBox(
            index = 3,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Code,
                label = "Developer tools",
                pastel = BansifyPastelPalette.Peach,
                expressivePastel = expressivePastel,
                showChevron = true,
                testTag = "menu_developer_tools",
                onClick = { onDismiss(); onDeveloperTools() }
            )
        }
        MenuGroupedItemBox(
            index = 4,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.HelpOutline,
                label = stringResource(R.string.help_and_feedback),
                pastel = BansifyPastelPalette.Mint,
                expressivePastel = expressivePastel,
                showChevron = true,
                testTag = "menu_help_about",
                onClick = { onDismiss(); onHelpAndFeedback() }
            )
        }
        MenuGroupedItemBox(
            index = 5,
            totalCount = 6,
            containerColor = cardContainer
        ) {
            UnifiedMenuRow(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.settings),
                pastel = BansifyPastelPalette.Purple,
                expressivePastel = expressivePastel,
                showChevron = true,
                testTag = "menu_settings_panel2",
                onClick = { onDismiss(); onSettings() }
            )
        }
    }
}

@Composable
internal fun MenuSectionHeader(
    title: String
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val textColor = if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant.copy(alpha = 0.85f)
    } else {
        BansifyTokens.LightOnSurfaceVariant.copy(alpha = 0.85f)
    }
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.35.sp
        ),
        color = textColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 3.dp)
    )
}

/**
 * Minimal, ultra-compact two-dot + pill indicator at the very bottom of the overflow menu.
 * No text label ("Quick actions" / "More tools") is displayed so it takes minimal vertical area.
 */
@Composable
internal fun MenuPanelDotsIndicator(
    currentPage: Int,
    onSelectPage: (Int) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = if (isDark) {
        Color.White.copy(alpha = 0.25f)
    } else {
        Color.Black.copy(alpha = 0.22f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .testTag("menu_panel_dots_indicator"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (page in 0..1) {
            val selected = currentPage == page
            val dotWidth by animateDpAsState(
                targetValue = if (selected) 16.dp else 6.dp,
                animationSpec = tween(150),
                label = "menu_dot_width_$page"
            )
            val dotColor by animateColorAsState(
                targetValue = if (selected) activeColor else inactiveColor,
                animationSpec = tween(150),
                label = "menu_dot_color_$page"
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp, vertical = 2.dp)
                    .clickable {
                        BansifyFeedback.selection()
                        onSelectPage(page)
                    }
                    .testTag("menu_panel_dot_${page + 1}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@Composable
internal fun CompactMenuFlowerAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    pastel: BansifyPastelPair,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val fill = when {
        isSimple && !enabled -> Color.Transparent
        isSimple && highlighted -> MaterialTheme.colorScheme.primaryContainer
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        !enabled -> if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.40f) else BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.container
        else -> if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.78f)
    }
    val stroke = when {
        !enabled -> Color.Transparent
        highlighted -> if (isDark) pastel.container.copy(alpha = 0.65f) else pastel.onContainer.copy(alpha = 0.32f)
        else -> if (isDark) pastel.container.copy(alpha = 0.26f) else pastel.onContainer.copy(alpha = 0.14f)
    }
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        isSimple && highlighted -> MaterialTheme.colorScheme.primary
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> if (isDark) pastel.container else pastel.onContainer
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .then(if (isSimple) Modifier.background(fill, CircleShape) else Modifier)
            .clickable(enabled = enabled) {
                BansifyFeedback.click()
                onClick()
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = fill)
                if (stroke != Color.Transparent) {
                    drawPath(path = path, color = stroke, style = Stroke(width = 1.dp.toPx()))
                }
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
internal fun MenuHairlineDivider(color: Color) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        thickness = 0.75.dp,
        color = color
    )
}

@Composable
internal fun UnifiedMenuRow(
    icon: ImageVector? = null,
    isIncognitoIcon: Boolean = false,
    label: String,
    pastel: BansifyPastelPair,
    expressivePastel: Boolean,
    testTag: String,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    toggleChecked: Boolean? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val badgeBg = when {
        isSimple -> Color.Transparent
        !enabled -> if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.40f) else BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        expressivePastel -> if (isDark) pastel.container.copy(alpha = 0.18f) else pastel.container
        else -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val badgeFg = when {
        !enabled -> onVariant.copy(alpha = 0.34f)
        isSimple -> onVariant
        expressivePastel -> if (isDark) pastel.container else pastel.onContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val rowBg = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.65f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(rowBg)
            .clickable(enabled = enabled) {
                BansifyFeedback.click()
                onClick()
            }
            .testTag(testTag)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(BansifyTokens.BadgeShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            if (isIncognitoIcon) {
                IncognitoIcon(size = 16.dp, tint = badgeFg)
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = if (enabled) onSurface else onSurface.copy(alpha = 0.38f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (toggleChecked != null) {
            Spacer(modifier = Modifier.width(6.dp))
            CompactMenuPillSwitch(checked = toggleChecked, onCheckedChange = { onClick() })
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
internal fun CompactMenuPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val trackColor = when {
        checked -> MaterialTheme.colorScheme.primary
        isDark -> BansifyTokens.DarkContainerHighest
        else -> BansifyTokens.LightContainerHighest
    }
    val thumbColor = when {
        checked -> MaterialTheme.colorScheme.onPrimary
        isDark -> BansifyTokens.DarkOnSurfaceVariant
        else -> BansifyTokens.LightOnSurfaceVariant
    }

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(20.dp)
            .clip(BansifyTokens.FullShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 2.5.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(modifier = Modifier.size(15.dp).clip(CircleShape).background(thumbColor))
    }
}

@Composable
internal fun UnifiedMenuZoomRow(
    zoomPercent: Int,
    pastel: BansifyPastelPair,
    expressivePastel: Boolean,
    onZoomChange: (Int) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val badgeBg = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        !expressivePastel -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
        isDark -> pastel.container.copy(alpha = 0.18f)
        else -> pastel.container
    }
    val leadingIconBg = if (isSimple) Color.Transparent else badgeBg
    val badgeFg = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        !expressivePastel -> MaterialTheme.colorScheme.primary
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val controlBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> pastel.container.copy(alpha = 0.28f)
        else -> pastel.onContainer.copy(alpha = 0.16f)
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(44.dp).testTag("menu_zoom_row").padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(BansifyTokens.BadgeShape).background(leadingIconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = badgeFg, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Zoom",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ZoomStepButton(
                icon = Icons.Outlined.Remove,
                contentDescription = "Zoom out",
                enabled = zoomPercent > 50,
                bg = badgeBg,
                fg = badgeFg,
                border = controlBorder,
                testTag = "menu_zoom_out",
                onClick = { onZoomChange((zoomPercent - 10).coerceIn(50, 200)) }
            )
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(badgeBg)
                    .border(0.9.dp, controlBorder, BansifyTokens.FullShape)
                    .clickable { BansifyFeedback.selection(); onZoomChange(100) }
                    .padding(horizontal = 7.dp)
                    .testTag("menu_zoom_reset"),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "$zoomPercent%", color = badgeFg, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            ZoomStepButton(
                icon = Icons.Outlined.Add,
                contentDescription = "Zoom in",
                enabled = zoomPercent < 200,
                bg = badgeBg,
                fg = badgeFg,
                border = controlBorder,
                testTag = "menu_zoom_in",
                onClick = { onZoomChange((zoomPercent + 10).coerceIn(50, 200)) }
            )
        }
    }
}

@Composable
private fun ZoomStepButton(
    icon: ImageVector, contentDescription: String, enabled: Boolean,
    bg: Color, fg: Color, border: Color, testTag: String, onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(26.dp).clip(CircleShape).background(bg).border(0.9.dp, border, CircleShape)
            .clickable(enabled = enabled) { BansifyFeedback.dialTick(); onClick() }.testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (enabled) fg else fg.copy(alpha = 0.35f), modifier = Modifier.size(13.dp))
    }
}
