package com.bansify.browser.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.updater.RemoteRelease
import com.bansify.browser.updater.UpdateState

/**
 * Settings-style Expressive Material 3 Update Screen / Sheet giving the user full control
 * over app updates:
 * - Current version vs New version comparison
 * - Build variant awareness badge (`DEBUG` vs `RELEASE`) & verified APK file size
 * - "What's changed" summary + full GitHub Release notes
 * - Live download progress with percentage & Cancel, or Retry on failure
 * - [Download & Install], [Open on GitHub], [Skip this version], and [Remind me later] (24h)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateAvailableSheet(
    updateState: UpdateState,
    release: RemoteRelease,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    onDownloadAndInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReady: () -> Unit,
    onOpenOnGitHub: (String) -> Unit,
    onSkipThisVersion: (RemoteRelease) -> Unit,
    onRemindMeLater: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val tokens = BansifyTokens
    val sheetBg = if (isDark) tokens.DarkBackground else tokens.LightBackground
    val cardBg = if (isDark) tokens.DarkContainer else tokens.LightContainer
    val cardHighBg = if (isDark) tokens.DarkContainerHigh else tokens.LightContainerHigh
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
    val accent = if (isDark) tokens.DarkPrimary else tokens.LightPrimary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val variantLabel = if (BuildConfig.DEBUG) "DEBUG VARIANT" else "RELEASE VARIANT"
    val variantPastel = if (BuildConfig.DEBUG) {
        tokens.CardPeach to tokens.OnCardPeach
    } else {
        tokens.CardMint to tokens.OnCardMint
    }
    val formattedSize = if (release.sizeBytes > 0L) {
        UrlUtils.formatFileSize(release.sizeBytes)
    } else {
        "GitHub Release APK"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("update_available_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header Row with Variant Pill & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(tokens.CardBlue, tokens.BadgeShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = "Update available",
                            tint = tokens.OnCardBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Bansify Browser Update",
                            color = onSurface,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = tokens.FullShape,
                                color = variantPastel.first
                            ) {
                                Text(
                                    text = variantLabel,
                                    color = variantPastel.second,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (release.isPrerelease) {
                                Surface(
                                    shape = tokens.FullShape,
                                    color = tokens.CardPurple
                                ) {
                                    Text(
                                        text = "BETA",
                                        color = tokens.OnCardPurple,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "• $formattedSize",
                                color = onVariant,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cardHighBg)
                        .clickable(onClick = onDismiss)
                        .testTag("update_sheet_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close update screen",
                        tint = onVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 2. Current Version vs New Version Bento Comparison Card
            Surface(
                shape = tokens.CardShape,
                color = cardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "INSTALLED",
                            color = onVariant,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "v${currentVersionName.removePrefix("v")}",
                            color = onSurface,
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Build $currentVersionCode",
                            color = onVariant,
                            fontSize = 11.5.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(cardHighBg, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowForward,
                            contentDescription = "Upgrades to",
                            tint = accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = if (release.isPrerelease) "BETA RELEASE" else "NEW RELEASE",
                            color = accent,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "v${release.versionName.removePrefix("v")}",
                            color = accent,
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (release.versionCode > 0) "Build ${release.versionCode}" else release.assetName.ifBlank { "Signed APK" },
                            color = onVariant,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3. "What's changed" Summary Card
            Surface(
                shape = tokens.CardShape,
                color = cardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NewReleases,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "WHAT'S CHANGED",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    Text(
                        text = release.whatsChangedSummary,
                        color = onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp
                    )
                    if (release.releaseNotes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .background(cardHighBg, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = release.releaseNotes,
                                color = onVariant,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            // 4. Live Download Progress OR Error Banner
            when (updateState) {
                is UpdateState.Downloading -> {
                    val pct = (updateState.progress * 100f).toInt().coerceIn(0, 100)
                    val dlText = if (updateState.totalBytes > 0L) {
                        "${UrlUtils.formatFileSize(updateState.downloadedBytes)} / ${UrlUtils.formatFileSize(updateState.totalBytes)}"
                    } else {
                        UrlUtils.formatFileSize(updateState.downloadedBytes)
                    }
                    Surface(
                        shape = tokens.CardShape,
                        color = cardBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading package… $pct%",
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = dlText,
                                    color = onVariant,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            LinearProgressIndicator(
                                progress = { updateState.progress.coerceIn(0f, 1f) },
                                color = accent,
                                trackColor = cardHighBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(tokens.FullShape)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(tokens.PillShape)
                                    .background(tokens.CardRose.copy(alpha = 0.85f))
                                    .clickable(onClick = onCancelDownload)
                                    .testTag("update_cancel_download_button")
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Cancel download",
                                    color = tokens.OnCardRose,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                is UpdateState.Failed -> {
                    Surface(
                        shape = tokens.CardShape,
                        color = tokens.CardRose.copy(alpha = if (isDark) 0.25f else 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (isDark) tokens.CardRose else tokens.OnCardRose,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = updateState.message,
                                color = if (isDark) tokens.DarkOnSurface else tokens.OnCardRose,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                else -> Unit
            }

            // 5. Primary Action Button: [Download & Install] / [Install Update] / [Retry Download]
            if (updateState !is UpdateState.Downloading) {
                val isReadyToInstall = updateState is UpdateState.ReadyToInstall
                val isFailed = updateState is UpdateState.Failed
                val primaryLabel = when {
                    isReadyToInstall -> "Install Update Now"
                    isFailed -> "Retry Download & Install"
                    else -> "Download & Install ($formattedSize)"
                }
                val primaryIcon = when {
                    isReadyToInstall -> Icons.Outlined.SystemUpdate
                    isFailed -> Icons.Outlined.Refresh
                    else -> Icons.Outlined.Download
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.PillShape)
                        .background(accent)
                        .clickable {
                            if (isReadyToInstall) {
                                onInstallReady()
                            } else {
                                onDownloadAndInstall()
                            }
                        }
                        .testTag("update_download_install_button")
                        .padding(vertical = 14.dp, horizontal = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        tint = if (isDark) tokens.DarkBackground else tokens.LightBackground,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = primaryLabel,
                        color = if (isDark) tokens.DarkBackground else tokens.LightBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 6. Secondary Action Row: [Open on GitHub]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(tokens.PillShape)
                    .background(cardHighBg)
                    .clickable {
                        val url = release.releasePageUrl.ifBlank {
                            "https://github.com/Bansify/browser/releases/tag/v${release.versionName.removePrefix("v")}"
                        }
                        onOpenOnGitHub(url)
                    }
                    .testTag("update_open_github_button")
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = onSurface,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open on GitHub",
                    color = onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 7. User Dismissal Controls: [Remind me later] (24h) & [Skip this version]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tokens.PillShape)
                        .border(1.dp, onVariant.copy(alpha = 0.25f), tokens.PillShape)
                        .clickable(onClick = onRemindMeLater)
                        .testTag("update_remind_later_button")
                        .padding(vertical = 11.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = onVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Remind me later",
                        color = onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tokens.PillShape)
                        .border(1.dp, onVariant.copy(alpha = 0.25f), tokens.PillShape)
                        .clickable { onSkipThisVersion(release) }
                        .testTag("update_skip_version_button")
                        .padding(vertical = 11.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = null,
                        tint = onVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Skip this version",
                        color = onVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
