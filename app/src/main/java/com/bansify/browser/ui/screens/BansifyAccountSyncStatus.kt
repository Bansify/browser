package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.sync.CategorySyncState
import com.bansify.browser.sync.SyncCategory
import com.bansify.browser.sync.SyncCategoryStatus
import com.bansify.browser.viewmodel.SyncPinUiState

internal data class SyncRowVisual(
    val badge: String,
    val detailLabel: String?,
    val isActiveGreen: Boolean,
    val badgeTintOverride: Color?
)

@Composable
internal fun resolveSyncRowVisual(
    category: SyncCategory,
    active: Boolean,
    lastSyncedAt: Long,
    accountState: BansifyAccountState,
    requiresPin: Boolean,
    hasSyncPassphrase: Boolean,
    syncKeyUnreadable: Boolean,
    syncPinUiState: SyncPinUiState
): SyncRowVisual {
    val state = accountState.categoryStatuses[category] ?: CategorySyncState()
    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = MaterialTheme.colorScheme.tertiary
    val accentColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (!active) {
        return SyncRowVisual(
            badge = stringResource(R.string.account_badge_not_syncing),
            detailLabel = null,
            isActiveGreen = false,
            badgeTintOverride = null
        )
    }

    if (accountState.isSyncing) {
        return SyncRowVisual(
            badge = stringResource(R.string.account_badge_syncing),
            detailLabel = null,
            isActiveGreen = false,
            badgeTintOverride = accentColor
        )
    }

    if (requiresPin && !hasSyncPassphrase) {
        return if (syncKeyUnreadable) {
            SyncRowVisual(
                badge = stringResource(R.string.account_badge_error),
                detailLabel = "Sync key unreadable — re-enter your Sync PIN below",
                isActiveGreen = false,
                badgeTintOverride = errorColor
            )
        } else {
            SyncRowVisual(
                badge = stringResource(
                    if (syncPinUiState.vaultExistsOnServer) R.string.account_badge_unlock
                    else R.string.account_badge_set_pin
                ),
                detailLabel = if (syncPinUiState.vaultExistsOnServer) {
                    "Enter your Sync PIN below to unlock"
                } else {
                    "Set a 6-digit Sync PIN below to sync"
                },
                isActiveGreen = false,
                badgeTintOverride = warningColor
            )
        }
    }

    return when (state.status) {
        SyncCategoryStatus.AUTH_EXPIRED -> SyncRowVisual(
            badge = stringResource(R.string.account_badge_sign_in),
            detailLabel = "Session expired — sign in again to sync",
            isActiveGreen = false,
            badgeTintOverride = errorColor
        )
        SyncCategoryStatus.OFFLINE -> SyncRowVisual(
            badge = stringResource(R.string.account_badge_offline),
            detailLabel = "Offline — will retry when back online",
            isActiveGreen = false,
            badgeTintOverride = warningColor
        )
        SyncCategoryStatus.RATE_LIMITED -> SyncRowVisual(
            badge = stringResource(R.string.account_badge_rate_limited),
            detailLabel = "Rate limited — will retry shortly",
            isActiveGreen = false,
            badgeTintOverride = warningColor
        )
        SyncCategoryStatus.SERVER_ERROR -> SyncRowVisual(
            badge = stringResource(R.string.account_badge_error),
            detailLabel = "Server error — tap Sync now to retry",
            isActiveGreen = false,
            badgeTintOverride = errorColor
        )
        SyncCategoryStatus.NEEDS_PIN_UNLOCK -> SyncRowVisual(
            badge = stringResource(
                if (syncPinUiState.vaultExistsOnServer) R.string.account_badge_unlock
                else R.string.account_badge_set_pin
            ),
            detailLabel = if (category == SyncCategory.SETTINGS) {
                "Unlock your Sync PIN to decrypt older settings backup"
            } else {
                "Enter your Sync PIN below to unlock"
            },
            isActiveGreen = false,
            badgeTintOverride = warningColor
        )
        SyncCategoryStatus.DECRYPT_ERROR -> {
            val detail = when {
                state.reason == "unrecoverable_legacy_backup" ->
                    "Older backup couldn't be decrypted — re-upload this device's settings"
                state.reason == "key_unreadable" ->
                    "Sync key unreadable — re-enter your Sync PIN below"
                state.reason == "local_decrypt_failed" && state.warningCount > 0 ->
                    "${state.warningCount} local item(s) couldn't decrypt on this device"
                state.warningCount > 0 ->
                    "${state.warningCount} item(s) couldn't decrypt"
                else -> "Couldn't decrypt remote backup"
            }
            SyncRowVisual(
                badge = stringResource(R.string.account_badge_error),
                detailLabel = detail,
                isActiveGreen = false,
                badgeTintOverride = errorColor
            )
        }
        SyncCategoryStatus.SYNCED, SyncCategoryStatus.SYNCING, SyncCategoryStatus.IDLE -> {
            val ts = maxOf(lastSyncedAt, state.lastSyncedAt)
            if (ts > 0L) {
                SyncRowVisual(
                    badge = stringResource(R.string.account_badge_synced),
                    detailLabel = stringResource(R.string.account_last_synced_fmt, UrlUtils.formatSyncTimestamp(ts)),
                    isActiveGreen = true,
                    badgeTintOverride = null
                )
            } else {
                SyncRowVisual(
                    badge = stringResource(R.string.account_badge_pending),
                    detailLabel = stringResource(R.string.account_not_synced_yet),
                    isActiveGreen = false,
                    badgeTintOverride = mutedColor
                )
            }
        }
    }
}

@Composable
internal fun ReuploadSettingsRecoveryAction(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("bansify_reupload_settings_button")
    ) {
        Text(
            text = stringResource(R.string.account_reupload_settings),
            style = MaterialTheme.typography.labelLarge
        )
    }
}
