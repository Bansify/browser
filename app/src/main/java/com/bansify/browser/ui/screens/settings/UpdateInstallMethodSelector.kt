package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.tv.tvFocusRing
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod

/**
 * Reusable Material 3 + Android TV D-pad friendly selector for [UpdateInstallMethod],
 * plus a live Shizuku status badge and permission grant action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdateInstallMethodSelector(
    selectedMethod: UpdateInstallMethod,
    shizukuStatus: ShizukuStatus,
    onSelectMethod: (UpdateInstallMethod) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        if (!compact) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.update_install_method_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.update_install_method_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.update_install_method_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ShizukuStatusBadge(status = shizukuStatus)
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UpdateInstallMethod.entries.forEach { method ->
                val isSelected = method == selectedMethod
                val labelRes = when (method) {
                    UpdateInstallMethod.AUTO -> R.string.update_install_method_auto
                    UpdateInstallMethod.SYSTEM_INSTALLER -> R.string.update_install_method_system
                    UpdateInstallMethod.SHIZUKU -> R.string.update_install_method_shizuku
                    UpdateInstallMethod.RELEASE_PAGE -> R.string.update_install_method_release_page
                }
                val tag = "update_install_method_${method.storageKey}"
                Surface(
                    onClick = {
                        BansifyFeedback.click()
                        onSelectMethod(method)
                    },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tvFocusRing(shape = CircleShape)
                        .semantics { selected = isSelected }
                        .testTag(tag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = if (compact) 14.dp else 16.dp)
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            fontSize = if (compact) 13.sp else 13.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (!compact) {
            val descRes = when (selectedMethod) {
                UpdateInstallMethod.AUTO -> R.string.update_install_method_auto_desc
                UpdateInstallMethod.SYSTEM_INSTALLER -> R.string.update_install_method_system_desc
                UpdateInstallMethod.SHIZUKU -> R.string.update_install_method_shizuku_desc
                UpdateInstallMethod.RELEASE_PAGE -> R.string.update_install_method_release_page_desc
            }
            Text(
                text = stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShizukuStatusBadge(status = shizukuStatus)
                if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        onClick = {
                            BansifyFeedback.click()
                            onRequestShizukuPermission()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .tvFocusRing(shape = RoundedCornerShape(14.dp))
                            .testTag("update_shizuku_grant_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.update_shizuku_grant_action),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else if (selectedMethod == UpdateInstallMethod.SHIZUKU &&
            shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED
        ) {
            Surface(
                onClick = {
                    BansifyFeedback.click()
                    onRequestShizukuPermission()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .tvFocusRing(shape = CircleShape)
                    .testTag("update_shizuku_grant_button")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.update_shizuku_grant_action),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ShizukuStatusBadge(status: ShizukuStatus) {
    val labelRes = when (status) {
        ShizukuStatus.READY -> R.string.update_shizuku_status_ready
        ShizukuStatus.PERMISSION_REQUIRED -> R.string.update_shizuku_status_permission
        ShizukuStatus.NOT_RUNNING -> R.string.update_shizuku_status_stopped
        ShizukuStatus.NOT_INSTALLED -> R.string.update_shizuku_status_missing
    }
    val icon = when (status) {
        ShizukuStatus.READY -> Icons.Outlined.CheckCircle
        ShizukuStatus.PERMISSION_REQUIRED -> Icons.Outlined.Key
        ShizukuStatus.NOT_RUNNING -> Icons.Outlined.PlayArrow
        ShizukuStatus.NOT_INSTALLED -> Icons.Outlined.ErrorOutline
    }
    val container = when (status) {
        ShizukuStatus.READY -> MaterialTheme.colorScheme.tertiaryContainer
        ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when (status) {
        ShizukuStatus.READY -> MaterialTheme.colorScheme.onTertiaryContainer
        ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier.testTag("update_shizuku_status_chip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(labelRes),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
