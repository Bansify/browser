package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressiveHeaderScallopAction
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.updater.ReleaseAnnouncement
import com.bansify.browser.updater.UpdateState

/**
 * Dedicated in-app **Browser Updates & Alerts** center.
 *
 * Distinct from website / push notification permissions (Settings -> Notifications):
 * surfaces app update status, live GitHub Release notes / announcements, and real
 * browser engine & shield status.
 */
@Composable
fun BrowserAlertsScreen(
    updateState: UpdateState,
    announcements: List<ReleaseAnnouncement>,
    isLoadingAnnouncements: Boolean,
    announcementsError: String?,
    settings: BrowserSettings,
    etpBlockedCount: Long,
    recentWebNotifications: List<com.bansify.browser.browser.WebNotificationManager.RecentWebNotification> = emptyList(),
    onClearRecentWebNotifications: () -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenWebsiteNotificationsSettings: () -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        onRefresh()
        onMarkAllRead()
    }

    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvasBg = expressiveCanvasColor()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .drawBehind {
                if (!isSimple) {
                    drawAmbientSettingsCanvas(
                        isDark = isDark,
                        primaryPastel = BansifyPastelPalette.Blue,
                        includeTopGradientWash = true
                    )
                }
            }
            .navigationBarsPadding()
            .testTag("browser_alerts_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveTopHeader(
            title = stringResource(R.string.browser_alerts_title),
            onBack = onBack,
            backTestTag = "browser_alerts_back_button",
            actions = {
                ExpressiveHeaderScallopAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.browser_alerts_check_now),
                    onClick = {
                        onCheckForUpdates()
                        onRefresh()
                    },
                    pastel = BansifyPastelPalette.Blue,
                    modifier = Modifier.testTag("browser_alerts_refresh_button")
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "alerts_scope_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.browser_alerts_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "alerts_update_status_card") {
                BrowserUpdateNotificationCard(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onCancelDownload = onCancelDownload,
                    onInstallUpdate = onInstallUpdate,
                    onOpenUpdateSheet = onOpenUpdateSheet
                )
            }

            item(key = "alerts_status_heading") {
                Text(
                    text = stringResource(R.string.browser_alerts_status_section),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            item(key = "alerts_browser_status_card") {
                val engineLabel = "Mozilla GeckoView Engine"
                val shieldSummary = buildString {
                    append("ETP ${settings.geckoEtpLevel.label}")
                    if (etpBlockedCount > 0L) append(" ($etpBlockedCount blocked)")
                    append(" • ")
                    append(if (settings.httpsFirstEnabled) "HTTPS-First on" else "HTTPS-First off")
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bansify Browser v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = engineLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = shieldSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (recentWebNotifications.isNotEmpty()) {
                item(key = "alerts_recent_web_heading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.notifications_recent_section),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.clear_all),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    BansifyFeedback.click()
                                    onClearRecentWebNotifications()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                itemsIndexed(
                    items = recentWebNotifications.take(6),
                    key = { idx, item -> "web_notif_${item.id}_$idx" }
                ) { index, notif ->
                    ExpressiveGroupedCard(
                        index = index,
                        totalCount = recentWebNotifications.take(6).size,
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
                            Text(
                                text = notif.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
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
                }
            }

            item(key = "alerts_releases_heading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.browser_alerts_releases_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isLoadingAnnouncements) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            if (announcements.isEmpty() && !isLoadingAnnouncements) {
                item(key = "alerts_releases_empty") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = announcementsError ?: "No recent release announcements loaded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onRefresh) {
                                    Text("Retry")
                                }
                                OutlinedButton(onClick = { onOpenUrl("https://github.com/Bansify/browser/releases") }) {
                                    Text("Open Releases")
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = announcements,
                    key = { _, item -> "release_${item.tag}" }
                ) { index, item ->
                    ReleaseAnnouncementCard(
                        index = index,
                        totalCount = announcements.size,
                        announcement = item,
                        isInstalled = item.cleanTag.equals(
                            BuildConfig.VERSION_NAME.removePrefix("v"),
                            ignoreCase = true
                        ),
                        onOpenReleasePage = { onOpenUrl(item.htmlUrl) }
                    )
                }
            }

            item(key = "alerts_website_notif_link") {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    onClick = {
                        BansifyFeedback.click()
                        onOpenWebsiteNotificationsSettings()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_alerts_website_notif_link")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.browser_alerts_website_notif_link),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.browser_alerts_website_notif_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserUpdateNotificationCard(
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateSheet: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val tokens = BansifyTokens
    val isHighlighted = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.ReadyToInstall

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("browser_alerts_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isHighlighted) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (updateState is UpdateState.UpToDate) {
                            Icons.Outlined.CheckCircle
                        } else {
                            Icons.Outlined.SystemUpdate
                        },
                        contentDescription = null,
                        tint = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val heading = when (updateState) {
                        is UpdateState.Available -> {
                            val prefix = if (updateState.release.isPrerelease) "Beta update available" else "Update available"
                            "$prefix: v${updateState.release.versionName.removePrefix("v")}"
                        }
                        is UpdateState.Downloading -> "Downloading update… ${(updateState.progress * 100).toInt()}%"
                        is UpdateState.ReadyToInstall -> "Ready to install v${updateState.version.removePrefix("v")}"
                        is UpdateState.Checking -> "Checking for browser updates…"
                        is UpdateState.UpToDate -> "Bansify Browser is up to date"
                        is UpdateState.Failed -> "Update check failed"
                        UpdateState.Idle -> "App update channel"
                    }
                    val detail = when (updateState) {
                        is UpdateState.Available -> updateState.release.whatsChangedSummary
                        is UpdateState.Downloading -> {
                            if (updateState.totalBytes > 0L) {
                                "${UrlUtils.formatFileSize(updateState.downloadedBytes)} / ${UrlUtils.formatFileSize(updateState.totalBytes)}"
                            } else {
                                UrlUtils.formatFileSize(updateState.downloadedBytes)
                            }
                        }
                        is UpdateState.ReadyToInstall -> "Verified APK is downloaded and ready to install."
                        is UpdateState.Checking -> "Contacting Bansify GitHub Releases…"
                        is UpdateState.UpToDate -> "Running latest build v${updateState.currentVersion.removePrefix("v")}"
                        is UpdateState.Failed -> updateState.message
                        UpdateState.Idle -> "Installed v${BuildConfig.VERSION_NAME} (${BuildConfig.ENGINE_VARIANT})"
                    }
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                }
            }

            if (updateState is UpdateState.Downloading) {
                LinearProgressIndicator(
                    progress = { updateState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(tokens.FullShape)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (updateState) {
                    is UpdateState.Available -> {
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download & install")
                        }
                        OutlinedButton(onClick = onOpenUpdateSheet) {
                            Text("Details")
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        Button(
                            onClick = onInstallUpdate,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Install now")
                        }
                    }

                    is UpdateState.Downloading -> {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel download")
                        }
                    }

                    is UpdateState.Checking -> {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Checking…")
                        }
                    }

                    else -> {
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.browser_alerts_check_now))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseAnnouncementCard(
    index: Int,
    totalCount: Int,
    announcement: ReleaseAnnouncement,
    isInstalled: Boolean,
    onOpenReleasePage: () -> Unit
) {
    var expanded by remember(announcement.tag) { mutableStateOf(index == 0) }
    val dateLabel = remember(announcement.publishedAt) {
        announcement.publishedAt.substringBefore('T').ifBlank { "" }
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    expanded = !expanded
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isInstalled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = announcement.tag,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isInstalled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }

                if (isInstalled) {
                    Text(
                        text = "INSTALLED",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.6.sp
                    )
                } else if (announcement.isPrerelease) {
                    Text(
                        text = "PRE-RELEASE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        letterSpacing = 0.6.sp
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (dateLabel.isNotBlank()) {
                    Text(
                        text = dateLabel,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (expanded && announcement.body.isNotBlank()) {
                    announcement.body
                } else {
                    announcement.summaryText
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
                maxLines = if (expanded) 14 else 2,
                overflow = TextOverflow.Ellipsis
            )

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                BansifyFeedback.click()
                                onOpenReleasePage()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Open release notes",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
