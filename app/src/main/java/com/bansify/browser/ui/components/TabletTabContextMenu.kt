package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TabUnselected
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.TabMemoryState
import com.bansify.browser.data.BrowserTab

/**
 * Chrome-style rich right-click context menu for Desktop/Tablet tab strip items,
 * including a truthful live RAM/engine state header and full tab management actions.
 */
@Composable
internal fun TabletTabContextMenu(
    expanded: Boolean,
    tab: BrowserTab,
    isSelected: Boolean,
    hasTabsToRight: Boolean,
    hasOtherClosableTabs: Boolean,
    memoryBreakdown: AppMemoryBreakdown,
    onDismiss: () -> Unit,
    onNewTabToRight: (String) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onReloadTab: (String) -> Unit,
    onBookmarkTab: (String) -> Unit,
    onCopyTabUrl: (String) -> Unit,
    onToggleDesktopSiteTab: (String) -> Unit,
    onHibernateTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onCloseTabsToRight: (String) -> Unit,
    canOpenInSplitView: Boolean = false,
    onOpenInSplitView: (String) -> Unit = {}
) {
    val themeScheme = MaterialTheme.colorScheme
    val tabMem = memoryBreakdown.tabSummaries[tab.id]
    val state = tabMem?.state ?: when {
        tab.isNewTab -> TabMemoryState.NEW_TAB
        isSelected -> TabMemoryState.ACTIVE
        else -> TabMemoryState.SLEEPING
    }
    val sharedMb = memoryBreakdown.estimatedSharedMbPerLiveTab
    val statusText = when (state) {
        TabMemoryState.ACTIVE -> when {
            sharedMb != null && memoryBreakdown.liveWebTabsCount > 1 ->
                "Active · ~$sharedMb MB shared"
            memoryBreakdown.contentProcessPssMb > 0 ->
                "Active · ${memoryBreakdown.contentProcessPssMb} MB"
            memoryBreakdown.totalAppPssMb > 0 ->
                "Active · App ${memoryBreakdown.totalAppPssMb} MB"
            else -> "Active"
        }
        TabMemoryState.LIVE_WARM -> when {
            sharedMb != null && memoryBreakdown.liveWebTabsCount > 1 ->
                "Live in RAM · ~$sharedMb MB shared"
            sharedMb != null -> "Live in RAM · ~$sharedMb MB"
            else -> "Live in RAM"
        }
        TabMemoryState.SLEEPING -> "Sleeping · Memory freed"
        TabMemoryState.NEW_TAB -> "New tab · Minimal RAM"
    }
    val dotColor = when (state) {
        TabMemoryState.ACTIVE -> Color(0xFF1E8E3E)
        TabMemoryState.LIVE_WARM -> themeScheme.primary
        TabMemoryState.SLEEPING -> themeScheme.onSurfaceVariant.copy(alpha = 0.55f)
        TabMemoryState.NEW_TAB -> themeScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = themeScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(240.dp)
            .testTag("tablet_tab_context_menu")
    ) {
        // Real tab engine / RAM status header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = themeScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = statusText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = themeScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (memoryBreakdown.totalAppPssMb > 0 && state != TabMemoryState.SLEEPING && state != TabMemoryState.NEW_TAB) {
                Text(
                    text = "Total app memory: ${memoryBreakdown.totalAppPssMb} MB",
                    fontSize = 10.5.sp,
                    color = themeScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            color = themeScheme.outlineVariant.copy(alpha = 0.55f)
        )

        TabStripSimpleMenuItem(
            icon = Icons.Default.Add,
            label = "New tab to the right",
            onClick = {
                onDismiss()
                onNewTabToRight(tab.id)
            }
        )
        TabStripSimpleMenuItem(
            icon = Icons.Outlined.LibraryAdd,
            label = "Duplicate tab",
            onClick = {
                onDismiss()
                onDuplicateTab(tab.id)
            }
        )
        TabStripSimpleMenuItem(
            icon = Icons.Outlined.PushPin,
            label = if (tab.isPinned) "Unpin tab" else "Pin tab",
            onClick = {
                onDismiss()
                onTogglePinTab(tab.id)
            }
        )
        if (canOpenInSplitView) {
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.VerticalSplit,
                label = "Open in split view",
                onClick = {
                    onDismiss()
                    onOpenInSplitView(tab.id)
                }
            )
        }

        if (!tab.isNewTab) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                color = themeScheme.outlineVariant.copy(alpha = 0.55f)
            )
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.Refresh,
                label = "Reload",
                onClick = {
                    onDismiss()
                    onReloadTab(tab.id)
                }
            )
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.BookmarkAdd,
                label = "Bookmark tab",
                onClick = {
                    onDismiss()
                    onBookmarkTab(tab.id)
                }
            )
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.ContentCopy,
                label = "Copy link",
                onClick = {
                    onDismiss()
                    onCopyTabUrl(tab.id)
                }
            )
            TabStripSimpleMenuItem(
                icon = if (tab.isDesktopSite) Icons.Outlined.PhoneAndroid else Icons.Outlined.DesktopWindows,
                label = if (tab.isDesktopSite) "Switch to mobile site" else "Switch to desktop site",
                onClick = {
                    onDismiss()
                    onToggleDesktopSiteTab(tab.id)
                }
            )
            if (state == TabMemoryState.LIVE_WARM && !isSelected) {
                TabStripSimpleMenuItem(
                    icon = Icons.Outlined.Bedtime,
                    label = "Sleep tab (free RAM)",
                    onClick = {
                        onDismiss()
                        onHibernateTab(tab.id)
                    }
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            color = themeScheme.outlineVariant.copy(alpha = 0.55f)
        )

        TabStripSimpleMenuItem(
            icon = Icons.Default.Close,
            label = stringResource(R.string.close_tab),
            onClick = {
                onDismiss()
                onCloseTab(tab.id)
            }
        )
        if (hasOtherClosableTabs) {
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.CloseFullscreen,
                label = "Close other tabs",
                onClick = {
                    onDismiss()
                    onCloseOtherTabs(tab.id)
                }
            )
        }
        if (hasTabsToRight) {
            TabStripSimpleMenuItem(
                icon = Icons.Outlined.TabUnselected,
                label = "Close tabs to the right",
                onClick = {
                    onDismiss()
                    onCloseTabsToRight(tab.id)
                }
            )
        }
    }
}
