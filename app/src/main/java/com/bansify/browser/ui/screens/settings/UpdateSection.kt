package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.updater.UpdateState
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * "Check for updates" block for Settings -> About.
 *
 * The wording follows the install source: a Play-installed app must update through Play, a
 * sideloaded APK downloads from the release feed (or opens the release page when built with
 * `-PselfUpdateEnabled=false` for FOSS stores). Both share the same two switches.
 */
@Composable
fun BansifyUpdateCard(
    state: UpdateState,
    autoCheck: Boolean,
    showPopup: Boolean,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenPlay: () -> Unit,
    onSetAutoCheck: (Boolean) -> Unit,
    onSetShowPopup: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    val fromPlay = (state as? UpdateState.Available)?.fromPlay == true
    val selfUpdateEnabled = BuildConfig.SELF_UPDATE_ENABLED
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
        fromPlay -> stringResource(R.string.update_sub_play_store)
        !selfUpdateEnabled && state is UpdateState.Available -> stringResource(R.string.update_sub_release_page)
        state is UpdateState.ReadyToInstall -> stringResource(R.string.update_sub_ready)
        state is UpdateState.Failed -> state.message
        else -> stringResource(R.string.update_sub_default)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, BansifyTokens.CardShape)
            .padding(16.dp)
    ) {
        Text(title, color = onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = onVariant, fontSize = 13.sp)

        Spacer(Modifier.height(12.dp))

        val actionLabel = when {
            state is UpdateState.ReadyToInstall -> stringResource(R.string.update_action_install)
            fromPlay -> stringResource(R.string.update_action_open_play)
            !selfUpdateEnabled && state is UpdateState.Available -> stringResource(R.string.update_action_open_release_page)
            state is UpdateState.Downloading -> stringResource(R.string.update_action_downloading)
            state is UpdateState.Available -> stringResource(R.string.update_action_download)
            else -> stringResource(R.string.update_action_check_now)
        }
        Text(
            text = actionLabel,
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh, BansifyTokens.PillShape)
                .clickable {
                    when {
                        state is UpdateState.ReadyToInstall -> onInstall()
                        fromPlay -> onOpenPlay()
                        state is UpdateState.Downloading -> Unit
                        state is UpdateState.Available -> onDownload()
                        else -> onCheck()
                    }
                }
                .padding(vertical = 12.dp, horizontal = 16.dp)
        )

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
            onCheckedChange = onSetShowPopup
        )
    }
}

@Composable
private fun UpdateSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onSurface: androidx.compose.ui.graphics.Color,
    onVariant: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
