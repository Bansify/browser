package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Browser home — a Chrome-shaped new tab page with a scrollable,
 * sectioned LazyColumn feed (Recently visited, Bookmarks, Downloads, Reading list)
 * backed purely by the local Room database.
 */
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    recentBookmarks: List<BookmarkEntity>,
    recentHistory: List<HistoryEntity>,
    recentDownloads: List<DownloadEntity> = emptyList(),
    readingList: List<ReadingListEntity> = emptyList(),
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScannerClick: () -> Unit = {},
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddShortcut: (title: String, url: String) -> Unit,
    onUpdateShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onToggleIncognitoBlockThirdParty: (Boolean) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenReadingList: () -> Unit = {},
    onOpenReadingListItem: (ReadingListEntity) -> Unit = { onOpenUrl(it.url) },
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        if (dark) Color(0xFF1F1B24) else Color(0xFFF3EDF7)
    } else {
        MaterialTheme.colorScheme.background
    }

    var expandHistoryFeed by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .testTag("ntp_feed_lazy_column"),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "ntp_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(if (isIncognito) 40.dp else 56.dp))
                Wordmark(isIncognito = isIncognito)
                Spacer(Modifier.height(24.dp))
                SearchPill(
                    isIncognito = isIncognito,
                    onSearchClick = onSearchClick,
                    onVoiceSearchClick = onVoiceSearchClick,
                    onQrScannerClick = onQrScannerClick,
                )
            }
        }

        if (isIncognito) {
            item(key = "ntp_incognito_card") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(20.dp))
                    IncognitoCard(
                        blockThirdParty = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                        onToggle = onToggleIncognitoBlockThirdParty,
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "ntp_quick_pills_and_shortcuts") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickPill(
                        icon = Icons.Filled.BookmarkBorder,
                        label = stringResource(R.string.bookmarks),
                        modifier = Modifier.weight(1f),
                        onClick = onOpenBookmarks,
                    )
                    QuickPill(
                        icon = Icons.Outlined.MenuBook,
                        label = stringResource(R.string.reading_list_title),
                        modifier = Modifier.weight(1f),
                        onClick = onOpenReadingList,
                    )
                    QuickPill(
                        icon = Icons.Outlined.VisibilityOff,
                        label = stringResource(R.string.incognito_label),
                        modifier = Modifier.weight(1f),
                        onClick = onNewIncognitoTabClick,
                    )
                }

                Spacer(Modifier.height(20.dp))
                ShortcutRow(
                    shortcuts = shortcuts,
                    onOpenUrl = onOpenUrl,
                    onAdd = { onAddShortcut("", "") },
                )
            }
        }

        // Section 1: Recently visited (uses LazyColumn items so 200+ history entries compose lazily)
        if (settings.showFeedRecentlyVisited) {
            feedSectionRecentlyVisited(
                recentHistory = recentHistory,
                expanded = expandHistoryFeed,
                onToggleExpand = { expandHistoryFeed = !expandHistoryFeed },
                onSeeAll = onOpenHistory,
                onOpenUrl = onOpenUrl
            )
        }

        // Section 2: Bookmarks
        if (settings.showFeedBookmarks) {
            feedSectionBookmarks(
                bookmarks = recentBookmarks,
                onSeeAll = onOpenBookmarks,
                onOpenUrl = onOpenUrl
            )
        }

        // Section 3: Downloads
        if (settings.showFeedDownloads) {
            feedSectionDownloads(
                downloads = recentDownloads,
                onSeeAll = onOpenDownloads,
                onOpenUrl = onOpenUrl
            )
        }

        // Section 4: Reading list
        if (settings.showFeedReadingList) {
            feedSectionReadingList(
                readingList = readingList,
                onSeeAll = onOpenReadingList,
                onOpenItem = onOpenReadingListItem
            )
        }
    }
}

private fun LazyListScope.feedSectionRecentlyVisited(
    recentHistory: List<HistoryEntity>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSeeAll: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    item(key = "feed_header_history") {
        Spacer(Modifier.height(20.dp))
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
        itemsIndexed(
            items = visibleItems,
            key = { _, entry -> "feed_history_${entry.id}" }
        ) { index, entry ->
            val isLast = index == visibleItems.lastIndex && !hasExpandFooter
            FeedItemRow(
                title = entry.title.ifBlank { entry.url },
                subtitle = entry.url.hostLabel(),
                badge = entry.url.initial(),
                isLast = isLast,
                onClick = { onOpenUrl(entry.url) }
            )
        }
        if (hasExpandFooter) {
            item(key = "feed_history_expand_toggle") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable(onClick = onToggleExpand)
                        .padding(vertical = 11.dp),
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

private fun LazyListScope.feedSectionBookmarks(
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
                title = bm.title.ifBlank { bm.url },
                subtitle = bm.url.hostLabel(),
                badge = bm.url.initial(),
                isLast = index == visibleItems.lastIndex,
                onClick = { onOpenUrl(bm.url) }
            )
        }
    }
}

private fun LazyListScope.feedSectionDownloads(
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
                title = dl.fileName,
                subtitle = "$sizeLabel${dl.status}",
                badge = dl.fileName.take(1).uppercase().ifBlank { "D" },
                isLast = index == visibleItems.lastIndex,
                onClick = {
                    if (dl.url.startsWith("http")) {
                        onOpenUrl(dl.url)
                    } else {
                        onSeeAll()
                    }
                }
            )
        }
    }
}

private fun LazyListScope.feedSectionReadingList(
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
                title = item.title.ifBlank { item.url },
                subtitle = "${item.domain} • $statusLabel",
                badge = item.domain.take(1).uppercase().ifBlank { "R" },
                isLast = index == visibleItems.lastIndex,
                onClick = { onOpenItem(item) }
            )
        }
    }
}

@Composable
private fun FeedSectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun FeedItemRow(
    title: String,
    subtitle: String,
    badge: String,
    isLast: Boolean = false,
    onClick: () -> Unit
) {
    val rowShape = if (isLast) {
        RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
    } else {
        RectangleShape
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun FeedEmptyStateCard(
    icon: ImageVector,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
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

@Composable
private fun Wordmark(isIncognito: Boolean) {
    val dark = LocalIsDarkBrowserTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(if (isIncognito) R.string.incognito_label else R.string.brand_wordmark),
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp,
            color = if (isIncognito) {
                if (dark) Color(0xFFD0BCFF) else Color(0xFF6750A4)
            } else {
                MaterialTheme.colorScheme.onBackground
            },
        )
        if (!isIncognito) {
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun SearchPill(
    isIncognito: Boolean,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScannerClick: () -> Unit = {},
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(surface)
            .clickable(onClick = onSearchClick)
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(
                if (isIncognito) R.string.home_search_incognito else R.string.search_or_type_url
            ),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(
            onClick = onVoiceSearchClick,
            modifier = Modifier
                .size(40.dp)
                .testTag("ntp_mic_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.cd_voice_search),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
        IconButton(
            onClick = onQrScannerClick,
            modifier = Modifier
                .size(40.dp)
                .testTag("ntp_qr_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.QrCodeScanner,
                contentDescription = stringResource(R.string.cd_scan_qr),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun QuickPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShortcutRow(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.home_most_visited),
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(shortcuts, key = { it.id }) { shortcut ->
                Column(
                    modifier = Modifier
                        .width(76.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenUrl(shortcut.url) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortcut.title.initial(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = shortcut.title.ifBlank { shortcut.url.hostLabel() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun IncognitoCard(
    blockThirdParty: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(18.dp),
    ) {
        Text(
            text = stringResource(R.string.home_incognito_card_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_incognito_card_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.incognito_block_third_party_cookies_title),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.home_incognito_block_cookies_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = blockThirdParty, onCheckedChange = onToggle)
        }
    }
}

private fun String.hostLabel(): String = this
    .removePrefix("https://")
    .removePrefix("http://")
    .removePrefix("www.")
    .substringBefore('/')
    .ifBlank { this }

private fun String.initial(): String {
    val host = hostLabel()
    return host.take(1).uppercase().ifBlank { "?" }
}
