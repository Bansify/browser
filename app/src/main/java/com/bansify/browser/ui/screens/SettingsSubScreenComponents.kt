package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalCompactDensity
import com.bansify.browser.ui.theme.LocalExpressivePastelCards
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.roundToInt

internal data class SubScreenHeroSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val pastel: BansifyPastelPair,
    val badgeText: String? = null
)

@Composable
internal fun resolveSubScreenHeroSpec(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    resolvedFormFactor: DeviceFormFactor,
    siteSettingsAllowedCount: Int,
    siteSettingsBlockedCount: Int,
    adBlockedCount: Long,
    credentialsCount: Int
): SubScreenHeroSpec? {
    val tokens = BansifyTokens
    return when (subScreen) {
        SettingsSubScreen.ABOUT -> null
        SettingsSubScreen.BROWSER_ENGINE -> SubScreenHeroSpec(
            title = "Browser engine",
            subtitle = "Switch between Android WebView (Blink) & Mozilla GeckoView (Quantum) at runtime",
            icon = Icons.Outlined.Language,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            badgeText = settings.browserEngine.shortLabel
        )
        SettingsSubScreen.DEVICE_DISPLAY -> SubScreenHeroSpec(
            title = "Device & display",
            subtitle = "Choose device type and manage display DPI scaling",
            icon = Icons.Outlined.Devices,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            badgeText = if (settings.deviceFormFactor == DeviceFormFactor.AUTO) {
                "Auto • ${resolvedFormFactor.displayName}"
            } else {
                settings.deviceFormFactor.displayName
            }
        )
        SettingsSubScreen.TV_SETTINGS -> SubScreenHeroSpec(
            title = "Android TV & remote",
            subtitle = "Virtual pointer, speed, appearance & TV screen overscan",
            icon = Icons.Outlined.Tv,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            badgeText = if (settings.tvPointerEnabled) {
                "Pointer ON • ${(settings.tvPointerSpeed * 100).toInt()}%"
            } else {
                "D-Pad Focus"
            }
        )
        SettingsSubScreen.SITE_SETTINGS -> SubScreenHeroSpec(
            title = stringResource(R.string.site_settings_title),
            subtitle = "Permissions, scripts, cookies & media",
            icon = Icons.Outlined.Tune,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            badgeText = "$siteSettingsAllowedCount allowed • $siteSettingsBlockedCount blocked"
        )
        SettingsSubScreen.APPEARANCE -> SubScreenHeroSpec(
            title = stringResource(R.string.appearance_title),
            subtitle = "Theme style, Expressive colors, font & toolbar",
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = if (settings.themeStyle == com.bansify.browser.data.BrowserThemeStyle.SIMPLE) {
                "${themeModeShortLabel(settings.themeMode)} • Bansify Simple"
            } else {
                "${themeModeShortLabel(settings.themeMode)} • Expressive (${settings.accentPalette.displayName})"
            }
        )
        SettingsSubScreen.SOUND_VIBRATION -> SubScreenHeroSpec(
            title = "Sound & vibration",
            subtitle = "Tactile audio cues, scroll ticks & waveform haptics",
            icon = Icons.Outlined.VolumeUp,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = "${if (settings.soundEnabled) "${(settings.soundVolume * 100).roundToInt()}% sound" else "Muted"} • ${if (settings.hapticEnabled) "${(settings.hapticIntensity * 100).roundToInt()}% haptics" else "No haptics"}"
        )
        SettingsSubScreen.THEME -> SubScreenHeroSpec(
            title = stringResource(R.string.theme_title),
            subtitle = "Choose light, dark, or system default appearance",
            icon = Icons.Outlined.Palette,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = themeModeLabel(settings.themeMode)
        )
        SettingsSubScreen.TOOLBAR_SHORTCUT -> SubScreenHeroSpec(
            title = stringResource(R.string.toolbar_shortcut_title),
            subtitle = "Quick action button shown next to the address bar",
            icon = Icons.Outlined.ViewDay,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            badgeText = toolbarShortcutLabel(settings.toolbarShortcut)
        )
        SettingsSubScreen.SEARCH_ENGINE -> SubScreenHeroSpec(
            title = stringResource(R.string.search_engine_title),
            subtitle = "Choose your default address bar search provider",
            icon = Icons.Outlined.Search,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = settings.searchEngine.displayName
        )
        SettingsSubScreen.ADDRESS_BAR -> SubScreenHeroSpec(
            title = stringResource(R.string.address_bar_title),
            subtitle = "Place the toolbar at the top or bottom of your screen",
            icon = Icons.Outlined.ViewDay,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            badgeText = if (settings.addressBarPosition == AddressBarPosition.BOTTOM) "Bottom" else "Top"
        )
        SettingsSubScreen.PRIVACY_SECURITY -> SubScreenHeroSpec(
            title = stringResource(R.string.privacy_security_title),
            subtitle = "Cookies, HTTPS-First, and safe browsing protection",
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            badgeText = safeBrowsingLevelLabel(settings.safeBrowsingLevel)
        )
        SettingsSubScreen.SAFE_BROWSING -> SubScreenHeroSpec(
            title = stringResource(R.string.safe_browsing_title),
            subtitle = "Protection against dangerous sites and downloads",
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue)
        )
        SettingsSubScreen.THIRD_PARTY_COOKIES -> SubScreenHeroSpec(
            title = stringResource(R.string.third_party_cookies_title),
            subtitle = "Control cross-site tracking cookies while browsing",
            icon = Icons.Outlined.Cookie,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.BLOCKING_PERMISSIONS -> SubScreenHeroSpec(
            title = stringResource(R.string.blocking_permissions_title),
            subtitle = "Ad & tracker shield and per-site hardware access",
            icon = Icons.Outlined.Block,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = "$adBlockedCount blocked"
        )
        SettingsSubScreen.SAFETY_CHECK -> SubScreenHeroSpec(
            title = stringResource(R.string.safety_check_title),
            subtitle = "Verify your browser security and privacy configuration",
            icon = Icons.Outlined.CheckCircle,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            badgeText = "Protected"
        )
        SettingsSubScreen.DEFAULT_BROWSER -> SubScreenHeroSpec(
            title = stringResource(R.string.default_browser_title),
            subtitle = "Open web links from all your apps in Bansify",
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose)
        )
        SettingsSubScreen.AUTOFILL -> SubScreenHeroSpec(
            title = stringResource(R.string.autofill_passwords_title),
            subtitle = "Encrypted password manager, forms, and addresses",
            icon = Icons.Outlined.Key,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            badgeText = "$credentialsCount saved"
        )
        SettingsSubScreen.HOMEPAGE -> SubScreenHeroSpec(
            title = stringResource(R.string.homepage_title),
            subtitle = "Configure your Home button and New Tab feed cards",
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            badgeText = stringResource(if (settings.homepageEnabled) R.string.state_on else R.string.state_off)
        )
        SettingsSubScreen.TABS -> SubScreenHeroSpec(
            title = stringResource(R.string.tabs_and_groups_title),
            subtitle = "External link handling and inactive tab auto-close",
            icon = Icons.Outlined.Tab,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue)
        )
        SettingsSubScreen.NOTIFICATIONS -> SubScreenHeroSpec(
            title = stringResource(R.string.notifications_title),
            subtitle = "Control site alerts and download completion banners",
            icon = Icons.Outlined.Notifications,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.LANGUAGES -> SubScreenHeroSpec(
            title = stringResource(R.string.languages_title),
            subtitle = "Preferred web content language and page translation",
            icon = Icons.Outlined.Language,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            badgeText = settings.preferredLanguage.substringBefore(" ")
        )
        SettingsSubScreen.ACCESSIBILITY -> SubScreenHeroSpec(
            title = stringResource(R.string.accessibility_title),
            subtitle = "Text scaling, pinch-to-zoom, and simplified reader view",
            icon = Icons.Outlined.Accessibility,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            badgeText = "${settings.textZoomPercent}%"
        )
        SettingsSubScreen.DOWNLOADS_SETTINGS -> SubScreenHeroSpec(
            title = stringResource(R.string.downloads),
            subtitle = "Download folder location and save prompts",
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan)
        )
        else -> null
    }
}

@Composable
internal fun safeBrowsingLevelLabel(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_label
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_label
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_label
        }
    )

@Composable
internal fun safeBrowsingLevelSummary(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_summary
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_summary
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_summary
        }
    )

@Composable
internal fun thirdPartyCookiePolicyLabel(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_label
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_label
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_label
        }
    )

@Composable
internal fun thirdPartyCookiePolicySummary(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_summary
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_summary
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_summary
        }
    )

@Composable
internal fun themeModeLabel(mode: ThemeMode): String =
    stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.theme_system_default
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    )

@Composable
internal fun themeModeShortLabel(mode: ThemeMode): String =
    when (mode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
    }

@Composable
internal fun toolbarShortcutLabel(shortcut: ToolbarShortcut): String =
    stringResource(
        when (shortcut) {
            ToolbarShortcut.NEW_TAB -> R.string.new_tab
            ToolbarShortcut.SHARE -> R.string.share
            ToolbarShortcut.BOOKMARK -> R.string.cd_bookmark
            ToolbarShortcut.NONE -> R.string.toolbar_shortcut_none_label
        }
    )

@Composable
internal fun AddressBarMiniPreview(isBottom: Boolean) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .align(if (isBottom) Alignment.BottomCenter else Alignment.TopCenter)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
internal fun SafetyCheckItemCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    isSafe: Boolean,
    safeColor: Color,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isSafe) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (isSafe) safeColor else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ExpressiveRadioCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.selection()
                    onSelect()
                }
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = {
                    BansifyFeedback.selection()
                    onSelect()
                }
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    pastel: BansifyPastelPair = bansifyPastelPair(index),
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val expressivePastel = LocalExpressivePastelCards.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val effectivePastel = if (expressivePastel) {
        pastel
    } else {
        BansifyPastelPair(
            container = if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest,
            onContainer = MaterialTheme.colorScheme.primary
        )
    }

    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) {
                    BansifyFeedback.selection()
                    onCheckedChange(!checked)
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                ExpressivePastelIconBadge(icon = icon, pastel = effectivePastel)
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) onSurface else onSurface.copy(alpha = 0.55f)
                )
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, fontSize = 13.sp, color = onVariant)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            BansifyPillSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
        }
    }
}
