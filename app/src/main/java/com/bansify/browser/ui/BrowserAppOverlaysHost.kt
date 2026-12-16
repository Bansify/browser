package com.bansify.browser.ui

import android.content.Context
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.bansify.browser.R
import com.bansify.browser.browser.*
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import android.webkit.ValueCallback
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.ui.components.ChromeOverflowMenu
import com.bansify.browser.ui.screens.BookmarksScreen
import com.bansify.browser.ui.screens.DeleteBrowsingDataScreen
import com.bansify.browser.ui.screens.DownloadsScreen
import com.bansify.browser.ui.screens.HistoryScreen
import com.bansify.browser.ui.screens.OmniboxOverlay
import com.bansify.browser.ui.screens.ReadingListScreen
import com.bansify.browser.ui.screens.RecentTabsScreen
import com.bansify.browser.ui.screens.ServiceScreen
import com.bansify.browser.ui.screens.SettingsScreen
import com.bansify.browser.ui.screens.TabSwitcherScreen
import com.bansify.browser.updater.UpdateState
import com.bansify.browser.viewmodel.*

@Composable
internal fun BrowserAppOverflowMenuHost(
    overflowMenuExpanded: Boolean,
    onDismissOverflow: () -> Unit,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomAddressBar: Boolean,
    settings: BrowserSettings,
    adBlockAllowlist: Set<String>,
    webViewPool: WebViewPool,
    viewModel: BrowserViewModel,
    onNavigateBackInCurrentTab: () -> Unit,
    onOpenReadingModeForCurrentTab: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit,
    onPinCurrentPageToHomeScreen: () -> Unit
) {
    val context = LocalContext.current

    ChromeOverflowMenu(
        expanded = overflowMenuExpanded,
        activeTab = activeTab,
        isBookmarked = isBookmarked,
        isBottomPlacement = isBottomAddressBar,
        onDismiss = onDismissOverflow,
        onBack = onNavigateBackInCurrentTab,
        onForward = {
            if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.goForward(activeTab.id)
            } else {
                webViewPool.goForward(activeTab.id)
            }
        },
        onToggleBookmark = { viewModel.toggleBookmarkForActiveTab() },
        onDownloadPage = {
            viewModel.saveOfflinePageForActiveTab(webViewPool)
        },
        onReloadOrStop = {
            val isGecko = activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW
            if (activeTab.isLoading) {
                if (isGecko) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.stopLoading(activeTab.id)
                } else {
                    webViewPool.stopLoading(activeTab.id)
                }
            } else {
                if (isGecko) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.reload(activeTab.id)
                } else {
                    webViewPool.reload(activeTab.id)
                }
            }
        },
        onNewTab = { viewModel.createNewTab(isIncognito = false) },
        onNewIncognitoTab = { viewModel.createNewTab(isIncognito = true) },
        onAddTabToNewGroup = { viewModel.addActiveTabToNewGroup() },
        onHistory = { viewModel.openOverlay(BrowserOverlay.History) },
        onDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
        onSiteControls = { viewModel.setPageInfoVisible(true) },
        onDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
        onBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
        onReadingList = { viewModel.openOverlay(BrowserOverlay.ReadingList) },
        onRecentTabs = { viewModel.openOverlay(BrowserOverlay.RecentTabs) },
        onOpenMail = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.MAIL)) },
        onOpenDrive = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.DRIVE)) },
        onOpenAccounts = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.ACCOUNTS)) },
        onOpenNotes = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.NOTES)) },
        onShare = {
            if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
        },
        onFindInPage = { viewModel.setFindInPageActive(true) },
        onPrint = {
            val isGecko = activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW
            if (!activeTab.isNewTab && isGecko && com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoPageHelper.printPage(context, activeTab) { msg ->
                    viewModel.showSnackbar(msg)
                }
            } else {
                val wv = webViewPool.getWebViewIfExists(activeTab.id)
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (!activeTab.isNewTab && wv != null && printManager != null) {
                    val jobName = activeTab.title.ifBlank { context.getString(R.string.app_name) }
                    runCatching {
                        printManager.print(
                            jobName,
                            wv.createPrintDocumentAdapter(jobName),
                            PrintAttributes.Builder().build()
                        )
                    }.onFailure { viewModel.showSnackbar(context.getString(R.string.snackbar_printing_unavailable)) }
                } else {
                    viewModel.showSnackbar(context.getString(R.string.snackbar_nothing_to_print))
                }
            }
        },
        onScanQrCode = { viewModel.setQrScannerVisible(true) },
        onAllowAdsOnThisSite = { viewModel.allowAdsForActiveTab() },
        showAllowAds = settings.adBlockEnabled && !activeTab.isNewTab &&
            !adBlockAllowlist.contains(
                runCatching { Uri.parse(activeTab.url).host }.getOrNull().orEmpty()
            ),
        onTranslate = {
            viewModel.prepareTranslateSheet(webViewPool.getWebViewIfExists(activeTab.id))
        },
        onReadingMode = onOpenReadingModeForCurrentTab,
        onAddToReadingList = onAddCurrentPageToReadingList,
        onAddToHomeScreen = onPinCurrentPageToHomeScreen,
        zoomPercent = settings.textZoomPercent,
        onZoomChange = { newZoom ->
            val clamped = newZoom.coerceIn(50, 200)
            viewModel.updateSettings { it.copy(textZoomPercent = clamped) }
            webViewPool.setPageZoomPercent(activeTab.id, clamped)
            if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.setPageZoomPercent(
                    zoomPercent = clamped,
                    settings = settings.copy(textZoomPercent = clamped)
                )
            }
        },
        onToggleDesktopSite = {
            val enabled = viewModel.toggleDesktopSiteForActiveTab()
            if (activeTab.effectiveEngine(settings) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            } else {
                webViewPool.setDesktopSite(activeTab.copy(isDesktopSite = enabled), enabled)
            }
            viewModel.showSnackbar(
                context.getString(
                    if (enabled) R.string.snackbar_desktop_site_enabled else R.string.snackbar_mobile_site_enabled
                )
            )
        },
        activeEngine = activeTab.effectiveEngine(settings),
        onSelectEngine = { engine ->
            viewModel.updateSettings { it.copy(browserEngine = engine) }
            viewModel.showSnackbar("Switched engine to ${engine.displayName} (${engine.badgeLabel})")
        },
        onOpenEngineSettings = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BROWSER_ENGINE))
        },
        onExtensions = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
        },
        activeProfileName = viewModel.activeProfile.collectAsState().value.name,
        onSwitchProfile = {
            viewModel.setProfileSwitcherVisible(true)
        },
        showDeveloperToolsInMenu = settings.developerOptionsEnabled && settings.showDeveloperToolsInMenu,
        onDeveloperTools = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS))
        },
        onSettings = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
        },
        onHelpAndFeedback = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT))
        }
    )
}

@Composable
internal fun BrowserAppOverlaysHost(
    overlay: BrowserOverlay,
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    activeTab: BrowserTab,
    tabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    downloads: List<DownloadEntity>,
    shortcuts: List<ShortcutEntity>,
    readingList: List<ReadingListEntity>,
    recentlyClosed: List<ClosedTab>,
    recentSearches: List<String>,
    settings: BrowserSettings,
    accountState: BansifyAccountState,
    updateState: UpdateState,
    autoCheckUpdates: Boolean,
    showUpdatePopup: Boolean,
    downloadProgress: Map<Long, Float>,
    adBlockedCount: Long,
    sitePermissionDecisions: List<SitePermissionDecision>,
    adBlockAllowlist: Set<String>,
    credentials: List<CredentialEntity>,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry>,
    onLaunchVoiceSearch: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit,
    onFileChooserRequested: ((ValueCallback<Array<Uri>>, Array<String>, Boolean) -> Unit)? = null
) {
    val context = LocalContext.current

    when (val currentOverlay = overlay) {
        BrowserOverlay.None -> Unit

        is BrowserOverlay.Omnibox -> {
            OmniboxOverlay(
                activeTab = activeTab,
                openTabs = tabs,
                bookmarks = bookmarks,
                history = history,
                shortcuts = shortcuts,
                recentSearches = recentSearches,
                settings = settings,
                onDismiss = { viewModel.closeOverlay() },
                onSubmitUrl = { input -> viewModel.openUrlInActiveTab(input) },
                onVoiceSearchClick = onLaunchVoiceSearch,
                onQrScannerClick = {
                    viewModel.closeOverlay()
                    viewModel.setQrScannerVisible(true)
                },
                onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                onSwitchToTab = { tabId -> viewModel.selectTab(tabId) },
                onShareCurrentUrl = {
                    if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
                },
                onCopyCurrentUrl = {
                    if (!activeTab.isNewTab) copyBrowserUrlToClipboard(context, viewModel, activeTab.url)
                },
                onSelectSearchEngine = { engine ->
                    viewModel.updateSettings { it.copy(searchEngine = engine) }
                }
            )
        }

        is BrowserOverlay.TabSwitcher -> {
            TabSwitcherScreen(
                tabs = tabs,
                activeTabId = activeTab.id,
                initialShowIncognito = currentOverlay.showIncognito,
                onDismiss = { viewModel.closeOverlay() },
                onSelectTab = { tabId -> viewModel.selectTab(tabId) },
                onCloseTab = { tabId -> viewModel.closeTab(tabId) },
                onCreateNewTab = { incognito -> viewModel.createNewTab(isIncognito = incognito) },
                onCreateNewTabInGroup = { groupName, groupColor, incognito ->
                    viewModel.createNewTabInGroup(groupName, groupColor, incognito)
                },
                onCloseAllTabs = { incognitoOnly -> viewModel.closeAllTabs(incognitoOnly) },
                onOpenSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
                },
                onAssignTabToGroup = { tabId, groupName, groupColor ->
                    viewModel.assignTabToGroup(tabId, groupName, groupColor)
                },
                onCreateGroupWithTabs = { tabIds, groupName, groupColor ->
                    viewModel.createTabGroupWithTabs(tabIds, groupName, groupColor)
                },
                onRenameGroup = { oldName, newName, isIncognito ->
                    viewModel.renameTabGroup(oldName, newName, isIncognito)
                },
                onRecolorGroup = { groupName, newColor, isIncognito ->
                    viewModel.recolorTabGroup(groupName, newColor, isIncognito)
                },
                onRemoveTabFromGroup = { tabId ->
                    viewModel.removeTabFromGroup(tabId)
                },
                onUngroupAll = { groupName, isIncognito ->
                    viewModel.ungroupAllInGroup(groupName, isIncognito)
                },
                onCloseGroup = { groupName, isIncognito ->
                    viewModel.closeTabGroup(groupName, isIncognito)
                }
            )
        }

        BrowserOverlay.Bookmarks -> {
            BookmarksScreen(
                bookmarks = bookmarks,
                accountState = accountState,
                onClose = { viewModel.closeOverlay() },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onOpenInNewTab = { url, incog -> viewModel.createNewTab(url = url, isIncognito = incog) },
                onAddBookmark = {
                    viewModel.startEditingBookmark(
                        BookmarkEntity(
                            id = 0L,
                            title = if (activeTab.isNewTab) "" else activeTab.title,
                            url = if (activeTab.isNewTab) "https://" else activeTab.url
                        )
                    )
                },
                onEditBookmark = { bm -> viewModel.startEditingBookmark(bm) },
                onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                onCopyUrl = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
                onOpenSyncSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
                },
                onOpenReadingList = {
                    viewModel.openOverlay(BrowserOverlay.ReadingList)
                },
                onMoveBookmarkToFolder = { bookmarkId, targetFolder ->
                    viewModel.moveBookmarkToFolder(bookmarkId, targetFolder)
                },
                onCreateFolderFromBookmarks = { firstId, secondId, folderName ->
                    viewModel.createFolderFromBookmarks(firstId, secondId, folderName)
                },
                onRenameFolder = { oldFolder, newFolder ->
                    viewModel.renameBookmarkFolder(oldFolder, newFolder)
                }
            )
        }

        BrowserOverlay.ReadingList -> {
            ReadingListScreen(
                items = readingList,
                canSaveCurrentPage = !activeTab.isNewTab,
                onClose = { viewModel.closeOverlay() },
                onOpenItemOffline = { item -> viewModel.openReadingListItemOffline(item) },
                onToggleRead = { item -> viewModel.toggleReadingListItemRead(item) },
                onDeleteItem = { id -> viewModel.deleteReadingListItem(id) },
                onSaveCurrentPage = onAddCurrentPageToReadingList
            )
        }

        BrowserOverlay.History -> {
            HistoryScreen(
                history = history,
                onClose = { viewModel.closeOverlay() },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) }
            )
        }

        BrowserOverlay.Downloads -> {
            DownloadsScreen(
                downloads = downloads,
                onClose = { viewModel.closeOverlay() },
                onOpenDownloadUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onShareDownload = { dl -> viewModel.shareDownloadedFile(dl.id) },
                downloadProgress = downloadProgress,
                onOpenFile = { id -> viewModel.openDownloadedFile(id) },
                onCancelDownload = { id -> viewModel.cancelDownload(id) },
                onRetryDownload = { id -> viewModel.retryDownload(id) },
                onDeleteDownload = { id -> viewModel.deleteDownload(id) },
                onOpenDownloadsSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DOWNLOADS_SETTINGS))
                }
            )
        }

        BrowserOverlay.RecentTabs -> {
            val remoteTabs = viewModel.remoteTabs.collectAsState().value
            RecentTabsScreen(
                recentlyClosedTabs = recentlyClosed,
                remoteTabs = remoteTabs,
                onClose = { viewModel.closeOverlay() },
                onReopenTab = { url -> viewModel.createNewTab(url = url, isIncognito = false) },
                onOpenFullHistory = { viewModel.openOverlay(BrowserOverlay.History) }
            )
        }

        BrowserOverlay.DeleteBrowsingData -> {
            DeleteBrowsingDataScreen(
                historyCount = history.size,
                openNormalTabCount = tabs.count { !it.isIncognito },
                onBack = { viewModel.closeOverlay() },
                onConfirmClear = { range, clearHist, clearCookies, clearCache, clearSiteData, closeTabs ->
                    viewModel.clearBrowsingData(
                        timeRange = range,
                        clearHistory = clearHist,
                        clearCookies = clearCookies,
                        clearCache = clearCache,
                        clearSiteData = clearSiteData,
                        closeOpenTabs = closeTabs,
                        onClearWebViewCache = { webViewPool.clearAllCaches() }
                    )
                }
            )
        }

        is BrowserOverlay.Settings -> {
            val hasSyncPassphrase = viewModel.hasSyncPassphrase.collectAsState().value
            SettingsScreen(
                subScreen = currentOverlay.subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                onCheckForUpdates = { viewModel.checkForUpdates() },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                onInstallUpdate = { viewModel.installPendingUpdate() },
                onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                onOpenPlayListing = { viewModel.openPlayListing() },
                onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                onSetShowUpdatePopup = { viewModel.setShowUpdatePopup(it) },
                settings = settings,
                accountState = accountState,
                bookmarksCount = bookmarks.size,
                historyCount = history.size,
                openTabsCount = tabs.count { !it.isIncognito },
                shortcutsCount = shortcuts.size,
                downloadsCount = downloads.size,
                onBack = { viewModel.navigateSettingsBack() },
                onNavigateSubScreen = { sub -> viewModel.navigateSettingsSubScreen(sub) },
                onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
                onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                onSignInBansify = { _, _, _ -> viewModel.startBansifySignIn() },
                onUpdateBansifyProfile = { name, email, color ->
                    viewModel.updateBansifyProfile(name, email, color)
                },
                onSignOutBansify = { viewModel.signOutBansifyAccount() },
                onUpdateBansifySync = { transform -> viewModel.updateBansifySync(transform) },
                onSyncNow = { viewModel.triggerManualSync() },
                adBlockedCount = adBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetAdBlockCount = { AdBlocker.resetBlockedCount() },
                onForgetSitePermission = { origin -> viewModel.forgetSitePermission(origin) },
                onForgetAllSitePermissions = { viewModel.forgetAllSitePermissions() },
                adBlockAllowlist = adBlockAllowlist,
                onDisallowAds = { host -> viewModel.disallowAds(host) },
                onClearAdsAllowlist = { viewModel.clearAdBlockAllowlist() },
                credentials = credentials,
                onSaveCredential = { id, origin, username, plainPassword ->
                    viewModel.saveManualCredential(id, origin, username, plainPassword)
                },
                onDeleteCredential = { id -> viewModel.deleteCredential(id) },
                onDeleteAllCredentials = { viewModel.deleteAllCredentials() },
                activeTab = activeTab,
                activeWebView = webViewPool.getWebViewIfExists(activeTab.id),
                deviceDefaultUserAgent = webViewPool.getDeviceDefaultUserAgent(activeTab.id),
                effectiveUserAgent = webViewPool.getEffectiveUserAgent(activeTab, settings),
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onApplicationVersionClick = { viewModel.onApplicationVersionTapped() },
                onSetDeveloperOptionsMasterEnabled = { enabled ->
                    viewModel.setDeveloperOptionsMasterEnabled(enabled)
                },
                onSetRemoteDebuggingEnabled = { enabled ->
                    viewModel.setRemoteDebuggingEnabled(enabled)
                },
                onResetDeveloperSettings = {
                    viewModel.resetDeveloperSettings { updatedTabs ->
                        updatedTabs.forEach { tab ->
                            webViewPool.applyUserAgentForTab(tab, viewModel.settings.value)
                        }
                    }
                },
                onEvaluateConsoleSnippet = { snippet ->
                    viewModel.evaluateConsoleSnippet(
                        webView = webViewPool.getWebViewIfExists(activeTab.id),
                        snippet = snippet
                    )
                },
                onClearConsole = { viewModel.clearConsole() },
                onClearDevErrors = { viewModel.clearDevErrors() },
                onApplyUserAgent = { preset, customUa ->
                    viewModel.applyUserAgentToActiveTab(preset, customUa) { updatedTab ->
                        webViewPool.applyUserAgentForTab(updatedTab, settings)
                    }
                },
                onClearWebViewCache = { webViewPool.clearAllCaches() },
                onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
                onOpenService = { serviceId -> viewModel.openOverlay(BrowserOverlay.Service(serviceId)) },
                onOpenGeckoDiagnostics = {
                    viewModel.openUrlInActiveTab(GeckoEngineController.ABOUT_GECKO_URL)
                },
                onBrowseAmoInGeckoTab = { amoUrl ->
                    viewModel.createGeckoTab(
                        url = amoUrl,
                        showEngineNotice = false,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPage = { extUrl, extTitle ->
                    viewModel.createGeckoTab(
                        url = extUrl,
                        initialTitle = extTitle,
                        showEngineNotice = false,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPopupById = { extId ->
                    if (com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
                        val ext = com.bansify.browser.browser.gecko.ExtensionManager.extensions.value
                            .firstOrNull { it.id == extId }
                        if (ext != null) {
                            viewModel.closeOverlay()
                            val opened = com.bansify.browser.browser.gecko.ExtensionActionController.openExtensionPopupOrOptions(
                                context = context,
                                extension = ext,
                                activeTabId = activeTab.id
                            )
                            if (!opened) {
                                viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                            }
                        }
                    }
                },
                hasSyncPassphrase = hasSyncPassphrase,
                onSetSyncPassphrase = { phrase -> viewModel.setSyncPassphrase(phrase) },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) }
            )
        }

        is BrowserOverlay.Service -> {
            ServiceScreen(
                serviceId = currentOverlay.id,
                settings = settings,
                adBlockAllowlist = adBlockAllowlist,
                onClose = { viewModel.closeOverlay() },
                onOpenInRealTab = { url ->
                    viewModel.createNewTab(url = url, isIncognito = false)
                    viewModel.closeOverlay()
                },
                onFileChooserRequested = onFileChooserRequested
            )
        }

        BrowserOverlay.BrowserAlerts -> {
            val announcements = viewModel.browserAnnouncements.collectAsState().value
            val isLoadingAnnouncements = viewModel.isLoadingAnnouncements.collectAsState().value
            val announcementsError = viewModel.announcementsError.collectAsState().value
            com.bansify.browser.ui.screens.BrowserAlertsScreen(
                updateState = updateState,
                announcements = announcements,
                isLoadingAnnouncements = isLoadingAnnouncements,
                announcementsError = announcementsError,
                settings = settings,
                adBlockedCount = adBlockedCount,
                onBack = { viewModel.closeOverlay() },
                onRefresh = { viewModel.loadBrowserAnnouncements(forceRefresh = true) },
                onMarkAllRead = { viewModel.markBrowserAlertsSeen() },
                onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onCancelDownload = { viewModel.cancelUpdateDownload() },
                onInstallUpdate = { viewModel.installPendingUpdate() },
                onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                onOpenUrl = { url ->
                    viewModel.closeOverlay()
                    viewModel.openUrlInActiveTab(url)
                },
                onOpenWebsiteNotificationsSettings = {
                    viewModel.openOverlay(
                        BrowserOverlay.Settings(
                            subScreen = SettingsSubScreen.NOTIFICATIONS,
                            closeOnBack = true
                        )
                    )
                }
            )
        }
    }
}
