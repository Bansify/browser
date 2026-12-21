package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.resolveDisplayFontFamily
import com.bansify.browser.ui.theme.resolveFontFamily
import com.bansify.browser.ui.theme.resolveHeroBrandFontFamily

internal fun LazyListScope.settingsThemeItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val modes = ThemeMode.entries
    items(modes.size) { idx ->
        val mode = modes[idx]
        ExpressiveRadioCard(
            index = idx,
            totalCount = modes.size,
            title = themeModeLabel(mode),
            subtitle = stringResource(
                when (mode) {
                    ThemeMode.SYSTEM -> R.string.theme_system_subtitle
                    ThemeMode.LIGHT -> R.string.theme_light_subtitle
                    ThemeMode.DARK -> R.string.theme_dark_subtitle
                }
            ),
            selected = settings.themeMode == mode,
            onSelect = { onUpdateSettings { it.copy(themeMode = mode) } }
        )
    }
    item(key = "theme_force_dark_websites") {
        val isSystemDark = isSystemInDarkTheme()
        val isWebsiteDarkActive = settings.themeMode == ThemeMode.DARK ||
            (settings.themeMode == ThemeMode.SYSTEM && isSystemDark)
        Spacer(modifier = Modifier.height(10.dp))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.theme_force_dark_websites_title),
            subtitle = stringResource(
                when {
                    !isWebsiteDarkActive -> R.string.theme_force_dark_websites_light_sub
                    settings.forceDarkWebsites -> R.string.theme_force_dark_websites_on_sub
                    else -> R.string.theme_force_dark_websites_off_sub
                }
            ),
            checked = settings.forceDarkWebsites,
            icon = Icons.Outlined.DarkMode,
            pastel = BansifyPastelPair(BansifyTokens.CardPurple, BansifyTokens.OnCardPurple),
            testTag = "settings_theme_force_dark_websites_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(forceDarkWebsites = enabled) }
            }
        )
    }
}

internal fun LazyListScope.settingsToolbarShortcutItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val options = ToolbarShortcut.entries
    items(options.size) { idx ->
        val shortcut = options[idx]
        ExpressiveRadioCard(
            index = idx,
            totalCount = options.size,
            title = toolbarShortcutLabel(shortcut),
            subtitle = stringResource(
                when (shortcut) {
                    ToolbarShortcut.NEW_TAB -> R.string.toolbar_shortcut_new_tab_subtitle
                    ToolbarShortcut.SHARE -> R.string.toolbar_shortcut_share_subtitle
                    ToolbarShortcut.BOOKMARK -> R.string.toolbar_shortcut_bookmark_subtitle
                    ToolbarShortcut.NONE -> R.string.toolbar_shortcut_none_subtitle
                }
            ),
            selected = settings.toolbarShortcut == shortcut,
            onSelect = { onUpdateSettings { it.copy(toolbarShortcut = shortcut) } }
        )
    }
}

@Composable
internal fun FontStyleChoiceCard(
    fontStyle: AppFontStyle,
    selected: Boolean,
    isDark: Boolean,
    isSimpleActive: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    onSurface: Color,
    onVariant: Color,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val cardBg = if (isSimpleActive) {
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.55f)
        else MaterialTheme.colorScheme.surfaceContainer
    } else if (isDark) {
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
        else BansifyTokens.DarkContainer
    } else {
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else BansifyTokens.LightContainer
    }
    val borderColor = if (selected) {
        primaryColor
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isSimpleActive) 0.85f else 0.55f)
    }
    val specimenFont = resolveHeroBrandFontFamily(fontStyle)
    val previewTitleFont = resolveDisplayFontFamily(fontStyle)
    val previewBodyFont = resolveFontFamily(fontStyle)

    Surface(
        shape = cardShape,
        color = cardBg,
        tonalElevation = if (isSimpleActive && !selected) 0.5.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = borderColor,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .testTag("font_style_${fontStyle.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) primaryColor
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .border(
                        width = 0.8.dp,
                        color = if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aa",
                    fontFamily = specimenFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = if (selected) onPrimaryColor else onSurface
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = fontStyle.displayName,
                        fontFamily = previewTitleFont,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (fontStyle.tag != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (selected) primaryColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = fontStyle.tag,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                color = if (selected) primaryColor else onVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (fontStyle.realFontName != fontStyle.displayName) {
                        "${fontStyle.realFontName} • ${fontStyle.subtitle}"
                    } else {
                        fontStyle.subtitle
                    },
                    fontFamily = previewBodyFont,
                    fontSize = 11.5.sp,
                    color = onVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) primaryColor else Color.Transparent)
                    .border(
                        width = if (selected) 0.dp else 1.5.dp,
                        color = if (selected) Color.Transparent else onVariant.copy(alpha = 0.45f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected font",
                        tint = onPrimaryColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
