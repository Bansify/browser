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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.UsageDomainStat
import com.bansify.browser.data.UsageInsightsStore
import com.bansify.browser.data.UsageReportSnapshot
import com.bansify.browser.data.UsageTimeframe
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Private on-device Screen Time & Browsing Usage Report screen.
 * Shows daily totals, 7-day bar chart, most visited domains, time-of-day patterns, and
 * browser summary stats with zero cloud sync and zero Incognito tracking.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UsageInsightsScreen(
    usageVersion: Long,
    trackingEnabled: Boolean,
    etpBlockedCount: Long,
    openTabsCount: Int,
    bookmarksCount: Int,
    downloadsCount: Int,
    loadReport: (UsageTimeframe) -> UsageReportSnapshot,
    onBack: () -> Unit,
    onSetTrackingEnabled: (Boolean) -> Unit = {},
    onClearUsageReport: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    var selectedTimeframe by remember { mutableStateOf(UsageTimeframe.TODAY) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val report = remember(selectedTimeframe, usageVersion, trackingEnabled) {
        loadReport(selectedTimeframe)
    }

    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.usage_reset_dialog_title)) },
            text = { Text(stringResource(R.string.usage_reset_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearUsageReport()
                    },
                    modifier = Modifier.testTag("usage_clear_confirm_button")
                ) {
                    Text(stringResource(R.string.usage_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.usage_reset_cancel))
                }
            }
        )
    }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides BansifyPastelPalette.Purple) {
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
                            primaryPastel = BansifyPastelPalette.Purple,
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
                        title = stringResource(R.string.settings_usage_insights_title),
                        subtitle = stringResource(R.string.usage_screen_subtitle),
                        icon = Icons.Outlined.BarChart,
                        pastel = BansifyPastelPalette.Purple,
                        onBack = onBack,
                        backButtonTestTag = "usage_back_button",
                        inScrollableList = true
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("usage_insights_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                item(key = "filters_and_total") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UsageTimeframe.entries.forEach { tf ->
                                FilterChip(
                                    selected = selectedTimeframe == tf,
                                    onClick = { selectedTimeframe = tf },
                                    label = { Text(tf.label) },
                                    modifier = Modifier.testTag("usage_tf_${tf.name.lowercase()}")
                                )
                            }
                        }

                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.usage_privacy_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.usage_total_time_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = UsageInsightsStore.formatDurationCompact(report.totalMs),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("usage_total_time_value")
                                )
                                val subtitleParts = buildList {
                                    if (selectedTimeframe != UsageTimeframe.TODAY) {
                                        add(
                                            stringResource(
                                                R.string.usage_avg_daily_fmt,
                                                UsageInsightsStore.formatDurationCompact(report.averageDailyMs)
                                            )
                                        )
                                    }
                                    if (report.peakDayMs > 0L && report.peakDayLabel.isNotBlank() && selectedTimeframe != UsageTimeframe.TODAY) {
                                        add(
                                            stringResource(
                                                R.string.usage_peak_day_fmt,
                                                report.peakDayLabel,
                                                UsageInsightsStore.formatDurationCompact(report.peakDayMs)
                                            )
                                        )
                                    }
                                    if (report.peakHour in 0..23) {
                                        add(
                                            stringResource(
                                                R.string.usage_peak_hour_fmt,
                                                UsageInsightsStore.formatHourLabel(report.peakHour)
                                            )
                                        )
                                    }
                                }
                                if (subtitleParts.isNotEmpty()) {
                                    Text(
                                        text = subtitleParts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "chart_7day") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.usage_chart_7day_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        UsageWeeklyBarChart(
                            days = report.last7Days,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                item(key = "top_domains") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.usage_top_domains_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        if (report.topDomains.isEmpty()) {
                            Text(
                                text = stringResource(R.string.usage_top_domains_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                report.topDomains.forEachIndexed { idx, stat ->
                                    TopDomainRow(
                                        rank = idx + 1,
                                        stat = stat,
                                        onClick = { onOpenUrl("https://${stat.domain}") }
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "time_of_day") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.usage_time_of_day_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        UsageTimeOfDayBreakdown(
                            buckets = report.timeOfDayBuckets,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                item(key = "summary_grid") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.usage_summary_title))
                    UsageSummaryMetricGrid(
                        pagesVisited = report.totalVisits,
                        uniqueDomains = report.uniqueDomainsCount,
                        trackersBlocked = etpBlockedCount,
                        openTabsCount = openTabsCount,
                        bookmarksCount = bookmarksCount,
                        downloadsCount = downloadsCount
                    )
                }

                item(key = "privacy_controls") {
                    ExpressiveSettingsSectionTitle(stringResource(R.string.usage_privacy_controls_title))
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetTrackingEnabled(!trackingEnabled) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.usage_tracking_toggle_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = stringResource(R.string.usage_tracking_toggle_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BansifyPillSwitch(
                                    checked = trackingEnabled,
                                    onCheckedChange = onSetTrackingEnabled,
                                    modifier = Modifier.testTag("usage_tracking_switch")
                                )
                            }

                            TextButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .height(48.dp)
                                    .testTag("usage_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.usage_reset_action))
                            }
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
private fun TopDomainRow(
    rank: Int,
    stat: UsageDomainStat,
    onClick: () -> Unit
) {
    val openCd = stringResource(R.string.cd_usage_open_domain_fmt, stat.domain)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = openCd }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("usage_domain_row_$rank"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UsageDomainAvatar(
                domain = stat.domain,
                modifier = Modifier.size(36.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.domain,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.usage_domain_visits_fmt, stat.visits),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = UsageInsightsStore.formatDurationCompact(stat.totalMs),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { stat.shareFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            strokeCap = StrokeCap.Round
        )
    }
}
