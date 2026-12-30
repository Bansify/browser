package com.bansify.browser.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TabUnselected
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens

internal fun LazyListScope.settingsBlockingPermissionsItems(
    settings: BrowserSettings,
    etpBlockedCount: Long,
    sitePermissionDecisions: List<SitePermissionDecision>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onResetEtpBlockedCount: () -> Unit,
    onOpenExtensions: () -> Unit,
    onForgetSitePermission: (String, SitePermission) -> Unit,
    onForgetAllSitePermissions: () -> Unit
) {
    val tokens = BansifyTokens
    val isEtpEnabled = settings.geckoEtpLevel != GeckoEtpLevel.OFF
    item {
        ExpressiveSettingsSectionTitle("Tracker & content blocking")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 6,
            title = stringResource(R.string.blocking_etp_title),
            subtitle = if (isEtpEnabled) {
                "${settings.geckoEtpLevel.label} • $etpBlockedCount trackers blocked"
            } else {
                "Off — trackers and fingerprinters are allowed"
            },
            checked = isEtpEnabled,
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_blocking_etp_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings {
                    it.copy(geckoEtpLevel = if (enabled) GeckoEtpLevel.STANDARD else GeckoEtpLevel.OFF)
                }
            }
        )
        AnimatedVisibility(visible = isEtpEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = settings.geckoEtpLevel == GeckoEtpLevel.STANDARD,
                    onClick = {
                        onUpdateSettings { it.copy(geckoEtpLevel = GeckoEtpLevel.STANDARD) }
                    },
                    label = { Text(stringResource(R.string.blocking_etp_level_standard)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("settings_etp_level_standard")
                )
                FilterChip(
                    selected = settings.geckoEtpLevel == GeckoEtpLevel.STRICT,
                    onClick = {
                        onUpdateSettings { it.copy(geckoEtpLevel = GeckoEtpLevel.STRICT) }
                    },
                    label = { Text(stringResource(R.string.blocking_etp_level_strict)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("settings_etp_level_strict")
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 6,
            title = stringResource(R.string.blocking_tcp_title),
            subtitle = stringResource(R.string.blocking_tcp_subtitle),
            checked = settings.geckoTotalCookieProtection,
            icon = Icons.Outlined.Cookie,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_blocking_tcp_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(geckoTotalCookieProtection = enabled) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 6,
            title = stringResource(R.string.blocking_rfp_title),
            subtitle = stringResource(R.string.blocking_rfp_subtitle),
            checked = settings.geckoResistFingerprinting,
            icon = Icons.Outlined.Fingerprint,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_blocking_rfp_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(geckoResistFingerprinting = enabled) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 6,
            title = "Safe cookie banner reject (beta)",
            subtitle = "Auto-clicks Reject on known popups. Always skips login, OAuth, checkout & bypassed sites.",
            checked = settings.cookieBannerAutoReject,
            icon = Icons.Outlined.Cookie,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_blocking_cookie_banner_switch",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(cookieBannerAutoReject = enabled) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 4,
            totalCount = 6,
            title = stringResource(R.string.blocking_ublock_row_title),
            subtitle = stringResource(R.string.blocking_ublock_row_subtitle),
            icon = Icons.Outlined.Extension,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_blocking_extensions_row",
            onClick = onOpenExtensions
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 5,
            totalCount = 6,
            title = stringResource(R.string.blocking_site_permissions_title),
            subtitle = stringResource(
                if (settings.sitePermissionPromptsEnabled) {
                    R.string.blocking_site_permissions_on_subtitle
                } else {
                    R.string.blocking_site_permissions_off_subtitle
                }
            ),
            checked = settings.sitePermissionPromptsEnabled,
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(sitePermissionPromptsEnabled = v) } }
        )

        if (etpBlockedCount > 0) {
            TextButton(onClick = onResetEtpBlockedCount) {
                Text("Reset tracker counter")
            }
        }
    }

    item {
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle("Remembered site permissions")
        Column(modifier = Modifier.fillMaxWidth()) {
            if (sitePermissionDecisions.isEmpty()) {
                Text(
                    text = "No site hardware or notification permissions remembered yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            } else {
                sitePermissionDecisions.forEach { decision ->
                    val permTitle = when (decision.permission) {
                        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera)
                        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone)
                        SitePermission.LOCATION -> stringResource(R.string.site_permission_location)
                        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications)
                    }
                    val decisionLabel = if (decision.granted) {
                        stringResource(R.string.site_permission_status_allowed)
                    } else {
                        stringResource(R.string.site_permission_status_blocked)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = permTitle,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "${decision.origin} • $decisionLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (decision.granted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        TextButton(
                            onClick = { onForgetSitePermission(decision.origin, decision.permission) },
                            modifier = Modifier.testTag("forget_site_perm_${decision.permission.name.lowercase()}")
                        ) {
                            Text(stringResource(R.string.remove))
                        }
                    }
                }
                TextButton(
                    onClick = onForgetAllSitePermissions,
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    Text(stringResource(R.string.clear_all))
                }
            }
        }
    }
}

internal fun LazyListScope.settingsPrivacySecurityItems(
    settings: BrowserSettings,
    appLockSummary: String = "Off",
    onOpenAppLockSettings: () -> Unit = {},
    onOpenDeleteBrowsingData: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 8,
            title = stringResource(R.string.delete_browsing_data),
            subtitle = stringResource(R.string.privacy_delete_browsing_data_subtitle),
            icon = Icons.Outlined.DeleteOutline,
            pastel = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
            onClick = onOpenDeleteBrowsingData
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 1,
            totalCount = 8,
            title = stringResource(R.string.safe_browsing_title),
            subtitle = safeBrowsingLevelLabel(settings.safeBrowsingLevel),
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onClick = { onNavigateSubScreen(SettingsSubScreen.SAFE_BROWSING) }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 7,
            title = stringResource(R.string.privacy_always_secure_connections),
            subtitle = stringResource(R.string.privacy_gecko_https_only_subtitle),
            checked = settings.geckoHttpsOnlyMode || settings.httpsFirstEnabled,
            icon = Icons.Outlined.Lock,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_privacy_https_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(geckoHttpsOnlyMode = v, httpsFirstEnabled = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 7,
            title = stringResource(R.string.privacy_do_not_track_title),
            subtitle = stringResource(R.string.privacy_do_not_track_subtitle),
            checked = settings.doNotTrackEnabled,
            icon = Icons.Outlined.VisibilityOff,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            onCheckedChange = { v -> onUpdateSettings { it.copy(doNotTrackEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 4,
            totalCount = 8,
            title = stringResource(R.string.privacy_strip_tracking_title),
            subtitle = stringResource(R.string.privacy_strip_tracking_subtitle),
            checked = settings.stripTrackingParamsEnabled,
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_privacy_strip_tracking_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(stripTrackingParamsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 5,
            totalCount = 8,
            title = stringResource(R.string.third_party_cookies_title),
            subtitle = thirdPartyCookiePolicyLabel(settings.thirdPartyCookiePolicy),
            icon = Icons.Outlined.Cookie,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onClick = { onNavigateSubScreen(SettingsSubScreen.THIRD_PARTY_COOKIES) }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 6,
            totalCount = 8,
            title = stringResource(R.string.privacy_lock_incognito_title),
            subtitle = stringResource(R.string.privacy_lock_incognito_subtitle),
            checked = settings.lockIncognitoOnLeave,
            icon = Icons.Outlined.Key,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onCheckedChange = { v -> onUpdateSettings { it.copy(lockIncognitoOnLeave = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 7,
            totalCount = 8,
            title = stringResource(R.string.app_lock_settings_title),
            subtitle = appLockSummary,
            icon = Icons.Outlined.Lock,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_privacy_app_lock_row",
            onClick = onOpenAppLockSettings
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.privacy_history_section_title))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.privacy_save_browsing_history_title),
            subtitle = stringResource(
                if (settings.saveBrowsingHistory) {
                    R.string.privacy_save_browsing_history_on_subtitle
                } else {
                    R.string.privacy_save_browsing_history_off_subtitle
                }
            ),
            checked = settings.saveBrowsingHistory,
            icon = Icons.Outlined.History,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "privacy_save_browsing_history_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(saveBrowsingHistory = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.privacy_save_search_history_title),
            subtitle = stringResource(
                if (settings.saveSearchHistory) {
                    R.string.privacy_save_search_history_on_subtitle
                } else {
                    R.string.privacy_save_search_history_off_subtitle
                }
            ),
            checked = settings.saveSearchHistory,
            icon = Icons.Outlined.ManageSearch,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "privacy_save_search_history_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(saveSearchHistory = v) } }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.privacy_clear_on_exit_section_title))
        val exitGroupCount = if (settings.clearDataOnExitEnabled) 5 else 1
        ExpressiveSwitchCard(
            index = 0,
            totalCount = exitGroupCount,
            title = stringResource(R.string.privacy_clear_on_exit_master_title),
            subtitle = stringResource(
                if (settings.clearDataOnExitEnabled) {
                    R.string.privacy_clear_on_exit_master_on_subtitle
                } else {
                    R.string.privacy_clear_on_exit_master_off_subtitle
                }
            ),
            checked = settings.clearDataOnExitEnabled,
            icon = Icons.Outlined.AutoDelete,
            pastel = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
            testTag = "privacy_clear_on_exit_master_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(clearDataOnExitEnabled = v) } }
        )
        AnimatedVisibility(visible = settings.clearDataOnExitEnabled) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(2.dp))
                ExpressiveSwitchCard(
                    index = 1,
                    totalCount = 5,
                    title = stringResource(R.string.privacy_clear_on_exit_history_title),
                    subtitle = stringResource(R.string.privacy_clear_on_exit_history_subtitle),
                    checked = settings.clearOnExitHistory,
                    icon = Icons.Outlined.History,
                    pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
                    testTag = "privacy_clear_on_exit_history_switch",
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clearOnExitHistory = v) } }
                )
                Spacer(modifier = Modifier.height(2.dp))
                ExpressiveSwitchCard(
                    index = 2,
                    totalCount = 5,
                    title = stringResource(R.string.privacy_clear_on_exit_cookies_title),
                    subtitle = stringResource(R.string.privacy_clear_on_exit_cookies_subtitle_dual),
                    checked = settings.clearOnExitCookies,
                    icon = Icons.Outlined.Cookie,
                    pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
                    testTag = "privacy_clear_on_exit_cookies_switch",
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clearOnExitCookies = v) } }
                )
                Spacer(modifier = Modifier.height(2.dp))
                ExpressiveSwitchCard(
                    index = 3,
                    totalCount = 5,
                    title = stringResource(R.string.privacy_clear_on_exit_cache_title),
                    subtitle = stringResource(R.string.privacy_clear_on_exit_cache_subtitle),
                    checked = settings.clearOnExitCache,
                    icon = Icons.Outlined.Cached,
                    pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
                    testTag = "privacy_clear_on_exit_cache_switch",
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clearOnExitCache = v) } }
                )
                Spacer(modifier = Modifier.height(2.dp))
                ExpressiveSwitchCard(
                    index = 4,
                    totalCount = 5,
                    title = stringResource(R.string.privacy_clear_on_exit_tabs_title),
                    subtitle = stringResource(R.string.privacy_clear_on_exit_tabs_subtitle),
                    checked = settings.clearOnExitTabs,
                    icon = Icons.Outlined.TabUnselected,
                    pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
                    testTag = "privacy_clear_on_exit_tabs_switch",
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clearOnExitTabs = v) } }
                )
            }
        }
    }
}

internal fun LazyListScope.settingsSafeBrowsingItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val levels = SafeBrowsingLevel.entries
    items(levels.size) { idx ->
        val level = levels[idx]
        ExpressiveRadioCard(
            index = idx,
            totalCount = levels.size,
            title = safeBrowsingLevelLabel(level),
            subtitle = safeBrowsingLevelSummary(level),
            selected = settings.safeBrowsingLevel == level,
            onSelect = { onUpdateSettings { it.copy(safeBrowsingLevel = level) } }
        )
    }
}

internal fun LazyListScope.settingsThirdPartyCookiesItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val policies = ThirdPartyCookiePolicy.entries
    items(policies.size) { idx ->
        val policy = policies[idx]
        ExpressiveRadioCard(
            index = idx,
            totalCount = policies.size,
            title = thirdPartyCookiePolicyLabel(policy),
            subtitle = thirdPartyCookiePolicySummary(policy),
            selected = settings.thirdPartyCookiePolicy == policy,
            onSelect = { onUpdateSettings { it.copy(thirdPartyCookiePolicy = policy) } }
        )
    }
}

internal fun LazyListScope.settingsSiteSettingsItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSettingsSectionTitle(stringResource(R.string.site_settings_content_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 7,
            title = stringResource(R.string.site_settings_javascript_title),
            subtitle = stringResource(
                if (settings.javascriptEnabled) {
                    R.string.site_settings_allowed_recommended
                } else {
                    R.string.site_settings_blocked
                }
            ),
            checked = settings.javascriptEnabled,
            icon = Icons.Outlined.Code,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            onCheckedChange = { v -> onUpdateSettings { it.copy(javascriptEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 7,
            title = stringResource(R.string.site_settings_cookies_title),
            subtitle = stringResource(
                if (settings.cookiesEnabled) {
                    R.string.site_settings_cookies_allowed_subtitle
                } else {
                    R.string.site_settings_cookies_blocked_subtitle
                }
            ),
            checked = settings.cookiesEnabled,
            icon = Icons.Outlined.Cookie,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v -> onUpdateSettings { it.copy(cookiesEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 7,
            title = stringResource(R.string.site_settings_popups_title),
            subtitle = stringResource(
                if (settings.popupsAllowed) {
                    R.string.site_settings_allowed
                } else {
                    R.string.site_settings_blocked_recommended
                }
            ),
            checked = settings.popupsAllowed,
            icon = Icons.Outlined.OpenInNew,
            pastel = BansifyPastelPair(tokens.CardRose, tokens.OnCardRose),
            onCheckedChange = { v -> onUpdateSettings { it.copy(popupsAllowed = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 7,
            title = stringResource(R.string.desktop_site),
            subtitle = stringResource(
                if (settings.defaultDesktopSite) {
                    R.string.site_settings_desktop_on_subtitle
                } else {
                    R.string.site_settings_desktop_off_subtitle
                }
            ),
            checked = settings.defaultDesktopSite,
            icon = Icons.Outlined.DesktopWindows,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onCheckedChange = { v -> onUpdateSettings { it.copy(defaultDesktopSite = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 4,
            totalCount = 7,
            title = stringResource(R.string.site_settings_autoplay_title),
            subtitle = stringResource(
                if (settings.mediaAutoplayEnabled) {
                    R.string.site_settings_allowed
                } else {
                    R.string.site_settings_autoplay_off_subtitle
                }
            ),
            checked = settings.mediaAutoplayEnabled,
            icon = Icons.Outlined.PlayCircle,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { v -> onUpdateSettings { it.copy(mediaAutoplayEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 5,
            totalCount = 7,
            title = "Background audio playback",
            subtitle = "Keep audio and music playing when switching apps or locking the screen",
            checked = settings.backgroundMediaPlaybackEnabled,
            icon = Icons.Outlined.PlayCircle,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_background_media_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(backgroundMediaPlaybackEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 6,
            totalCount = 7,
            title = "Picture-in-Picture (PiP) video",
            subtitle = "Allow floating PiP window from Bansify Video Player or when pressing Home",
            checked = settings.pipVideoEnabled,
            icon = Icons.Outlined.DesktopWindows,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_pip_video_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(pipVideoEnabled = v) } }
        )
    }
}
