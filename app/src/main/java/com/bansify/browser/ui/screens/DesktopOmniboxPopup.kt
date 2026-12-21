package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.bansify.browser.ui.components.desktopMouseDragAndWheelScroll
import com.bansify.browser.ui.theme.ChromeLinkBlueDark
import com.bansify.browser.ui.theme.ChromeLinkBlueLight
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Floating Desktop Omnibox & Search Suggestions dropdown anchored directly below the
 * top tab strip (`TabletTabStrip`).
 *
 * Uses Bansify's existing Material 3 colors, rounded pill bar, and segmented suggestion
 * rows — keeping the active webpage or Desktop Home visible underneath a soft scrim
 * instead of replacing the screen with an opaque mobile overlay.
 */
@Composable
fun DesktopOmniboxPopup(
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

    var highlightedIndex by remember { mutableIntStateOf(-1) }
    var visible by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(query, suggestions.size) {
        highlightedIndex = -1
    }

    LaunchedEffect(highlightedIndex) {
        if (highlightedIndex >= 0) {
            val offset = if (!activeTab.isNewTab) 1 else 0
            listState.animateScrollToItem(highlightedIndex + offset)
        }
    }

    LaunchedEffect(Unit) {
        visible = true
        focusRequester.requestFocus()
    }

    val isDark = LocalIsDarkBrowserTheme.current
    val linkBlue = if (isDark) ChromeLinkBlueDark else ChromeLinkBlueLight
    val cardColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val scrimColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.24f)

    fun activateHighlightedOrQuery() {
        val selected = suggestions.getOrNull(highlightedIndex)
        when (selected) {
            is OmniboxItem.OpenTabMatch -> onSwitchToTab(selected.tab.id)
            is OmniboxItem.SiteMatch -> onSubmitUrl(selected.url)
            is OmniboxItem.RecentSearch -> onSubmitUrl(selected.query)
            is OmniboxItem.LiveSuggestion -> onSubmitUrl(selected.query)
            is OmniboxItem.DirectSearch -> onSubmitUrl(selected.query)
            null -> {
                val target = inlineAutocomplete?.url ?: query
                if (target.isNotBlank()) onSubmitUrl(target)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 46.dp)
            .navigationBarsPadding()
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("desktop_omnibox_scrim")
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically(
                initialOffsetY = { -it / 6 },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp, start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cardColor,
                shadowElevation = 14.dp,
                tonalElevation = 4.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.72f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 880.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("desktop_omnibox_floating_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top search pill input inside the floating card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (inlineAutocomplete != null) {
                            Box(
                                modifier = Modifier.size(48.dp),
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
                                testTag = "desktop_omnibox_engine_picker"
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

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
                                                background = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
                                            )
                                        ) {
                                            append(suffix)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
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
                                    fontSize = 15.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { activateHighlightedOrQuery() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (event.key) {
                                            Key.DirectionDown -> {
                                                highlightedIndex = OmniboxSuggestionsHelper.moveHighlightIndex(
                                                    currentIndex = highlightedIndex,
                                                    delta = 1,
                                                    itemCount = suggestions.size
                                                )
                                                true
                                            }
                                            Key.DirectionUp -> {
                                                highlightedIndex = OmniboxSuggestionsHelper.moveHighlightIndex(
                                                    currentIndex = highlightedIndex,
                                                    delta = -1,
                                                    itemCount = suggestions.size
                                                )
                                                true
                                            }
                                            Key.Enter, Key.NumPadEnter -> {
                                                activateHighlightedOrQuery()
                                                true
                                            }
                                            Key.Escape -> {
                                                onDismiss()
                                                true
                                            }
                                            else -> false
                                        }
                                    }
                                    .testTag("omnibox_text_input"),
                                decorationBox = { inner ->
                                    if (rawText.isEmpty()) {
                                        Text(
                                            text = stringResource(
                                                R.string.omnibox_search_or_type_url_fmt,
                                                settings.searchEngine.displayName
                                            ),
                                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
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
                                modifier = Modifier.testTag("omnibox_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_clear),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onVoiceSearchClick,
                            modifier = Modifier.testTag("omnibox_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = stringResource(R.string.cd_voice_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("desktop_omnibox_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (!activeTab.isNewTab || suggestions.isNotEmpty()) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .desktopMouseDragAndWheelScroll(listState)
                                .testTag("desktop_omnibox_suggestions_list"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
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
                                OmniboxSuggestionItemCard(
                                    index = index,
                                    totalCount = suggestions.size,
                                    item = item,
                                    query = query,
                                    linkBlue = linkBlue,
                                    searchEngineName = settings.searchEngine.displayName,
                                    onSubmitUrl = onSubmitUrl,
                                    onSwitchToTab = onSwitchToTab,
                                    onInsertText = { inserted -> inputState.replaceWith(inserted) },
                                    isHighlighted = index == highlightedIndex
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.desktop_omnibox_keyboard_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
