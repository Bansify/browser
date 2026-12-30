package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.HomeWallpaperConfig
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.DiscoverArticleCard
import com.bansify.browser.ui.components.DiscoverEmptyErrorCard
import com.bansify.browser.ui.components.DiscoverLoadingPlaceholderCard
import com.bansify.browser.ui.components.DiscoverPullMoreFooterCard
import com.bansify.browser.ui.components.DiscoverSectionHeader
import com.bansify.browser.ui.components.HomeReportFeedbackCard
import com.bansify.browser.ui.components.HomeWallpaperBackdrop
import com.bansify.browser.ui.components.desktopMouseDragAndWheelScroll
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

/**
 * Dedicated Android Desktop New Tab / Home dashboard.
 *
 * Uses the same pinned header/omnibox bar as active webpages (provided by the scaffold),
 * opens with a single full-width `"Bansify Browser"` + inline shortcuts strip, followed by a
 * two-column workspace (Bansify Services & Bookmarks on the left; Quick Shortcuts & Quick Access
 * on the right) and the multi-column Daily Discover feed below.
 */
@Composable
fun DesktopHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity> = emptyList(),
    topSystemBarPadding: Dp = 0.dp,
    topHeaderBar: (@Composable () -> Unit)? = null,
    actions: HomeScreenActions,
    discover: HomeScreenDiscoverProps = HomeScreenDiscoverProps(),
    visibleServices: List<ServiceId> = BansifyServicesConfig.DEFAULT_HOME_DOCK_ORDER,
    wallpaperConfig: HomeWallpaperConfig = HomeWallpaperConfig(),
    onCustomizeWallpaperClick: () -> Unit = {}
) {
    val discoverState = discover.state
    val dark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val background = when {
        isIncognito -> IncognitoBackground
        isSimple -> MaterialTheme.colorScheme.background
        else -> expressiveCanvasColor()
    }
    val ambientPrimaryContainer = MaterialTheme.colorScheme.primaryContainer
    val ambientTertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val showDiscoverSection = !isIncognito && settings.showNtpDiscover

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val listState = rememberLazyListState()
    val isDiscoverVisible by remember(showDiscoverSection) {
        derivedStateOf {
            if (!showDiscoverSection) return@derivedStateOf false
            listState.layoutInfo.visibleItemsInfo.any { info ->
                val key = info.key as? String
                key != null && key.startsWith("desktop_ntp_discover_")
            }
        }
    }

    LaunchedEffect(showDiscoverSection) {
        if (showDiscoverSection) discover.onHydrateCache()
    }
    LaunchedEffect(isDiscoverVisible) {
        if (isDiscoverVisible) discover.onVisible()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .drawBehind {
                if (!isIncognito && !isSimple && !wallpaperConfig.isActive) {
                    drawAmbientSettingsCanvas(
                        isDark = dark,
                        primaryPastel = BansifyPastelPalette.Purple,
                        includeTopGradientWash = true,
                        accentContainerColor = ambientPrimaryContainer,
                        accentCompanionColor = ambientTertiaryContainer
                    )
                }
            }
            .testTag("desktop_home_screen")
    ) {
        HomeWallpaperBackdrop(
            config = wallpaperConfig,
            isIncognito = isIncognito,
            isDark = dark
        )
        val layoutPlan = remember(maxWidth) {
            resolveDesktopHomeLayoutPlan(maxWidth.value.toInt())
        }
        val discoverRows = remember(discoverState.articles, layoutPlan.discoverColumns) {
            if (layoutPlan.discoverColumns <= 1) {
                emptyList()
            } else {
                discoverState.articles.chunked(layoutPlan.discoverColumns)
            }
        }

        val hasLeftColumn = settings.showNtpBansifyServices || settings.showNtpBookmarks
        val hasRightColumn = true // Quick Access card is always shown alongside optional Quick Shortcuts

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .desktopMouseDragAndWheelScroll(listState)
                .testTag("desktop_ntp_lazy_column"),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            if (topHeaderBar != null) {
                item(key = "desktop_ntp_top_bar", contentType = "top_bar") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topSystemBarPadding)
                    ) {
                        topHeaderBar()
                    }
                }
            } else {
                item(key = "desktop_ntp_top_spacer", contentType = "spacer") {
                    Spacer(Modifier.height(topSystemBarPadding + 14.dp))
                }
            }

            // Single full-width top line: "Bansify Browser" followed inline by all shortcuts
            item(key = "desktop_ntp_shortcuts_strip", contentType = "shortcuts_strip") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DesktopHomeShortcutsStrip(
                        shortcuts = shortcuts,
                        isIncognito = isIncognito,
                        onOpenUrl = actions.onOpenUrl,
                        onAddClick = { showAddShortcutDialog = true },
                        onEditShortcut = { editingShortcut = it },
                        onDeleteShortcut = actions.onDeleteShortcut,
                        onReorderShortcuts = actions.onReorderShortcuts,
                        onWallpaperClick = onCustomizeWallpaperClick,
                        modifier = Modifier.widthIn(max = layoutPlan.maxContentWidthDp.dp)
                    )
                }
            }

            if (isIncognito) {
                item(key = "desktop_ntp_incognito", contentType = "incognito") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        ) {
                            IncognitoCard(
                                blockThirdParty = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                                onToggle = actions.onToggleIncognitoBlockThirdParty
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // Two-column desktop workspace grid (collapses cleanly when window narrows < 900dp)
            item(key = "desktop_ntp_workspace", contentType = "workspace") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val workspaceModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = layoutPlan.maxContentWidthDp.dp)

                    val leftColumnContent: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (settings.showNtpBansifyServices) {
                                Column(modifier = Modifier.fillMaxWidth()) {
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
                                }
                            }
                            if (settings.showNtpBookmarks) {
                                Column(modifier = Modifier.fillMaxWidth()) {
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
                                }
                            }
                        }
                    }

                    val rightColumnContent: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (settings.showNtpShortcuts) {
                                Column(modifier = Modifier.fillMaxWidth()) {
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
                                }
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HomeCardSectionHeader(
                                    title = stringResource(R.string.home_quick_access_section),
                                    actionLabel = stringResource(R.string.home_settings_action),
                                    onActionClick = actions.onCustomizeHomeClick,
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
                            }
                        }
                    }

                    if (layoutPlan.useTwoColumnWorkspace && hasLeftColumn && hasRightColumn) {
                        Row(
                            modifier = workspaceModifier.testTag("desktop_home_two_column_workspace"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1f)) { leftColumnContent() }
                            Box(modifier = Modifier.weight(1f)) { rightColumnContent() }
                        }
                    } else {
                        Column(
                            modifier = workspaceModifier,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (hasLeftColumn) leftColumnContent()
                            if (hasRightColumn) rightColumnContent()
                        }
                    }
                }
            }

            if (showDiscoverSection) {
                item(key = "desktop_ntp_discover_header", contentType = "discover_header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 26.dp, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = layoutPlan.maxContentWidthDp.dp)
                        ) {
                            DiscoverSectionHeader(
                                isRefreshing = discoverState.isRefreshingMore,
                                onRefreshClick = { discover.onRefreshMore(false) }
                            )
                        }
                    }
                }

                when {
                    discoverState.isLoading && discoverState.articles.isEmpty() -> {
                        item(key = "desktop_ntp_discover_loading", contentType = "discover_skeleton") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 40.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = layoutPlan.maxContentWidthDp.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    repeat(layoutPlan.discoverColumns.coerceAtLeast(1)) {
                                        DiscoverLoadingPlaceholderCard(
                                            modifier = Modifier.weight(1f),
                                            applyOuterPadding = false,
                                            compactDesktop = true
                                        )
                                    }
                                }
                            }
                        }
                    }

                    discoverState.articles.isEmpty() && discoverState.errorMessage != null -> {
                        item(key = "desktop_ntp_discover_error", contentType = "discover_error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 720.dp)
                                ) {
                                    DiscoverEmptyErrorCard(
                                        message = discoverState.errorMessage,
                                        onRetry = { discover.onRefreshMore(false) }
                                    )
                                }
                            }
                        }
                    }

                    discoverState.articles.isNotEmpty() -> {
                        if (layoutPlan.discoverColumns <= 1) {
                            items(
                                items = discoverState.articles,
                                key = { article -> "desktop_ntp_discover_article_${article.id}" },
                                contentType = { "discover_article" }
                            ) { article ->
                                DiscoverArticleCard(
                                    article = article,
                                    onClick = { actions.onOpenUrl(article.url) }
                                )
                            }
                        } else {
                            items(
                                items = discoverRows,
                                key = { row -> "desktop_ntp_discover_row_${row.first().id}" },
                                contentType = { "discover_article_row" }
                            ) { row ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 40.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = layoutPlan.maxContentWidthDp.dp)
                                            .height(IntrinsicSize.Max),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        row.forEach { article ->
                                            DiscoverArticleCard(
                                                article = article,
                                                onClick = { actions.onOpenUrl(article.url) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                applyOuterPadding = false,
                                                compactDesktop = true
                                            )
                                        }
                                        repeat(layoutPlan.discoverColumns - row.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "desktop_ntp_discover_footer", contentType = "discover_footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                DiscoverPullMoreFooterCard(
                                    pullProgress = 0f,
                                    isRefreshing = discoverState.isRefreshingMore,
                                    onTriggerRefresh = { discover.onRefreshMore(true) }
                                )
                            }
                        }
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
