package com.bansify.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.TimeOfDayBucket
import com.bansify.browser.data.UsageDayPoint
import com.bansify.browser.data.UsageInsightsStore

/**
 * Pure-Compose 7-day screen time bar chart (zero extra chart library dependency).
 */
@Composable
fun UsageWeeklyBarChart(
    days: List<UsageDayPoint>,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val regularColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
    val emptyTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val maxMs = days.maxOfOrNull { it.totalMs }?.coerceAtLeast(1L) ?: 1L
    val chartDesc = days.joinToString(", ") { day ->
        "${day.shortLabel} ${UsageInsightsStore.formatDurationCompact(day.totalMs)}"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartDesc },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            if (days.isEmpty()) return@Canvas
            val count = days.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.56f).coerceAtMost(32.dp.toPx())
            val maxHeight = size.height - 6.dp.toPx()
            val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

            days.forEachIndexed { index, point ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f
                // Subtle baseline track
                drawRoundRect(
                    color = emptyTrackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, maxHeight),
                    cornerRadius = corner
                )
                val fraction = if (point.totalMs > 0L) {
                    (point.totalMs.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                } else {
                    0f
                }
                if (fraction > 0f) {
                    val barHeight = maxHeight * fraction
                    drawRoundRect(
                        color = if (point.isToday) activeColor else regularColor,
                        topLeft = Offset(left, maxHeight - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEach { point ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = point.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (point.isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = if (point.totalMs > 0L) {
                            UsageInsightsStore.formatDurationCompact(point.totalMs)
                        } else {
                            "—"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Horizontal distribution bars for Morning / Afternoon / Evening / Night browsing activity.
 */
@Composable
fun UsageTimeOfDayBreakdown(
    buckets: List<TimeOfDayBucket>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        buckets.forEach { bucket ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${UsageInsightsStore.formatDurationCompact(bucket.totalMs)} · ${(bucket.shareFraction * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { bucket.shareFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Compact 2-column metric grid summarizing browser stats alongside screen time.
 */
@Composable
fun UsageSummaryMetricGrid(
    pagesVisited: Int,
    uniqueDomains: Int,
    trackersBlocked: Long,
    openTabsCount: Int,
    bookmarksCount: Int,
    downloadsCount: Int,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        Pair(
            stringResource(R.string.usage_metric_pages) to pagesVisited.toString(),
            stringResource(R.string.usage_metric_domains) to uniqueDomains.toString()
        ),
        Pair(
            stringResource(R.string.usage_metric_trackers) to trackersBlocked.toString(),
            stringResource(R.string.usage_metric_open_tabs) to openTabsCount.toString()
        ),
        Pair(
            stringResource(R.string.usage_metric_bookmarks) to bookmarksCount.toString(),
            stringResource(R.string.usage_metric_downloads) to downloadsCount.toString()
        )
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { (left, right) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = left.first,
                    value = left.second,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = right.first,
                    value = right.second,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun UsageDomainAvatar(
    domain: String,
    modifier: Modifier = Modifier
) {
    val initial = domain.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
