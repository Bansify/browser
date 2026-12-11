package com.bansify.browser.ui.screens

import android.os.Build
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalCompactDensity
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

internal fun LazyListScope.settingsAppearanceItems(
    settings: BrowserSettings,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        val isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val isDark = LocalIsDarkBrowserTheme.current
        val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
        val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
        val primaryColor = MaterialTheme.colorScheme.primary
        val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

        // 1. Theme mode 3-column grid (Light, Dark, System) matching HTML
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

        Spacer(modifier = Modifier.height(16.dp))

        // 2. Browser themes & palettes 2-column Bento Grid (Bansify, Chrome, Firefox, Indian, Ocean, Lavender, Mint, Bansify Simple)
        ExpressiveSettingsSectionTitle("Browser themes & palettes")
        val accentOptions = listOf(
            Triple(AccentPalette.INDIGO, BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue), listOf(Color(0xFF4B46C8), Color(0xFFC2C0FF), Color(0xFFE8D5FC))),
            Triple(AccentPalette.CHROME, BansifyPastelPair(Color(0xFFD2E3FC), Color(0xFF0842A0)), listOf(Color(0xFF1A73E8), Color(0xFFEA4335), Color(0xFF34A853))),
            Triple(AccentPalette.FIREFOX, BansifyPastelPair(Color(0xFFFFDEC7), Color(0xFF571E00)), listOf(Color(0xFFFF9400), Color(0xFFE66000), Color(0xFF7542E5))),
            Triple(AccentPalette.INDIAN, BansifyPastelPair(Color(0xFFFFE0B2), Color(0xFF5C1D00)), listOf(Color(0xFFFF9933), Color(0xFF000080), Color(0xFF138808))),
            Triple(AccentPalette.OCEAN, BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan), listOf(Color(0xFF00687B), Color(0xFF55D6F4), Color(0xFFC2EFF8))),
            Triple(AccentPalette.LAVENDER, BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple), listOf(Color(0xFF6B3FA0), Color(0xFFD9B8FF), Color(0xFFE8D5FC))),
            Triple(AccentPalette.MINT, BansifyPastelPair(tokens.CardMint, tokens.OnCardMint), listOf(Color(0xFF1A7F42), Color(0xFF8CE5B1), Color(0xFFCDEFD8))),
            Triple(AccentPalette.SIMPLE, BansifyPastelPair(Color(0xFFECEEF1), Color(0xFF1F1F1F)), listOf(Color(0xFF1F1F1F), Color(0xFF5F6368), Color(0xFF1A73E8)))
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rowIdx in 0 until (accentOptions.size / 2)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (colIdx in 0..1) {
                        val idx = rowIdx * 2 + colIdx
                        val (paletteOption, pastelPair, swatchDots) = accentOptions[idx]
                        val isChosen = (!isDynamicColorSupported || !settings.useDynamicColor) &&
                            settings.accentPalette == paletteOption
                        val cardShape = RoundedCornerShape(22.dp)
                        Surface(
                            shape = cardShape,
                            color = pastelPair.container,
                            modifier = Modifier
                                .weight(1f)
                                .clip(cardShape)
                                .then(
                                    if (isChosen) {
                                        Modifier.border(2.dp, primaryColor, cardShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    onUpdateSettings {
                                        it.copy(
                                            accentPalette = paletteOption,
                                            useDynamicColor = false
                                        )
                                    }
                                }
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
                                            text = paletteOption.displayName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = pastelPair.onContainer,
                                            maxLines = 1
                                        )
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
                                        text = paletteOption.subtitle,
                                        fontSize = 11.5.sp,
                                        color = pastelPair.onContainer.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. Layout & typography grouped rows (HTML items + all existing Appearance items)
        ExpressiveSettingsSectionTitle("Layout & typography")
        val totalLayoutRows = 9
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
                        text = if (settings.addressBarPosition == AddressBarPosition.BOTTOM) {
                            "Bottom toolbar"
                        } else {
                            "Top toolbar"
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

        // Row 1: Search bar position on New Tab page (inline Top / Bottom pill)
        ExpressiveGroupedCard(index = 1, totalCount = totalLayoutRows) {
            val isSearchTop = settings.searchBarPosition == SearchBarPosition.TOP
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_bar_position_row")
                    .clickable {
                        val next = if (isSearchTop) SearchBarPosition.BOTTOM else SearchBarPosition.TOP
                        onUpdateSettings { it.copy(searchBarPosition = next) }
                    }
                    .padding(horizontal = 16.dp, vertical = rowVertPad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Search,
                    pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.search_bar_position_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = stringResource(
                            if (isSearchTop) {
                                R.string.search_bar_position_top_subtitle
                            } else {
                                R.string.search_bar_position_bottom_subtitle
                            }
                        ),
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
                        Box(
                            modifier = Modifier
                                .testTag("settings_search_bar_position_top")
                                .clip(RoundedCornerShape(50))
                                .background(if (isSearchTop) primaryColor else Color.Transparent)
                                .clickable {
                                    onUpdateSettings { it.copy(searchBarPosition = SearchBarPosition.TOP) }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.search_bar_position_top),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSearchTop) onPrimaryColor else onVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .testTag("settings_search_bar_position_bottom")
                                .clip(RoundedCornerShape(50))
                                .background(if (!isSearchTop) primaryColor else Color.Transparent)
                                .clickable {
                                    onUpdateSettings { it.copy(searchBarPosition = SearchBarPosition.BOTTOM) }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.search_bar_position_bottom),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!isSearchTop) onPrimaryColor else onVariant
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))

        // Row 2: Expressive pastel cards (from HTML)
        ExpressiveSwitchCard(
            index = 2,
            totalCount = totalLayoutRows,
            title = "Expressive pastel cards",
            subtitle = "Soft tinted Bento tiles",
            checked = settings.expressivePastelCards,
            icon = Icons.Outlined.AutoAwesome,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(expressivePastelCards = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))

        // Row 3: Compact density (from HTML)
        ExpressiveSwitchCard(
            index = 3,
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

        // Row 4: Font size (from HTML, links to Accessibility text scaling)
        ExpressiveGroupedCard(index = 4, totalCount = totalLayoutRows) {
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
                        .background(tokens.CardPeach)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (settings.textZoomPercent == 100) "Default" else "${settings.textZoomPercent}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.OnCardPeach
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))

        // Row 5: Dynamic color (Material You) switch (preserved feature & testTag)
        ExpressiveSwitchCard(
            index = 5,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.appearance_dynamic_color_title),
            subtitle = stringResource(
                if (isDynamicColorSupported) {
                    R.string.appearance_dynamic_color_subtitle
                } else {
                    R.string.appearance_dynamic_color_unsupported_subtitle
                }
            ),
            checked = isDynamicColorSupported && settings.useDynamicColor,
            enabled = isDynamicColorSupported,
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_dynamic_color_switch",
            onCheckedChange = { v ->
                if (isDynamicColorSupported) {
                    onUpdateSettings { it.copy(useDynamicColor = v) }
                }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))

        // Row 6: Toolbar shortcut (preserved feature)
        ExpressiveSettingsCardRow(
            index = 6,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.toolbar_shortcut_title),
            subtitle = toolbarShortcutLabel(settings.toolbarShortcut),
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onClick = { onNavigateSubScreen(SettingsSubScreen.TOOLBAR_SHORTCUT) }
        )
        Spacer(modifier = Modifier.height(2.dp))

        // Row 7: Show recent cards on New Tab (preserved feature)
        ExpressiveSwitchCard(
            index = 7,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.appearance_show_recent_cards_title),
            subtitle = stringResource(R.string.appearance_show_recent_cards_subtitle),
            checked = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
            onCheckedChange = { v -> onUpdateSettings { it.copy(showRecentCardsOnNtp = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))

        // Row 8: Theme sub-screen row (preserved feature & test navigation)
        ExpressiveSettingsCardRow(
            index = 8,
            totalCount = totalLayoutRows,
            title = stringResource(R.string.theme_title),
            subtitle = themeModeLabel(settings.themeMode),
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            onClick = { onNavigateSubScreen(SettingsSubScreen.THEME) }
        )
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
