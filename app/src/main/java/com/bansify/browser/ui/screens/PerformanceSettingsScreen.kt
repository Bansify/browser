package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.DeviceRamSnapshot
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.PerformanceMode
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import java.util.Locale

/**
 * Low-end device performance tuning, live RAM monitor, background tab hibernation controls,
 * and one-tap memory trimming screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PerformanceSettingsScreen(
    config: PerformanceConfig,
    ramSnapshot: DeviceRamSnapshot,
    onBack: () -> Unit,
    onRefreshRam: () -> Unit = {},
    onFreeUpRamNow: () -> Unit = {},
    onSetMode: (PerformanceMode) -> Unit = {},
    onSetAutoSuspendIdleTabs: (Boolean) -> Unit = {},
    onSetIdleSuspendMinutes: (Int) -> Unit = {},
    onSetMaxLiveTabsOverride: (Int) -> Unit = {},
    onSetReducedAmbientEffects: (Boolean) -> Unit = {},
    onSetPauseHeavyBackgroundMedia: (Boolean) -> Unit = {},
    onSetDisableWebFontsInLite: (Boolean) -> Unit = {},
    onSetCollapseProcessesInLite: (Boolean) -> Unit = {},
    onOpenAboutMemory: () -> Unit = {},
    onResetDefaults: () -> Unit = {},
    onOpenUsageInsights: () -> Unit = {}
) {
    BackHandler { onBack() }
    LaunchedEffect(Unit) { onRefreshRam() }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    val isLiteEffective = PerformanceConfig.resolveEffectiveLiteMode(
        config = config,
        totalRamBytes = ramSnapshot.totalRamBytes,
        isLowRamDevice = ramSnapshot.isLowRamDevice
    )

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Mint) {
        Scaffold(
            containerColor = canvasBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = BansifyPastelPalette.Mint,
                            includeTopGradientWash = true
                        )
                    }
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                ) {
                    ExpressivePastelHeroHeader(
                        title = stringResource(R.string.settings_performance_title),
                        subtitle = stringResource(R.string.perf_screen_subtitle),
                        icon = Icons.Outlined.Speed,
                        pastel = BansifyPastelPalette.Mint,
                        onBack = onBack,
                        backButtonTestTag = "perf_back_button",
                        inScrollableList = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("performance_settings_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                item(key = "ram_card") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.perf_ram_section_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    val totalGb = formatGb(ramSnapshot.totalRamBytes)
                                    val usedGb = formatGb(
                                        (ramSnapshot.totalRamBytes - ramSnapshot.availableRamBytes).coerceAtLeast(0L)
                                    )
                                    val availGb = formatGb(ramSnapshot.availableRamBytes)
                                    Text(
                                        text = if (ramSnapshot.totalRamBytes > 0L) {
                                            stringResource(R.string.perf_ram_used_fmt, usedGb, totalGb)
                                        } else {
                                            stringResource(R.string.perf_ram_section_title)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (ramSnapshot.totalRamBytes > 0L) {
                                                append(stringResource(R.string.perf_ram_avail_fmt, availGb))
                                                append(" · ")
                                            }
                                            append(
                                                stringResource(
                                                    R.string.perf_ram_tabs_fmt,
                                                    ramSnapshot.liveSessionsCount,
                                                    ramSnapshot.liveSessionCapacity,
                                                    ramSnapshot.hibernatedStatesCount
                                                )
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (ramSnapshot.totalRamBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { ramSnapshot.usedRamFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    strokeCap = StrokeCap.Round
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ramSnapshot.isLowRamDevice || isLiteEffective) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = if (ramSnapshot.isLowRamDevice) {
                                                stringResource(R.string.perf_ram_low_device_badge)
                                            } else {
                                                "Lite active"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (ramSnapshot.warmServiceAppsCount > 0) {
                                    Text(
                                        text = stringResource(
                                            R.string.perf_ram_warm_services_fmt,
                                            ramSnapshot.warmServiceAppsCount
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (ramSnapshot.appPssMb > 0 || ramSnapshot.processBreakdown.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = stringResource(R.string.perf_app_process_header),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${ramSnapshot.appPssMb} MB",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        ramSnapshot.processBreakdown.take(6).forEach { proc ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = proc.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "${proc.pssMb} MB",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onFreeUpRamNow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("perf_free_ram_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CleaningServices,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.perf_free_ram_action),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = onOpenAboutMemory,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("perf_about_memory_button")
                                ) {
                                    Text(text = "about:memory", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                item(key = "mode_selector") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.perf_mode_section_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PerformanceMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = config.mode == mode,
                                        onClick = { onSetMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("perf_mode_${mode.storageCode}")
                                    )
                                }
                            }
                            val description = when (config.mode) {
                                PerformanceMode.AUTO -> stringResource(R.string.perf_mode_auto_desc)
                                PerformanceMode.BALANCED -> stringResource(R.string.perf_mode_balanced_desc)
                                PerformanceMode.LITE_LOW_RAM -> stringResource(R.string.perf_mode_lite_desc)
                                PerformanceMode.MAX_PERFORMANCE -> stringResource(R.string.perf_mode_max_desc)
                            }
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item(key = "tabs_saver") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.perf_tabs_section_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PerformanceToggleRow(
                                title = stringResource(R.string.perf_auto_suspend_title),
                                subtitle = stringResource(R.string.perf_auto_suspend_sub),
                                checked = config.autoSuspendIdleTabs,
                                testTag = "perf_auto_suspend_switch",
                                onCheckedChange = onSetAutoSuspendIdleTabs
                            )

                            if (config.autoSuspendIdleTabs) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.perf_idle_delay_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2, 5, 10, 15).forEach { minutes ->
                                            FilterChip(
                                                selected = config.idleSuspendMinutes == minutes,
                                                onClick = { onSetIdleSuspendMinutes(minutes) },
                                                label = { Text(stringResource(R.string.perf_idle_delay_fmt, minutes)) },
                                                modifier = Modifier.testTag("perf_idle_${minutes}m")
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.perf_live_cap_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0, 3, 5, 8).forEach { cap ->
                                        FilterChip(
                                            selected = config.maxLiveTabsOverride == cap,
                                            onClick = { onSetMaxLiveTabsOverride(cap) },
                                            label = {
                                                Text(
                                                    if (cap == 0) stringResource(R.string.perf_live_cap_auto)
                                                    else "$cap"
                                                )
                                            },
                                            modifier = Modifier.testTag("perf_cap_$cap")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "relief") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.perf_relief_section_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PerformanceToggleRow(
                                title = stringResource(R.string.perf_reduced_ambient_title),
                                subtitle = stringResource(R.string.perf_reduced_ambient_sub),
                                checked = config.reducedAmbientEffects,
                                testTag = "perf_reduced_ambient_switch",
                                onCheckedChange = onSetReducedAmbientEffects
                            )
                            PerformanceToggleRow(
                                title = stringResource(R.string.perf_pause_bg_media_title),
                                subtitle = stringResource(R.string.perf_pause_bg_media_sub),
                                checked = config.pauseHeavyBackgroundMedia,
                                testTag = "perf_pause_bg_media_switch",
                                onCheckedChange = onSetPauseHeavyBackgroundMedia
                            )
                            PerformanceToggleRow(
                                title = stringResource(R.string.perf_collapse_processes_title),
                                subtitle = stringResource(R.string.perf_collapse_processes_sub),
                                checked = config.collapseProcessesInLite,
                                testTag = "perf_collapse_processes_switch",
                                onCheckedChange = onSetCollapseProcessesInLite
                            )
                            PerformanceToggleRow(
                                title = stringResource(R.string.perf_disable_fonts_title),
                                subtitle = stringResource(R.string.perf_disable_fonts_sub),
                                checked = config.disableWebFontsInLite,
                                testTag = "perf_disable_fonts_switch",
                                onCheckedChange = onSetDisableWebFontsInLite
                            )
                        }
                    }
                }

                item(key = "usage_link") {
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenUsageInsights)
                                .padding(16.dp)
                                .testTag("perf_open_usage_insights_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.perf_open_insights_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.perf_open_insights_sub),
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
                    }
                }

                item(key = "reset") {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = onResetDefaults,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("perf_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.perf_reset_action))
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(20.dp))
                }
                }
            }
        }
    }
}

@Composable
private fun PerformanceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        BansifyPillSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun formatGb(bytes: Long): String {
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f GB", gb.coerceAtLeast(0.0))
}
