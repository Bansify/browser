package com.bansify.browser.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bansify.browser.browser.gecko.isLightArgbColor
import com.bansify.browser.ui.components.EdgeSwipeTabZones
import com.bansify.browser.ui.tv.findActivity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.bansify.browser.R
import com.bansify.browser.browser.*
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.components.ChromeToolbar
import com.bansify.browser.ui.components.PasswordFillSuggestionBar
import com.bansify.browser.ui.components.TabletTabStrip
import com.bansify.browser.ui.components.ToolbarDownloadChipState
import com.bansify.browser.ui.screens.ChromeHomeScreen
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.viewmodel.*

@Composable
internal fun BrowserAppMainScaffold(
    viewModel: BrowserViewModel,
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    tabCountForCurrentMode: Int,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    isBookmarked: Boolean,
    findInPage: FindInPageState,
    isBottomAddressBar: Boolean,
    isTabletLayout: Boolean,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    downloadChipState: ToolbarDownloadChipState,
    activeTabFillableCredentials: List<CredentialEntity>,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    downloads: List<DownloadEntity>,
    readingList: List<ReadingListEntity>,
    pageError: PageError?,
    onLaunchVoiceSearch: () -> Unit,
    onOpenReadingMode: () -> Unit = {},
    isDesktopMode: Boolean = false,
    isTvMode: Boolean = false,
    headerFocusRequester: FocusRequester? = null,
    onWebHeaderBottomWindowY: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    var dismissedFillKey by remember { mutableStateOf<Pair<String, String>?>(null) }
    var dismissedSimplifiedUrl by remember { mutableStateOf<String?>(null) }

    val activeProfile by viewModel.activeProfile.collectAsState()
    val hasUnreadBrowserAlerts by viewModel.hasUnreadBrowserAlerts.collectAsState()
    val discoverState by viewModel.discoverState.collectAsState()
    val geckoFullscreenTabId =
        com.bansify.browser.browser.gecko.GeckoContextMenuBridge.fullscreenTabId.collectAsState().value

    val swipeScope = rememberCoroutineScope()
    val headerDragOffset = remember { Animatable(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var isSettlingTabSwipe by remember { mutableStateOf(false) }

    val sameModeTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val currentTabIndex = sameModeTabs.indexOfFirst { it.id == activeTab.id }.coerceAtLeast(0)
    val prevTab = if (sameModeTabs.size > 1) {
        sameModeTabs[(currentTabIndex - 1 + sameModeTabs.size) % sameModeTabs.size]
    } else null
    val nextTab = if (sameModeTabs.size > 1) {
        sameModeTabs[(currentTabIndex + 1) % sameModeTabs.size]
    } else null

    LaunchedEffect(activeTab.id) {
        if (!isSettlingTabSwipe && headerDragOffset.value != 0f) {
            headerDragOffset.snapTo(0f)
        }
    }

    val captureActiveTabThumbnail: () -> Unit = {
        if (!activeTab.isNewTab) {
            com.bansify.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
                viewModel.onThumbnailCaptured(activeTab.id, bmp)
            }
        }
    }

    val handleHeaderHorizontalDragOffset: (Float) -> Unit = { rawDx ->
        if (!isSettlingTabSwipe) {
            val maxDrag = viewportWidthPx.coerceAtLeast(1f)
            val clamped = rawDx.coerceIn(-maxDrag, maxDrag)
            swipeScope.launch { headerDragOffset.snapTo(clamped) }
        }
    }

    val handleHeaderHorizontalDragEnd: (Float, Float) -> Unit = { totalDx, velocityX ->
        if (!isSettlingTabSwipe) {
            val width = viewportWidthPx.coerceAtLeast(1f)
            val commitByDistance = abs(totalDx) >= width * 0.24f
            val commitByVelocity = abs(velocityX) >= 950f && abs(totalDx) >= width * 0.08f
            val direction = when {
                (commitByDistance || commitByVelocity) && totalDx < 0f && nextTab != null -> 1
                (commitByDistance || commitByVelocity) && totalDx > 0f && prevTab != null -> -1
                else -> 0
            }
            if (direction != 0) {
                isSettlingTabSwipe = true
                captureActiveTabThumbnail()
                swipeScope.launch {
                    val target = if (direction > 0) -width else width
                    headerDragOffset.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 155, easing = FastOutSlowInEasing)
                    )
                    viewModel.switchAdjacentTab(direction)
                    headerDragOffset.snapTo(0f)
                    isSettlingTabSwipe = false
                }
            } else {
                swipeScope.launch {
                    headerDragOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
            }
        }
    }

    val toolbarComposable: @Composable (Boolean) -> Unit = { inScrollableHome ->
        ChromeToolbar(
            activeTab = activeTab,
            tabCount = tabCountForCurrentMode,
            settings = settings,
            accountState = accountState,
            isBookmarked = isBookmarked,
            findInPage = findInPage,
            isBottomPlacement = isBottomAddressBar,
            isTabletTabStripVisible = isTabletLayout,
            isTvMode = isTvMode,
            headerFocusRequester = headerFocusRequester,
            overflowMenuExpanded = overflowMenuExpanded,
            onOverflowMenuChange = onOverflowMenuChange,
            onHomeClick = {
                captureActiveTabThumbnail()
                viewModel.navigateHome()
            },
            onAccountClick = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
            },
            onProfileSwitcherClick = {
                viewModel.setProfileSwitcherVisible(true)
            },
            onProfileLongClick = {
                viewModel.setProfileSwitcherVisible(true)
            },
            activeProfile = activeProfile,
            onOmniboxClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
            onVoiceSearchClick = onLaunchVoiceSearch,
            onOpenMailClick = {
                viewModel.openOverlay(BrowserOverlay.Service( com.bansify.browser.data.ServiceId.MAIL ))
            },
            downloadChipState = downloadChipState,
            onDownloadChipClick = { viewModel.openOverlay(BrowserOverlay.Downloads) },
            onPageInfoClick = { viewModel.setPageInfoVisible(true) },
            onTabSwitcherClick = {
                if (!activeTab.isNewTab) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
                        viewModel.onThumbnailCaptured(activeTab.id, bmp)
                    }
                }
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
            },
            onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
            onNewIncognitoTabClick = { viewModel.createNewTab(isIncognito = true) },
            onCloseActiveTabClick = { viewModel.closeTab(activeTab.id) },
            onAddTabToNewGroupClick = { viewModel.addActiveTabToNewGroup() },
            onSwipeSwitchTab = { direction ->
                captureActiveTabThumbnail()
                viewModel.switchAdjacentTab(direction)
            },
            headerDragOffsetX = headerDragOffset.value,
            translateHeaderContent = !inScrollableHome,
            prevTabPreview = prevTab,
            nextTabPreview = nextTab,
            onHeaderHorizontalDragOffset = handleHeaderHorizontalDragOffset,
            onHeaderHorizontalDragEnd = handleHeaderHorizontalDragEnd,
            onCopyUrl = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
            onPasteAndGo = { input -> viewModel.openUrlInActiveTab(input) },
            onToggleAddressBarPosition = {
                val nextPos = if (isBottomAddressBar) AddressBarPosition.TOP else AddressBarPosition.BOTTOM
                if (activeTab.isNewTab) {
                    viewModel.updateSettings { it.copy(homeToolbarPosition = nextPos) }
                    val message = if (nextPos == AddressBarPosition.BOTTOM) {
                        "Home toolbar moved to bottom"
                    } else {
                        "Home toolbar moved to top"
                    }
                    viewModel.showSnackbar(message)
                } else {
                    viewModel.updateSettings { it.copy(addressBarPosition = nextPos) }
                    val message = if (nextPos == AddressBarPosition.BOTTOM) {
                        "Address bar moved to bottom"
                    } else {
                        "Address bar moved to top"
                    }
                    viewModel.showSnackbar(message)
                }
            },
            onEditUrlClick = {
                val seed = if (activeTab.isNewTab) "" else activeTab.url
                viewModel.openOverlay(BrowserOverlay.Omnibox(seed))
            },
            onShareClick = {
                if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
            },
            onToggleBookmarkClick = { viewModel.toggleBookmarkForActiveTab() },
            onFindQueryChange = { query ->
                viewModel.updateFindQuery(query)
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.findInPage(activeTab.id, query)
            },
            onFindNext = { forward ->
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.findNext(activeTab.id, forward)
            },
            onCloseFindInPage = {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.clearFindMatches(activeTab.id)
                viewModel.setFindInPageActive(false)
            },
            onShieldClick = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BLOCKING_PERMISSIONS))
            },
            onSelectSearchEngine = { engine ->
                viewModel.updateSettings { it.copy(searchEngine = engine) }
            },
            onExtensionsClick = {
                viewModel.setExtensionsToolbarSheetVisible(true)
            },
            onOpenExtensionsManager = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            onBackClick = {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.goBack(activeTab.id)
            },
            onForwardClick = {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.goForward(activeTab.id)
            },
            onReloadOrStopClick = {
                if (activeTab.isLoading) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.stopLoading(activeTab.id)
                } else {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(
                        activeTab.id,
                        fallbackUrl = activeTab.url
                    )
                }
            },
            onReaderModeClick = onOpenReadingMode,
            onToggleDesktopSiteClick = {
                val enabled = viewModel.toggleDesktopSiteForActiveTab()
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            },
            onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
            onOpenBrowserAlerts = {
                viewModel.openOverlay(BrowserOverlay.BrowserAlerts())
            },
            hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
            inScrollableHome = inScrollableHome,
            overflowMenuContent = {}
        )
    }

    val tabletStripComposable: @Composable () -> Unit = {
        TabletTabStrip(
            tabs = tabs,
            activeTab = activeTab,
            onSelectTab = { tabId ->
                if (tabId != activeTab.id) {
                    captureActiveTabThumbnail()
                }
                viewModel.selectTab(tabId)
            },
            onCloseTab = { tabId -> viewModel.closeTab(tabId) },
            onCloseOtherTabs = { keepTabId -> viewModel.closeOtherTabs(keepTabId) },
            onNewTabClick = {
                captureActiveTabThumbnail()
                viewModel.createNewTab(isIncognito = activeTab.isIncognito)
            },
            onReorderTab = { fromTabId, toTabId -> viewModel.reorderTab(fromTabId, toTabId) },
            onOpenTabGroupsGrid = {
                captureActiveTabThumbnail()
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
            }
        )
    }

    val isStandaloneApp by viewModel.isStandaloneWebAppMode.collectAsState()
    val currentOverlay by viewModel.overlay.collectAsState()
    val isDarkBrowserTheme = LocalIsDarkBrowserTheme.current
    val isGeckoFullscreen = geckoFullscreenTabId != null && geckoFullscreenTabId == activeTab.id && !activeTab.isNewTab
    val hideChromeForWebApp = (isStandaloneApp && !activeTab.isNewTab) || isGeckoFullscreen

    // Chrome-style top-address-bar mode: let Android navigation bar match the webpage's background color.
    val useWebPageNavBar = !activeTab.isNewTab &&
        !isBottomAddressBar &&
        !hideChromeForWebApp &&
        !activeTab.isIncognito
    val webPageNavBarColors = remember { mutableStateMapOf<String, Int>() }
    val defaultWebNavBarArgb = if (isDarkBrowserTheme && settings.forceDarkWebsites) 0xFF131318.toInt() else 0xFFFFFFFF.toInt()
    val resolvedWebNavBarArgb = webPageNavBarColors[activeTab.id] ?: defaultWebNavBarArgb

    LaunchedEffect(useWebPageNavBar, activeTab.id, activeTab.url, activeTab.isLoading, isDarkBrowserTheme, settings.forceDarkWebsites) {
        if (!useWebPageNavBar || currentOverlay != BrowserOverlay.None) return@LaunchedEffect
        kotlinx.coroutines.delay(if (activeTab.isLoading) 350L else 180L)
        com.bansify.browser.browser.gecko.GeckoSessionRegistry.sampleBottomEdgeColorAsync(activeTab.id) { sampledArgb ->
            webPageNavBarColors[activeTab.id] = sampledArgb
        }
    }

    val view = LocalView.current
    val hostWindow = remember(context) { context.findActivity()?.window }
    val shouldSyncWebNavIcons = useWebPageNavBar && currentOverlay == BrowserOverlay.None && !view.isInEditMode
    val isLightWebNavIcons = isLightArgbColor(resolvedWebNavBarArgb)
    if (shouldSyncWebNavIcons) {
        SideEffect {
            val controller = hostWindow?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightNavigationBars = isLightWebNavIcons
        }
    }
    DisposableEffect(shouldSyncWebNavIcons, isDarkBrowserTheme) {
        onDispose {
            if (shouldSyncWebNavIcons) {
                val controller = hostWindow?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
                controller?.isAppearanceLightNavigationBars = !isDarkBrowserTheme
            }
        }
    }

    val scaffoldBg = when {
        isGeckoFullscreen -> Color.Black
        activeTab.isIncognito -> com.bansify.browser.ui.theme.IncognitoBackground
        useWebPageNavBar -> Color(resolvedWebNavBarArgb)
        !activeTab.isNewTab && (isBottomAddressBar || hideChromeForWebApp) -> MaterialTheme.colorScheme.surface
        else -> com.bansify.browser.ui.components.expressiveCanvasColor()
    }

    val topSystemBarInsetHeight = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .asPaddingValues()
        .calculateTopPadding()
        .coerceAtLeast(24.dp)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = scaffoldBg,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!hideChromeForWebApp && isTabletLayout) {
                    tabletStripComposable()
                }
                if (!hideChromeForWebApp && !isBottomAddressBar && !activeTab.isNewTab) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                onWebHeaderBottomWindowY(coords.positionInWindow().y + coords.size.height.toFloat())
                            }
                    ) {
                        toolbarComposable(false)
                    }
                } else if (!isTabletLayout && !activeTab.isNewTab && (isBottomAddressBar || hideChromeForWebApp)) {
                    // Dedicated status-bar + display-cutout shield for webpages (Home extends edge-to-edge behind status bar)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(topSystemBarInsetHeight)
                            .background(scaffoldBg)
                    )
                }
            }
        },
        bottomBar = {
            if (!hideChromeForWebApp && isBottomAddressBar) toolbarComposable(false)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            val activeOrigin = remember(activeTab.url) {
                com.bansify.browser.data.PasswordCrypto.extractOrigin(activeTab.url)
            }
            val currentFillKey = activeTab.id to activeOrigin
            val showPasswordFillSheet = !activeTab.isNewTab &&
                !activeTab.isIncognito &&
                activeTabFillableCredentials.isNotEmpty() &&
                dismissedFillKey != currentFillKey

            if (!activeTab.isNewTab &&
                !isGeckoFullscreen &&
                !activeTab.isLoading &&
                settings.simplifiedViewEnabled &&
                pageError == null &&
                dismissedSimplifiedUrl != activeTab.url &&
                com.bansify.browser.browser.gecko.GeckoPageHelper.isLikelyReadableArticleUrl(activeTab.url)
            ) {
                com.bansify.browser.ui.components.SimplifiedViewBanner(
                    onOpenSimplified = {
                        dismissedSimplifiedUrl = activeTab.url
                        onOpenReadingMode()
                    },
                    onDismiss = {
                        dismissedSimplifiedUrl = activeTab.url
                    }
                )
            }

            val dragPx = headerDragOffset.value
            val incomingPeekTab = when {
                dragPx > 0f -> prevTab
                dragPx < 0f -> nextTab
                else -> null
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { viewportWidthPx = it.width.toFloat() }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(dragPx.roundToInt(), 0) }
                ) {
                    if (activeTab.isNewTab && isDesktopMode) {
                        com.bansify.browser.ui.screens.DesktopHomeScreen(
                            isIncognito = activeTab.isIncognito,
                            settings = settings,
                            shortcuts = shortcuts,
                            bookmarks = bookmarks,
                            topSystemBarPadding = if (!isTabletLayout) topSystemBarInsetHeight else 0.dp,
                            topHeaderBar = if (!isBottomAddressBar) {
                                { toolbarComposable(true) }
                            } else {
                                null
                            },
                            onSearchClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                            onVoiceSearchClick = onLaunchVoiceSearch,
                            onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                            onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                            onUpdateShortcut = { shortcut -> viewModel.updateShortcut(shortcut) },
                            onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                            onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
                            onToggleIncognitoBlockThirdParty = { block ->
                                viewModel.toggleIncognitoBlockThirdPartyCookies(block)
                            },
                            onOpenDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                            onOpenBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                            onOpenService = { serviceId -> viewModel.openOverlay(BrowserOverlay.Service(serviceId)) },
                            onSelectSearchEngine = { engine ->
                                viewModel.updateSettings { it.copy(searchEngine = engine) }
                            },
                            onCustomizeHomeClick = {
                                viewModel.openOverlay(
                                    BrowserOverlay.Settings(
                                        subScreen = SettingsSubScreen.HOMEPAGE,
                                        closeOnBack = true
                                    )
                                )
                            },
                            onOpenBugReport = {
                                viewModel.openOverlay(
                                    BrowserOverlay.Settings(
                                        subScreen = SettingsSubScreen.BUG_REPORT,
                                        closeOnBack = true
                                    )
                                )
                            },
                            onOpenFeatureFeedback = {
                                viewModel.openOverlay(
                                    BrowserOverlay.Settings(
                                        subScreen = SettingsSubScreen.FEEDBACK,
                                        closeOnBack = true
                                    )
                                )
                            },
                            onOpenCommunity = {
                                viewModel.openOverlay(
                                    BrowserOverlay.Settings(
                                        subScreen = SettingsSubScreen.COMMUNITY_CREDITS,
                                        closeOnBack = true
                                    )
                                )
                            },
                            discoverState = discoverState,
                            onHydrateDiscoverCache = { viewModel.hydrateDiscoverCacheIfPresent() },
                            onDiscoverVisible = { viewModel.onDiscoverVisible() },
                            onRefreshDiscoverMore = { scrollBack -> viewModel.refreshDiscoverMore(scrollBack) },
                            onOpenHelpSupport = {
                                viewModel.openOverlay(
                                    BrowserOverlay.Settings(
                                        subScreen = SettingsSubScreen.HELP_SUPPORT,
                                        closeOnBack = true
                                    )
                                )
                            },
                            onOpenSettings = {
                                viewModel.openOverlay(BrowserOverlay.Settings())
                            }
                        )
                    } else if (activeTab.isNewTab) {
                        ChromeHomeScreen(
                        isIncognito = activeTab.isIncognito,
                        settings = settings,
                        shortcuts = shortcuts,
                        bookmarks = bookmarks,
                        topSystemBarPadding = if (!isTabletLayout) topSystemBarInsetHeight else 0.dp,
                        hideInlineSearchBar = isTvMode,
                        topHeaderBar = if (!isBottomAddressBar) {
                            { toolbarComposable(true) }
                        } else {
                            null
                        },
                        onSearchClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                        onVoiceSearchClick = onLaunchVoiceSearch,
                        onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                        onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                        onUpdateShortcut = { shortcut -> viewModel.updateShortcut(shortcut) },
                        onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                        onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
                        onToggleIncognitoBlockThirdParty = { block ->
                            viewModel.toggleIncognitoBlockThirdPartyCookies(block)
                        },
                        onOpenDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                        onOpenBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                        onOpenService = { serviceId -> viewModel.openOverlay(BrowserOverlay.Service(serviceId)) },
                        onSelectSearchEngine = { engine ->
                            viewModel.updateSettings { it.copy(searchEngine = engine) }
                        },
                        onCustomizeHomeClick = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.HOMEPAGE,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenBugReport = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.BUG_REPORT,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenFeatureFeedback = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.FEEDBACK,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenBrowserAlerts = {
                            viewModel.openOverlay(BrowserOverlay.BrowserAlerts())
                        },
                        hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                        onOpenCommunity = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.COMMUNITY_CREDITS,
                                    closeOnBack = true
                                )
                            )
                        },
                        discoverState = discoverState,
                        onHydrateDiscoverCache = { viewModel.hydrateDiscoverCacheIfPresent() },
                        onDiscoverVisible = { viewModel.onDiscoverVisible() },
                        onRefreshDiscoverMore = { scrollBack -> viewModel.refreshDiscoverMore(scrollBack) },
                        onOpenHelpSupport = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.HELP_SUPPORT,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenSettings = {
                            viewModel.openOverlay(BrowserOverlay.Settings())
                        }
                    )
                    } else {
                        com.bansify.browser.ui.gecko.GeckoViewContainer(
                            activeTab = activeTab,
                            settings = settings,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                EdgeSwipeTabZones(
                    enabled = settings.edgeSwipeTabsEnabled && !hideChromeForWebApp,
                    rightEdgeTestTag = "home_swipe_tab_switcher_zone",
                    leftEdgeTestTag = "left_edge_swipe_tab_switcher_zone",
                    onTrigger = {
                        captureActiveTabThumbnail()
                        viewModel.openOverlay(
                            BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito)
                        )
                    }
                )

                if (incomingPeekTab != null && viewportWidthPx > 0f) {
                    val peekOffsetPx = if (dragPx > 0f) dragPx - viewportWidthPx else dragPx + viewportWidthPx
                    com.bansify.browser.ui.components.AdjacentTabPeekCard(
                        tab = incomingPeekTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(peekOffsetPx.roundToInt(), 0) }
                    )
                }

                if (!activeTab.isNewTab) {
                    val detectedVideo by viewModel.activeTabDetectedVideo.collectAsState()
                    val activeNativeVideo by viewModel.activeNativeVideoPlayer.collectAsState()
                    val video = detectedVideo
                    if (video != null && activeNativeVideo == null && pageError == null) {
                        com.bansify.browser.ui.components.FloatingNativeVideoPill(
                            video = video,
                            onOpenNativePlayer = { viewModel.openNativeVideoPlayer(video) },
                            onDismiss = { viewModel.dismissDetectedVideoForTab(activeTab.id) },
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 68.dp)
                        )
                    }
                }

                if (isGeckoFullscreen) {
                    com.bansify.browser.ui.components.GeckoFullscreenExitPill(
                        onExit = { com.bansify.browser.browser.gecko.GeckoContextMenuBridge.exitFullscreen() },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                    )
                }

                if (pageError != null && pageError.tabId == activeTab.id) {
                    PageErrorOverlay(
                        error = pageError,
                        onRetry = {
                            viewModel.dismissPageError()
                            com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(
                                pageError.tabId,
                                fallbackUrl = pageError.url.ifBlank { activeTab.url }
                            )
                        },
                        onClose = {
                            viewModel.dismissPageError()
                            viewModel.closeTab(pageError.tabId)
                        }
                    )
                }
            }

            if (showPasswordFillSheet) {
                PasswordFillSuggestionBar(
                    credentials = activeTabFillableCredentials,
                    onSelectCredential = { username, plainPassword ->
                        com.bansify.browser.browser.gecko.GeckoJsBridge.fillCredentialInTab(
                            activeTab.id,
                            username,
                            plainPassword
                        )
                        dismissedFillKey = currentFillKey
                    },
                    onDismiss = {
                        dismissedFillKey = currentFillKey
                    },
                    onOpenPasswordManager = {
                        dismissedFillKey = currentFillKey
                        viewModel.openOverlay(
                            BrowserOverlay.Settings(
                                subScreen = SettingsSubScreen.AUTOFILL,
                                closeOnBack = true
                            )
                        )
                    }
                )
            }
        }
    }
}
