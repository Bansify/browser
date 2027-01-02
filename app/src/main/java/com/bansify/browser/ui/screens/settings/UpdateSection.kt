package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod
import com.bansify.browser.updater.UpdateState

/**
 * "Check for updates" block for Settings -> About.
 *
 *Build-variant aware: displays whether the app checks Debug (`*-Debug.apk`) or Release
 * (`*-Release.apk`) GitHub assets, shows release notes & file size when an update is available,
 * supports cancelling an in-progress download, retrying a failed download, and opening the full
 * Update Screen.
 */
@Composable
fun BansifyUpdateCard(
    state: UpdateState,
    autoCheck: Boolean,
    showPopup: Boolean,
    includeBetaUpdates: Boolean = false,
    installMethod: UpdateInstallMethod = UpdateInstallMethod.AUTO,
    shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    isInstallingWithShizuku: Boolean = false,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenPlay: () -> Unit,
    onSetAutoCheck: (Boolean) -> Unit,
    onSetShowPopup: (Boolean) -> Unit,
    onSetIncludeBetaUpdates: (Boolean) -> Unit = {},
    onSelectInstallMethod: (UpdateInstallMethod) -> Unit = {},
    onRequestShizukuPermission: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val containerHigh = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    val fromPlay = (state as? UpdateState.Available)?.fromPlay == true
    val selfUpdateEnabled = BuildConfig.SELF_UPDATE_ENABLED
    val isPlayManaged = fromPlay || !selfUpdateEnabled
    val activeRelease = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.ReadyToInstall -> state.release
        is UpdateState.Failed -> state.release
        else -> null
    }

    val title = when (state) {
        is UpdateState.Available -> stringResource(R.string.update_title_available_fmt, state.release.versionName)
        is UpdateState.ReadyToInstall -> stringResource(R.string.update_title_ready)
        is UpdateState.Downloading -> stringResource(R.string.update_title_downloading_fmt, (state.progress * 100).toInt())
        is UpdateState.Checking -> stringResource(R.string.update_title_checking)
        is UpdateState.UpToDate -> stringResource(R.string.update_title_up_to_date)
        is UpdateState.Failed -> stringResource(R.string.update_title_failed)
        else -> stringResource(R.string.update_title_default)
    }
    val subtitle = when {
        isPlayManaged -> stringResource(R.string.update_sub_play_store)
        state is UpdateState.ReadyToInstall -> stringResource(R.string.update_sub_ready)
        state is UpdateState.Failed -> state.message
        state is UpdateState.Available -> {
            val sizeLabel = if (state.release.sizeBytes > 0L) {
                " (${UrlUtils.formatFileSize(state.release.sizeBytes)})"
            } else ""
            "${state.release.whatsChangedSummary}$sizeLabel"
        }
        else -> stringResource(R.string.update_sub_default)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, BansifyTokens.CardShape)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isPlayManaged && (activeRelease?.isPrerelease == true || includeBetaUpdates)) {
                    Surface(
                        shape = BansifyTokens.FullShape,
                        color = BansifyTokens.CardPurple
                    ) {
                        Text(
                            text = if (activeRelease?.isPrerelease == true) "BETA PRE-RELEASE" else "BETA ON",
                            color = BansifyTokens.OnCardPurple,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Surface(
                    shape = BansifyTokens.FullShape,
                    color = if (BuildConfig.DEBUG) BansifyTokens.CardPeach else BansifyTokens.CardMint
                ) {
                    Text(
                        text = when {
                            BuildConfig.DEBUG -> "DEBUG CHANNEL"
                            isPlayManaged -> "PLAY STORE"
                            else -> "RELEASE CHANNEL"
                        },
                        color = if (BuildConfig.DEBUG) BansifyTokens.OnCardPeach else BansifyTokens.OnCardMint,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = onVariant, fontSize = 13.sp)

        if (state is UpdateState.Downloading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                color = accent,
                trackColor = containerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(BansifyTokens.FullShape)
            )
        }

        Spacer(Modifier.height(12.dp))

        val actionLabel = when {
            isInstallingWithShizuku -> stringResource(R.string.update_action_installing_shizuku)
            isPlayManaged -> stringResource(R.string.update_action_open_play)
            state is UpdateState.ReadyToInstall -> stringResource(R.string.update_action_install)
            state is UpdateState.Downloading -> "Cancel download"
            state is UpdateState.Failed && state.release != null -> "Retry download"
            state is UpdateState.Available -> stringResource(R.string.update_action_download)
            else -> stringResource(R.string.update_action_check_now)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(BansifyTokens.PillShape)
                    .background(containerHigh)
                    .clickable(enabled = !isInstallingWithShizuku) {
                        when {
                            isPlayManaged -> onOpenPlay()
                            state is UpdateState.ReadyToInstall -> onInstall()
                            state is UpdateState.Downloading -> onCancelDownload()
                            state is UpdateState.Failed && state.release != null -> onDownload()
                            state is UpdateState.Available -> onDownload()
                            else -> onCheck()
                        }
                    }
                    .testTag("settings_about_update_primary_button")
                    .padding(vertical = 12.dp, horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            if (activeRelease != null) {
                Box(
                    modifier = Modifier
                        .clip(BansifyTokens.PillShape)
                        .background(containerHigh)
                        .clickable(onClick = onOpenUpdateSheet)
                        .testTag("settings_about_update_details_button")
                        .padding(vertical = 12.dp, horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Release details",
                        color = onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (!isPlayManaged) {
            Spacer(Modifier.height(12.dp))

            UpdateSwitchRow(
                title = stringResource(R.string.update_switch_auto_title),
                subtitle = stringResource(R.string.update_switch_auto_sub),
                checked = autoCheck,
                onSurface = onSurface,
                onVariant = onVariant,
                onCheckedChange = onSetAutoCheck
            )
            UpdateSwitchRow(
                title = stringResource(R.string.update_switch_popup_title),
                subtitle = stringResource(R.string.update_switch_popup_sub),
                checked = showPopup,
                onSurface = onSurface,
                onVariant = onVariant,
                onCheckedChange = onSetShowPopup,
                switchTestTag = "settings_update_popup_switch"
            )
            UpdateSwitchRow(
                title = stringResource(R.string.update_switch_beta_title),
                subtitle = stringResource(R.string.update_switch_beta_sub),
                checked = includeBetaUpdates,
                onSurface = onSurface,
                onVariant = onVariant,
                onCheckedChange = onSetIncludeBetaUpdates,
                switchTestTag = "settings_update_beta_switch"
            )

            Spacer(Modifier.height(12.dp))
            UpdateInstallMethodSelector(
                selectedMethod = installMethod,
                shizukuStatus = shizukuStatus,
                onSelectMethod = onSelectInstallMethod,
                onRequestShizukuPermission = onRequestShizukuPermission,
                compact = false
            )
        }
    }
}

@Composable
private fun UpdateSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onSurface: androidx.compose.ui.graphics.Color,
    onVariant: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = onSurface, fontSize = 14.sp)
            Text(subtitle, color = onVariant, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag.isNotEmpty()) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}
