package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

@Composable
internal fun ChromeOverflowMenuPageAndAppRows(
    isWebPage: Boolean,
    isDesktopSite: Boolean,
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
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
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
        toggleChecked = isDesktopSite,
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
internal fun CompactMenuPillSwitch(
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

