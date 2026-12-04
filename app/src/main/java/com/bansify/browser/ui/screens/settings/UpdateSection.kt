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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.updater.UpdateState
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * "Check for updates" block for Settings -> About.
 *
 * The wording follows the install source: a Play-installed app must update through Play, a
 * sideloaded APK downloads from the release feed. Both share the same two switches.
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
    val title = when (state) {
        is UpdateState.Available -> "Update available: v${state.release.versionName}"
        is UpdateState.ReadyToInstall -> "Update ready to install"
        is UpdateState.Downloading -> "Downloading… ${(state.progress * 100).toInt()}%"
        is UpdateState.Checking -> "Checking for updates…"
        is UpdateState.UpToDate -> "You are up to date"
        is UpdateState.Failed -> "Update check failed"
        else -> "Check for updates"
    }
    val subtitle = when {
        fromPlay -> "Update with Play Store"
        state is UpdateState.ReadyToInstall -> "Downloaded and verified. Install it now."
        state is UpdateState.Failed -> state.message
        else -> "Check with latest release"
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
            state is UpdateState.ReadyToInstall -> "Install update"
            fromPlay -> "Open Play Store"
            state is UpdateState.Downloading -> "Downloading…"
            else -> "Check now"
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
            title = "Auto update",
            subtitle = "Check for a new build every time Bansify opens",
            checked = autoCheck,
            onSurface = onSurface,
            onVariant = onVariant,
            onCheckedChange = onSetAutoCheck
        )
        UpdateSwitchRow(
            title = "Show popup when a new update is available",
            subtitle = "Otherwise the update waits in this screen",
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
