package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.VaultBadge
import com.bansify.browser.data.VaultSnapshot

internal enum class RecoveryFlowStep {
    EXPLAINER,
    SHOW_WORDS,
    CONFIRM_WORDS,
    NO_SCREEN_LOCK,
    BIOMETRIC_UNLOCK,
    DONE,
    UNLOCK_NEW_DEVICE,
    LOST_KEY
}

/**
 * Calm entry row card for Settings → Autofill and passwords (Part E1).
 * Uses neutral/tonal styling (never red error styling) for Off/Locked states.
 */
@Composable
internal fun RecoveryKeyEntryRow(
    snapshot: VaultSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeText = when (snapshot.badge) {
        VaultBadge.ON -> stringResource(R.string.recovery_key_badge_on)
        VaultBadge.LOCKED -> stringResource(R.string.recovery_key_badge_locked)
        VaultBadge.OFF -> stringResource(R.string.recovery_key_badge_off)
    }
    val subtitle = when (snapshot.badge) {
        VaultBadge.ON -> stringResource(R.string.recovery_key_subtitle_on)
        VaultBadge.LOCKED -> stringResource(R.string.recovery_key_subtitle_locked)
        VaultBadge.OFF -> stringResource(R.string.recovery_key_subtitle_off)
    }
    val badgeContainer = when (snapshot.badge) {
        VaultBadge.ON -> MaterialTheme.colorScheme.primaryContainer
        VaultBadge.LOCKED -> MaterialTheme.colorScheme.secondaryContainer
        VaultBadge.OFF -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeContent = when (snapshot.badge) {
        VaultBadge.ON -> MaterialTheme.colorScheme.onPrimaryContainer
        VaultBadge.LOCKED -> MaterialTheme.colorScheme.onSecondaryContainer
        VaultBadge.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("recovery_key_entry_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recovery_key_row_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeContent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
internal fun RecoveryWordGrid(words: List<String>) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 360.dp || fontScale >= 1.35f) 2 else 4
        val rows = words.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEachIndexed { rowIdx, rowWords ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowWords.forEachIndexed { colIdx, word ->
                        val number = rowIdx * columns + colIdx + 1
                        val cd = stringResource(R.string.recovery_key_word_cd_fmt, number, word)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = cd }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                Text(
                                    text = "$number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = word,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    repeat(columns - rowWords.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
