package com.bansify.browser.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens

/**
 * Bansify Expressive Home / New Tab Page:
 * 1. Top Header Bar (`HomeTopStatusBar` with 44.dp flower buttons)
 * 2. Chrome-style centered "Bansify Browser" Wordmark + "Made In India ❤️ Made For World" tagline
 * 3. Sleek 44.dp Search Bar Row aligned with the 44.dp header buttons
 * 4. Website Shortcuts Dock Card FIRST right below the Search Bar (controlled by `settings.showNtpShortcuts`)
 * 5. Bansify Apps Dock Card (controlled by `settings.showNtpBansifyServices`)
 * 6. Continue Where You Left Off / Recent Open Tabs (controlled by `settings.showRecentCardsOnNtp`)
 * 7. Bansify Discover Feed (controlled by `settings.showNtpDiscoverFeed`)
 * 8. Activity Feed Sections: Recently Visited, Bookmarks, Downloads, Reading List (controlled by `settings.showRecentCardsOnNtp` + individual switches)
 * 9. Quick "Customize home page" pill button at the bottom
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    recentTabs: List<BrowserTab> = emptyList(),
    bookmarks: List<BookmarkEntity> = emptyList(),
    recentHistory: List<HistoryEntity> = emptyList(),
    downloads: List<DownloadEntity> = emptyList(),
    readingList: List<ReadingListEntity> = emptyList(),
    topHeaderBar: (@Composable () -> Unit)? = null,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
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
    onOpenSafeBrowsing: () -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onSelectTab: (String) -> Unit = {},
    onCloseTab: (String) -> Unit = {},
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
    onCustomizeHomeClick: () -> Unit = {}
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        com.bansify.browser.ui.theme.IncognitoBackground
    } else {
        com.bansify.browser.ui.components.expressiveCanvasColor()
    }

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }
    var historyFeedExpanded by remember { mutableStateOf(false) }

    val isBottomSearchBar = settings.searchBarPosition == SearchBarPosition.BOTTOM
    val listState = rememberLazyListState()
    val searchHeaderItemIndex = if (topHeaderBar != null) 2 else 1
    val isSearchPinned by remember(searchHeaderItemIndex) {
        derivedStateOf {
            listState.firstVisibleItemIndex >= searchHeaderItemIndex
        }
    }

    Column(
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
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .stepScrollSound()
                .testTag("ntp_feed_lazy_column"),
            contentPadding = PaddingValues(bottom = if (isBottomSearchBar) 16.dp else 32.dp),
        ) {
            if (topHeaderBar != null) {
                item(key = "ntp_top_bar", contentType = "top_bar") {
                    topHeaderBar()
                }
            }

            // "Bansify Browser" + "Made In India ❤️ Made For World" hero between the header and the search bar
            item(key = "ntp_wordmark", contentType = "wordmark") {
                Wordmark(
                    isIncognito = isIncognito,
                    currentSearchEngine = settings.searchEngine,
                    onSelectSearchEngine = onSelectSearchEngine,
                    onVoiceSearchClick = onVoiceSearchClick
                )
            }

            if (!isBottomSearchBar) {
                stickyHeader(key = "ntp_header", contentType = "header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSearchPinned) background else Color.Transparent)
                            .padding(
                                top = if (isSearchPinned) 6.dp else 2.dp,
                                bottom = 8.dp
                            )
                    ) {
                        SearchPill(
                            isIncognito = isIncognito,
                            currentSearchEngine = settings.searchEngine,
                            onSelectSearchEngine = onSelectSearchEngine,
                            onSearchClick = onSearchClick,
                            onVoiceSearchClick = onVoiceSearchClick,
                        )
                    }
                }
            }

            if (isIncognito) {
                item(key = "ntp_incognito_card") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        IncognitoCard(
                            blockThirdParty = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                            onToggle = onToggleIncognitoBlockThirdParty,
                        )
                    }
                }
                return@LazyColumn
            }

            item(key = "ntp_quick_actions_and_rows") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(4.dp))

                    // 1. Website Shortcuts FIRST right below the Search Bar (fixed 3 rows per page + swipeable dot pager)
                    if (settings.showNtpShortcuts) {
                        MostVisitedSingleRow(
                            shortcuts = shortcuts,
                            onOpenUrl = onOpenUrl,
                            onOpenService = onOpenService,
                            onAddClick = { showAddShortcutDialog = true },
                            onEditShortcut = { editingShortcut = it }
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    // 2. Bansify Apps / Services Dock Card below Website Shortcuts (Mail, Drive, Accounts, Notes, Pay, Files)
                    if (settings.showNtpBansifyServices) {
                        BansifyWorkspaceSuiteSection(
                            onOpenService = onOpenService,
                            onOpenFiles = onOpenDownloads
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    // 3. Continue where you left off (Recent open tabs) — OFF by default; opt-in via Settings -> Homepage
                    if (settings.showRecentTabsOnNtp && recentTabs.isNotEmpty()) {
                        RecentTabsPreviewRow(
                            recentTabs = recentTabs,
                            onSelectTab = onSelectTab,
                            onCloseTab = onCloseTab
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    // 4. Chrome Discover / News-style Bansify Feature & Announcement Feed
                    if (settings.showNtpDiscoverFeed) {
                        BansifyDiscoverFeedSection(
                            onOpenUrl = onOpenUrl,
                            onOpenService = onOpenService
                        )
                    }
                }
            }

            // 5. Customizable Activity Feed Sections from Settings -> Homepage
            if (settings.showRecentCardsOnNtp) {
                if (settings.showFeedRecentlyVisited) {
                    feedSectionRecentlyVisited(
                        recentHistory = recentHistory,
                        expanded = historyFeedExpanded,
                        onToggleExpand = { historyFeedExpanded = !historyFeedExpanded },
                        onSeeAll = onOpenHistory,
                        onOpenUrl = onOpenUrl
                    )
                }
                if (settings.showFeedBookmarks) {
                    feedSectionBookmarks(
                        bookmarks = bookmarks,
                        onSeeAll = onOpenBookmarks,
                        onOpenUrl = onOpenUrl
                    )
                }
                if (settings.showFeedDownloads) {
                    feedSectionDownloads(
                        downloads = downloads,
                        onSeeAll = onOpenDownloads,
                        onOpenUrl = onOpenUrl
                    )
                }
                if (settings.showFeedReadingList) {
                    feedSectionReadingList(
                        readingList = readingList,
                        onSeeAll = onOpenReadingList,
                        onOpenItem = onOpenReadingListItem
                    )
                }
            }

            // 6. Quick "Customize home page" button at the bottom of the Home Screen
            item(key = "ntp_customize_home_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val isSimple = com.bansify.browser.ui.theme.LocalIsSimpleTheme.current
                    val pillBg = when {
                        isSimple -> MaterialTheme.colorScheme.surfaceContainer
                        dark -> BansifyTokens.DarkContainerHigh.copy(alpha = 0.85f)
                        else -> BansifyTokens.LightContainer.copy(alpha = 0.92f)
                    }
                    val pillBorder = when {
                        isSimple -> MaterialTheme.colorScheme.outlineVariant
                        dark -> BansifyPastelPalette.Purple.container.copy(alpha = 0.25f)
                        else -> BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.14f)
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pillBg)
                            .border(1.dp, pillBorder, RoundedCornerShape(50))
                            .clickable {
                                BansifyFeedback.click()
                                onCustomizeHomeClick()
                            }
                            .testTag("ntp_customize_home_button")
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Customize home page",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (isBottomSearchBar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ntp_bottom_search_bar_container")
                    .padding(top = 6.dp, bottom = 10.dp)
            ) {
                SearchPill(
                    isIncognito = isIncognito,
                    currentSearchEngine = settings.searchEngine,
                    onSelectSearchEngine = onSelectSearchEngine,
                    onSearchClick = onSearchClick,
                    onVoiceSearchClick = onVoiceSearchClick,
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
