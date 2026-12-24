package com.bansify.browser.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.bansify.browser.browser.SearchSuggestionsClient
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ShortcutEntity
import kotlinx.coroutines.delay

/**
 * Shared state holder powering both the full-screen mobile [OmniboxOverlay] and the
 * floating [DesktopOmniboxPopup] so autocomplete, live suggestions, and ranking stay
 * identical across every form factor.
 */
@Stable
internal class OmniboxInputState(
    initialText: String
) {
    var fieldValue by mutableStateOf(
        TextFieldValue(
            text = initialText,
            selection = TextRange(0, initialText.length)
        )
    )
    var suppressInlineAutocomplete by mutableStateOf(initialText.isNotEmpty())
    var liveSuggestions by mutableStateOf<List<String>>(emptyList())

    val rawText: String get() = fieldValue.text
    val query: String get() = fieldValue.text.trim()

    fun clear() {
        suppressInlineAutocomplete = false
        fieldValue = TextFieldValue("")
    }

    fun replaceWith(text: String, moveCursorToEnd: Boolean = true) {
        suppressInlineAutocomplete = true
        fieldValue = TextFieldValue(
            text = text,
            selection = if (moveCursorToEnd) TextRange(text.length) else TextRange(0, text.length)
        )
    }

    fun onValueChange(next: TextFieldValue, hadInlineAutocomplete: Boolean) {
        val prevText = fieldValue.text
        val nextText = next.text
        val isDeleting = nextText.length < prevText.length
        val isCursorMovedOnly = nextText == prevText && next.selection != fieldValue.selection
        val isTypingForwardAtEnd = nextText.length > prevText.length &&
            next.selection.collapsed &&
            next.selection.end == nextText.length &&
            !nextText.contains(' ')

        if (isDeleting && hadInlineAutocomplete &&
            nextText.length == prevText.length - 1 &&
            prevText.startsWith(nextText) &&
            next.composition == null
        ) {
            // First backspace removes only the highlighted autocomplete suffix,
            // preserving the user's exact typed text.
            suppressInlineAutocomplete = true
            fieldValue = fieldValue.copy(selection = TextRange(prevText.length))
        } else {
            suppressInlineAutocomplete = when {
                isDeleting -> true
                isCursorMovedOnly -> true
                nextText.isEmpty() -> false
                nextText.contains(' ') -> true
                isTypingForwardAtEnd -> false
                else -> true
            }
            fieldValue = next
        }
    }
}

internal data class OmniboxResolvedSuggestions(
    val inlineAutocomplete: OmniboxItem.SiteMatch?,
    val items: List<OmniboxItem>
)

@Composable
internal fun rememberOmniboxInputState(
    activeTab: BrowserTab
): OmniboxInputState {
    val initialText = if (activeTab.isNewTab) "" else activeTab.url
    return remember(activeTab.id) { OmniboxInputState(initialText) }
}

@Composable
internal fun rememberOmniboxSuggestions(
    state: OmniboxInputState,
    activeTab: BrowserTab,
    openTabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    shortcuts: List<ShortcutEntity>,
    recentSearches: List<String>,
    settings: BrowserSettings
): OmniboxResolvedSuggestions {
    val rawText = state.rawText
    val query = state.query

    val allSiteCandidates = remember(shortcuts, bookmarks, history) {
        buildList {
            shortcuts.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "sc_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = OmniboxSuggestionsHelper.stripDisplayUrl(it.url),
                        accentColor = it.accentColor
                    )
                )
            }
            bookmarks.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "bm_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = OmniboxSuggestionsHelper.stripDisplayUrl(it.url)
                    )
                )
            }
            history.distinctBy { it.url }.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "hi_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = OmniboxSuggestionsHelper.stripDisplayUrl(it.url)
                    )
                )
            }
        }.distinctBy { it.displayUrl.lowercase() }
    }

    val canShowInlineAutocomplete = OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
        rawText = rawText,
        suppressInlineAutocomplete = state.suppressInlineAutocomplete,
        selectionCollapsed = state.fieldValue.selection.collapsed,
        selectionEnd = state.fieldValue.selection.end
    )

    val inlineAutocomplete = remember(rawText, canShowInlineAutocomplete, allSiteCandidates) {
        if (!canShowInlineAutocomplete) {
            null
        } else {
            allSiteCandidates.firstOrNull {
                it.displayUrl.startsWith(rawText, ignoreCase = true) && it.displayUrl.length > rawText.length
            }
        }
    }

    LaunchedEffect(query, settings.searchEngine, settings.searchSuggestionsEnabled, activeTab.isIncognito) {
        if (!SearchSuggestionsClient.shouldFetchSuggestions(
                query = query,
                searchEngine = settings.searchEngine,
                suggestionsEnabled = settings.searchSuggestionsEnabled,
                isIncognito = activeTab.isIncognito
            )
        ) {
            state.liveSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        state.liveSuggestions = SearchSuggestionsClient.fetchSuggestions(
            query = query,
            engine = settings.searchEngine,
            maxResults = 6
        )
    }

    val items = remember(
        query,
        openTabs,
        activeTab.id,
        recentSearches,
        allSiteCandidates,
        inlineAutocomplete,
        state.liveSuggestions
    ) {
        buildList<OmniboxItem> {
            if (query.isEmpty()) {
                recentSearches.distinct().take(6).forEach { add(OmniboxItem.RecentSearch(it)) }
                allSiteCandidates.take(6).forEach { add(it) }
            } else {
                inlineAutocomplete?.let { add(it) }

                val isLikelyUrl = OmniboxSuggestionsHelper.isLikelyUrlQuery(query)
                add(OmniboxItem.DirectSearch(query = query, isUrl = isLikelyUrl))

                openTabs.filter {
                    it.id != activeTab.id && !it.isNewTab &&
                        (it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true))
                }.take(2).forEach { add(OmniboxItem.OpenTabMatch(it)) }

                val shownQueries = mutableSetOf(query.lowercase())
                recentSearches
                    .filter { it.contains(query, ignoreCase = true) && !it.equals(query, ignoreCase = true) }
                    .take(3)
                    .forEach {
                        if (shownQueries.add(it.lowercase())) {
                            add(OmniboxItem.RecentSearch(it))
                        }
                    }

                if (!isLikelyUrl) {
                    state.liveSuggestions.forEach { suggestion ->
                        if (shownQueries.add(suggestion.lowercase())) {
                            add(OmniboxItem.LiveSuggestion(suggestion))
                        }
                    }
                }

                allSiteCandidates.filter {
                    it.key != inlineAutocomplete?.key &&
                        (it.title.contains(query, ignoreCase = true) || it.displayUrl.contains(query, ignoreCase = true))
                }.take(6).forEach { add(it) }
            }
        }
    }

    return OmniboxResolvedSuggestions(
        inlineAutocomplete = inlineAutocomplete,
        items = items
    )
}
