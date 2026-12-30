package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.HomeWallpaperConfig
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.HomeReportFeedbackCard
import com.bansify.browser.ui.components.HomeWallpaperBackdrop
import com.bansify.browser.ui.components.desktopMouseDragAndWheelScroll
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlinx.coroutines.yield

/**
 * Bansify Home / New Tab Page:
 * 1. Top Header Bar (`HomeTopStatusBar`)
 * 2. Brand Header ("Bansify Browser" + "Made In India ❤️ Made For World")
 * 3. Unified Search Pill (`SearchPill`) either pinned at the bottom (`SearchBarPosition.BOTTOM`, default)
 *    or below the Brand Header (`SearchBarPosition.TOP`), configurable in Settings -> Homepage
 * 4. Two-part Quick Shortcuts:
 *    - Part 1: Website Shortcuts Dock Card (6 per row)
 *    - Part 2: Bookmarks Dock Card (6 per row)
 * 5. Bansify Apps / Services Dock Card (controlled by `settings.showNtpBansifyServices`)
 * 6. Quick Access Dock Card (`HomeReportFeedbackCard`)
 * 7. Daily Discover News Section (delegated to [chromeHomeDiscoverSection])
 *
 * Dialogs and Incognito summary live in [ChromeHomeDialogs.kt].
 */
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity> = emptyList(),
    topSystemBarPadding: Dp = 0.dp,
    hideInlineSearchBar: Boolean = false,
    topHeaderBar: (@Composable () -> Unit)? = null,
    actions: HomeScreenActions,
    discover: HomeScreenDiscoverProps = HomeScreenDiscoverProps(),
    @Suppress("UNUSED_PARAMETER") hasUnreadBrowserAlerts: Boolean = false,
    visibleServices: List<ServiceId> = BansifyServicesConfig.DEFAULT_HOME_DOCK_ORDER,
    wallpaperConfig: HomeWallpaperConfig = HomeWallpaperConfig(),
    onCustomizeWallpaperClick: () -> Unit = {}
) {
    val discoverState = discover.state
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) IncognitoBackground else expressiveCanvasColor()
    val ambientPrimaryContainer = MaterialTheme.colorScheme.primaryContainer
    val ambientTertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val searchAtTop = !hideInlineSearchBar && settings.searchBarPosition == SearchBarPosition.TOP
    val showDiscoverSection = !isIncognito && settings.showNtpDiscover
    val hasTopDockSection = settings.showNtpShortcuts || settings.showNtpBookmarks || settings.showNtpBansifyServices

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val listState = rememberLazyListState()
    val canScrollDown by remember {
        derivedStateOf { listState.canScrollForward }
    }

    val discoverStartIndex = remember(topHeaderBar != null, searchAtTop, isIncognito, hasTopDockSection) {
        var idx = 2 // top_bar/spacer + wordmark
        if (searchAtTop) idx += 1
        if (!isIncognito) {
            if (hasTopDockSection) idx += 1
            idx += 1
        }
        idx
    }

    val isSearchPinned by remember(searchAtTop) {
        derivedStateOf {
            searchAtTop && (
                listState.firstVisibleItemIndex > 2 ||
                    (listState.firstVisibleItemIndex == 2 && listState.firstVisibleItemScrollOffset > 0)
                )
        }
    }

    var quickAccessHeightPx by remember { mutableIntStateOf(0) }
    var pinnedSearchHeightPx by remember { mutableIntStateOf(0) }

    val isDiscoverVisible by remember(showDiscoverSection) {
        derivedStateOf {
            if (!showDiscoverSection) return@derivedStateOf false
            listState.layoutInfo.visibleItemsInfo.any { info ->
                val key = info.key as? String
                key != null && key.startsWith("ntp_discover_")
            }
        }
    }

    LaunchedEffect(showDiscoverSection) {
        if (showDiscoverSection) {
            discover.onHydrateCache()
        }
    }

    LaunchedEffect(isDiscoverVisible) {
        if (isDiscoverVisible) {
            discover.onVisible()
        }
    }

    var prevArticleCount by remember { mutableIntStateOf(discoverState.articles.size) }
    LaunchedEffect(discoverState.articles.size) {
        val hadZeroNowLoaded = prevArticleCount == 0 && discoverState.articles.isNotEmpty()
        prevArticleCount = discoverState.articles.size
        if (hadZeroNowLoaded && showDiscoverSection && listState.firstVisibleItemIndex > discoverStartIndex) {
            yield()
            val quickAccessIdx = (discoverStartIndex - 1).coerceAtLeast(0)
            if (searchAtTop && quickAccessHeightPx > pinnedSearchHeightPx && pinnedSearchHeightPx > 0) {
                listState.scrollToItem(
                    index = quickAccessIdx,
                    scrollOffset = quickAccessHeightPx - pinnedSearchHeightPx
                )
            } else {
                listState.scrollToItem(index = discoverStartIndex, scrollOffset = 0)
            }
        }
    }

    var lastHandledScrollNonce by remember { mutableIntStateOf(discoverState.refreshScrollNonce) }
    LaunchedEffect(discoverState.refreshScrollNonce) {
        if (discoverState.refreshScrollNonce > lastHandledScrollNonce) {
            lastHandledScrollNonce = discoverState.refreshScrollNonce
            if (showDiscoverSection) {
                yield()
                val quickAccessIdx = (discoverStartIndex - 1).coerceAtLeast(0)
                if (searchAtTop && quickAccessHeightPx > pinnedSearchHeightPx && pinnedSearchHeightPx > 0) {
                    listState.animateScrollToItem(
                        index = quickAccessIdx,
                        scrollOffset = quickAccessHeightPx - pinnedSearchHeightPx
                    )
                } else {
                    listState.animateScrollToItem(index = discoverStartIndex, scrollOffset = 0)
                }
            }
        }
    }

    val density = LocalDensity.current
    val pullMoreThresholdPx = with(density) { 128.dp.toPx() }
    var pullMoreOffsetPx by remember { mutableFloatStateOf(0f) }
    val pullMoreProgress by remember {
        derivedStateOf { (pullMoreOffsetPx / pullMoreThresholdPx).coerceIn(0f, 1f) }
    }

    val discoverNestedScroll = rememberDiscoverPullMoreConnection(
        showDiscoverSection = showDiscoverSection,
        isRefreshingMore = discoverState.isRefreshingMore,
        isDiscoverVisible = isDiscoverVisible,
        listState = listState,
        pullMoreThresholdPx = pullMoreThresholdPx,
        getOffsetPx = { pullMoreOffsetPx },
        setOffsetPx = { pullMoreOffsetPx = it },
        onRefreshDiscoverMore = discover.onRefreshMore
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
    ) {
        HomeWallpaperBackdrop(
            config = wallpaperConfig,
            isIncognito = isIncognito,
            isDark = dark
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (!isIncognito && !wallpaperConfig.isActive) {
                        drawAmbientSettingsCanvas(
                            isDark = dark,
                            primaryPastel = BansifyPastelPalette.Purple,
                            includeTopGradientWash = true,
                            accentContainerColor = ambientPrimaryContainer,
                            accentCompanionColor = ambientTertiaryContainer
                        )
                    }
                }
        ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val discoverColumns = when {
                maxWidth >= 1120.dp -> 4
                maxWidth >= 820.dp -> 3
                maxWidth >= 560.dp -> 2
                else -> 1
            }
            val discoverRows = remember(discoverState.articles, discoverColumns) {
                if (discoverColumns <= 1) emptyList() else discoverState.articles.chunked(discoverColumns)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .desktopMouseDragAndWheelScroll(listState)
                    .nestedScroll(discoverNestedScroll)
                    .stepScrollSound()
                    .testTag("ntp_feed_lazy_column"),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                if (topHeaderBar != null) {
                    item(key = "ntp_top_bar", contentType = "top_bar") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topSystemBarPadding)
                        ) {
                            topHeaderBar()
                        }
                    }
                } else {
                    item(key = "ntp_top_spacer", contentType = "spacer") {
                        Spacer(Modifier.height(topSystemBarPadding + 16.dp))
                    }
                }

                item(key = "ntp_wordmark", contentType = "wordmark") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!hideInlineSearchBar && !searchAtTop) {
                            Spacer(
                                modifier = Modifier
                                    .height(if (topHeaderBar != null) 28.dp else 18.dp)
                                    .testTag("ntp_wordmark_top_gap")
                            )
                        }
                        Wordmark(
                            isIncognito = isIncognito,
                            currentSearchEngine = settings.searchEngine,
                            onSelectSearchEngine = actions.onSelectSearchEngine,
                            onVoiceSearchClick = actions.onVoiceSearchClick
                        )
                    }
                }

                if (searchAtTop) {
                    item(key = "ntp_top_search_bar", contentType = "search_bar") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 14.dp)
                                .alpha(if (isSearchPinned) 0f else 1f)
                                .testTag("ntp_top_search_bar_container")
                        ) {
                            SearchPill(
                                isIncognito = isIncognito,
                                currentSearchEngine = settings.searchEngine,
                                onSelectSearchEngine = actions.onSelectSearchEngine,
                                onSearchClick = actions.onSearchClick,
                                onVoiceSearchClick = actions.onVoiceSearchClick,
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
                                onToggle = actions.onToggleIncognitoBlockThirdParty,
                            )
                        }
                    }
                    return@LazyColumn
                }

                if (hasTopDockSection) {
                    item(key = "ntp_quick_actions_and_rows") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(4.dp))

                            if (settings.showNtpShortcuts) {
                                HomeCardSectionHeader(
                                    title = stringResource(R.string.home_shortcuts_section),
                                    actionLabel = stringResource(R.string.home_add_shortcut_action),
                                    onActionClick = { showAddShortcutDialog = true },
                                    headerTestTag = "ntp_shortcuts_section_header",
                                    actionTestTag = "ntp_shortcuts_add_action"
                                )
                                HomeShortcutsDockCard(
                                    shortcuts = shortcuts,
                                    onOpenUrl = actions.onOpenUrl,
                                    onOpenService = actions.onOpenService,
                                    onAddClick = { showAddShortcutDialog = true },
                                    onEditShortcut = { editingShortcut = it },
                                    onDeleteShortcut = actions.onDeleteShortcut,
                                    onReorderShortcuts = actions.onReorderShortcuts
                                )
                                Spacer(Modifier.height(14.dp))
                            }

                            if (settings.showNtpBookmarks) {
                                HomeCardSectionHeader(
                                    title = stringResource(R.string.home_bookmarks_section),
                                    actionLabel = stringResource(R.string.see_all),
                                    onActionClick = actions.onOpenBookmarks,
                                    headerTestTag = "ntp_bookmarks_section_header",
                                    actionTestTag = "ntp_bookmarks_see_all"
                                )
                                HomeBookmarksDockCard(
                                    bookmarks = bookmarks,
                                    onOpenUrl = actions.onOpenUrl
                                )
                                Spacer(Modifier.height(14.dp))
                            }

                            if (settings.showNtpBansifyServices) {
                                HomeCardSectionHeader(
                                    title = stringResource(R.string.home_bansify_services_section),
                                    actionLabel = stringResource(R.string.home_service_settings_action),
                                    onActionClick = actions.onOpenServiceSettings,
                                    headerTestTag = "ntp_bansify_services_section_header",
                                    actionTestTag = "ntp_bansify_services_settings"
                                )
                                BansifyWorkspaceSuiteSection(
                                    onOpenService = actions.onOpenService,
                                    visibleServices = visibleServices
                                )
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                    }
                }

                if (!isIncognito) {
                    item(key = "ntp_community_report_box") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { quickAccessHeightPx = it.height }
                        ) {
                            HomeCardSectionHeader(
                                title = stringResource(R.string.home_quick_access_section),
                                actionLabel = if (!isIncognito) "Wallpaper" else stringResource(R.string.home_settings_action),
                                onActionClick = if (!isIncognito) onCustomizeWallpaperClick else actions.onCustomizeHomeClick,
                                headerTestTag = "ntp_quick_access_section_header",
                                actionTestTag = "ntp_quick_access_home_settings"
                            )
                            HomeReportFeedbackCard(
                                onOpenBugReport = actions.onOpenBugReport,
                                onOpenFeatureFeedback = actions.onOpenFeatureFeedback,
                                onOpenPublicReports = actions.onOpenUrl,
                                onOpenCommunity = actions.onOpenCommunity,
                                onOpenHelpSupport = actions.onOpenHelpSupport,
                                onOpenSettings = actions.onOpenSettings
                            )
                            Spacer(Modifier.height(if (showDiscoverSection) 16.dp else 10.dp))
                        }
                    }
                }

                if (showDiscoverSection) {
                    chromeHomeDiscoverSection(
                        discoverState = discoverState,
                        discoverColumns = discoverColumns,
                        discoverRows = discoverRows,
                        pullMoreProgress = pullMoreProgress,
                        onOpenUrl = actions.onOpenUrl,
                        onRefreshDiscoverMore = discover.onRefreshMore
                    )
                }
            }

            if (isSearchPinned) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(background.copy(alpha = 0.96f))
                        .padding(top = topSystemBarPadding)
                        .onSizeChanged { pinnedSearchHeightPx = it.height }
                        .testTag("ntp_pinned_search_bar_container")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 6.dp)
                    ) {
                        SearchPill(
                            isIncognito = isIncognito,
                            currentSearchEngine = settings.searchEngine,
                            onSelectSearchEngine = actions.onSelectSearchEngine,
                            onSearchClick = actions.onSearchClick,
                            onVoiceSearchClick = actions.onVoiceSearchClick,
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }

        if (!hideInlineSearchBar && !searchAtTop) {
            val dockWithBottomToolbar = topHeaderBar == null
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (canScrollDown || dockWithBottomToolbar) background else Color.Transparent)
                    .navigationBarsPadding()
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
                        .padding(top = 10.dp, bottom = if (topHeaderBar == null) 8.dp else 12.dp)
                ) {
                    SearchPill(
                        isIncognito = isIncognito,
                        currentSearchEngine = settings.searchEngine,
                        onSelectSearchEngine = actions.onSelectSearchEngine,
                        onSearchClick = actions.onSearchClick,
                        onVoiceSearchClick = actions.onVoiceSearchClick,
                    )
                }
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
                actions.onAddShortcut(title, url)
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
                actions.onUpdateShortcut(target.copy(title = title, url = url))
                editingShortcut = null
            },
            onDelete = {
                actions.onDeleteShortcut(target.id)
                editingShortcut = null
            }
        )
    }
}
