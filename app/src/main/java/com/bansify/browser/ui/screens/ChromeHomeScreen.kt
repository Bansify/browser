package com.bansify.browser.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
 * Bansify Browser Home / New Tab Page:
 * 1. Top header row (Home, Profile, Tabs, 3-dot Overflow) + "Bansify Browser" wordmark
 * 2. Search bar (at the top under wordmark, or pinned at the bottom above the system navigation bar)
 * 3. One thin quick-action icon row (6 icons: Bookmarks, Reading List, History, Downloads, Safe Browsing, Incognito)
 * 4. One horizontally scrollable Most Visited row
 * 5. One horizontally scrollable Recently Opened Tabs row with tab preview thumbnails
 */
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
                    Spacer(
                        Modifier.height(
                            if (topHeaderBar != null) 14.dp else if (isIncognito) 24.dp else 28.dp
                        )
                    )
                    Wordmark(isIncognito = isIncognito)
                    if (!isBottomSearchBar) {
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

            item(key = "ntp_quick_actions_and_rows") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(14.dp))

                    // Item 4: One thin quick-action icon row (6 icons, no labels)
                    QuickActionIconRow(
                        onOpenBookmarks = onOpenBookmarks,
                        onOpenReadingList = onOpenReadingList,
                        onOpenHistory = onOpenHistory,
                        onOpenDownloads = onOpenDownloads,
                        onOpenSafeBrowsing = onOpenSafeBrowsing,
                        onNewIncognitoTabClick = onNewIncognitoTabClick
                    )

                    Spacer(Modifier.height(14.dp))

                    // Item 5: Single horizontally scrollable Most Visited row
                    MostVisitedSingleRow(
                        shortcuts = shortcuts,
                        onOpenUrl = onOpenUrl,
                        onOpenService = onOpenService,
                        onAddClick = { showAddShortcutDialog = true },
                        onEditShortcut = { editingShortcut = it }
                    )

                    if (recentTabs.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))

                        // Item 6: Second row — recently opened tabs with previews
                        RecentTabsPreviewRow(
                            recentTabs = recentTabs,
                            onSelectTab = onSelectTab,
                            onCloseTab = onCloseTab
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
