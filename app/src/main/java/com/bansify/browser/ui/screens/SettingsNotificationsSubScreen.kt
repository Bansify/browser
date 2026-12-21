package com.bansify.browser.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bansify.browser.R
import com.bansify.browser.browser.ReportReplyCheckJobService
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.settings.BansifyTokens

internal fun openAppNotificationSettings(context: Context) {
    val appNotifIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    runCatching { context.startActivity(appNotifIntent) }
}

internal fun LazyListScope.settingsNotificationsItems(
    context: Context,
    settings: BrowserSettings,
    sitePermissionDecisions: List<SitePermissionDecision>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToggleSiteNotification: (String, Boolean) -> Unit,
    onForgetSitePermission: (String, SitePermission) -> Unit,
    onRequestOsNotificationPermission: ((Boolean) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val tokens = BansifyTokens
    val testSentMsg = context.getString(R.string.notifications_test_sent_snackbar)
    val testBlockedMsg = context.getString(R.string.notifications_test_blocked_snackbar)
    item(key = "notifications_full_panel") {
        val lifecycleOwner = LocalLifecycleOwner.current
        var osNotifAllowed by remember(context) {
            mutableStateOf(WebNotificationManager.canPostNotifications(context))
        }
        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val recentWebNotifications by WebNotificationManager.recentNotifications.collectAsStateWithLifecycle()
        val siteNotifRules = remember(sitePermissionDecisions) {
            sitePermissionDecisions.filter { it.permission == SitePermission.NOTIFICATIONS }
        }

        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_system_section))
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 1,
            title = stringResource(
                if (osNotifAllowed) R.string.notifications_system_allowed_title
                else R.string.notifications_system_blocked_title
            ),
            subtitle = stringResource(
                if (osNotifAllowed) R.string.notifications_system_allowed_subtitle
                else R.string.notifications_system_blocked_subtitle
            ),
            icon = if (osNotifAllowed) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
            pastel = if (osNotifAllowed) {
                BansifyPastelPair(tokens.CardMint, tokens.OnCardMint)
            } else {
                BansifyPastelPair(tokens.CardRose, tokens.OnCardRose)
            },
            testTag = "settings_notifications_os_status",
            onClick = {
                val needRuntimeAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                if (needRuntimeAsk) {
                    onRequestOsNotificationPermission { granted ->
                        osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                        if (!granted) {
                            openAppNotificationSettings(context)
                        }
                    }
                } else {
                    openAppNotificationSettings(context)
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_privacy_section))
        NotificationPrivacyNoticeCard(
            title = stringResource(R.string.notifications_privacy_card_title),
            body = stringResource(R.string.notifications_privacy_card_body),
            footnote = stringResource(R.string.notifications_privacy_card_footnote),
            testTag = "settings_notifications_privacy_notice"
        )
        Spacer(modifier = Modifier.height(6.dp))
        BackgroundReportChecksSwitchCard(
            checked = settings.backgroundReportChecksEnabled,
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(backgroundReportChecksEnabled = enabled) }
                ReportReplyCheckJobService.syncSchedule(context, enabled)
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_website_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 5,
            title = stringResource(R.string.notifications_show_title),
            subtitle = stringResource(R.string.notifications_show_sites_subtitle),
            checked = settings.notificationsEnabled,
            icon = Icons.Outlined.Notifications,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_notifications_master_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(notificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 5,
            title = stringResource(R.string.notifications_quiet_prompts_title),
            subtitle = stringResource(R.string.notifications_quiet_prompts_subtitle),
            checked = settings.quietNotificationPrompts,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.NotificationsOff,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_notifications_quiet_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(quietNotificationPrompts = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 5,
            title = stringResource(R.string.notifications_sound_title),
            subtitle = stringResource(R.string.notifications_sound_subtitle),
            checked = settings.webNotificationSoundEnabled,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.VolumeUp,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_notifications_sound_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(webNotificationSoundEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 5,
            title = stringResource(R.string.notifications_vibrate_title),
            subtitle = stringResource(R.string.notifications_vibrate_subtitle),
            checked = settings.webNotificationVibrateEnabled,
            enabled = settings.notificationsEnabled && settings.webNotificationSoundEnabled,
            icon = Icons.Outlined.Vibration,
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_notifications_vibrate_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(webNotificationVibrateEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 4,
            totalCount = 5,
            title = stringResource(R.string.notifications_incognito_redact_title),
            subtitle = stringResource(R.string.notifications_incognito_redact_subtitle),
            checked = settings.incognitoHideNotificationContent,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.VisibilityOff,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_notifications_incognito_redact_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(incognitoHideNotificationContent = v) } }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_browser_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 3,
            title = stringResource(R.string.notifications_downloads_title),
            subtitle = stringResource(R.string.notifications_downloads_subtitle),
            checked = settings.downloadNotificationsEnabled,
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_notifications_downloads_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(downloadNotificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 3,
            title = stringResource(R.string.notifications_updates_title),
            subtitle = stringResource(R.string.notifications_updates_subtitle),
            checked = settings.updateNotificationsEnabled,
            icon = Icons.Outlined.SystemUpdate,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_notifications_updates_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(updateNotificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 2,
            totalCount = 3,
            title = stringResource(R.string.notifications_test_title),
            subtitle = stringResource(R.string.notifications_test_subtitle),
            icon = Icons.Outlined.Campaign,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_notifications_test_button",
            onClick = {
                if (WebNotificationManager.postTestNotification(context, settings)) {
                    onShowSnackbar(testSentMsg)
                } else {
                    onRequestOsNotificationPermission { granted ->
                        osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                        if (granted && WebNotificationManager.postTestNotification(context, settings)) {
                            onShowSnackbar(testSentMsg)
                        } else {
                            onShowSnackbar(testBlockedMsg)
                        }
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_sites_section))
        if (siteNotifRules.isEmpty()) {
            ExpressiveGroupedCard(index = 0, totalCount = 1, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.notifications_sites_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            siteNotifRules.forEachIndexed { idx, decision ->
                ExpressiveGroupedCard(
                    index = idx,
                    totalCount = siteNotifRules.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = decision.origin,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    if (decision.granted) R.string.site_permission_status_allowed
                                    else R.string.site_permission_status_blocked
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (decision.granted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        BansifyPillSwitch(
                            checked = decision.granted,
                            onCheckedChange = { allow ->
                                BansifyFeedback.selection()
                                onToggleSiteNotification(decision.origin, allow)
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                BansifyFeedback.click()
                                onForgetSitePermission(decision.origin, SitePermission.NOTIFICATIONS)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (idx < siteNotifRules.lastIndex) Spacer(modifier = Modifier.height(2.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_recent_section))
            if (recentWebNotifications.isNotEmpty()) {
                TextButton(
                    onClick = {
                        BansifyFeedback.click()
                        WebNotificationManager.clearRecentNotifications()
                    }
                ) {
                    Text(stringResource(R.string.clear_all))
                }
            }
        }
        if (recentWebNotifications.isEmpty()) {
            ExpressiveGroupedCard(index = 0, totalCount = 1, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.notifications_recent_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val previewList = recentWebNotifications.take(10)
            previewList.forEachIndexed { idx, notif ->
                ExpressiveGroupedCard(
                    index = idx,
                    totalCount = previewList.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = notif.sourceUrl.isNotBlank()) {
                                BansifyFeedback.click()
                                onOpenUrl(notif.sourceUrl)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notif.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (notif.wasSilent) {
                                Text(
                                    text = "Silent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = notif.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (notif.text.isNotBlank()) {
                            Text(
                                text = notif.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (idx < previewList.lastIndex) Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
