package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.settings.BansifyTokens
import kotlin.math.roundToInt

internal fun LazyListScope.settingsHomepageItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.state_on),
            subtitle = stringResource(R.string.homepage_show_button_subtitle),
            checked = settings.homepageEnabled,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(homepageEnabled = enabled) }
            }
        )
        if (settings.homepageEnabled) {
            Spacer(modifier = Modifier.height(14.dp))
            ExpressiveSettingsSectionTitle(stringResource(R.string.homepage_open_this_page))
            ExpressiveRadioCard(
                index = 0,
                totalCount = 2,
                title = stringResource(R.string.homepage_bansify_title),
                subtitle = stringResource(R.string.homepage_bansify_subtitle),
                selected = !settings.useCustomHomepage,
                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = false) } }
            )
            Spacer(modifier = Modifier.height(2.dp))
            ExpressiveRadioCard(
                index = 1,
                totalCount = 2,
                title = stringResource(R.string.homepage_custom_address_title),
                subtitle = null,
                selected = settings.useCustomHomepage,
                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = true) } }
            )
            if (settings.useCustomHomepage) {
                var urlDraft by remember(settings.customHomepageUrl) {
                    mutableStateOf(settings.customHomepageUrl)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { value ->
                        urlDraft = value
                        onUpdateSettings { it.copy(customHomepageUrl = value) }
                    },
                    label = { Text(stringResource(R.string.homepage_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Home page cards")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 5,
            title = "Website shortcuts",
            subtitle = "Show 3-row swipeable website shortcuts grid below the search bar",
            checked = settings.showNtpShortcuts,
            icon = Icons.Outlined.Language,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_ntp_shortcuts_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpShortcuts = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 5,
            title = "Bansify Apps & Services",
            subtitle = "Show quick access to Mail, Drive, Accounts, Notes, Pay, and Files",
            checked = settings.showNtpBansifyServices,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_ntp_services_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpBansifyServices = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 5,
            title = "Bansify Discover feed",
            subtitle = "Show Bansify feature highlights, announcements, and news cards",
            checked = settings.showNtpDiscoverFeed,
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_ntp_discover_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpDiscoverFeed = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 5,
            title = "Open tabs on home page",
            subtitle = "Show a horizontal preview strip of your open tabs on the Home Page (off by default)",
            checked = settings.showRecentTabsOnNtp,
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_ntp_recent_tabs_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showRecentTabsOnNtp = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 4,
            totalCount = 5,
            title = stringResource(R.string.appearance_show_recent_cards_title),
            subtitle = stringResource(R.string.appearance_show_recent_cards_subtitle),
            checked = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.CheckCircle,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_ntp_recent_cards_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showRecentCardsOnNtp = v) }
            }
        )

        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.homepage_feed_sections_title))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 4,
            title = stringResource(R.string.feed_section_recently_visited),
            subtitle = stringResource(R.string.homepage_feed_recently_visited_subtitle),
            checked = settings.showFeedRecentlyVisited,
            enabled = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.Language,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_feed_recently_visited_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showFeedRecentlyVisited = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 4,
            title = stringResource(R.string.bookmarks),
            subtitle = stringResource(R.string.homepage_feed_bookmarks_subtitle),
            checked = settings.showFeedBookmarks,
            enabled = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.CheckCircle,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_feed_bookmarks_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showFeedBookmarks = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 4,
            title = stringResource(R.string.downloads),
            subtitle = stringResource(R.string.homepage_feed_downloads_subtitle),
            checked = settings.showFeedDownloads,
            enabled = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_feed_downloads_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showFeedDownloads = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 4,
            title = stringResource(R.string.reading_list_title),
            subtitle = stringResource(R.string.homepage_feed_reading_list_subtitle),
            checked = settings.showFeedReadingList,
            enabled = settings.showRecentCardsOnNtp,
            icon = Icons.Outlined.Info,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_feed_reading_list_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showFeedReadingList = v) }
            }
        )
    }
}

internal fun LazyListScope.settingsTabsItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_behavior_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.tabs_external_links_title),
            subtitle = stringResource(R.string.tabs_external_links_subtitle),
            checked = settings.openExternalLinksInNewTab,
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(openExternalLinksInNewTab = v) }
            }
        )
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_auto_close_section))
        val options = listOf(
            0 to stringResource(R.string.tabs_auto_close_never),
            7 to stringResource(R.string.tabs_auto_close_days_fmt, 7),
            14 to stringResource(R.string.tabs_auto_close_days_fmt, 14),
            21 to stringResource(R.string.tabs_auto_close_days_fmt, 21)
        )
        options.forEachIndexed { idx, (days, label) ->
            ExpressiveRadioCard(
                index = idx,
                totalCount = options.size,
                title = label,
                subtitle = null,
                selected = settings.autoCloseTabsDays == days,
                onSelect = { onUpdateSettings { it.copy(autoCloseTabsDays = days) } }
            )
            if (idx < options.lastIndex) Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

internal fun LazyListScope.settingsNotificationsItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.notifications_show_title),
            subtitle = stringResource(R.string.notifications_show_subtitle),
            checked = settings.notificationsEnabled,
            icon = Icons.Outlined.Notifications,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { v -> onUpdateSettings { it.copy(notificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.notifications_downloads_title),
            subtitle = stringResource(R.string.notifications_downloads_subtitle),
            checked = settings.downloadNotificationsEnabled,
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onCheckedChange = { v -> onUpdateSettings { it.copy(downloadNotificationsEnabled = v) } }
        )
    }
}

internal fun LazyListScope.settingsLanguagesItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSettingsSectionTitle(stringResource(R.string.languages_preferred_section))
        val languages = listOf(
            "English (United States)" to R.string.lang_pref_english_us,
            "Hindi (India)" to R.string.lang_pref_hindi_in,
            "Marathi (India)" to R.string.lang_pref_marathi_in,
            "Spanish (Spain)" to R.string.lang_pref_spanish_es,
            "French (France)" to R.string.lang_pref_french_fr,
            "German (Germany)" to R.string.lang_pref_german_de,
            "Japanese (Japan)" to R.string.lang_pref_japanese_jp
        )
        languages.forEachIndexed { idx, (langKey, labelRes) ->
            ExpressiveRadioCard(
                index = idx,
                totalCount = languages.size,
                title = stringResource(labelRes),
                subtitle = if (settings.preferredLanguage == langKey) {
                    stringResource(R.string.languages_active_header_subtitle)
                } else {
                    null
                },
                selected = settings.preferredLanguage == langKey,
                onSelect = { onUpdateSettings { it.copy(preferredLanguage = langKey) } }
            )
            if (idx < languages.lastIndex) Spacer(modifier = Modifier.height(2.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.languages_translation_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.languages_offer_translate_title),
            subtitle = stringResource(R.string.languages_offer_translate_subtitle),
            checked = settings.offerTranslatePages,
            icon = Icons.Outlined.Language,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(offerTranslatePages = v) } }
        )
    }
}

internal fun LazyListScope.settingsAccessibilityItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveGroupedCard(index = 0, totalCount = 3) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.accessibility_text_scaling_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${settings.textZoomPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Slider(
                    value = settings.textZoomPercent.toFloat(),
                    onValueChange = { v ->
                        val snapped = (v / 5f).roundToInt() * 5
                        onUpdateSettings { it.copy(textZoomPercent = snapped.coerceIn(50, 200)) }
                    },
                    valueRange = 50f..200f,
                    steps = 29
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.accessibility_text_scaling_preview),
                    fontSize = (14f * (settings.textZoomPercent / 100f)).sp,
                    lineHeight = (20f * (settings.textZoomPercent / 100f)).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 3,
            title = stringResource(R.string.accessibility_force_zoom_title),
            subtitle = stringResource(R.string.accessibility_force_zoom_subtitle),
            checked = settings.forceEnableZoom,
            icon = Icons.Outlined.FormatSize,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v -> onUpdateSettings { it.copy(forceEnableZoom = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 3,
            title = stringResource(R.string.accessibility_simplified_view_title),
            subtitle = stringResource(R.string.accessibility_simplified_view_subtitle),
            checked = settings.simplifiedViewEnabled,
            icon = Icons.Outlined.Accessibility,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(simplifiedViewEnabled = v) } }
        )
    }
}

internal fun LazyListScope.settingsDownloadsItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.downloads_location_title),
            subtitle = stringResource(R.string.downloads_location_path),
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onClick = {}
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.downloads_ask_where_title),
            subtitle = stringResource(R.string.downloads_ask_where_subtitle),
            checked = settings.askWhereToSaveDownloads,
            icon = Icons.Outlined.CheckCircle,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(askWhereToSaveDownloads = v) } }
        )
    }
}
