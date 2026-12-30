package com.bansify.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.bansify.browser.browser.gecko.GeckoContextMenuBridge
import com.bansify.browser.browser.gecko.GeckoJsBridge
import com.bansify.browser.browser.gecko.GeckoPageHelper
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.isLightArgbColor
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.components.AdjacentTabPeekCard
import com.bansify.browser.ui.components.ChromeToolbar
import com.bansify.browser.ui.components.ChromeToolbarState
import com.bansify.browser.ui.components.ChromeToolbarSwipeState
import com.bansify.browser.ui.components.EdgeSwipeTabZones
import com.bansify.browser.ui.components.FloatingNativeVideoPill
import com.bansify.browser.ui.components.GeckoFullscreenExitPill
import com.bansify.browser.ui.components.HomeEntranceContainer
import com.bansify.browser.ui.components.PasswordFillSuggestionBar
import com.bansify.browser.ui.components.SimplifiedViewBanner
import com.bansify.browser.ui.components.SplitViewWorkspace
import com.bansify.browser.ui.components.TabletTabStrip
import com.bansify.browser.ui.components.ToolbarDownloadChipState
import com.bansify.browser.ui.components.ViewportRevealVeil
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.gecko.GeckoViewContainer
import com.bansify.browser.ui.screens.ChromeHomeScreen
import com.bansify.browser.ui.screens.DesktopHomeScreen
import com.bansify.browser.ui.screens.HomeScreenActions
import com.bansify.browser.ui.screens.HomeScreenDiscoverProps
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.tv.findActivity
import com.bansify.browser.viewmodel.BrowserViewModel
import com.bansify.browser.viewmodel.PageError
import com.bansify.browser.viewmodel.addActiveTabToNewGroup
import com.bansify.browser.viewmodel.addShortcut
import com.bansify.browser.viewmodel.closeOtherTabs
import com.bansify.browser.viewmodel.closeTab
import com.bansify.browser.viewmodel.closeTabsToRight
import com.bansify.browser.viewmodel.createNewTab
import com.bansify.browser.viewmodel.createNewTabToRight
import com.bansify.browser.viewmodel.deleteShortcut
import com.bansify.browser.viewmodel.dismissDetectedVideoForTab
import com.bansify.browser.viewmodel.dismissPageError
import com.bansify.browser.viewmodel.duplicateTab
import com.bansify.browser.viewmodel.freeUpRamNow
import com.bansify.browser.viewmodel.hibernateTab
import com.bansify.browser.viewmodel.hydrateDiscoverCacheIfPresent
import com.bansify.browser.viewmodel.navigateHome
import com.bansify.browser.viewmodel.openBansifyService
import com.bansify.browser.viewmodel.onDiscoverVisible
import com.bansify.browser.viewmodel.onThumbnailCaptured
import com.bansify.browser.viewmodel.openNativeVideoPlayer
import com.bansify.browser.viewmodel.openOverlay
import com.bansify.browser.viewmodel.openUrlInActiveTab
import com.bansify.browser.viewmodel.refreshDiscoverMore
import com.bansify.browser.viewmodel.refreshRamSnapshot
import com.bansify.browser.viewmodel.reloadTabById
import com.bansify.browser.viewmodel.reorderShortcuts
import com.bansify.browser.viewmodel.reorderTab
import com.bansify.browser.viewmodel.selectTab
import com.bansify.browser.viewmodel.setExtensionsToolbarSheetVisible
import com.bansify.browser.viewmodel.setPageInfoVisible
import com.bansify.browser.viewmodel.setProfileSwitcherVisible
import com.bansify.browser.viewmodel.showSnackbar
import com.bansify.browser.viewmodel.switchAdjacentTab
import com.bansify.browser.viewmodel.toggleBookmarkForTab
import com.bansify.browser.viewmodel.toggleDesktopSiteForTab
import com.bansify.browser.viewmodel.toggleIncognitoBlockThirdPartyCookies
import com.bansify.browser.viewmodel.togglePinTab
import com.bansify.browser.viewmodel.closeSplitView
import com.bansify.browser.viewmodel.dragSplitDivider
import com.bansify.browser.viewmodel.focusSplitPane
import com.bansify.browser.viewmodel.openTabInSplitView
import com.bansify.browser.viewmodel.setHomeWallpaperSheetVisible
import com.bansify.browser.viewmodel.swapSplitPanes
import com.bansify.browser.viewmodel.updateSettings
import com.bansify.browser.viewmodel.updateShortcut
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val isAppLockEnabled = viewModel.appLockState.collectAsState().value.isEnabled
    val discoverState by viewModel.discoverState.collectAsState()
    val homeWallpaperConfig by viewModel.homeWallpaperConfig.collectAsState()
    val splitViewState by viewModel.splitViewState.collectAsState()
    val geckoFullscreenTabId = GeckoContextMenuBridge.fullscreenTabId.collectAsState().value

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
            GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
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

    val toolbarActions = buildChromeToolbarActions(
        context = context,
        viewModel = viewModel,
        activeTab = activeTab,
        isBottomAddressBar = isBottomAddressBar,
        onCaptureThumbnail = captureActiveTabThumbnail,
        onLaunchVoiceSearch = onLaunchVoiceSearch,
        onOpenReadingMode = onOpenReadingMode
    )

    val toolbarComposable: @Composable (Boolean) -> Unit = { inScrollableHome ->
        ChromeToolbar(
            state = ChromeToolbarState(
                activeTab = activeTab,
                tabCount = tabCountForCurrentMode,
                isBookmarked = isBookmarked,
                findInPage = findInPage,
                isBottomPlacement = isBottomAddressBar,
                isTabletTabStripVisible = isTabletLayout,
                inScrollableHome = inScrollableHome,
                isTvMode = isTvMode,
                activeProfile = activeProfile,
                hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                isAppLockEnabled = isAppLockEnabled,
                downloadChipState = downloadChipState,
                headerFocusRequester = headerFocusRequester
            ),
            settings = settings,
            accountState = accountState,
            actions = toolbarActions,
            swipeState = ChromeToolbarSwipeState(
                headerDragOffsetX = headerDragOffset.value,
                translateHeaderContent = !inScrollableHome,
                prevTabPreview = prevTab,
                nextTabPreview = nextTab,
                onHeaderHorizontalDragOffset = handleHeaderHorizontalDragOffset,
                onHeaderHorizontalDragEnd = handleHeaderHorizontalDragEnd,
                onSwipeSwitchTab = { direction ->
                    captureActiveTabThumbnail()
                    viewModel.switchAdjacentTab(direction)
                }
            ),
            overflowMenuExpanded = overflowMenuExpanded,
            onOverflowMenuChange = onOverflowMenuChange,
            overflowMenuContent = {}
        )
    }

    val appMemoryBreakdown by viewModel.appMemoryBreakdown.collectAsState()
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
            },
            memoryBreakdown = appMemoryBreakdown,
            onRefreshMemory = { viewModel.refreshRamSnapshot() },
            onTogglePinTab = { tabId -> viewModel.togglePinTab(tabId) },
            onDuplicateTab = { tabId ->
                captureActiveTabThumbnail()
                viewModel.duplicateTab(tabId)
            },
            onNewTabToRight = { anchorId ->
                captureActiveTabThumbnail()
                viewModel.createNewTabToRight(anchorId)
            },
            onCloseTabsToRight = { anchorId -> viewModel.closeTabsToRight(anchorId) },
            onReloadTab = { tabId -> viewModel.reloadTabById(tabId) },
            onBookmarkTab = { tabId -> viewModel.toggleBookmarkForTab(tabId) },
            onCopyTabUrl = { tabId ->
                tabs.firstOrNull { it.id == tabId }?.url?.let { url ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                    viewModel.showSnackbar("Link copied")
                }
            },
            onToggleDesktopSiteTab = { tabId -> viewModel.toggleDesktopSiteForTab(tabId) },
            onHibernateTab = { tabId -> viewModel.hibernateTab(tabId) },
            onFreeUpRamNow = { viewModel.freeUpRamNow() },
            onOpenPerformanceSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.PERFORMANCE))
            },
            onOpenAboutMemory = {
                captureActiveTabThumbnail()
                viewModel.createNewTab(url = "about:memory", isIncognito = false)
            },
            onOpenInSplitView = { tabId -> viewModel.openTabInSplitView(tabId) }
        )
    }

    val isStandaloneApp by viewModel.isStandaloneWebAppMode.collectAsState()
    val currentOverlay by viewModel.overlay.collectAsState()
    val isDarkBrowserTheme = LocalIsDarkBrowserTheme.current
    val isGeckoFullscreen = geckoFullscreenTabId != null && geckoFullscreenTabId == activeTab.id && !activeTab.isNewTab
    val hideChromeForWebApp = (isStandaloneApp && !activeTab.isNewTab) || isGeckoFullscreen

    // Chrome-style top-address-bar mode: let Android navigation bar match the webpage's background color.
    // Skip on TV/Desktop where full-frame GPU pixel readbacks waste Mali/RAM bandwidth with no mobile nav bar.
    val useWebPageNavBar = !activeTab.isNewTab &&
        !isBottomAddressBar &&
        !hideChromeForWebApp &&
        !activeTab.isIncognito &&
        !isTvMode &&
        !isDesktopMode
    val webPageNavBarColors = remember { mutableStateMapOf<String, Int>() }
    val defaultWebNavBarArgb = if (isDarkBrowserTheme && settings.forceDarkWebsites) 0xFF131318.toInt() else 0xFFFFFFFF.toInt()
    val resolvedWebNavBarArgb = webPageNavBarColors[activeTab.id] ?: defaultWebNavBarArgb

    LaunchedEffect(useWebPageNavBar, activeTab.id, activeTab.url, activeTab.isLoading, isDarkBrowserTheme, settings.forceDarkWebsites) {
        if (!useWebPageNavBar || currentOverlay != BrowserOverlay.None) return@LaunchedEffect
        delay(if (activeTab.isLoading) 350L else 180L)
        GeckoSessionRegistry.sampleBottomEdgeColorAsync(activeTab.id) { sampledArgb ->
            webPageNavBarColors[activeTab.id] = sampledArgb
        }
    }

    val view = LocalView.current
    val hostWindow = remember(context) { context.findActivity()?.window }
    val shouldSyncWebNavIcons = useWebPageNavBar && currentOverlay == BrowserOverlay.None && !view.isInEditMode
    val isLightWebNavIcons = isLightArgbColor(resolvedWebNavBarArgb)
    if (shouldSyncWebNavIcons) {
        SideEffect {
            val controller = hostWindow?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightNavigationBars = isLightWebNavIcons
        }
    }
    DisposableEffect(shouldSyncWebNavIcons, isDarkBrowserTheme) {
        onDispose {
            if (shouldSyncWebNavIcons) {
                val controller = hostWindow?.let { WindowCompat.getInsetsController(it, view) }
                controller?.isAppearanceLightNavigationBars = !isDarkBrowserTheme
            }
        }
    }

    val scaffoldBg = when {
        isGeckoFullscreen -> Color.Black
        activeTab.isIncognito -> IncognitoBackground
        useWebPageNavBar -> Color(resolvedWebNavBarArgb)
        !activeTab.isNewTab && (isBottomAddressBar || hideChromeForWebApp) -> MaterialTheme.colorScheme.surface
        else -> expressiveCanvasColor()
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
                val pinTopToolbar = !hideChromeForWebApp && !isBottomAddressBar &&
                    (!activeTab.isNewTab || isDesktopMode || isTabletLayout)
                if (pinTopToolbar) {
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
                PasswordCrypto.extractOrigin(activeTab.url)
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
                GeckoPageHelper.isLikelyReadableArticleUrl(activeTab.url)
            ) {
                SimplifiedViewBanner(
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
                    val openSettingsSub: (SettingsSubScreen) -> Unit = { sub ->
                        viewModel.openOverlay(BrowserOverlay.Settings(subScreen = sub, closeOnBack = true))
                    }
                    if (activeTab.isNewTab) {
                        val servicesConfig = viewModel.bansifyServicesConfig.collectAsState().value
                        val visibleHomeServices = servicesConfig.visibleHomeDockServices()
                        val homeActions = HomeScreenActions(
                            onSearchClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                            onVoiceSearchClick = onLaunchVoiceSearch,
                            onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                            onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                            onUpdateShortcut = { shortcut -> viewModel.updateShortcut(shortcut) },
                            onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                            onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
                            onToggleIncognitoBlockThirdParty = { block -> viewModel.toggleIncognitoBlockThirdPartyCookies(block) },
                            onOpenDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                            onOpenBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                            onOpenService = { serviceId -> viewModel.openBansifyService(serviceId) },
                            onOpenServiceSettings = { openSettingsSub(SettingsSubScreen.BANSIFY_SERVICES) },
                            onSelectSearchEngine = { engine -> viewModel.updateSettings { it.copy(searchEngine = engine) } },
                            onCustomizeHomeClick = { openSettingsSub(SettingsSubScreen.HOMEPAGE) },
                            onOpenBugReport = { openSettingsSub(SettingsSubScreen.BUG_REPORT) },
                            onOpenFeatureFeedback = { openSettingsSub(SettingsSubScreen.FEEDBACK) },
                            onOpenBrowserAlerts = { viewModel.openOverlay(BrowserOverlay.BrowserAlerts()) },
                            onOpenCommunity = { openSettingsSub(SettingsSubScreen.COMMUNITY_CREDITS) },
                            onOpenHelpSupport = { openSettingsSub(SettingsSubScreen.HELP_SUPPORT) },
                            onOpenSettings = { viewModel.openOverlay(BrowserOverlay.Settings()) }
                        )
                        val homeDiscover = HomeScreenDiscoverProps(
                            state = discoverState,
                            onHydrateCache = { viewModel.hydrateDiscoverCacheIfPresent() },
                            onVisible = { viewModel.onDiscoverVisible() },
                            onRefreshMore = { scrollBack -> viewModel.refreshDiscoverMore(scrollBack) }
                        )
                        val isHomeTopBarPinned = !isBottomAddressBar && (isDesktopMode || isTabletLayout)
                        val homeTopBar: (@Composable () -> Unit)? =
                            if (!isBottomAddressBar && !isHomeTopBarPinned) { { toolbarComposable(true) } } else null
                        val homeTopPadding = if (!isTabletLayout && !isHomeTopBarPinned) topSystemBarInsetHeight else 0.dp
                        HomeEntranceContainer {
                        if (isDesktopMode) {
                            DesktopHomeScreen(
                                isIncognito = activeTab.isIncognito,
                                settings = settings,
                                shortcuts = shortcuts,
                                bookmarks = bookmarks,
                                topSystemBarPadding = homeTopPadding,
                                topHeaderBar = homeTopBar,
                                actions = homeActions,
                                discover = homeDiscover,
                                visibleServices = visibleHomeServices,
                                wallpaperConfig = homeWallpaperConfig,
                                onCustomizeWallpaperClick = { viewModel.setHomeWallpaperSheetVisible(true) }
                            )
                        } else {
                            ChromeHomeScreen(
                                isIncognito = activeTab.isIncognito,
                                settings = settings,
                                shortcuts = shortcuts,
                                bookmarks = bookmarks,
                                topSystemBarPadding = homeTopPadding,
                                hideInlineSearchBar = isTvMode,
                                topHeaderBar = homeTopBar,
                                actions = homeActions,
                                discover = homeDiscover,
                                hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                                visibleServices = visibleHomeServices,
                                wallpaperConfig = homeWallpaperConfig,
                                onCustomizeWallpaperClick = { viewModel.setHomeWallpaperSheetVisible(true) }
                            )
                        }
                        }
                    } else {
                        val secondaryTab = splitViewState.secondaryTabId?.let { id -> tabs.firstOrNull { it.id == id && it.id != activeTab.id } }
                        if (splitViewState.isActive && secondaryTab != null && (isDesktopMode || isTabletLayout)) {
                            SplitViewWorkspace(
                                primaryTab = activeTab,
                                secondaryTab = secondaryTab,
                                settings = settings,
                                splitState = splitViewState,
                                onFocusPane = { viewModel.focusSplitPane(it) },
                                onDividerDragDelta = { viewModel.dragSplitDivider(it) },
                                onSwapPanes = { viewModel.swapSplitPanes() },
                                onCloseSplit = { viewModel.closeSplitView() }
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                GeckoViewContainer(activeTab = activeTab, settings = settings, modifier = Modifier.fillMaxSize())
                                ViewportRevealVeil(
                                    transitionKey = activeTab.id to activeTab.isNewTab,
                                    veilColor = if (activeTab.isIncognito) IncognitoBackground else MaterialTheme.colorScheme.background
                                )
                            }
                        }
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
                    AdjacentTabPeekCard(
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
                        FloatingNativeVideoPill(
                            video = video,
                            onOpenNativePlayer = { viewModel.openNativeVideoPlayer(video) },
                            onDismiss = { viewModel.dismissDetectedVideoForTab(activeTab.id) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 68.dp)
                        )
                    }
                }

                if (isGeckoFullscreen) {
                    GeckoFullscreenExitPill(
                        onExit = { GeckoContextMenuBridge.exitFullscreen() },
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }

                if (pageError != null && pageError.tabId == activeTab.id) {
                    PageErrorOverlay(
                        error = pageError,
                        onRetry = {
                            viewModel.dismissPageError()
                            GeckoSessionRegistry.reload(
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
                        GeckoJsBridge.fillCredentialInTab(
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
