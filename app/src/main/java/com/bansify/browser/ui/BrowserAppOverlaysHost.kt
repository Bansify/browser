package com.bansify.browser.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.bansify.browser.R
import com.bansify.browser.browser.*
import com.bansify.browser.browser.gecko.ExtensionActionController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoPageHelper
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.ui.components.ChromeOverflowMenu
import com.bansify.browser.ui.components.browserOverlayContentTransform
import com.bansify.browser.ui.components.browserOverlayTransitionKey
import com.bansify.browser.ui.screens.BookmarksScreen
import com.bansify.browser.ui.screens.BrowserAlertsScreen
import com.bansify.browser.ui.screens.DeleteBrowsingDataScreen
import com.bansify.browser.ui.screens.DesktopOmniboxPopup
import com.bansify.browser.ui.screens.DownloadsScreen
import com.bansify.browser.ui.screens.HistoryScreen
import com.bansify.browser.ui.screens.OmniboxOverlay
import com.bansify.browser.ui.screens.ReadingListScreen
import com.bansify.browser.ui.screens.RecentTabsScreen
import com.bansify.browser.ui.screens.ServiceScreen
import com.bansify.browser.ui.screens.SettingsScreen
import com.bansify.browser.ui.screens.TabSwitcherScreen
import com.bansify.browser.ui.tv.shouldDefaultToDesktopSite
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
    viewModel: BrowserViewModel,
    onNavigateBackInCurrentTab: () -> Unit,
    onOpenReadingModeForCurrentTab: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit,
    onPinCurrentPageToHomeScreen: () -> Unit
) {
    val context = LocalContext.current
    val nothingToPrintMsg = stringResource(R.string.snackbar_nothing_to_print)
    val desktopSiteEnabledMsg = stringResource(R.string.snackbar_desktop_site_enabled)
    val mobileSiteEnabledMsg = stringResource(R.string.snackbar_mobile_site_enabled)

    ChromeOverflowMenu(
        expanded = overflowMenuExpanded,
        activeTab = activeTab,
        isBookmarked = isBookmarked,
        isBottomPlacement = isBottomAddressBar,
        onDismiss = onDismissOverflow,
        onBack = onNavigateBackInCurrentTab,
        onForward = {
            GeckoSessionRegistry.goForward(activeTab.id)
        },
        onToggleBookmark = { viewModel.toggleBookmarkForActiveTab() },
        onDownloadPage = {
            viewModel.saveOfflinePageForActiveTab()
        },
        onReloadOrStop = {
            if (activeTab.isLoading) {
                GeckoSessionRegistry.stopLoading(activeTab.id)
            } else {
                GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url
                )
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
        onOpenMail = { viewModel.openBansifyService(ServiceId.MAIL) },
        onOpenDrive = { viewModel.openBansifyService(ServiceId.DRIVE) },
        onOpenAccounts = { viewModel.openBansifyService(ServiceId.ACCOUNTS) },
        onOpenNotes = { viewModel.openBansifyService(ServiceId.NOTES) },
        onShare = {
            if (!activeTab.isNewTab) {
                shareBrowserText(context, activeTab.title, activeTab.url, stripTracking = settings.stripTrackingParamsEnabled)
            }
        },
        onShareQr = {
            if (!activeTab.isNewTab) viewModel.setShareQrDialogVisible(true)
        },
        onFindInPage = { viewModel.setFindInPageActive(true) },
        onTranslate = { viewModel.openTranslateSheet() },
        onPrint = {
            if (!activeTab.isNewTab) {
                GeckoPageHelper.printPage(context, activeTab) { msg ->
                    viewModel.showSnackbar(msg)
                }
            } else {
                viewModel.showSnackbar(nothingToPrintMsg)
            }
        },
        onReadingMode = onOpenReadingModeForCurrentTab,
        onAddToReadingList = onAddCurrentPageToReadingList,
        onAddToHomeScreen = onPinCurrentPageToHomeScreen,
        zoomPercent = settings.textZoomPercent,
        onZoomChange = { newZoom ->
            val clamped = newZoom.coerceIn(50, 200)
            viewModel.updateSettings { it.copy(textZoomPercent = clamped) }
            GeckoSessionRegistry.setPageZoomPercent(
                zoomPercent = clamped,
                settings = settings.copy(textZoomPercent = clamped)
            )
        },
        onToggleDesktopSite = {
            val enabled = viewModel.toggleDesktopSiteForActiveTab()
            GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            viewModel.showSnackbar(
                if (enabled) desktopSiteEnabledMsg else mobileSiteEnabledMsg
            )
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
    includeBetaUpdates: Boolean,
    downloadProgress: Map<Long, Float>,
    etpBlockedCount: Long,
    sitePermissionDecisions: List<SitePermissionDecision>,
    credentials: List<CredentialEntity>,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry>,
    onLaunchVoiceSearch: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit,
    isDesktopMode: Boolean = false
) {
    val context = LocalContext.current

    AnimatedContent(
        targetState = overlay,
        contentKey = { browserOverlayTransitionKey(it) },
        transitionSpec = { browserOverlayContentTransform() },
        label = "browser_overlay_transition"
    ) { currentOverlay ->
    when (currentOverlay) {
        BrowserOverlay.None -> Unit

        is BrowserOverlay.Omnibox -> {
            if (isDesktopMode) {
                DesktopOmniboxPopup(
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
                    onSwitchToTab = { tabId -> viewModel.selectTab(tabId) },
                    onShareCurrentUrl = {
                        if (!activeTab.isNewTab) {
                            shareBrowserText(context, activeTab.title, activeTab.url, stripTracking = settings.stripTrackingParamsEnabled)
                        }
                    },
                    onCopyCurrentUrl = {
                        if (!activeTab.isNewTab) {
                            copyBrowserUrlToClipboard(context, viewModel, activeTab.url, stripTracking = settings.stripTrackingParamsEnabled)
                        }
                    },
                    onSelectSearchEngine = { engine ->
                        viewModel.updateSettings { it.copy(searchEngine = engine) }
                    }
                )
            } else {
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
                    onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                    onSwitchToTab = { tabId -> viewModel.selectTab(tabId) },
                    onShareCurrentUrl = {
                        if (!activeTab.isNewTab) {
                            shareBrowserText(context, activeTab.title, activeTab.url, stripTracking = settings.stripTrackingParamsEnabled)
                        }
                    },
                    onCopyCurrentUrl = {
                        if (!activeTab.isNewTab) {
                            copyBrowserUrlToClipboard(context, viewModel, activeTab.url, stripTracking = settings.stripTrackingParamsEnabled)
                        }
                    },
                    onSelectSearchEngine = { engine ->
                        viewModel.updateSettings { it.copy(searchEngine = engine) }
                    }
                )
            }
        }

        is BrowserOverlay.TabSwitcher -> {
            TabSwitcherScreen(
                tabs = tabs,
                activeTabId = activeTab.id,
                initialShowIncognito = currentOverlay.showIncognito,
                onDismiss = { viewModel.popOverlay() },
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
                },
                onCloseDuplicateTabs = { incognito -> viewModel.closeDuplicateTabs(incognitoOnly = incognito) },
                onCloseInactiveTabs = { viewModel.closeInactiveTabs() },
                edgeSwipeTabsEnabled = settings.edgeSwipeTabsEnabled
            )
        }

        BrowserOverlay.Bookmarks -> {
            BookmarksScreen(
                bookmarks = bookmarks,
                accountState = accountState,
                onClose = { viewModel.popOverlay() },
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
                onClose = { viewModel.popOverlay() },
                onOpenItemOffline = { item -> viewModel.openReadingListItemOffline(item) },
                onToggleRead = { item -> viewModel.toggleReadingListItemRead(item) },
                onDeleteItem = { id -> viewModel.deleteReadingListItem(id) },
                onSaveCurrentPage = onAddCurrentPageToReadingList
            )
        }

        BrowserOverlay.History -> {
            HistoryScreen(
                history = history,
                onClose = { viewModel.popOverlay() },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) }
            )
        }

        BrowserOverlay.Downloads -> {
            DownloadsScreen(
                downloads = downloads,
                onClose = { viewModel.popOverlay() },
                onOpenDownloadUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onShareDownload = { dl -> viewModel.shareDownloadedFile(dl.id) },
                downloadProgress = downloadProgress,
                onOpenFile = { id -> viewModel.openDownloadedFile(id) },
                onCancelDownload = { id -> viewModel.cancelDownload(id) },
                onRetryDownload = { id -> viewModel.retryDownload(id) },
                onPauseDownload = { id -> viewModel.pauseDownload(id) },
                onResumeDownload = { id -> viewModel.resumeDownload(id) },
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
                onClose = { viewModel.popOverlay() },
                onReopenTab = { url -> viewModel.createNewTab(url = url, isIncognito = false) },
                onOpenFullHistory = { viewModel.openOverlay(BrowserOverlay.History) }
            )
        }

        BrowserOverlay.DeleteBrowsingData -> {
            DeleteBrowsingDataScreen(
                historyCount = history.size,
                openNormalTabCount = tabs.count { !it.isIncognito },
                onBack = { viewModel.popOverlay() },
                onConfirmClear = { range, clearHist, clearCookies, clearCache, clearSiteData, closeTabs ->
                    viewModel.clearBrowsingData(
                        timeRange = range,
                        clearHistory = clearHist,
                        clearCookies = clearCookies,
                        clearCache = clearCache,
                        clearSiteData = clearSiteData,
                        closeOpenTabs = closeTabs
                    )
                }
            )
        }

        is BrowserOverlay.Settings -> {
            val hasSyncPassphrase = viewModel.hasSyncPassphrase.collectAsState().value
            val syncKeyUnreadable = viewModel.syncKeyUnreadable.collectAsState().value
            val syncPinUiState = viewModel.syncPinUiState.collectAsState().value
            val savedAddresses = viewModel.savedAddresses.collectAsState().value
            val updateInstallMethod = viewModel.updateInstallMethod.collectAsState().value
            val shizukuStatus = viewModel.shizukuStatus.collectAsState().value
            val isInstallingWithShizuku = viewModel.isInstallingWithShizuku.collectAsState().value
            val translationEngineState = viewModel.translationEngineState.collectAsState().value
            val activeModelOpLangs = viewModel.activeModelOperationLangs.collectAsState().value
            val servicesConfig = viewModel.bansifyServicesConfig.collectAsState().value
            val warmServiceAppsCount = viewModel.warmServiceAppsCount.collectAsState().value
            val performanceConfig = viewModel.performanceConfig.collectAsState().value
            val ramSnapshot = viewModel.ramSnapshot.collectAsState().value
            val usageTrackingEnabled = viewModel.usageTrackingEnabled.collectAsState().value
            val usageInsightsVersion = viewModel.usageInsightsVersion.collectAsState().value
            SettingsScreen(
                subScreen = currentOverlay.subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                includeBetaUpdates = includeBetaUpdates,
                updateInstallMethod = updateInstallMethod,
                shizukuStatus = shizukuStatus,
                isInstallingWithShizuku = isInstallingWithShizuku,
                onCheckForUpdates = { viewModel.checkForUpdates() },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                onInstallUpdate = { viewModel.installPendingUpdate() },
                onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                onOpenPlayListing = { viewModel.openPlayListing() },
                onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                onSetShowUpdatePopup = { viewModel.setShowUpdatePopup(it) },
                onSetIncludeBetaUpdates = { viewModel.setIncludeBetaUpdates(it) },
                onSelectUpdateInstallMethod = { viewModel.setUpdateInstallMethod(it) },
                onRequestShizukuPermission = { viewModel.requestShizukuUpdatePermission() },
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
                etpBlockedCount = etpBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetEtpBlockedCount = { GeckoEngineController.resetEtpBlockedCount() },
                onForgetSitePermission = { origin, permission -> viewModel.forgetSitePermission(origin, permission) },
                onForgetAllSitePermissions = { viewModel.forgetAllSitePermissions() },
                onToggleSiteNotification = { origin, allowed -> viewModel.setSiteNotificationAllowed(origin, allowed) },
                onRequestOsNotificationPermission = { cb -> viewModel.requestOsNotificationPermission(cb) },
                credentials = credentials,
                onSaveCredential = { id, origin, username, plainPassword ->
                    viewModel.saveManualCredential(id, origin, username, plainPassword)
                },
                onDeleteCredential = { id -> viewModel.deleteCredential(id) },
                onDeleteAllCredentials = { viewModel.deleteAllCredentials() },
                savedAddresses = savedAddresses,
                onSaveAddress = { addr -> viewModel.saveAddress(addr) },
                onDeleteAddress = { id -> viewModel.deleteAddress(id) },
                activeTab = activeTab,
                deviceDefaultUserAgent = GeckoEngineController.buildGeckoUserAgent(isDesktop = activeTab.isDesktopSite),
                effectiveUserAgent = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(activeTab),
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
                    viewModel.resetDeveloperSettings()
                    val resetTab = activeTab.copy(
                        userAgentPreset = UserAgentPreset.DEFAULT,
                        customUserAgent = ""
                    )
                    GeckoSessionRegistry.applyUserAgentForTab(
                        tab = resetTab,
                        settings = settings,
                        reloadIfOpen = false
                    )
                },
                onEvaluateConsoleSnippet = { snippet ->
                    viewModel.evaluateConsoleSnippet(snippet = snippet)
                },
                onClearConsole = { viewModel.clearConsole() },
                onClearDevErrors = { viewModel.clearDevErrors() },
                onApplyUserAgent = { preset, customUa ->
                    viewModel.applyUserAgentToActiveTab(preset, customUa) { updatedTab ->
                        GeckoSessionRegistry.applyUserAgentForTab(
                            tab = updatedTab,
                            settings = settings,
                            reloadIfOpen = true
                        )
                    }
                },
                onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
                onOpenService = { serviceId -> viewModel.openBansifyService(serviceId) },
                onOpenGeckoDiagnostics = {
                    viewModel.openUrlInActiveTab(GeckoEngineController.ABOUT_GECKO_URL)
                },
                onBrowseAmoInGeckoTab = { amoUrl ->
                    viewModel.createNewTab(
                        url = amoUrl,
                        isIncognito = activeTab.isIncognito,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPage = { extUrl, extTitle ->
                    val allowPrivateExt = activeTab.isIncognito &&
                        ExtensionManager.extensions.value.any { ext ->
                            val base = ext.metaData.baseUrl
                            !base.isNullOrBlank() &&
                                extUrl.startsWith(base, ignoreCase = true) &&
                                ext.metaData.allowedInPrivateBrowsing == true
                        }
                    viewModel.createNewTab(
                        url = extUrl,
                        isIncognito = allowPrivateExt,
                        initialTitle = extTitle,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPopupById = { extId ->
                    val ext = ExtensionManager.extensions.value
                        .firstOrNull { it.id == extId }
                    if (ext != null) {
                        viewModel.closeOverlay()
                        val opened = ExtensionActionController.openExtensionPopupOrOptions(
                            context = context,
                            extension = ext,
                            activeTabId = activeTab.id
                        )
                        if (!opened) {
                            viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                        }
                    }
                },
                hasSyncPassphrase = hasSyncPassphrase,
                syncKeyUnreadable = syncKeyUnreadable,
                syncPinUiState = syncPinUiState,
                onRefreshSyncPinStatus = { viewModel.refreshSyncPinStatus() },
                onSetupSyncPin = { pin, onDone -> viewModel.setupSyncPin(pin, onDone) },
                onUnlockSyncPin = { pin, onDone -> viewModel.unlockSyncPin(pin, onDone) },
                onChangeSyncPin = { cur, next, onDone -> viewModel.changeSyncPin(cur, next, onDone) },
                onResetSyncPinVault = { onDone -> viewModel.resetSyncPinVault(onDone) },
                onClearSyncPinError = { viewModel.clearSyncPinError() },
                onReuploadSettings = { viewModel.reuploadLocalSettings() },
                appLockSummary = viewModel.appLockState.collectAsState().value.summaryLabel(),
                onOpenAppLockSettings = { viewModel.setAppLockSettingsSheetVisible(true) },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                translationEngineState = translationEngineState,
                activeModelOperationLangs = activeModelOpLangs,
                onRefreshTranslationModels = { viewModel.refreshTranslationData(includeModels = true) },
                onDownloadTranslationModel = { code -> viewModel.downloadTranslationModel(code) },
                onDeleteTranslationModel = { code -> viewModel.deleteTranslationModel(code) },
                onDeleteAllTranslationModels = { viewModel.deleteAllTranslationModels() },
                servicesConfig = servicesConfig,
                warmServiceAppsCount = warmServiceAppsCount,
                onSetServiceFastCacheEnabled = { enabled -> viewModel.setServiceFastCacheEnabled(enabled) },
                onSetServiceMaxCachedApps = { count -> viewModel.setServiceMaxCachedApps(count) },
                onSetServiceOpenTarget = { target -> viewModel.setServiceOpenTarget(target) },
                onSetServiceDefaultViewMode = { mode -> viewModel.setServiceDefaultViewMode(mode) },
                onSetServicePullToRefreshEnabled = { enabled -> viewModel.setServicePullToRefreshEnabled(enabled) },
                onSetServiceAppViewMode = { id, mode -> viewModel.setServiceAppViewMode(id, mode) },
                onSetServiceVisibleOnHome = { id, visible -> viewModel.setServiceVisibleOnHome(id, visible) },
                onClearServicesCache = { viewModel.clearBansifyServicesCache() },
                onResetServicesConfig = { viewModel.resetBansifyServicesConfig() },
                performanceConfig = performanceConfig,
                ramSnapshot = ramSnapshot,
                onRefreshRamSnapshot = { viewModel.refreshRamSnapshot() },
                onFreeUpRamNow = { viewModel.freeUpRamNow() },
                onSetPerformanceMode = { mode -> viewModel.setPerformanceMode(mode) },
                onSetAutoSuspendIdleTabs = { enabled -> viewModel.setAutoSuspendIdleTabs(enabled) },
                onSetIdleSuspendMinutes = { mins -> viewModel.setIdleSuspendMinutes(mins) },
                onSetMaxLiveTabsOverride = { cap -> viewModel.setMaxLiveTabsOverride(cap) },
                onSetReducedAmbientEffects = { enabled -> viewModel.setReducedAmbientEffects(enabled) },
                onSetPauseHeavyBackgroundMedia = { enabled -> viewModel.setPauseHeavyBackgroundMedia(enabled) },
                onSetDisableWebFontsInLite = { enabled -> viewModel.setDisableWebFontsInLite(enabled) },
                onSetCollapseProcessesInLite = { enabled -> viewModel.setCollapseProcessesInLite(enabled) },
                onOpenAboutMemory = { viewModel.createNewTab(url = "about:memory", isIncognito = false) },
                onResetPerformanceConfig = { viewModel.resetPerformanceConfig() },
                usageTrackingEnabled = usageTrackingEnabled,
                usageInsightsVersion = usageInsightsVersion,
                onLoadUsageReport = { tf -> viewModel.buildUsageReport(tf) },
                onSetUsageTrackingEnabled = { enabled -> viewModel.setUsageTrackingEnabled(enabled) },
                onClearUsageReport = { viewModel.clearUsageInsights() }
            )
        }

        is BrowserOverlay.Service -> {
            val activeProfileId = viewModel.activeProfile.collectAsState().value.id
            val servicesConfig = viewModel.bansifyServicesConfig.collectAsState().value
            val useDesktopForService = servicesConfig.resolveDesktopMode(
                serviceId = currentOverlay.id,
                globalDefaultDesktop = shouldDefaultToDesktopSite(settings, viewModel.isTvFormFactorActive)
            )
            ServiceScreen(
                serviceId = currentOverlay.id,
                activeProfileId = activeProfileId,
                settings = settings,
                onClose = { viewModel.popOverlay() },
                onOpenInRealTab = { url ->
                    viewModel.createNewTab(url = url, isIncognito = false)
                    viewModel.closeOverlay()
                },
                onSitePermissionRequest = { tabId, origin, perm, cb ->
                    viewModel.onSitePermissionRequest(tabId, origin, perm, cb)
                },
                useDesktopMode = useDesktopForService,
                pullToRefreshEnabled = servicesConfig.pullToRefreshEnabled,
                fastCacheEnabled = servicesConfig.fastCacheEnabled,
                maxCachedApps = servicesConfig.maxCachedApps,
                sessionPool = viewModel.serviceSessionPool
            )
        }

        is BrowserOverlay.BrowserAlerts -> {
            val announcements = viewModel.browserAnnouncements.collectAsState().value
            val isLoadingAnnouncements = viewModel.isLoadingAnnouncements.collectAsState().value
            val isLoadingMoreAnnouncements = viewModel.isLoadingMoreAnnouncements.collectAsState().value
            val hasMoreAnnouncements = viewModel.hasMoreAnnouncements.collectAsState().value
            val announcementsError = viewModel.announcementsError.collectAsState().value
            val recentWebNotifications = WebNotificationManager.recentNotifications.collectAsState().value
            BrowserAlertsScreen(
                updateState = updateState,
                announcements = announcements,
                isLoadingAnnouncements = isLoadingAnnouncements,
                isLoadingMoreAnnouncements = isLoadingMoreAnnouncements,
                hasMoreAnnouncements = hasMoreAnnouncements,
                announcementsError = announcementsError,
                settings = settings,
                etpBlockedCount = etpBlockedCount,
                recentWebNotifications = recentWebNotifications,
                focusReleaseTag = currentOverlay.focusReleaseTag,
                onClearRecentWebNotifications = { WebNotificationManager.clearRecentNotifications() },
                onBack = { viewModel.popOverlay() },
                onRefresh = { viewModel.loadBrowserAnnouncements(forceRefresh = true) },
                onLoadMore = { viewModel.loadMoreBrowserAnnouncements() },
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
}
