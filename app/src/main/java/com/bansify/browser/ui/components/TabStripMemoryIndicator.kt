package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.TabMemoryState
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens

/**
 * Compact live RAM pill inside the Desktop/Tablet tab strip. Clicking opens a truthful
 * process-level memory breakdown and per-tab live/sleeping list with quick sleep/free actions.
 */
@Composable
internal fun TabStripMemoryIndicator(
    visibleTabs: List<BrowserTab>,
    activeTabId: String,
    memoryBreakdown: AppMemoryBreakdown,
    isDark: Boolean,
    isIncognito: Boolean,
    appFont: FontFamily,
    onRefreshMemory: () -> Unit,
    onSelectTab: (String) -> Unit,
    onHibernateTab: (String) -> Unit,
    onFreeUpRamNow: () -> Unit,
    onOpenPerformanceSettings: () -> Unit,
    onOpenAboutMemory: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val themeScheme = MaterialTheme.colorScheme
    val totalMb = memoryBreakdown.totalAppPssMb
    val accentDot = when {
        totalMb >= 700 -> Color(0xFFD93025)
        totalMb >= 450 -> Color(0xFFE37400)
        totalMb > 0 -> Color(0xFF1E8E3E)
        else -> themeScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    val pillBg = when {
        isIncognito -> Color.White.copy(alpha = 0.10f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    val pillText = if (isIncognito) Color.White.copy(alpha = 0.88f) else themeScheme.onSurfaceVariant

    Box {
        Row(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .height(28.dp)
                .clip(BansifyTokens.FullShape)
                .background(pillBg)
                .desktopHoverAndFocus(shape = BansifyTokens.FullShape)
                .clickable {
                    BansifyFeedback.click()
                    onRefreshMemory()
                    expanded = !expanded
                }
                .padding(horizontal = 9.dp)
                .testTag("tablet_strip_ram_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentDot)
            )
            Text(
                text = if (totalMb > 0) "${totalMb} MB" else "RAM",
                fontFamily = appFont,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = pillText,
                maxLines = 1
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = themeScheme.surfaceContainerHigh,
            modifier = Modifier
                .width(304.dp)
                .testTag("tablet_strip_ram_popover")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = accentDot,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (totalMb > 0) "Memory · $totalMb MB total" else "Memory overview",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = themeScheme.onSurface
                        )
                        Text(
                            text = if (memoryBreakdown.liveWebTabsCount > 1 && memoryBreakdown.contentProcessPssMb > 0) {
                                "Web processes share ${memoryBreakdown.contentProcessPssMb} MB across ${memoryBreakdown.liveWebTabsCount} live tabs"
                            } else {
                                "Live OS process PSS · real-time"
                            },
                            fontSize = 11.sp,
                            color = themeScheme.onSurfaceVariant
                        )
                    }
                }

                // Real OS process breakdown
                if (memoryBreakdown.processes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = themeScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            memoryBreakdown.processes.take(6).forEach { proc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = proc.label,
                                        fontSize = 11.5.sp,
                                        color = themeScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${proc.pssMb} MB",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = themeScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    color = themeScheme.outlineVariant.copy(alpha = 0.55f)
                )

                Text(
                    text = "Open tabs (${visibleTabs.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = themeScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                )

                val sharedMb = memoryBreakdown.estimatedSharedMbPerLiveTab
                visibleTabs.forEach { tab ->
                    val summary = memoryBreakdown.tabSummaries[tab.id]
                    val state = summary?.state ?: if (tab.isNewTab) TabMemoryState.NEW_TAB else TabMemoryState.SLEEPING
                    val label = when (state) {
                        TabMemoryState.ACTIVE -> if (sharedMb != null && memoryBreakdown.liveWebTabsCount > 1) {
                            "Active · ~$sharedMb MB*"
                        } else {
                            "Active"
                        }
                        TabMemoryState.LIVE_WARM -> if (sharedMb != null) {
                            "Live · ~$sharedMb MB*"
                        } else {
                            "Live"
                        }
                        TabMemoryState.SLEEPING -> "Sleeping"
                        TabMemoryState.NEW_TAB -> "New tab"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                expanded = false
                                onSelectTab(tab.id)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SiteAvatar(
                            title = tab.title,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 16.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { "New tab" },
                                fontSize = 12.sp,
                                fontWeight = if (tab.id == activeTabId) FontWeight.SemiBold else FontWeight.Normal,
                                color = themeScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                color = themeScheme.onSurfaceVariant
                            )
                        }
                        if (state == TabMemoryState.LIVE_WARM && tab.id != activeTabId) {
                            IconButton(
                                onClick = {
                                    BansifyFeedback.click()
                                    onHibernateTab(tab.id)
                                    onRefreshMemory()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bedtime,
                                    contentDescription = "Sleep tab",
                                    tint = themeScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (memoryBreakdown.liveWebTabsCount > 1 && sharedMb != null) {
                    Text(
                        text = "*Estimated share of content process memory; use about:memory for exact per-document usage.",
                        fontSize = 10.sp,
                        color = themeScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    color = themeScheme.outlineVariant.copy(alpha = 0.55f)
                )

                TabStripSimpleMenuItem(
                    icon = Icons.Outlined.CleaningServices,
                    label = "Free up RAM now",
                    onClick = {
                        expanded = false
                        onFreeUpRamNow()
                    }
                )
                TabStripSimpleMenuItem(
                    icon = Icons.Outlined.Speed,
                    label = "Performance settings",
                    onClick = {
                        expanded = false
                        onOpenPerformanceSettings()
                    }
                )
                TabStripSimpleMenuItem(
                    icon = Icons.Outlined.OpenInNew,
                    label = "Open about:memory",
                    onClick = {
                        expanded = false
                        onOpenAboutMemory()
                    }
                )
            }
        }
    }
}
