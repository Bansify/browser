package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor

internal data class SettingsRow(
    val title: String,
    val subtitle: String,
    val target: SettingsSubScreen,
    val icon: ImageVector,
    val badge: Color,
    val onBadge: Color,
    val testTag: String = ""
)

internal data class SettingsSection(
    val label: String,
    val pastel: BansifyPastelPair,
    val artSeed: Int,
    val rows: List<SettingsRow>
)

/**
 * Settings home, built to the Bansify design system: tonal charcoal/lavender canvas,
 * indigo-violet accents, pastel Bento badges, pinned flower-shaped back header, scrollable
 * search bar, bottom Support & feedback section, and unified multi-card spanning fluid &
 * floral artwork across each section in both light and dark themes.
 */
@Composable
fun BansifySettingsHome(
    settings: BrowserSettings,
    appVersion: String,
    preferenceCount: Int,
    onBack: () -> Unit,
    onNavigate: (SettingsSubScreen) -> Unit,
    onReplayOnboarding: () -> Unit = {},
    appLockSummary: String = "Off",
    onOpenAppLockSettings: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvas = if (isSimple) MaterialTheme.colorScheme.background else if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val container = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    var query by remember { mutableStateOf("") }

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val resolvedDevice = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)
    val deviceSummary = buildString {
        if (settings.deviceFormFactor == DeviceFormFactor.AUTO) {
            append("Auto (${resolvedDevice.displayName})")
        } else {
            append(settings.deviceFormFactor.displayName)
        }
        append(" • ")
        if (settings.followDeviceDpi) {
            append("Device DPI (${config.densityDpi})")
        } else {
            val activeDpi = if (settings.customDpi in 160..640) settings.customDpi else config.densityDpi
            append("Custom $activeDpi DPI")
        }
    }

    val addressBarSub = if (settings.addressBarPosition == AddressBarPosition.BOTTOM) "Bottom" else "Top"
    val soundVibrationSub = buildString {
        if (settings.soundEnabled) {
            append("Sounds ${(settings.soundVolume * 100).toInt()}%")
        } else {
            append("Sounds Off")
        }
        append(" • ")
        if (settings.hapticEnabled) {
            append("Vibration ${(settings.hapticIntensity * 100).toInt()}%")
        } else {
            append("Vibration Off")
        }
    }

    val sections = remember(settings, addressBarSub, appVersion, deviceSummary, soundVibrationSub, appLockSummary) {
        listOf(
            SettingsSection(
                label = "Account",
                pastel = BansifyPastelPalette.Blue,
                artSeed = 0,
                rows = listOf(
                    SettingsRow("You and Bansify", "Sync bookmarks, tabs and passwords", SettingsSubScreen.BANSIFY_ACCOUNT, Icons.Outlined.Person, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_bansify_account"),
                    SettingsRow("Bansify services", "Mail, Drive, Accounts, AI, Pay & Notes settings", SettingsSubScreen.BANSIFY_SERVICES, Icons.Outlined.Cloud, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_bansify_services")
                )
            ),
            SettingsSection(
                label = "Basics",
                pastel = BansifyPastelPalette.Purple,
                artSeed = 1,
                rows = buildList {
                    add(SettingsRow("Extensions", "Firefox Add-ons (.xpi) & Mozilla store", SettingsSubScreen.EXTENSIONS, Icons.Outlined.Extension, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_extensions"))
                    add(SettingsRow("Device & display", deviceSummary, SettingsSubScreen.DEVICE_DISPLAY, Icons.Outlined.Devices, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_device_display"))
                    if (resolvedDevice == DeviceFormFactor.ANDROID_TV || settings.deviceFormFactor == DeviceFormFactor.ANDROID_TV) {
                        val tvSub = if (settings.tvPointerEnabled) {
                            "Pointer ON • ${settings.tvPointerStyle.label} • ${(settings.tvPointerSpeed * 100).toInt()}% speed"
                        } else {
                            "D-Pad focus mode • Overscan ${settings.tvOverscanMarginDp}dp"
                        }
                        add(SettingsRow("Android TV & remote", tvSub, SettingsSubScreen.TV_SETTINGS, Icons.Outlined.Tv, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_android_tv"))
                    }
                    add(SettingsRow("Search engine", settings.searchEngine.displayName, SettingsSubScreen.SEARCH_ENGINE, Icons.Outlined.Search, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_search_engine"))
                    add(SettingsRow("Address bar", addressBarSub, SettingsSubScreen.ADDRESS_BAR, Icons.Outlined.Link, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_address_bar"))
                    add(SettingsRow("Homepage", if (settings.homepageEnabled) "On" else "Off", SettingsSubScreen.HOMEPAGE, Icons.Outlined.Home, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_homepage"))
                    add(
                        SettingsRow(
                            "Tabs and groups",
                            "External apps (${settings.externalAppLinksMode.label}) • Inactive tabs",
                            SettingsSubScreen.TABS,
                            Icons.Outlined.Tune,
                            BansifyTokens.CardBlue,
                            BansifyTokens.OnCardBlue,
                            "settings_tabs"
                        )
                    )
                    add(SettingsRow("Autofill and passwords", "Saved passwords, forms & addresses", SettingsSubScreen.AUTOFILL, Icons.Outlined.Shield, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_autofill"))
                    add(SettingsRow("Default browser", "Set Bansify as your default", SettingsSubScreen.DEFAULT_BROWSER, Icons.Outlined.CheckCircle, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_default_browser"))
                }
            ),
            SettingsSection(
                label = "Privacy & security",
                pastel = BansifyPastelPalette.Mint,
                artSeed = 2,
                rows = listOf(
                    SettingsRow("Privacy and security", "Cookies, data and safe browsing", SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Shield, BansifyTokens.CardBlue, BansifyTokens.OnCardBlue, "settings_privacy"),
                    SettingsRow("App lock", appLockSummary, SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Lock, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_home_app_lock"),
                    SettingsRow("Safety check", "Review what needs attention", SettingsSubScreen.SAFETY_CHECK, Icons.Outlined.CheckCircle, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_safety_check"),
                    SettingsRow("Blocking & permissions", "Ads, trackers and site access", SettingsSubScreen.BLOCKING_PERMISSIONS, Icons.Outlined.Block, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_blocking_permissions"),
                    SettingsRow("Site settings", "Content and per-site rules", SettingsSubScreen.SITE_SETTINGS, Icons.Outlined.Tune, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_site_settings")
                )
            ),
            SettingsSection(
                label = "Appearance & content",
                pastel = BansifyPastelPalette.Rose,
                artSeed = 3,
                rows = listOf(
                    SettingsRow("Appearance", "Theme, accent and layout", SettingsSubScreen.APPEARANCE, Icons.Outlined.Palette, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_appearance"),
                    SettingsRow("Sound & vibration", soundVibrationSub, SettingsSubScreen.SOUND_VIBRATION, Icons.Outlined.VolumeUp, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_sound_vibration"),
                    SettingsRow("Notifications", "Downloads and site alerts", SettingsSubScreen.NOTIFICATIONS, Icons.Outlined.Notifications, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_notifications"),
                    SettingsRow("Accessibility", "Text size and zoom", SettingsSubScreen.ACCESSIBILITY, Icons.Outlined.Accessibility, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_accessibility"),
                    SettingsRow("Page translation", "On-device offline language packs", SettingsSubScreen.TRANSLATION_MODELS, Icons.Outlined.Translate, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_translation_models"),
                    SettingsRow("Downloads", "Where files are saved", SettingsSubScreen.DOWNLOADS_SETTINGS, Icons.Outlined.Download, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_downloads")
                )
            ),
            SettingsSection(
                label = "Performance & insights",
                pastel = BansifyPastelPalette.Mint,
                artSeed = 5,
                rows = listOf(
                    SettingsRow("Performance & memory", "RAM saver, tab hibernation & low-end mode", SettingsSubScreen.PERFORMANCE, Icons.Outlined.Speed, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_performance"),
                    SettingsRow("Screen time & usage", "Private on-device report & top domains", SettingsSubScreen.USAGE_INSIGHTS, Icons.Outlined.BarChart, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_usage_insights")
                )
            ),
            SettingsSection(
                label = "Advanced",
                pastel = BansifyPastelPalette.Peach,
                artSeed = 6,
                rows = buildList {
                    val devSub = if (settings.developerOptionsEnabled) {
                        "On • Website console, inspect & remote debugging"
                    } else {
                        "Off • Website console, inspect & remote debugging"
                    }
                    add(
                        SettingsRow("Developer options", devSub, SettingsSubScreen.DEVELOPER_OPTIONS, Icons.Outlined.Code, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_developer_options")
                    )
                    add(
                        SettingsRow("Crash logs & diagnostics", "App crash reports, guardian status & device info", SettingsSubScreen.APP_CRASH_LOGS, Icons.Outlined.BugReport, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_app_crash_logs")
                    )
                    add(
                        SettingsRow("Show onboarding again", "Replay the 4-step welcome guide", SettingsSubScreen.MAIN, Icons.Outlined.CheckCircle, BansifyTokens.CardMint, BansifyTokens.OnCardMint, "settings_show_onboarding_again")
                    )
                    add(
                        SettingsRow("About Bansify", "Bansify Browser $appVersion • GeckoView", SettingsSubScreen.ABOUT, Icons.Outlined.Info, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_about")
                    )
                }
            ),
            SettingsSection(
                label = "Support & feedback",
                pastel = BansifyPastelPalette.Cyan,
                artSeed = 4,
                rows = listOf(
                    SettingsRow("Help & support", "Troubleshooting guides, FAQs & diagnostics", SettingsSubScreen.HELP_SUPPORT, Icons.Outlined.HelpOutline, BansifyTokens.CardCyan, BansifyTokens.OnCardCyan, "settings_help_support"),
                    SettingsRow("Rate & send feedback", "Give 1–5 ★ rating & share your ideas", SettingsSubScreen.FEEDBACK, Icons.Outlined.RateReview, BansifyTokens.CardPeach, BansifyTokens.OnCardPeach, "settings_send_feedback"),
                    SettingsRow("Report bug & contribute", "Broken website, adblock miss or issue", SettingsSubScreen.BUG_REPORT, Icons.Outlined.BugReport, BansifyTokens.CardRose, BansifyTokens.OnCardRose, "settings_bug_report"),
                    SettingsRow("Creator & Community", "BansifyOfficial & Pawan Kumar Meena", SettingsSubScreen.COMMUNITY_CREDITS, Icons.Outlined.Code, BansifyTokens.CardPurple, BansifyTokens.OnCardPurple, "settings_community_credits")
                )
            )
        )
    }

    val visibleSections = remember(query, sections) {
        if (query.isBlank()) {
            sections
        } else {
            sections.mapNotNull { section ->
                val hits = section.rows.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.subtitle.contains(query, ignoreCase = true)
                }
                if (hits.isEmpty()) null else section.copy(rows = hits)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .drawBehind {
                drawAmbientSettingsCanvas(
                    isDark = isDark,
                    primaryPastel = BansifyPastelPalette.Purple,
                    includeTopGradientWash = true
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = BansifyTokens.PageMargin,
                    end = BansifyTokens.PageMargin,
                    top = 8.dp,
                    bottom = 8.dp
                )
        ) {
            SettingsHomeHeaderRow(
                appVersion = appVersion,
                isDark = isDark,
                container = container,
                onSurface = onSurface,
                onVariant = onVariant,
                onBack = onBack
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .stepScrollSound()
                .testTag("settings_home_list"),
            contentPadding = PaddingValues(
                start = BansifyTokens.PageMargin,
                end = BansifyTokens.PageMargin,
                top = 2.dp,
                bottom = 32.dp
            )
        ) {
            item(key = "search") {
                SettingsHomeSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    isDark = isDark,
                    container = container,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    accent = accent
                )
            }

            if (visibleSections.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "No matching settings",
                        color = onVariant,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }

            visibleSections.forEach { section ->
                item(key = "label-${section.label}") {
                    if (section.label.isBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        Spacer(modifier = Modifier.height(BansifyTokens.SectionGap))
                        Text(
                            text = section.label.uppercase(),
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }
            itemsIndexed(section.rows, key = { _, item -> item.title }) { rowIndex, row ->
                SettingsRowCard(
                    row = row,
                    rowIndex = rowIndex,
                    totalRows = section.rows.size,
                    sectionPastel = section.pastel,
                    artSeed = section.artSeed,
                    container = container,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    onClick = {
                        when (row.testTag) {
                            "settings_show_onboarding_again" -> onReplayOnboarding()
                            "settings_home_app_lock" -> onOpenAppLockSettings()
                            else -> onNavigate(row.target)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(BansifyTokens.RowGap))
            }
        }

        item(key = "footer") {
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Made in India \u2764\uFE0F Made for India",
                color = onVariant,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                textAlign = TextAlign.Center
            )
        }
        }
    }
}
