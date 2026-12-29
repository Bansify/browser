package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.SecureGreen
import com.bansify.browser.ui.theme.SecureGreenDark
import com.bansify.browser.viewmodel.SyncPinUiState

/**
 * Shared Sync PIN status & action card used in both Bansify Account and Autofill & Passwords settings.
 */
@Composable
internal fun SyncPinEntryCard(
    uiState: SyncPinUiState,
    onActionClick: () -> Unit,
    onResetClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String = "sync_pin_entry_row"
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val cooldownSec = rememberCooldownRemainingSeconds(uiState.lockedUntil)
    val inCooldown = cooldownSec > 0L && !uiState.permanentlyLocked

    val badgeLabel = when {
        uiState.permanentlyLocked -> "Locked"
        inCooldown -> formatCooldownTime(cooldownSec)
        uiState.isUnlockedLocally -> "Active"
        uiState.vaultExistsOnServer -> "Unlock"
        else -> "Set PIN"
    }
    val actionLabel = when {
        uiState.permanentlyLocked -> "Reset"
        uiState.isUnlockedLocally -> "Change"
        uiState.vaultExistsOnServer -> "Unlock"
        else -> "Set PIN"
    }
    val title = when {
        uiState.permanentlyLocked -> "Sync PIN permanently locked"
        inCooldown -> "Sync PIN cooling down"
        uiState.isUnlockedLocally -> "6-digit Sync PIN active"
        uiState.vaultExistsOnServer -> "Unlock synced passwords"
        else -> "Encryption Sync PIN"
    }
    val subtitle = when {
        uiState.permanentlyLocked ->
            "Too many wrong attempts (${uiState.maxAttempts}/${uiState.maxAttempts}). Reset cloud vault to create a new PIN."
        inCooldown ->
            "Wait ${formatCooldownTime(cooldownSec)} before trying again (${uiState.attemptsRemaining} tries left)."
        uiState.isUnlockedLocally ->
            if (uiState.pepperProtected) {
                "End-to-end encrypted with server-side secret protection & 10-attempt lockout."
            } else {
                "Passwords & autofills are end-to-end encrypted. Account password resets never break them."
            }
        uiState.vaultExistsOnServer ->
            "Enter your 6-digit Sync PIN once on this phone to decrypt saved logins."
        else ->
            "Simple 6-digit PIN with end-to-end encryption and 10-attempt lockout protection."
    }
    val green = if (isDark) SecureGreenDark else SecureGreen
    val accentBg = when {
        uiState.permanentlyLocked -> MaterialTheme.colorScheme.errorContainer
        inCooldown || uiState.vaultExistsOnServer && !uiState.isUnlockedLocally -> MaterialTheme.colorScheme.tertiaryContainer
        uiState.isUnlockedLocally -> green.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val accentFg = when {
        uiState.permanentlyLocked -> MaterialTheme.colorScheme.onErrorContainer
        inCooldown || uiState.vaultExistsOnServer && !uiState.isUnlockedLocally -> MaterialTheme.colorScheme.onTertiaryContainer
        uiState.isUnlockedLocally -> green
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val icon = when {
        uiState.permanentlyLocked || inCooldown -> Icons.Outlined.WarningAmber
        uiState.isUnlockedLocally -> Icons.Outlined.Shield
        uiState.vaultExistsOnServer -> Icons.Outlined.Lock
        else -> Icons.Outlined.LockOpen
    }

    Surface(
        onClick = onActionClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentBg
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accentFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onResetClick != null && (uiState.isUnlockedLocally || uiState.vaultExistsOnServer)) {
                    TextButton(
                        onClick = onResetClick,
                        modifier = Modifier.testTag("${testTag}_reset_button")
                    ) {
                        Text("Forgot / Reset", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                FilledTonalButton(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("${testTag}_action_button")
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
