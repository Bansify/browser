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
import androidx.compose.material3.HorizontalDivider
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

/**
 * Bansify Expressive Home / New Tab Page:
 * Every section uses a consistent horizontal rounded dock card (`RoundedCornerShape(24.dp)`) with
 * zero uppercase section headings above the cards:
 * 1. Top Brand Banner Card (left circular Bansify icon + right "Bansify Browser" & "Made in India" tagline)
 * 2. Search Bar Pill (Search engine logo + dropdown arrow inside on the left, prompt in the center, Mic inside on the right)
 * 3. Quick Shortcuts Dock Card (Saved, Reading, History, Downloads, Safety, Private)
 * 4. Bansify Apps Dock Card right below Quick Shortcuts (Mail, Drive, Accounts, Notes, Pay, Files)
 * 5. Most Visited Sites Dock Card (+ Add option first inside the row, followed by Google, GitHub, YouTube, Bansify)
 * 6. Open/Recent Tabs Dock Card at the bottom (flower icon badge + first word of tab title)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    recentTabs: List<BrowserTab> = emptyList(),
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
    onOpenSafeBrowsing: () -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onSelectTab: (String) -> Unit = {},
    onCloseTab: (String) -> Unit = {},
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        com.bansify.browser.ui.theme.IncognitoBackground
    } else {
        com.bansify.browser.ui.components.expressiveCanvasColor()
    }

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val isBottomSearchBar = settings.searchBarPosition == SearchBarPosition.BOTTOM
    val listState = rememberLazyListState()
    val isSearchPinned by remember(topHeaderBar) {
        derivedStateOf {
            if (topHeaderBar != null) {
                listState.firstVisibleItemIndex > 0
            } else {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4
            }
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

            if (!isBottomSearchBar) {
                stickyHeader(key = "ntp_header", contentType = "header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSearchPinned) background else Color.Transparent)
                            .padding(
                                top = if (topHeaderBar != null || isSearchPinned) 4.dp else 10.dp,
                                bottom = 6.dp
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

                    // 0. 3-Slide 16:9 Hero Banner Carousel right below the Search Bar (with 3-dot indicator)
                    Wordmark(
                        isIncognito = isIncognito,
                        currentSearchEngine = settings.searchEngine,
                        onSelectSearchEngine = onSelectSearchEngine,
                        onVoiceSearchClick = onVoiceSearchClick
                    )

                    Spacer(Modifier.height(10.dp))

                    // 1. Quick Shortcuts Dock Card (6 flower-badged actions)
                    QuickActionIconRow(
                        onOpenBookmarks = onOpenBookmarks,
                        onOpenReadingList = onOpenReadingList,
                        onOpenHistory = onOpenHistory,
                        onOpenDownloads = onOpenDownloads,
                        onOpenSafeBrowsing = onOpenSafeBrowsing,
                        onNewIncognitoTabClick = onNewIncognitoTabClick
                    )

                    Spacer(Modifier.height(10.dp))

                    // 2. Bansify Apps Dock Card right below Quick Shortcuts (Mail, Drive, Accounts, Notes, Pay, Files)
                    BansifyWorkspaceSuiteSection(
                        onOpenService = onOpenService,
                        onOpenFiles = onOpenDownloads
                    )

                    Spacer(Modifier.height(12.dp))

                    // 3. Most Visited Sites Multi-Row Wrapping Grid Card (+ Add option first, followed by 14+ popular sites)
                    MostVisitedSingleRow(
                        shortcuts = shortcuts,
                        onOpenUrl = onOpenUrl,
                        onOpenService = onOpenService,
                        onAddClick = { showAddShortcutDialog = true },
                        onEditShortcut = { editingShortcut = it }
                    )

                    Spacer(Modifier.height(14.dp))

                    // 4. Chrome Discover / News-style Bansify Feature & Announcement Feed below shortcuts
                    BansifyDiscoverFeedSection(
                        onOpenUrl = onOpenUrl,
                        onOpenService = onOpenService
                    )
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
