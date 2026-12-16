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
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.HomeReportFeedbackCard
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Bansify Home / New Tab Page:
 * 1. Top Header Bar (`HomeTopStatusBar`)
 * 2. Brand Header ("BANSIFY BROWSER" + "Made In India ❤️ Made For World")
 * 3. Unified Search Pill (`SearchPill`) either below the Brand Header (`SearchBarPosition.TOP`, default)
 *    or pinned at the bottom (`SearchBarPosition.BOTTOM`), configurable in Settings -> Homepage
 * 4. Two-part Quick Shortcuts:
 *    - Part 1: Website Shortcuts Dock Card (6 per row)
 *    - Part 2: Bookmarks Dock Card (6 per row)
 * 5. Bansify Apps / Services Dock Card (controlled by `settings.showNtpBansifyServices`)
 * 6. Anonymous Bug Report & Feature Request Box (`HomeReportFeedbackCard`)
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity> = emptyList(),
    topHeaderBar: (@Composable () -> Unit)? = null,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddShortcut: (title: String, url: String) -> Unit,
    onUpdateShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onToggleIncognitoBlockThirdParty: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onCustomizeHomeClick: () -> Unit = {},
    onOpenBugReport: () -> Unit = {},
    onOpenFeatureFeedback: () -> Unit = {},
    onOpenBrowserAlerts: () -> Unit = {},
    hasUnreadBrowserAlerts: Boolean = false,
    onOpenHelpSupport: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        com.bansify.browser.ui.theme.IncognitoBackground
    } else {
        com.bansify.browser.ui.components.expressiveCanvasColor()
    }
    val searchAtTop = settings.searchBarPosition == SearchBarPosition.TOP

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val listState = rememberLazyListState()
    val canScrollDown by remember {
        derivedStateOf { listState.canScrollForward }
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
            contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            if (topHeaderBar != null) {
                item(key = "ntp_top_bar", contentType = "top_bar") {
                    topHeaderBar()
                }
            } else {
                item(key = "ntp_top_spacer", contentType = "spacer") {
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "ntp_wordmark", contentType = "wordmark") {
                Wordmark(
                    isIncognito = isIncognito,
                    currentSearchEngine = settings.searchEngine,
                    onSelectSearchEngine = onSelectSearchEngine,
                    onVoiceSearchClick = onVoiceSearchClick
                )
            }

            if (searchAtTop) {
                item(key = "ntp_top_search_bar", contentType = "search_bar") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 14.dp)
                            .testTag("ntp_top_search_bar_container")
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
                    Spacer(Modifier.height(6.dp))

                    // Two-part Quick Shortcuts: Part 1 (Home Shortcuts) + Part 2 (Bookmarks)
                    if (settings.showNtpShortcuts) {
                        HomeCardSectionHeader(
                            title = stringResource(R.string.home_shortcuts_section),
                            actionLabel = "+ ${stringResource(R.string.home_add_shortcut)}",
                            onActionClick = { showAddShortcutDialog = true },
                            headerTestTag = "ntp_shortcuts_section_header",
                            actionTestTag = "ntp_shortcuts_header_add"
                        )
                        MostVisitedSingleRow(
                            shortcuts = shortcuts,
                            onOpenUrl = onOpenUrl,
                            onOpenService = onOpenService,
                            onAddClick = { showAddShortcutDialog = true },
                            onEditShortcut = { editingShortcut = it }
                        )
                        Spacer(Modifier.height(14.dp))

                        HomeCardSectionHeader(
                            title = stringResource(R.string.home_bookmarks_section),
                            actionLabel = stringResource(R.string.see_all),
                            onActionClick = onOpenBookmarks,
                            headerTestTag = "ntp_bookmarks_section_header",
                            actionTestTag = "ntp_bookmarks_see_all"
                        )
                        HomeBookmarksDockCard(
                            bookmarks = bookmarks,
                            onOpenUrl = onOpenUrl
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    // Bansify Apps / Services Dock Card (Mail, Drive, Accounts, Notes, Pay, Files)
                    if (settings.showNtpBansifyServices) {
                        HomeCardSectionHeader(
                            title = stringResource(R.string.home_bansify_services_section),
                            headerTestTag = "ntp_bansify_services_section_header"
                        )
                        BansifyWorkspaceSuiteSection(
                            onOpenService = onOpenService,
                            onOpenFiles = onOpenDownloads
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }

            if (!isIncognito) {
                item(key = "ntp_community_report_box") {
                    HomeCardSectionHeader(
                        title = stringResource(R.string.home_quick_access_section),
                        headerTestTag = "ntp_quick_access_section_header"
                    )
                    HomeReportFeedbackCard(
                        onOpenBugReport = onOpenBugReport,
                        onOpenFeatureFeedback = onOpenFeatureFeedback,
                        onOpenPublicReports = onOpenUrl,
                        onOpenBrowserAlerts = onOpenBrowserAlerts,
                        hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                        onOpenHelpSupport = onOpenHelpSupport,
                        onOpenSettings = onOpenSettings
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        // Bottom-sticky Search Bar when user selects Bottom position in Homepage settings
        if (!searchAtTop) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (canScrollDown) background.copy(alpha = 0.96f) else Color.Transparent)
                    .testTag("ntp_bottom_search_bar_container")
            ) {
                if (canScrollDown) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = if (topHeaderBar == null) 8.dp else 12.dp)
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
