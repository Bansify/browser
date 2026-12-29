package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AppLockState
import com.bansify.browser.data.AppLockTimeout
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.PinVerifyResult
import com.bansify.browser.data.StartupProfileMode
import com.bansify.browser.feedback.BansifyFeedback

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppLockSettingsSheet(
    lockState: AppLockState,
    profiles: List<BrowserProfile>,
    startupProfileMode: StartupProfileMode,
    onDismiss: () -> Unit,
    onSetupPin: (pin: String, pinLength: Int) -> Boolean,
    onChangePin: (currentPin: String, newPin: String, newPinLength: Int) -> PinVerifyResult,
    onVerifyPin: (String) -> PinVerifyResult,
    onDisableLock: () -> Unit,
    onSetApplyToAllProfiles: (Boolean) -> Unit,
    onSetProfileLocked: (profileId: String, locked: Boolean) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetTimeout: (AppLockTimeout) -> Unit,
    onSetDefaultProfile: (String) -> Unit,
    onSetStartupProfileMode: (StartupProfileMode) -> Unit,
    onLockNow: () -> Unit
) {
    var dialogMode by remember { mutableStateOf(AppLockDialogMode.NONE) }
    var verifyTitle by remember { mutableStateOf("") }
    var verifyMessage by remember { mutableStateOf("") }
    var pendingVerifiedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requirePinVerification(title: String, message: String, onVerified: () -> Unit) {
        verifyTitle = title
        verifyMessage = message
        pendingVerifiedAction = onVerified
        dialogMode = AppLockDialogMode.VERIFY
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("app_lock_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_lock_settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = lockState.summaryLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (lockState.isEnabled) {
                    TextButton(
                        onClick = {
                            BansifyFeedback.click()
                            onDismiss()
                            onLockNow()
                        },
                        modifier = Modifier.testTag("app_lock_lock_now_button")
                    ) {
                        Text("Lock now")
                    }
                }
            }

            // 1. Master App Lock toggle card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_lock_enable_title),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.app_lock_enable_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockState.isEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    dialogMode = AppLockDialogMode.SETUP
                                } else {
                                    requirePinVerification(
                                        title = "Turn off App lock",
                                        message = "Enter your current PIN to turn off Browser App lock."
                                    ) {
                                        onDisableLock()
                                    }
                                }
                            },
                            modifier = Modifier.testTag("app_lock_master_switch")
                        )
                    }

                    if (lockState.isEnabled) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { dialogMode = AppLockDialogMode.CHANGE }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("app_lock_change_pin_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Password,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_lock_change_pin),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${lockState.pinLength}-digit local PIN · separate from Sync PIN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_lock_biometric_toggle_title),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.app_lock_biometric_toggle_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = lockState.biometricEnabled,
                                onCheckedChange = onSetBiometricEnabled,
                                modifier = Modifier.testTag("app_lock_biometric_switch")
                            )
                        }
                    }
                }
            }

            // 2. Auto-lock timeout
            if (lockState.isEnabled) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_lock_timeout_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLockTimeout.entries.forEach { timeout ->
                                FilterChip(
                                    selected = lockState.timeout == timeout,
                                    onClick = {
                                        BansifyFeedback.selection()
                                        onSetTimeout(timeout)
                                    },
                                    label = { Text(timeout.label) },
                                    modifier = Modifier.testTag("app_lock_timeout_${timeout.storageKey}")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Apply to all profiles (Default ON) + per-profile toggles
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_lock_apply_all_title),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.app_lock_apply_all_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockState.applyToAllProfiles,
                            onCheckedChange = { applyAll ->
                                if (!applyAll && lockState.isEnabled) {
                                    requirePinVerification(
                                        title = "Customize per profile",
                                        message = "Enter your PIN before turning off protection for all profiles."
                                    ) {
                                        onSetApplyToAllProfiles(false)
                                    }
                                } else {
                                    onSetApplyToAllProfiles(applyAll)
                                }
                            },
                            modifier = Modifier.testTag("app_lock_apply_all_switch")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    profiles.forEachIndexed { idx, profile ->
                        val profileLocked = lockState.isProfileProtected(profile.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(profile.avatarColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = profile.initial,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = profile.name,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (profile.isDefault) {
                                        ProfileMainBadge()
                                    }
                                }
                                Text(
                                    text = when {
                                        !lockState.isEnabled -> "Enable App lock above to protect"
                                        profileLocked -> "Locked with PIN"
                                        else -> "Unlocked (no PIN required)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (profiles.size > 1) {
                                IconButton(
                                    onClick = {
                                        BansifyFeedback.selection()
                                        onSetDefaultProfile(profile.id)
                                    },
                                    modifier = Modifier.testTag("profile_set_main_${profile.id}")
                                ) {
                                    Icon(
                                        imageVector = if (profile.isDefault) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                        contentDescription = if (profile.isDefault) "Main profile" else "Set as Main profile",
                                        tint = if (profile.isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = if (lockState.isEnabled) profileLocked else !lockState.exemptProfileIds.contains(profile.id) && lockState.applyToAllProfiles,
                                enabled = lockState.isEnabled,
                                onCheckedChange = { wantLocked ->
                                    if (!wantLocked && lockState.isEnabled) {
                                        requirePinVerification(
                                            title = "Remove lock for ${profile.name}",
                                            message = "Enter your current PIN to leave this profile unlocked."
                                        ) {
                                            onSetProfileLocked(profile.id, false)
                                        }
                                    } else {
                                        onSetProfileLocked(profile.id, wantLocked)
                                    }
                                },
                                modifier = Modifier.testTag("profile_lock_switch_${profile.id}")
                            )
                        }
                        if (idx < profiles.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }

            // 4. Startup profile behavior
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.profile_startup_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = stringResource(R.string.profile_startup_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StartupProfileMode.entries.forEach { mode ->
                            FilterChip(
                                selected = startupProfileMode == mode,
                                onClick = {
                                    BansifyFeedback.selection()
                                    onSetStartupProfileMode(mode)
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("profile_startup_mode_${mode.storageKey}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    AppLockSetupOrChangeDialog(
        mode = dialogMode,
        currentPinLength = lockState.pinLength,
        lockedUntilMs = lockState.lockedUntilMs,
        verifyTitle = verifyTitle,
        verifyMessage = verifyMessage,
        onDismiss = {
            dialogMode = AppLockDialogMode.NONE
            pendingVerifiedAction = null
        },
        onSetupConfirm = { pin, pinLength -> onSetupPin(pin, pinLength) },
        onChangeConfirm = { current, next, len -> onChangePin(current, next, len) },
        onVerifyConfirm = { pin ->
            val res = onVerifyPin(pin)
            if (res is PinVerifyResult.Success) {
                pendingVerifiedAction?.invoke()
                pendingVerifiedAction = null
            }
            res
        }
    )
}
