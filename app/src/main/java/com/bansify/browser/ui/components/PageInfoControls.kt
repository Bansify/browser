package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Compact status chips + live zoom stepper shown inside the unified Per-Site Settings Card
 * (`PageInfoBottomSheet`).
 */
@Composable
internal fun PageInfoStatsAndZoomSection(
    etpBlockedCount: Long,
    etpEnabledOnSite: Boolean,
    cookieBannerAutoRejectEnabled: Boolean,
    pageZoomPercent: Int,
    onAdjustZoom: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = if (etpEnabledOnSite) scheme.primaryContainer.copy(alpha = 0.7f) else scheme.surfaceContainerHighest,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("page_info_tracker_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = if (etpEnabledOnSite) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (etpEnabledOnSite) "$etpBlockedCount blocked" else "Shield off",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (etpEnabledOnSite) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                )
            }
        }
        if (cookieBannerAutoRejectEnabled) {
            Surface(
                color = if (etpEnabledOnSite) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("page_info_cookie_guard_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Cookie,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (etpEnabledOnSite) "Banner guard on" else "Banner guard skipped",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSecondaryContainer
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.ZoomIn,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = "Page zoom",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .background(scheme.surfaceContainerHigh, RoundedCornerShape(999.dp))
                .padding(horizontal = 2.dp)
        ) {
            IconButton(
                onClick = { onAdjustZoom((pageZoomPercent - 10).coerceIn(50, 200)) },
                modifier = Modifier.testTag("page_info_zoom_out")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "Zoom out",
                    modifier = Modifier.size(18.dp)
                )
            }
            TextButton(
                onClick = { onAdjustZoom(100) },
                modifier = Modifier.testTag("page_info_zoom_reset")
            ) {
                Text(
                    text = "$pageZoomPercent%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = { onAdjustZoom((pageZoomPercent + 10).coerceIn(50, 200)) },
                modifier = Modifier.testTag("page_info_zoom_in")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Zoom in",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
