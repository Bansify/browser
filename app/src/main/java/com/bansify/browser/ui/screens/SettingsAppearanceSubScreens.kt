package com.bansify.browser.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ViewCompact
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalCompactDensity
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

internal fun LazyListScope.settingsAppearanceItems(
    settings: BrowserSettings,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        val isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val isDark = LocalIsDarkBrowserTheme.current
        val isSimpleTheme = LocalIsSimpleTheme.current
        val isExpressiveSelected = settings.themeStyle == BrowserThemeStyle.EXPRESSIVE
        val onSurface = if (isSimpleTheme) MaterialTheme.colorScheme.onSurface else if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
        val onVariant = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
        val primaryColor = MaterialTheme.colorScheme.primary
        val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

        ExpressiveSettingsSectionTitle("Theme mode")
        ThemeModeSelectionRow(
            selectedMode = settings.themeMode,
            primaryColor = primaryColor,
            onPrimaryColor = onPrimaryColor,
            onSurface = onSurface,
            onSelectMode = { mode -> onUpdateSettings { it.copy(themeMode = mode) } }
        )

        Spacer(modifier = Modifier.height(10.dp))

        val isSystemDark = isSystemInDarkTheme()
        val isWebsiteDarkActive = settings.themeMode == ThemeMode.DARK ||
            (settings.themeMode == ThemeMode.SYSTEM && isSystemDark)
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
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_force_dark_websites_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(forceDarkWebsites = enabled) }
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        ExpressiveSettingsSectionTitle("Browser theme")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemeStyleChoiceCard(
                style = BrowserThemeStyle.EXPRESSIVE,
                selected = isExpressiveSelected,
                isDark = isDark,
                isSimpleActive = isSimpleTheme,
                primaryColor = primaryColor,
                onPrimaryColor = onPrimaryColor,
                onSurface = onSurface,
                onVariant = onVariant,
                previewAccents = expressivePreviewSwatches(settings.accentPalette),
                testTag = "theme_style_expressive",
                onClick = {
                    onUpdateSettings { it.copy(themeStyle = BrowserThemeStyle.EXPRESSIVE) }
                },
                modifier = Modifier.weight(1f)
            )
            ThemeStyleChoiceCard(
                style = BrowserThemeStyle.SIMPLE,
                selected = !isExpressiveSelected,
                isDark = isDark,
                isSimpleActive = isSimpleTheme,
                primaryColor = primaryColor,
                onPrimaryColor = onPrimaryColor,
                onSurface = onSurface,
                onVariant = onVariant,
                previewAccents = expressivePreviewSwatches(settings.accentPalette),
                testTag = "theme_style_simple",
                onClick = {
                    onUpdateSettings { it.copy(themeStyle = BrowserThemeStyle.SIMPLE) }
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        ExpressiveSettingsSectionTitle(
            if (isExpressiveSelected) "Expressive colors" else "Simple colors"
        )

        val accentOptions = listOf(
            Triple(AccentPalette.INDIGO, BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue), listOf(Color(0xFF4B46C8), Color(0xFFC2C0FF), Color(0xFFE8D5FC))),
            Triple(AccentPalette.CHROME, BansifyPastelPair(Color(0xFFD2E3FC), Color(0xFF0842A0)), listOf(Color(0xFF1A73E8), Color(0xFFEA4335), Color(0xFF34A853))),
            Triple(AccentPalette.FIREFOX, BansifyPastelPair(Color(0xFFFFDEC7), Color(0xFF571E00)), listOf(Color(0xFFFF9400), Color(0xFFE66000), Color(0xFF7542E5))),
            Triple(AccentPalette.INDIAN, BansifyPastelPair(Color(0xFFFFE0B2), Color(0xFF5C1D00)), listOf(Color(0xFFFF9933), Color(0xFF000080), Color(0xFF138808))),
            Triple(AccentPalette.OCEAN, BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan), listOf(Color(0xFF00687B), Color(0xFF55D6F4), Color(0xFFC2EFF8))),
            Triple(AccentPalette.LAVENDER, BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple), listOf(Color(0xFF6B3FA0), Color(0xFFD9B8FF), Color(0xFFE8D5FC))),
            Triple(AccentPalette.MINT, BansifyPastelPair(tokens.CardMint, tokens.OnCardMint), listOf(Color(0xFF1A7F42), Color(0xFF8CE5B1), Color(0xFFCDEFD8)))
        )

        val chunked = accentOptions.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chunked.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (paletteOption, pastelPair, swatchDots) ->
                        val isChosen = (!isDynamicColorSupported || !settings.useDynamicColor) &&
                            settings.accentPalette == paletteOption
                        ExpressiveColorPaletteCard(
                            title = paletteOption.displayName,
                            subtitle = paletteOption.subtitle,
                            pastelPair = pastelPair,
                            swatchDots = swatchDots,
                            isChosen = isChosen,
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            testTag = "expressive_color_${paletteOption.name.lowercase()}",
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        accentPalette = paletteOption,
                                        useDynamicColor = false
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowItems.size == 1) {
                        if (isDynamicColorSupported) {
                            ExpressiveColorPaletteCard(
                                title = "Wallpaper",
                                subtitle = "Material You",
                                pastelPair = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
                                swatchDots = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.tertiary
                                ),
                                isChosen = settings.useDynamicColor,
                                primaryColor = primaryColor,
                                onPrimaryColor = onPrimaryColor,
                                testTag = "expressive_color_dynamic",
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(useDynamicColor = true)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isExpressiveSelected,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))
                ExpressiveSwitchCard(
                    index = 0,
                    totalCount = 1,
                    title = "Expressive pastel cards",
                    subtitle = "Soft tinted Bento tiles & floral artwork",
                    checked = settings.expressivePastelCards,
                    icon = Icons.Outlined.AutoAwesome,
                    pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(expressivePastelCards = v) }
                    }
                )
            }
        }

        if (!isExpressiveSelected) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Refined modern minimal surfaces with subtle ambient glow, crisp bordered buttons, and full accent palette customization.",
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = onVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        ExpressiveSettingsSectionTitle("Font style")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFontStyle.entries.forEach { fontOption ->
                FontStyleChoiceCard(
                    fontStyle = fontOption,
                    selected = settings.appFontStyle == fontOption,
                    isDark = isDark,
                    isSimpleActive = isSimpleTheme,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    onClick = {
                        BansifyFeedback.selection()
                        onUpdateSettings { it.copy(appFontStyle = fontOption) }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        ExpressiveSettingsSectionTitle("Layout & typography")
        val totalLayoutRows = 6
        val compact = LocalCompactDensity.current
        val rowVertPad = if (compact) 10.dp else 14.dp

        ExpressiveGroupedCard(index = 0, totalCount = totalLayoutRows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateSubScreen(SettingsSubScreen.ADDRESS_BAR) }
                    .padding(horizontal = 16.dp, vertical = rowVertPad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.ViewDay,
                    pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.address_bar_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = when {
                            settings.addressBarPosition == AddressBarPosition.BOTTOM &&
                                settings.homeToolbarPosition == AddressBarPosition.BOTTOM ->
                                "Bottom toolbar • Home bar at bottom"
                            settings.addressBarPosition == AddressBarPosition.BOTTOM ->
                                "Bottom toolbar"
                            settings.homeToolbarPosition == AddressBarPosition.BOTTOM ->
                                "Top toolbar • Home bar at bottom"
                            else -> "Top toolbar"
                        },
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.surfaceContainerHighest()
                ) {
                    Row(
                        modifier = Modifier.padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isTop = settings.addressBarPosition == AddressBarPosition.TOP
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isTop) primaryColor else Color.Transparent)
                                .clickable {
                                    onUpdateSettings { it.copy(addressBarPosition = AddressBarPosition.TOP) }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.address_bar_top),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isTop) onPrimaryColor else onVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (!isTop) primaryColor else Color.Transparent)
                                .clickable {
                                    onUpdateSettings { it.copy(addressBarPosition = AddressBarPosition.BOTTOM) }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.address_bar_bottom),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!isTop) onPrimaryColor else onVariant
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))

        ExpressiveSwitchCard(
            index = 1,
            totalCount = totalLayoutRows,
            title = "Compact density",
            subtitle = "Fit more rows per screen",
            checked = settings.compactDensity,
            icon = Icons.Outlined.ViewCompact,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(compactDensity = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))

        ExpressiveGroupedCard(index = 2, totalCount = totalLayoutRows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateSubScreen(SettingsSubScreen.ACCESSIBILITY) }
                    .padding(horizontal = 16.dp, vertical = rowVertPad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.FormatSize,
                    pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Font size",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = "Space Grotesk • ${settings.textZoomPercent}%",
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(tokens.FullShape)
                        .background(if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else tokens.CardPeach)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (settings.textZoomPercent == 100) "Default" else "${settings.textZoomPercent}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else tokens.OnCardPeach
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))

        ExpressiveSwitchCard(
            index = 3,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.appearance_dynamic_color_title),
            subtitle = when {
                !isDynamicColorSupported -> stringResource(R.string.appearance_dynamic_color_unsupported_subtitle)
                !isExpressiveSelected -> "Available in Bansify Expressive theme"
                else -> stringResource(R.string.appearance_dynamic_color_subtitle)
            },
            checked = isDynamicColorSupported && isExpressiveSelected && settings.useDynamicColor,
            enabled = isDynamicColorSupported && isExpressiveSelected,
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_dynamic_color_switch",
            onCheckedChange = { v ->
                if (isDynamicColorSupported && isExpressiveSelected) {
                    onUpdateSettings { it.copy(useDynamicColor = v) }
                }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))

        ExpressiveSettingsCardRow(
            index = 4,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.toolbar_shortcut_title),
            subtitle = toolbarShortcutLabel(settings.toolbarShortcut),
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onClick = { onNavigateSubScreen(SettingsSubScreen.TOOLBAR_SHORTCUT) }
        )
        Spacer(modifier = Modifier.height(2.dp))

        ExpressiveSettingsCardRow(
            index = 5,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.theme_title),
            subtitle = themeModeLabel(settings.themeMode),
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            onClick = { onNavigateSubScreen(SettingsSubScreen.THEME) }
        )
    }
}
