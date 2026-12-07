package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.AdBlocker
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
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
    onOpenService: (ServiceId) -> Unit = {},
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        com.bansify.browser.ui.theme.IncognitoBackground
    } else {
        com.bansify.browser.ui.components.expressiveCanvasColor()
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
            item(key = "ntp_top_bar", contentType = "top_bar") {
                topHeaderBar()
            }
        }

        item(key = "ntp_header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (topHeaderBar == null) {
                            Modifier.padding(top = 8.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Spacer(Modifier.height(if (topHeaderBar != null) 14.dp else if (isIncognito) 24.dp else 28.dp))
                Wordmark(isIncognito = isIncognito)
                Spacer(Modifier.height(18.dp))
                SearchPill(
                    isIncognito = isIncognito,
                    currentSearchEngine = settings.searchEngine,
                    onSelectSearchEngine = onSelectSearchEngine,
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
                    onOpenService = onOpenService,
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

@Composable
internal fun IncognitoCard(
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

@Composable
internal fun AddOrEditShortcutDialog(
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
        title = { Text(if (isEditing) stringResource(R.string.edit) else "Add shortcut") },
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
                    placeholder = { Text(stringResource(R.string.placeholder_example_https_url)) },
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
                        Text(text = stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim().let {
                        if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it
                    }
                    val cleanTitle = title.trim().ifBlank { cleanUrl.hostLabel() }
                    if (cleanUrl.isNotBlank()) onSave(cleanTitle, cleanUrl)
                },
                enabled = url.isNotBlank()
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

