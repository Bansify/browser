package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

internal fun LazyListScope.feedSectionRecentlyVisited(
    recentHistory: List<HistoryEntity>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSeeAll: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    item(key = "feed_header_history") {
        Spacer(Modifier.height(16.dp))
        FeedSectionHeader(
            title = stringResource(R.string.feed_section_recently_visited),
            actionLabel = stringResource(R.string.see_all),
            onAction = onSeeAll,
            testTag = "feed_section_recently_visited"
        )
    }

    if (recentHistory.isEmpty()) {
        item(key = "feed_empty_history") {
            FeedEmptyStateCard(
                icon = Icons.Filled.History,
                text = stringResource(R.string.feed_empty_recently_visited)
            )
        }
    } else {
        val visibleItems = if (expanded) recentHistory else recentHistory.take(5)
        val hasExpandFooter = recentHistory.size > 5
        val totalCards = visibleItems.size + if (hasExpandFooter) 1 else 0
        itemsIndexed(
            items = visibleItems,
            key = { _, entry -> "feed_history_${entry.id}" }
        ) { index, entry ->
            FeedItemRow(
                index = index,
                totalCount = totalCards,
                title = entry.title.ifBlank { entry.url },
                subtitle = entry.url.hostLabel(),
                badge = entry.url.initial(),
                url = entry.url,
                pastel = bansifyPastelPairForKey(entry.url),
                onClick = { onOpenUrl(entry.url) }
            )
            if (index < totalCards - 1) {
                Spacer(Modifier.height(2.dp))
            }
        }
        if (hasExpandFooter) {
            item(key = "feed_history_expand_toggle") {
                ExpressiveGroupedCard(
                    index = totalCards - 1,
                    totalCount = totalCards,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleExpand)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (expanded) {
                                stringResource(R.string.feed_show_fewer)
                            } else {
                                stringResource(R.string.feed_show_more_fmt, recentHistory.size - 5)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.feedSectionBookmarks(
    bookmarks: List<BookmarkEntity>,
    onSeeAll: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    item(key = "feed_header_bookmarks") {
        Spacer(Modifier.height(16.dp))
        FeedSectionHeader(
            title = stringResource(R.string.bookmarks),
            actionLabel = stringResource(R.string.see_all),
            onAction = onSeeAll,
            testTag = "feed_section_bookmarks"
        )
    }

    if (bookmarks.isEmpty()) {
        item(key = "feed_empty_bookmarks") {
            FeedEmptyStateCard(
                icon = Icons.Filled.BookmarkBorder,
                text = stringResource(R.string.feed_empty_bookmarks)
            )
        }
    } else {
        val visibleItems = bookmarks.take(5)
        itemsIndexed(
            items = visibleItems,
            key = { _, bm -> "feed_bookmark_${bm.id}" }
        ) { index, bm ->
            FeedItemRow(
                index = index,
                totalCount = visibleItems.size,
                title = bm.title.ifBlank { bm.url },
                subtitle = bm.url.hostLabel(),
                badge = bm.url.initial(),
                url = bm.url,
                pastel = bansifyPastelPairForKey(bm.url),
                onClick = { onOpenUrl(bm.url) }
            )
            if (index < visibleItems.lastIndex) {
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

internal fun LazyListScope.feedSectionDownloads(
    downloads: List<DownloadEntity>,
    onSeeAll: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    item(key = "feed_header_downloads") {
        Spacer(Modifier.height(16.dp))
        FeedSectionHeader(
            title = stringResource(R.string.downloads),
            actionLabel = stringResource(R.string.see_all),
            onAction = onSeeAll,
            testTag = "feed_section_downloads"
        )
    }

    if (downloads.isEmpty()) {
        item(key = "feed_empty_downloads") {
            FeedEmptyStateCard(
                icon = Icons.Outlined.DownloadDone,
                text = stringResource(R.string.feed_empty_downloads)
            )
        }
    } else {
        val visibleItems = downloads.take(4)
        itemsIndexed(
            items = visibleItems,
            key = { _, dl -> "feed_download_${dl.id}" }
        ) { index, dl ->
            val sizeLabel = remember(dl.sizeBytes) {
                when {
                    dl.sizeBytes <= 0L -> ""
                    dl.sizeBytes < 1024L -> "${dl.sizeBytes} B • "
                    dl.sizeBytes < 1024L * 1024L -> "${dl.sizeBytes / 1024L} KB • "
                    else -> String.format(java.util.Locale.US, "%.1f MB • ", dl.sizeBytes / (1024.0 * 1024.0))
                }
            }
            FeedItemRow(
                index = index,
                totalCount = visibleItems.size,
                title = dl.fileName,
                subtitle = "$sizeLabel${dl.status}",
                badge = dl.fileName.take(1).uppercase().ifBlank { "D" },
                url = null,
                pastel = bansifyPastelPair(index + 2),
                onClick = {
                    if (dl.url.startsWith("http")) {
                        onOpenUrl(dl.url)
                    } else {
                        onSeeAll()
                    }
                }
            )
            if (index < visibleItems.lastIndex) {
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

internal fun LazyListScope.feedSectionReadingList(
    readingList: List<ReadingListEntity>,
    onSeeAll: () -> Unit,
    onOpenItem: (ReadingListEntity) -> Unit
) {
    item(key = "feed_header_reading_list") {
        Spacer(Modifier.height(16.dp))
        FeedSectionHeader(
            title = stringResource(R.string.reading_list_title),
            actionLabel = stringResource(R.string.see_all),
            onAction = onSeeAll,
            testTag = "feed_section_reading_list"
        )
    }

    if (readingList.isEmpty()) {
        item(key = "feed_empty_reading_list") {
            FeedEmptyStateCard(
                icon = Icons.Outlined.MenuBook,
                text = stringResource(R.string.feed_empty_reading_list)
            )
        }
    } else {
        val visibleItems = readingList.take(4)
        itemsIndexed(
            items = visibleItems,
            key = { _, item -> "feed_reading_${item.id}" }
        ) { index, item ->
            val statusLabel = if (item.isRead) {
                stringResource(R.string.reading_list_read)
            } else {
                stringResource(R.string.reading_list_unread)
            }
            FeedItemRow(
                index = index,
                totalCount = visibleItems.size,
                title = item.title.ifBlank { item.url },
                subtitle = "${item.domain} • $statusLabel",
                badge = item.domain.take(1).uppercase().ifBlank { "R" },
                url = item.url,
                pastel = bansifyPastelPairForKey(item.domain),
                onClick = { onOpenItem(item) }
            )
            if (index < visibleItems.lastIndex) {
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
internal fun FeedSectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun FeedItemRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    badge: String,
    url: String? = null,
    pastel: BansifyPastelPair,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    onClick()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!url.isNullOrBlank()) {
                com.bansify.browser.ui.components.SiteAvatar(
                    title = title,
                    url = url,
                    size = 36.dp
                )
            } else {
                val isSimpleTheme = LocalIsSimpleTheme.current
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh
                            else pastel.container
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badge,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else pastel.onContainer,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.NorthWest,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun FeedEmptyStateCard(
    icon: ImageVector,
    text: String
) {
    ExpressiveGroupedCard(
        index = 0,
        totalCount = 1,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
