package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.updater.ReleaseAnnouncement
import com.bansify.browser.updater.UpdateState

/**
 * Dedicated in-app **Browser Updates & Alerts** center.
 *
 * Distinct from website / push notification permissions (Settings -> Notifications):
 * surfaces app update status, rich categorized release catalogs, and live browser engine
 * & shield status styled with onboarding-style full-pill (`CircleShape`) actions.
 */
@Composable
fun BrowserAlertsScreen(
    updateState: UpdateState,
    announcements: List<ReleaseAnnouncement>,
    isLoadingAnnouncements: Boolean,
    isLoadingMoreAnnouncements: Boolean = false,
    hasMoreAnnouncements: Boolean = false,
    announcementsError: String?,
    settings: BrowserSettings,
    etpBlockedCount: Long,
    recentWebNotifications: List<WebNotificationManager.RecentWebNotification> = emptyList(),
    focusReleaseTag: String? = null,
    onClearRecentWebNotifications: () -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit = {},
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
    val listState = rememberLazyListState()

    val cleanFocusTag = remember(focusReleaseTag) {
        focusReleaseTag?.removePrefix("v")?.trim()?.takeIf { it.isNotBlank() }
    }
    val focusedReleaseIndex = remember(cleanFocusTag, announcements) {
        if (cleanFocusTag == null) {
            -1
        } else {
            announcements.indexOfFirst { it.cleanTag.equals(cleanFocusTag, ignoreCase = true) }
        }
    }

    val recentWebSectionItemCount = if (recentWebNotifications.isNotEmpty()) {
        1 + recentWebNotifications.take(6).size
    } else {
        0
    }
    val releasesStartListIndex = 4 + recentWebSectionItemCount + 1

    LaunchedEffect(cleanFocusTag, focusedReleaseIndex) {
        if (cleanFocusTag != null && focusedReleaseIndex >= 0) {
            listState.animateScrollToItem(releasesStartListIndex + focusedReleaseIndex)
        }
    }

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
            backTestTag = "browser_alerts_back_button"
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "alerts_scope_banner") {
                AlertsScopeBanner()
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.browser_alerts_status_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = {
                            onCheckForUpdates()
                            onRefresh()
                        },
                        modifier = Modifier.testTag("browser_alerts_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.browser_alerts_check_now))
                    }
                }
            }

            item(key = "alerts_browser_status_card") {
                AlertsBrowserStatusCard(
                    settings = settings,
                    etpBlockedCount = etpBlockedCount
                )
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
                        Surface(
                            onClick = {
                                BansifyFeedback.click()
                                onClearRecentWebNotifications()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.clear_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = recentWebNotifications.take(6),
                    key = { idx, item -> "web_notif_${item.id}_$idx" }
                ) { index, notif ->
                    RecentWebNotificationAlertRow(
                        index = index,
                        totalCount = recentWebNotifications.take(6).size,
                        notif = notif,
                        onOpenUrl = onOpenUrl
                    )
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
                    } else if (announcements.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "Showing ${announcements.size}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (announcements.isEmpty() && !isLoadingAnnouncements) {
                item(key = "alerts_releases_empty") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AlertsPillButton(
                                    label = "Retry",
                                    isPrimary = true,
                                    onClick = onRefresh,
                                    modifier = Modifier.weight(1f)
                                )
                                if (BuildConfig.SELF_UPDATE_ENABLED) {
                                    AlertsPillButton(
                                        label = "Open Releases",
                                        isPrimary = false,
                                        onClick = { onOpenUrl("https://github.com/Bansify/browser/releases") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val activeReleaseTag = when (updateState) {
                    is UpdateState.Available -> updateState.release.versionName.removePrefix("v").trim()
                    is UpdateState.ReadyToInstall -> updateState.version.removePrefix("v").trim()
                    is UpdateState.Downloading -> updateState.release?.versionName?.removePrefix("v")?.trim()
                    else -> null
                }

                itemsIndexed(
                    items = announcements,
                    key = { _, item -> "release_${item.tag}" }
                ) { index, item ->
                    val isInstalled = item.cleanTag.equals(
                        BuildConfig.VERSION_NAME.removePrefix("v"),
                        ignoreCase = true
                    )
                    val isPendingUpdate = activeReleaseTag != null &&
                        item.cleanTag.equals(activeReleaseTag, ignoreCase = true)
                    val isFocused = cleanFocusTag != null &&
                        item.cleanTag.equals(cleanFocusTag, ignoreCase = true)

                    ReleaseAnnouncementCard(
                        index = index,
                        totalCount = announcements.size,
                        announcement = item,
                        isInstalled = isInstalled,
                        isPendingUpdate = isPendingUpdate,
                        isFocused = isFocused,
                        onOpenUrl = onOpenUrl,
                        onOpenReleasePage = { onOpenUrl(item.htmlUrl) }
                    )
                }

                if (hasMoreAnnouncements) {
                    item(key = "alerts_releases_load_more") {
                        Surface(
                            onClick = {
                                if (!isLoadingMoreAnnouncements) {
                                    BansifyFeedback.click()
                                    onLoadMore()
                                }
                            },
                            enabled = !isLoadingMoreAnnouncements,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("browser_alerts_load_more_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLoadingMoreAnnouncements) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Loading older releases…",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Load more releases (10)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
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
