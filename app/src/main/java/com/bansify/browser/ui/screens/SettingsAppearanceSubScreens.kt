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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewCompact
import androidx.compose.material.icons.outlined.ViewDay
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
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalCompactDensity
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveDisplayFontFamily
import com.bansify.browser.ui.theme.resolveFontFamily
import com.bansify.browser.ui.theme.resolveHeroBrandFontFamily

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

        // 1. Theme mode 3-column grid (Light, Dark, System)
        ExpressiveSettingsSectionTitle("Theme mode")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modeCards = listOf(
                Triple(ThemeMode.LIGHT, stringResource(R.string.theme_light), Icons.Outlined.LightMode),
                Triple(ThemeMode.DARK, stringResource(R.string.theme_dark), Icons.Outlined.DarkMode),
                Triple(ThemeMode.SYSTEM, "System", Icons.Outlined.BrightnessAuto)
            )
            modeCards.forEach { (mode, label, modeIcon) ->
                val isSelected = settings.themeMode == mode
                val cardBg = if (isSelected) primaryColor else tokens.surfaceContainer()
                val contentColor = if (isSelected) onPrimaryColor else onSurface
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp,
                            color = contentColor
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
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

        // 2. Browser Theme Style — divided cleanly into 2 parts: Bansify Expressive & Bansify Simple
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
                previewAccents = listOf(Color(0xFF1D63DC), Color(0xFF38BDF8), Color(0xFF64748B)),
                testTag = "theme_style_simple",
                onClick = {
                    onUpdateSettings { it.copy(themeStyle = BrowserThemeStyle.SIMPLE) }
                },
                modifier = Modifier.weight(1f)
            )
        }

        // 2B. Expressive-only color customization (all color palettes live inside Bansify Expressive)
        AnimatedVisibility(
            visible = isExpressiveSelected,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(16.dp))
                ExpressiveSettingsSectionTitle("Expressive colors")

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
                                                themeStyle = BrowserThemeStyle.EXPRESSIVE,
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
                                    val isDynamicChosen = settings.useDynamicColor
                                    ExpressiveColorPaletteCard(
                                        title = "Wallpaper",
                                        subtitle = "Material You",
                                        pastelPair = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
                                        swatchDots = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary,
                                            MaterialTheme.colorScheme.tertiary
                                        ),
                                        isChosen = isDynamicChosen,
                                        primaryColor = primaryColor,
                                        onPrimaryColor = onPrimaryColor,
                                        testTag = "expressive_color_dynamic",
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(
                                                    themeStyle = BrowserThemeStyle.EXPRESSIVE,
                                                    useDynamicColor = true
                                                )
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

                Spacer(modifier = Modifier.height(10.dp))

                // Expressive pastel cards toggle (belongs exclusively to Bansify Expressive)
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
                        tint = onVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Refined modern minimal surfaces with subtle ambient glow, crisp bordered buttons, and clean typography. Switch to Bansify Expressive anytime for custom pastel palettes.",
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = onVariant
                    )
                }
            }
        }

        // 2C. Independent Font style selector (works with both Bansify Expressive & Bansify Simple)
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

        // 3. Layout & typography grouped rows
        ExpressiveSettingsSectionTitle("Layout & typography")
        val totalLayoutRows = 6
        val compact = LocalCompactDensity.current
        val rowVertPad = if (compact) 10.dp else 14.dp

        // Row 0: Address bar position (inline Top / Bottom pill + sub-screen navigation)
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

        // Row 1: Compact density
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

        // Row 2: Font size (links to Accessibility text scaling)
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

        // Row 3: Dynamic color (Material You) switch (preserved feature & testTag)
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

        // Row 4: Toolbar shortcut (preserved feature)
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

        // Row 5: Theme sub-screen row (preserved feature & test navigation)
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

private fun expressivePreviewSwatches(palette: AccentPalette): List<Color> = when (palette) {
    AccentPalette.INDIGO -> listOf(Color(0xFF4B46C8), Color(0xFFC2C0FF), Color(0xFFE8D5FC))
    AccentPalette.CHROME -> listOf(Color(0xFF1A73E8), Color(0xFFEA4335), Color(0xFF34A853))
    AccentPalette.FIREFOX -> listOf(Color(0xFFFF9400), Color(0xFFE66000), Color(0xFF7542E5))
    AccentPalette.INDIAN -> listOf(Color(0xFFFF9933), Color(0xFF000080), Color(0xFF138808))
    AccentPalette.OCEAN -> listOf(Color(0xFF00687B), Color(0xFF55D6F4), Color(0xFFC2EFF8))
    AccentPalette.LAVENDER -> listOf(Color(0xFF6B3FA0), Color(0xFFD9B8FF), Color(0xFFE8D5FC))
    AccentPalette.MINT -> listOf(Color(0xFF1A7F42), Color(0xFF8CE5B1), Color(0xFFCDEFD8))
}

@Composable
private fun ThemeStyleChoiceCard(
    style: BrowserThemeStyle,
    selected: Boolean,
    isDark: Boolean,
    isSimpleActive: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    onSurface: Color,
    onVariant: Color,
    previewAccents: List<Color>,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    val cardBg = if (isSimpleActive) {
        MaterialTheme.colorScheme.surfaceContainer
    } else if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
    val borderColor = if (selected) {
        primaryColor
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val previewSurface = when {
        style == BrowserThemeStyle.SIMPLE && isDark -> Color(0xFF0B0E14)
        style == BrowserThemeStyle.SIMPLE -> Color(0xFFF1F4F9)
        isDark -> Color(0xFF1A1826)
        else -> previewAccents.last().copy(alpha = 0.55f)
    }
    val previewTileBg = when {
        style == BrowserThemeStyle.SIMPLE && isDark -> Color(0xFF19202D)
        style == BrowserThemeStyle.SIMPLE -> Color.White
        isDark -> previewAccents.first().copy(alpha = 0.30f)
        else -> Color.White.copy(alpha = 0.82f)
    }

    Surface(
        shape = cardShape,
        color = cardBg,
        modifier = modifier
            .clip(cardShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Miniature live-style theme preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(previewSurface)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(BansifyTokens.FullShape)
                            .background(previewTileBg)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        previewAccents.forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dot)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(3) { idx ->
                        val tileColor = if (style == BrowserThemeStyle.EXPRESSIVE) {
                            previewAccents[idx % previewAccents.size].copy(alpha = if (isDark) 0.36f else 0.72f)
                        } else {
                            previewTileBg
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(tileColor)
                                .then(
                                    if (style == BrowserThemeStyle.SIMPLE) {
                                        Modifier.border(
                                            0.75.dp,
                                            if (isDark) Color(0xFF2C3749) else Color(0xFFD6DEEA),
                                            RoundedCornerShape(6.dp)
                                        )
                                    } else Modifier
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.displayName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = style.subtitle,
                        fontSize = 11.sp,
                        color = onVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (selected) primaryColor else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) primaryColor else onVariant.copy(alpha = 0.5f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = onPrimaryColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveColorPaletteCard(
    title: String,
    subtitle: String,
    pastelPair: BansifyPastelPair,
    swatchDots: List<Color>,
    isChosen: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    Surface(
        shape = cardShape,
        color = pastelPair.container,
        modifier = modifier
            .clip(cardShape)
            .then(
                if (isChosen) {
                    Modifier.border(2.dp, primaryColor, cardShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isChosen) primaryColor else swatchDots.first()),
                contentAlignment = Alignment.Center
            ) {
                if (isChosen) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = onPrimaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = pastelPair.onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        swatchDots.forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dot)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = pastelPair.onContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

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
        val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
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
private fun FontStyleChoiceCard(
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
            // Live font specimen badge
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

