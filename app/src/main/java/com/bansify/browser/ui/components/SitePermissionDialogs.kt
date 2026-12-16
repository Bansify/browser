package com.bansify.browser.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bansify.browser.R
import com.bansify.browser.data.SitePermission
import com.bansify.browser.viewmodel.PendingSitePermission

@Composable
fun SitePermissionDialog(
    pending: PendingSitePermission,
    onAnswer: (grant: Boolean, remember: Boolean) -> Unit
) {
    val permission = pending.permission
    val originDisplay = pending.origin.ifBlank { stringResource(R.string.site_permission_default_origin) }
    val permLabel = when (permission) {
        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera_lower)
        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone_lower)
        SitePermission.LOCATION -> stringResource(R.string.site_permission_location_lower)
        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications_lower)
    }
    val permDesc = when (permission) {
        SitePermission.CAMERA -> stringResource(R.string.site_permission_camera_desc)
        SitePermission.MICROPHONE -> stringResource(R.string.site_permission_microphone_desc)
        SitePermission.LOCATION -> stringResource(R.string.site_permission_location_desc)
        SitePermission.NOTIFICATIONS -> stringResource(R.string.site_permission_notifications_desc)
    }
    AlertDialog(
        onDismissRequest = { onAnswer(false, false) },
        title = {
            Text(stringResource(R.string.site_permission_title_fmt, originDisplay, permLabel))
        },
        text = {
            Text(stringResource(R.string.site_permission_body_fmt, permDesc))
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true, true) }) {
                Text(stringResource(R.string.allow))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false, true) }) {
                Text(stringResource(R.string.block))
            }
        }
    )
}
