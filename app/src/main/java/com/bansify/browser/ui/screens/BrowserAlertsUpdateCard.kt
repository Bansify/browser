package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.expressiveCardColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.updater.UpdateState

@Composable
internal fun AlertsScopeBanner() {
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

@Composable
internal fun AlertsBrowserStatusCard(
    settings: BrowserSettings,
    etpBlockedCount: Long
) {
    val engineLabel = "Mozilla GeckoView Engine"
    val shieldSummary = buildString {
        append("ETP ${settings.geckoEtpLevel.label}")
        if (etpBlockedCount > 0L) append(" ($etpBlockedCount blocked)")
        append(" • ")
        append(if (settings.httpsFirstEnabled) "HTTPS-First on" else "HTTPS-First off")
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = expressiveCardColor(),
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

@Composable
internal fun RecentWebNotificationAlertRow(
    index: Int,
    totalCount: Int,
    notif: WebNotificationManager.RecentWebNotification,
    onOpenUrl: (String) -> Unit
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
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

@Composable
internal fun AlertsPillButton(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
        isDestructive -> MaterialTheme.colorScheme.errorContainer
        isPrimary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isDestructive -> MaterialTheme.colorScheme.onErrorContainer
        isPrimary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = {
            if (enabled) {
                BansifyFeedback.click()
                onClick()
            }
        },
        enabled = enabled,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
            }
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun BrowserUpdateNotificationCard(
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateSheet: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isHighlighted = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.ReadyToInstall

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.72f)
        } else {
            expressiveCardColor()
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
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
                    val isPlayManaged = !BuildConfig.SELF_UPDATE_ENABLED ||
                        (updateState as? UpdateState.Available)?.fromPlay == true
                    val detail = when (updateState) {
                        is UpdateState.Available -> {
                            if (isPlayManaged) {
                                stringResource(R.string.update_sub_play_store)
                            } else {
                                val sizeLabel = if (updateState.release.sizeBytes > 0L) {
                                    UrlUtils.formatFileSize(updateState.release.sizeBytes)
                                } else {
                                    "Signed APK"
                                }
                                "Version v${updateState.release.versionName.removePrefix("v")} ($sizeLabel) • Review full catalog below"
                            }
                        }
                        is UpdateState.Downloading -> {
                            if (updateState.totalBytes > 0L) {
                                "${UrlUtils.formatFileSize(updateState.downloadedBytes)} / ${UrlUtils.formatFileSize(updateState.totalBytes)}"
                            } else {
                                UrlUtils.formatFileSize(updateState.downloadedBytes)
                            }
                        }
                        is UpdateState.ReadyToInstall -> "Verified APK is downloaded and ready to install."
                        is UpdateState.Checking -> if (isPlayManaged) "Checking Google Play…" else "Contacting Bansify GitHub Releases…"
                        is UpdateState.UpToDate -> "Running latest build v${updateState.currentVersion.removePrefix("v")}"
                        is UpdateState.Failed -> updateState.message
                        UpdateState.Idle -> {
                            if (isPlayManaged) {
                                "Installed v${BuildConfig.VERSION_NAME} • Updates managed by Google Play"
                            } else {
                                "Installed v${BuildConfig.VERSION_NAME} (${BuildConfig.ENGINE_VARIANT})"
                            }
                        }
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
                        .height(7.dp)
                        .clip(CircleShape)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isPlayManaged = !BuildConfig.SELF_UPDATE_ENABLED ||
                    (updateState as? UpdateState.Available)?.fromPlay == true
                when (updateState) {
                    is UpdateState.Available -> {
                        AlertsPillButton(
                            label = if (isPlayManaged) {
                                stringResource(R.string.update_action_open_play)
                            } else {
                                stringResource(R.string.update_sheet_download_install)
                            },
                            isPrimary = true,
                            icon = if (isPlayManaged) Icons.Outlined.SystemUpdate else Icons.Outlined.Download,
                            onClick = onDownloadUpdate,
                            modifier = Modifier.weight(1f)
                        )
                        AlertsPillButton(
                            label = "Sheet",
                            isPrimary = false,
                            onClick = onOpenUpdateSheet
                        )
                    }

                    is UpdateState.ReadyToInstall -> {
                        AlertsPillButton(
                            label = stringResource(R.string.update_sheet_install_now),
                            isPrimary = true,
                            icon = Icons.Outlined.SystemUpdate,
                            onClick = onInstallUpdate,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is UpdateState.Downloading -> {
                        AlertsPillButton(
                            label = stringResource(R.string.update_sheet_cancel_download),
                            isPrimary = false,
                            isDestructive = true,
                            icon = Icons.Outlined.Close,
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is UpdateState.Checking -> {
                        AlertsPillButton(
                            label = "Checking…",
                            isPrimary = false,
                            enabled = false,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        AlertsPillButton(
                            label = if (isPlayManaged) {
                                stringResource(R.string.update_action_open_play)
                            } else {
                                stringResource(R.string.browser_alerts_check_now)
                            },
                            isPrimary = isPlayManaged,
                            icon = if (isPlayManaged) Icons.Outlined.SystemUpdate else Icons.Outlined.Refresh,
                            onClick = onCheckForUpdates,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
