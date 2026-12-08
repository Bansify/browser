package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

import androidx.compose.material.icons.outlined.Memory
import com.bansify.browser.data.BrowserEngine

@Composable
internal fun ChromeOverflowMenuPageAndAppRows(
    isWebPage: Boolean,
    isDesktopSite: Boolean,
    zoomPercent: Int,
    showAllowAds: Boolean,
    expressivePastel: Boolean,
    dividerColor: Color,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onFindInPage: () -> Unit,
    onPrint: () -> Unit,
    onAllowAdsOnThisSite: () -> Unit,
    onTranslate: () -> Unit,
    onReadingMode: () -> Unit,
    onAddToReadingList: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    onZoomChange: (Int) -> Unit,
    onToggleDesktopSite: () -> Unit,
    activeEngine: BrowserEngine = BrowserEngine.WEBVIEW,
    onSelectEngine: (BrowserEngine) -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    activeProfileName: String = "Personal",
    onSwitchProfile: () -> Unit = {},
    onDeveloperTools: () -> Unit = {},
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
    UnifiedMenuRow(
        icon = Icons.Outlined.Share,
        label = stringResource(R.string.share),
        pastel = BansifyPastelPalette.Blue,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_share",
        onClick = { onDismiss(); onShare() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.FindInPage,
        label = stringResource(R.string.find_in_page),
        pastel = BansifyPastelPalette.Cyan,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_find_in_page",
        onClick = { onDismiss(); onFindInPage() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.Print,
        label = stringResource(R.string.menu_print),
        pastel = BansifyPastelPalette.Purple,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_print",
        onClick = { onDismiss(); onPrint() }
    )
    if (showAllowAds) {
        UnifiedMenuRow(
            icon = Icons.Outlined.Shield,
            label = stringResource(R.string.menu_allow_ads_on_this_site),
            pastel = BansifyPastelPalette.Rose,
            expressivePastel = expressivePastel,
            testTag = "menu_allow_ads",
            onClick = { onDismiss(); onAllowAdsOnThisSite() }
        )
    }
    UnifiedMenuRow(
        icon = Icons.Outlined.Translate,
        label = stringResource(R.string.translate),
        pastel = BansifyPastelPalette.Mint,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_translate",
        onClick = { onDismiss(); onTranslate() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.ChromeReaderMode,
        label = stringResource(R.string.reading_mode_title),
        pastel = BansifyPastelPalette.Peach,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_reading_mode",
        onClick = { onDismiss(); onReadingMode() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.AddBox,
        label = stringResource(R.string.menu_add_to_reading_list),
        pastel = BansifyPastelPalette.Blue,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_add_to_reading_list",
        onClick = { onDismiss(); onAddToReadingList() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.AddToHomeScreen,
        label = stringResource(R.string.add_to_home_screen),
        pastel = BansifyPastelPalette.Purple,
        expressivePastel = expressivePastel,
        enabled = isWebPage,
        testTag = "menu_add_to_home_screen",
        onClick = { onDismiss(); onAddToHomeScreen() }
    )
    UnifiedMenuZoomRow(
        zoomPercent = zoomPercent,
        pastel = BansifyPastelPalette.Mint,
        expressivePastel = expressivePastel,
        onZoomChange = onZoomChange
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.DesktopWindows,
        label = stringResource(R.string.desktop_site),
        pastel = BansifyPastelPalette.Cyan,
        expressivePastel = expressivePastel,
        toggleChecked = isDesktopSite,
        testTag = "menu_desktop_site",
        onClick = { onDismiss(); onToggleDesktopSite() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.Memory,
        label = "Engine: ${activeEngine.badgeLabel} (Tap to switch)",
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

    MenuHairlineDivider(dividerColor)

    UnifiedMenuRow(
        icon = Icons.Outlined.ManageAccounts,
        label = "Profile: $activeProfileName",
        pastel = BansifyPastelPalette.Blue,
        expressivePastel = expressivePastel,
        showChevron = true,
        testTag = "menu_switch_profile",
        onClick = { onDismiss(); onSwitchProfile() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.Code,
        label = "Developer tools",
        pastel = BansifyPastelPalette.Peach,
        expressivePastel = expressivePastel,
        showChevron = true,
        testTag = "menu_developer_tools",
        onClick = { onDismiss(); onDeveloperTools() }
    )
    UnifiedMenuRow(
        icon = Icons.Outlined.Settings,
        label = stringResource(R.string.settings),
        pastel = BansifyPastelPalette.Purple,
        expressivePastel = expressivePastel,
        showChevron = true,
        testTag = "menu_settings",
        onClick = { onDismiss(); onSettings() }
    )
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
internal fun MenuHairlineDivider(color: Color) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        thickness = 0.6.dp,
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
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val badgeBg = when {
        !enabled -> if (isDark) BansifyTokens.DarkContainerHighest.copy(alpha = 0.40f) else BansifyTokens.LightContainerHighest.copy(alpha = 0.55f)
        expressivePastel -> if (isDark) pastel.container.copy(alpha = 0.18f) else pastel.container
        else -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val badgeFg = when {
        !enabled -> onVariant.copy(alpha = 0.34f)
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
            .height(43.dp)
            .background(rowBg)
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
                IncognitoIcon(size = 16.dp, tint = badgeFg)
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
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
            .height(22.dp)
            .clip(BansifyTokens.FullShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(thumbColor))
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
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val badgeBg = when {
        !expressivePastel -> if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
        isDark -> pastel.container.copy(alpha = 0.18f)
        else -> pastel.container
    }
    val badgeFg = when {
        !expressivePastel -> MaterialTheme.colorScheme.primary
        isDark -> pastel.container
        else -> pastel.onContainer
    }
    val controlBorder = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.16f)

    Row(
        modifier = Modifier.fillMaxWidth().height(43.dp).testTag("menu_zoom_row").padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = badgeFg, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = "Zoom",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            color = onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    .padding(horizontal = 8.dp)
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
        Icon(imageVector = icon, contentDescription = contentDescription, tint = if (enabled) fg else fg.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
    }
}
