package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.components.QuickSearchEngineBadgePicker
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.ChromeLinkBlueDark
import com.bansify.browser.ui.theme.ChromeLinkBlueLight
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

internal sealed interface OmniboxItem {
    val key: String

    data class RecentSearch(val query: String) : OmniboxItem {
        override val key = "search_$query"
    }

    data class SiteMatch(
        val id: String,
        val title: String,
        val url: String,
        val displayUrl: String,
        val accentColor: Long? = null
    ) : OmniboxItem {
        override val key = "site_$id"
    }

    data class OpenTabMatch(val tab: BrowserTab) : OmniboxItem {
        override val key = "tab_${tab.id}"
    }

    data class DirectSearch(val query: String, val isUrl: Boolean) : OmniboxItem {
        override val key = "direct_$query"
    }

    data class LiveSuggestion(val query: String) : OmniboxItem {
        override val key = "live_${query.lowercase()}"
    }
}

/**
 * Mobile Bansify Search / Omnibox Overlay:
 * - Bottom-anchored rounded pill search bar sitting directly above the keyboard (`imePadding()`).
 * - Scrollable suggestions list above the pill (`reverseLayout = true`) so the best match appears
 *   closest to the search pill and lower-ranked suggestions stack upward toward the top.
 * - Material 3 Expressive segmented card suggestion list (20dp outer / 4dp inner corners, 2dp gap).
 */
@Composable
fun OmniboxOverlay(
    activeTab: BrowserTab,
    openTabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    shortcuts: List<ShortcutEntity>,
    recentSearches: List<String>,
    settings: BrowserSettings,
    onDismiss: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onSwitchToTab: (String) -> Unit,
    onShareCurrentUrl: () -> Unit,
    onCopyCurrentUrl: () -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit = {}
) {
    BackHandler { onDismiss() }

    val inputState = rememberOmniboxInputState(activeTab = activeTab)
    val resolved = rememberOmniboxSuggestions(
        state = inputState,
        activeTab = activeTab,
        openTabs = openTabs,
        bookmarks = bookmarks,
        history = history,
        shortcuts = shortcuts,
        recentSearches = recentSearches,
        settings = settings
    )
    val rawText = inputState.rawText
    val query = inputState.query
    val inlineAutocomplete = resolved.inlineAutocomplete
    val suggestions = resolved.items

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val isDark = LocalIsDarkBrowserTheme.current
    val linkBlue = if (isDark) ChromeLinkBlueDark else ChromeLinkBlueLight

    Surface(
        color = expressiveCanvasColor(),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("omnibox_suggestions_list"),
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!activeTab.isNewTab) {
                    item(key = "current_page_card") {
                        OmniboxCurrentPageQuickCard(
                            activeTab = activeTab,
                            linkBlue = linkBlue,
                            onShareCurrentUrl = onShareCurrentUrl,
                            onCopyCurrentUrl = onCopyCurrentUrl,
                            onEditUrl = {
                                inputState.replaceWith(activeTab.url, moveCursorToEnd = true)
                            }
                        )
                    }
                }

                itemsIndexed(suggestions, key = { _, item -> item.key }) { index, item ->
                    val visualIndex = if (suggestions.size <= 1) 0 else suggestions.lastIndex - index
                    OmniboxSuggestionItemCard(
                        index = visualIndex,
                        totalCount = suggestions.size,
                        item = item,
                        query = query,
                        linkBlue = linkBlue,
                        searchEngineName = settings.searchEngine.displayName,
                        onSubmitUrl = onSubmitUrl,
                        onSwitchToTab = onSwitchToTab,
                        onInsertText = { inserted -> inputState.replaceWith(inserted) }
                    )
                }

                item(key = "omnibox_top_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
            }

            // Bottom Rounded Pill Omnibox Bar — sits right above the keyboard.
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .height(50.dp)
                    .testTag("omnibox_pill_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (inlineAutocomplete != null) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            SiteAvatar(
                                title = inlineAutocomplete.title,
                                url = inlineAutocomplete.url,
                                accentColor = inlineAutocomplete.accentColor,
                                size = 26.dp
                            )
                        }
                    } else {
                        QuickSearchEngineBadgePicker(
                            currentEngine = settings.searchEngine,
                            onSelectEngine = onSelectSearchEngine,
                            isIncognito = activeTab.isIncognito,
                            testTag = "omnibox_search_engine_picker"
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inlineAutocomplete != null) {
                            val suffix = inlineAutocomplete.displayUrl.substring(rawText.length)
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color.Transparent)) {
                                        append(rawText)
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            background = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        )
                                    ) {
                                        append(suffix)
                                    }
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }

                        BasicTextField(
                            value = inputState.fieldValue,
                            onValueChange = { next ->
                                inputState.onValueChange(
                                    next = next,
                                    hadInlineAutocomplete = inlineAutocomplete != null
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val target = inlineAutocomplete?.url ?: query
                                    if (target.isNotBlank()) onSubmitUrl(target)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("omnibox_text_input"),
                            decorationBox = { inner ->
                                if (rawText.isEmpty()) {
                                    Text(
                                        text = stringResource(
                                            R.string.omnibox_search_or_type_url_fmt,
                                            settings.searchEngine.displayName
                                        ),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    if (rawText.isNotEmpty()) {
                        IconButton(
                            onClick = { inputState.clear() },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("omnibox_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_clear),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Microphone is visible whether the field is empty or has text
                    IconButton(
                        onClick = onVoiceSearchClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("omnibox_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.cd_voice_search),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
