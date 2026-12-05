package com.bansify.browser.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.AdBlocker
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Browser Home / New Tab Page — implementing the Bansify Expressive Design System:
 * - Full-page scrolling layout (top flower action bar scrolls cleanly with the page, just like Settings)
 * - Centered "Bansify Browser" wordmark + "Made In India ❤️ Made For India" tagline
 * - Clean Omnibox search pill with Indigo search icon & Voice button
 * - 6-Card Expressive Pastel Bento Grid (Bookmarks, Reading list, Incognito / Ads blocked, Data saved, QR scanner)
 * - Most Visited rounded 24.dp card with 5-column pastel shortcut grid & Edit/Add dialog
 * - Grouped 20.dp/4.dp feed sections (Recently visited, Bookmarks, Downloads, Reading list)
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
    adBlockedCount: Long = 0L,
    adBlockedBytesSaved: Long = 0L,
    topHeaderBar: (@Composable () -> Unit)? = null,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScannerClick: () -> Unit = {},
    onShieldClick: () -> Unit = {},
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
        if (dark) Color(0xFF15131D) else Color(0xFFEEEAF6)
    } else {
        if (dark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    }

    var expandHistoryFeed by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val formattedDataSaved = remember(adBlockedBytesSaved) {
        AdBlocker.formatSavedData(adBlockedBytesSaved)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .drawBehind {
                if (!isIncognito) {
                    drawAmbientSettingsCanvas(
                        isDark = dark,
                        primaryPastel = BansifyPastelPalette.Purple,
                        includeTopGradientWash = true
                    )
                }
            }
            .stepScrollSound()
            .testTag("ntp_feed_lazy_column"),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        if (topHeaderBar != null) {
            item(key = "ntp_top_bar") {
                topHeaderBar()
            }
        }

        item(key = "ntp_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(if (topHeaderBar != null) 14.dp else if (isIncognito) 24.dp else 28.dp))
                Wordmark(isIncognito = isIncognito)
                Spacer(Modifier.height(18.dp))
                SearchPill(
                    isIncognito = isIncognito,
                    onSearchClick = onSearchClick,
                    onVoiceSearchClick = onVoiceSearchClick,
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

                // Row 1 of 6-Card Bento Grid: Bookmarks, Reading list, Incognito
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpressiveBentoQuickTile(
                        icon = Icons.Filled.BookmarkBorder,
                        label = stringResource(R.string.bookmarks),
                        badgeText = recentBookmarks.size.toString(),
                        pastel = BansifyPastelPalette.Purple,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_bookmarks_tile",
                        onClick = onOpenBookmarks,
                    )
                    ExpressiveBentoQuickTile(
                        icon = Icons.Outlined.MenuBook,
                        label = stringResource(R.string.reading_list_title),
                        badgeText = readingList.size.toString(),
                        pastel = BansifyPastelPalette.Blue,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_reading_list_tile",
                        onClick = onOpenReadingList,
                    )
                    ExpressiveBentoQuickTile(
                        icon = Icons.Outlined.VisibilityOff,
                        label = stringResource(R.string.incognito_label),
                        badgeText = "Safe",
                        pastel = BansifyPastelPalette.Mint,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_incognito_tile",
                        onClick = onNewIncognitoTabClick,
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Row 2 of 6-Card Bento Grid: Ads blocked (below Bookmarks), Data saved, QR scanner (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpressiveBentoQuickTile(
                        icon = Icons.Outlined.Shield,
                        label = stringResource(R.string.home_card_ads_blocked),
                        badgeText = adBlockedCount.toString(),
                        pastel = BansifyPastelPalette.Rose,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_ads_blocked_card",
                        onClick = onShieldClick,
                    )
                    ExpressiveBentoQuickTile(
                        icon = Icons.Outlined.DataSaverOn,
                        label = stringResource(R.string.home_card_data_saved),
                        badgeText = formattedDataSaved,
                        pastel = BansifyPastelPalette.Cyan,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_data_saved_card",
                        onClick = onShieldClick,
                    )
                    ExpressiveBentoQuickTile(
                        icon = Icons.Outlined.QrCodeScanner,
                        label = stringResource(R.string.home_card_qr_scanner),
                        badgeText = stringResource(R.string.home_card_scan_badge),
                        pastel = BansifyPastelPalette.Peach,
                        modifier = Modifier.weight(1f),
                        testTag = "ntp_qr_button",
                        onClick = onQrScannerClick,
                    )
                }

                Spacer(Modifier.height(14.dp))
                ShortcutBentoCard(
                    shortcuts = shortcuts,
                    onOpenUrl = onOpenUrl,
                    onAddClick = { showAddShortcutDialog = true },
                    onEditShortcut = { editingShortcut = it }
                )
            }
        }

        if (settings.showRecentCardsOnNtp) {
            // Section 1: Recently visited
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

    if (showAddShortcutDialog) {
        AddOrEditShortcutDialog(
            initialTitle = "",
            initialUrl = "",
            isEditing = false,
            onDismiss = { showAddShortcutDialog = false },
            onSave = { title, url ->
                onAddShortcut(title, url)
                showAddShortcutDialog = false
            },
            onDelete = null
        )
    }

    editingShortcut?.let { target ->
        AddOrEditShortcutDialog(
            initialTitle = target.title,
            initialUrl = target.url,
            isEditing = true,
            onDismiss = { editingShortcut = null },
            onSave = { title, url ->
                onUpdateShortcut(target.copy(title = title, url = url))
                editingShortcut = null
            },
            onDelete = {
                onDeleteShortcut(target.id)
                editingShortcut = null
            }
        )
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
                index = index,
                totalCount = visibleItems.size,
                title = bm.title.ifBlank { bm.url },
                subtitle = bm.url.hostLabel(),
                badge = bm.url.initial(),
                pastel = bansifyPastelPairForKey(bm.url),
                onClick = { onOpenUrl(bm.url) }
            )
            if (index < visibleItems.lastIndex) {
                Spacer(Modifier.height(2.dp))
            }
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
                index = index,
                totalCount = visibleItems.size,
                title = dl.fileName,
                subtitle = "$sizeLabel${dl.status}",
                badge = dl.fileName.take(1).uppercase().ifBlank { "D" },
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
                index = index,
                totalCount = visibleItems.size,
                title = item.title.ifBlank { item.url },
                subtitle = "${item.domain} • $statusLabel",
                badge = item.domain.take(1).uppercase().ifBlank { "R" },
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
private fun FeedSectionHeader(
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
private fun FeedItemRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    badge: String,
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
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(pastel.container),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = pastel.onContainer,
                )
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
private fun FeedEmptyStateCard(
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

@Composable
private fun Wordmark(isIncognito: Boolean) {
    val dark = LocalIsDarkBrowserTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isIncognito) {
            Text(
                text = stringResource(R.string.incognito_label),
                fontSize = 36.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-1.1).sp,
                color = if (dark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
                maxLines = 1
            )
        } else {
            val brandTitle = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append("Bansify ")
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append("Browser")
                }
            }
            Text(
                text = brandTitle,
                fontSize = 32.sp,
                letterSpacing = (-0.9).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_tagline_india),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SearchPill(
    isIncognito: Boolean,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(surface)
            .clickable {
                BansifyFeedback.click()
                onSearchClick()
            }
            .testTag("ntp_search_bar")
            .padding(start = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(
                if (isIncognito) R.string.home_search_incognito else R.string.search_or_type_url
            ),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable {
                    BansifyFeedback.click()
                    onVoiceSearchClick()
                }
                .testTag("ntp_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.cd_voice_search),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun ExpressiveBentoQuickTile(
    icon: ImageVector,
    label: String,
    badgeText: String,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    testTag: String = "",
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(pastel.container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = pastel.onContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutBentoCard(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_most_visited),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddClick)
            ) {
                Text(
                    text = "Edit",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Display shortcuts in a clean 5-column grid (chunked into rows of 5) + "+ Add" tile
        val visibleShortcuts = shortcuts.take(9)
        val totalSlots = visibleShortcuts.size + 1
        val rowsCount = (totalSlots + 4) / 5

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (rowIdx in 0 until rowsCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (colIdx in 0 until 5) {
                        val itemIndex = rowIdx * 5 + colIdx
                        if (itemIndex < visibleShortcuts.size) {
                            val shortcut = visibleShortcuts[itemIndex]
                            val pastel = bansifyPastelPair(itemIndex)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = { onOpenUrl(shortcut.url) },
                                        onLongClick = { onEditShortcut(shortcut) }
                                    )
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(pastel.container),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shortcut.title.ifBlank { shortcut.url }.initial(),
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pastel.onContainer
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = shortcut.title.ifBlank { shortcut.url.hostLabel() },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (itemIndex == visibleShortcuts.size) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onAddClick)
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.save),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Add",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddOrEditShortcutDialog(
    initialTitle: String,
    initialUrl: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditing) stringResource(R.string.edit) else "Add shortcut")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.homepage_url_label)) },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isEditing && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim().let {
                        if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) {
                            "https://$it"
                        } else {
                            it
                        }
                    }
                    val cleanTitle = title.trim().ifBlank { cleanUrl.hostLabel() }
                    if (cleanUrl.isNotBlank()) {
                        onSave(cleanTitle, cleanUrl)
                    }
                },
                enabled = url.isNotBlank()
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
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
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
    ) {
        Text(
            text = stringResource(R.string.home_incognito_card_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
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
