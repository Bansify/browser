package com.bansify.browser.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bansify.browser.R
import com.bansify.browser.browser.*
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.AppLockOverlay
import com.bansify.browser.ui.components.IncognitoLockOverlay
import com.bansify.browser.ui.components.ToolbarDownloadChipState
import com.bansify.browser.ui.onboarding.OnboardingFlow
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.resolveDeviceFormFactor
import com.bansify.browser.ui.tv.TvRemoteAndPointerHost
import com.bansify.browser.viewmodel.*
import java.util.Locale

@Composable
fun BrowserApp(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // Read through stringResource so configuration/locale changes recompose correctly.
    val voiceSearchPrompt = stringResource(
        R.string.voice_search_prompt_fmt,
        settings.searchEngine.displayName
    )
    val voiceSearchUnavailable = stringResource(R.string.snackbar_voice_search_unavailable)
    val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()
    val signInError by viewModel.signInError.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val includeBetaUpdates by viewModel.includeBetaUpdates.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    BansifyFeedback.updateState(settings, activeTab.isIncognito)
    val currentConfig = LocalConfiguration.current
    val resolvedFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, currentConfig)

    LaunchedEffect(viewModel) {
        viewModel.destroyedTabIds.collect { tabId ->
            GeckoSessionRegistry.destroy(tabId)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.loadUrlCommands.collect { (tabId, url) ->
            val tab = viewModel.tabs.value.firstOrNull { it.id == tabId }
            if (tab != null) {
                val currentSettings = viewModel.settings.value
                GeckoSessionRegistry.getOrCreate(
                    context = context,
                    tab = tab,
                    settings = currentSettings,
                    autoLoadInitialUrl = false,
                    profileId = viewModel.activeProfile.value.id
                )
                GeckoSessionRegistry.loadUrl(tabId, url, currentSettings)
            }
        }
    }

    val systemDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val websiteDarkModeActive = GeckoSessionSettingsMapper
        .isWebsiteDarkModeActive(settings, systemDarkTheme)
    LaunchedEffect(isSettingsLoaded, websiteDarkModeActive, settings.forceDarkWebsites, settings.javascriptEnabled, systemDarkTheme) {
        if (isSettingsLoaded) {
            GeckoRuntimeProvider.syncDarkMode(
                context = context,
                settings = settings,
                isSystemDark = systemDarkTheme
            )
            GeckoSessionRegistry.setDarkModeState(
                isDark = websiteDarkModeActive,
                forceDark = settings.forceDarkWebsites,
                settings = settings
            )
        }
    }

    if (!isSettingsLoaded || !settings.onboardingCompleted) {
        BansifyBrowserTheme(
            themeMode = settings.themeMode,
            themeStyle = settings.themeStyle,
            fontStyle = settings.appFontStyle,
            accentPalette = settings.accentPalette,
            expressivePastelCards = settings.expressivePastelCards,
            compactDensity = settings.compactDensity,
            deviceFormFactor = resolvedFormFactor,
            followDeviceDpi = settings.followDeviceDpi,
            customDpi = settings.customDpi,
            isIncognito = false,
            useDynamicColor = settings.useDynamicColor
        ) {
            if (!isSettingsLoaded) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            } else {
                OnboardingFlow(
                    onFinish = { viewModel.completeOnboarding() },
                    onSignIn = { viewModel.startBansifySignIn() },
                    onSetDefaultBrowser = {},
                    settings = settings,
                    onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                )
            }
        }
        return
    }
    val pageError by viewModel.pageError.collectAsStateWithLifecycle()
    val pendingPermission by viewModel.pendingPermission.collectAsStateWithLifecycle()
    val sitePermissionDecisions by viewModel.sitePermissionDecisions.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloadChipSavedVisible by viewModel.downloadChipSavedVisible.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val recentlyClosed by viewModel.recentlyClosedTabs.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val findInPage by viewModel.findInPage.collectAsStateWithLifecycle()
    val showPageInfo by viewModel.showPageInfoSheet.collectAsStateWithLifecycle()
    val readingMode by viewModel.readingModeContent.collectAsStateWithLifecycle()
    val editingBookmark by viewModel.editingBookmark.collectAsStateWithLifecycle()
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    val readingList by viewModel.readingList.collectAsStateWithLifecycle()
    val pendingPasswordCapture by viewModel.pendingPasswordCapture.collectAsStateWithLifecycle()
    val activeTabFillableCredentials by viewModel.activeTabFillableCredentials.collectAsStateWithLifecycle()
    val pendingHomeScreenShortcut by viewModel.pendingHomeScreenShortcut.collectAsStateWithLifecycle()
    val consoleEntries by viewModel.consoleEntries.collectAsStateWithLifecycle()
    val devErrorEntries by viewModel.devErrorEntries.collectAsStateWithLifecycle()

    var overflowMenuExpanded by remember { mutableStateOf(false) }

    var pendingOsPermission by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val osPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingPair = pendingOsPermission
        pendingOsPermission = null
        val effectiveRemember = if (
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            pendingPair?.first == android.Manifest.permission.POST_NOTIFICATIONS &&
            !granted
        ) {
            false
        } else {
            pendingPair?.second ?: false
        }
        viewModel.answerPendingPermission(granted, effectiveRemember)
    }

    var pendingOsNotifCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val osNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val cb = pendingOsNotifCallback
        pendingOsNotifCallback = null
        cb?.invoke(granted)
    }
    LaunchedEffect(viewModel) {
        viewModel.osNotificationPermissionRequests.collect { callback ->
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pendingOsNotifCallback?.invoke(false)
                pendingOsNotifCallback = callback
                runCatching {
                    osNotifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }.onFailure {
                    pendingOsNotifCallback = null
                    callback(false)
                }
            } else {
                callback(true)
            }
        }
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.openUrlInActiveTab(spoken)
            }
        }
    }

    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                voiceSearchPrompt
            )
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showSnackbar(voiceSearchUnavailable)
        }
    }

    BindBrowserAppEngineCallbacks(viewModel = viewModel, context = context)

    val siteViewOverrides by viewModel.siteViewOverrides.collectAsStateWithLifecycle()
    LaunchedEffect(siteViewOverrides) {
        EngineCookieSyncBridge.updateForceDarkOverrides(
            siteViewOverrides.mapNotNull { (host, pref) ->
                pref.forceDarkOverride?.let { host to it }
            }.toMap()
        )
    }
    val etpBypassedHosts by GeckoEngineController.bypassedHostsFlow.collectAsStateWithLifecycle()
    LaunchedEffect(settings.cookieBannerAutoReject, etpBypassedHosts) {
        viewModel.syncCookieBannerGuardState()
    }

    val pendingWidgetVoice by viewModel.pendingWidgetVoiceSearch.collectAsStateWithLifecycle()
    LaunchedEffect(pendingWidgetVoice) {
        if (pendingWidgetVoice) {
            viewModel.consumeWidgetVoiceSearch()
            launchVoiceSearch()
        }
    }

    LaunchedEffect(settings) {
        WebNotificationManager.updateSettings(settings)
        GeckoSessionRegistry.updateSettingsForAll(tabs, settings)
        GeckoRuntimeProvider.syncDarkMode(
            context = context,
            settings = settings,
            isSystemDark = systemDarkTheme
        )
    }
    LaunchedEffect(activeTab.id, activeTab.isIncognito, settings.cookiesEnabled, settings.thirdPartyCookiePolicy, settings.geckoTotalCookieProtection) {
        GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(
            settings = settings,
            isIncognitoTab = activeTab.isIncognito
        )
    }

    val isIncognitoLocked by viewModel.isIncognitoLocked.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val appLockState by viewModel.appLockState.collectAsStateWithLifecycle()
    val allProfiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeBrowserProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val hasIncognitoTab = tabs.any { it.isIncognito }
    val shouldSecureWindow = hasIncognitoTab || isAppLocked
    DisposableEffect(shouldSecureWindow) {
        val window = (context as? Activity)?.window
        if (shouldSecureWindow) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    var hadIncognitoTab by remember { mutableStateOf(false) }
    LaunchedEffect(hasIncognitoTab) {
        if (!hasIncognitoTab && isIncognitoLocked) {
            viewModel.unlockIncognitoTabs()
        }
        if (hadIncognitoTab && !hasIncognitoTab) {
            GeckoSessionRegistry.destroyIncognitoSessions()
        }
        hadIncognitoTab = hasIncognitoTab
    }
    LaunchedEffect(Unit) { viewModel.checkForUpdatesOnLaunch() }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.durationLong) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            } else {
                event.onDismiss?.invoke()
            }
        }
    }

    val isBookmarked = remember(bookmarks, activeTab.url) {
        if (activeTab.isNewTab) {
            false
        } else {
            val activeNorm = UrlUtils.normalizeBookmarkUrl(activeTab.url)
            bookmarks.any { UrlUtils.normalizeBookmarkUrl(it.url) == activeNorm }
        }
    }

    val tabCountForCurrentMode = remember(tabs, activeTab.isIncognito) {
        tabs.count { it.isIncognito == activeTab.isIncognito }
    }

    val downloadChipState: ToolbarDownloadChipState = remember(downloadProgress, downloadChipSavedVisible) {
        when {
            downloadProgress.isNotEmpty() -> {
                val avg = downloadProgress.values.average().toFloat().coerceIn(0f, 1f)
                ToolbarDownloadChipState.Active(
                    progress = avg,
                    activeCount = downloadProgress.size
                )
            }
            downloadChipSavedVisible -> ToolbarDownloadChipState.Saved
            else -> ToolbarDownloadChipState.Hidden
        }
    }

    fun pinCurrentPage() = pinCurrentPageToHomeScreen(activeTab, settings, viewModel)
    fun addCurrentPageToList() = addCurrentPageToReadingList(activeTab, settings, viewModel)
    fun navigateBack() = navigateBackInCurrentTab(activeTab, tabs, viewModel)
    fun openReadingMode() = openReadingModeForCurrentTab(activeTab, settings, viewModel)

    BackHandler(enabled = readingMode == null && findInPage.isActive && overlay == BrowserOverlay.None) {
        GeckoSessionRegistry.clearFindMatches(activeTab.id)
        viewModel.setFindInPageActive(false)
    }

    BackHandler(enabled = readingMode == null && !findInPage.isActive && overlay == BrowserOverlay.None && !activeTab.isNewTab) {
        navigateBack()
    }

    BackHandler(
        enabled = settings.clearDataOnExitEnabled &&
            readingMode == null &&
            !findInPage.isActive &&
            overlay == BrowserOverlay.None &&
            activeTab.isNewTab
    ) {
        performBrowserExitCleanup(context, viewModel)
    }

    val isTvMode = resolvedFormFactor == DeviceFormFactor.ANDROID_TV
    val isDesktopMode = resolvedFormFactor == DeviceFormFactor.DESKTOP
    LaunchedEffect(isTvMode) {
        viewModel.isTvFormFactorActive = isTvMode
    }

    val useIncognitoTheme = activeTab.isIncognito &&
        (overlay == BrowserOverlay.None || overlay is BrowserOverlay.Omnibox)

    val canUseBottomChrome = !isDesktopMode && !isTvMode
    val isBottomAddressBar = canUseBottomChrome && if (activeTab.isNewTab) {
        settings.homeToolbarPosition == AddressBarPosition.BOTTOM
    } else {
        settings.addressBarPosition == AddressBarPosition.BOTTOM
    }
    val isTabletLayout = when (resolvedFormFactor) {
        DeviceFormFactor.TABLET, DeviceFormFactor.DESKTOP -> true
        DeviceFormFactor.PHONE, DeviceFormFactor.ANDROID_TV -> false
        DeviceFormFactor.AUTO -> currentConfig.screenWidthDp >= 600
    }
    val headerFocusRequester = remember { FocusRequester() }
    var webHeaderBottomWindowY by remember { mutableFloatStateOf(0f) }

    val etpBlockedCount by GeckoEngineController.etpBlockedCount.collectAsStateWithLifecycle()

    BindBrowserKeyboardShortcuts(
        viewModel = viewModel,
        overflowMenuExpanded = overflowMenuExpanded,
        onOverflowMenuChange = { overflowMenuExpanded = it },
        onNavigateBackInCurrentTab = { navigateBack() }
    )

    BansifyBrowserTheme(
        themeMode = settings.themeMode,
        themeStyle = settings.themeStyle,
        fontStyle = settings.appFontStyle,
        accentPalette = settings.accentPalette,
        expressivePastelCards = settings.expressivePastelCards,
        compactDensity = settings.compactDensity,
        deviceFormFactor = resolvedFormFactor,
        followDeviceDpi = settings.followDeviceDpi,
        customDpi = settings.customDpi,
        isIncognito = useIncognitoTheme,
        useDynamicColor = settings.useDynamicColor
    ) {
        val isDarkNow = LocalIsDarkBrowserTheme.current
        val tvOverscan = if (isTvMode && settings.tvOverscanMarginDp > 0) settings.tvOverscanMarginDp.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (tvOverscan > 0.dp) {
                        Modifier.background(MaterialTheme.colorScheme.background).padding(tvOverscan)
                    } else Modifier
                )
        ) {
            BrowserAppMainScaffold(
                viewModel = viewModel,
                tabs = tabs,
                activeTab = activeTab,
                tabCountForCurrentMode = tabCountForCurrentMode,
                settings = settings,
                accountState = accountState,
                isBookmarked = isBookmarked,
                findInPage = findInPage,
                isBottomAddressBar = isBottomAddressBar,
                isTabletLayout = isTabletLayout,
                isDesktopMode = isDesktopMode,
                isTvMode = isTvMode,
                headerFocusRequester = headerFocusRequester,
                onWebHeaderBottomWindowY = { webHeaderBottomWindowY = it },
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = { overflowMenuExpanded = it },
                downloadChipState = downloadChipState,
                activeTabFillableCredentials = activeTabFillableCredentials,
                shortcuts = shortcuts,
                bookmarks = bookmarks,
                history = history,
                downloads = downloads,
                readingList = readingList,
                pageError = pageError,
                onLaunchVoiceSearch = { launchVoiceSearch() },
                onOpenReadingMode = { openReadingMode() }
            )

            BrowserAppOverflowMenuHost(
                overflowMenuExpanded = overflowMenuExpanded,
                onDismissOverflow = { overflowMenuExpanded = false },
                activeTab = activeTab,
                isBookmarked = isBookmarked,
                isBottomAddressBar = isBottomAddressBar,
                settings = settings,
                viewModel = viewModel,
                onNavigateBackInCurrentTab = { navigateBack() },
                onOpenReadingModeForCurrentTab = { openReadingMode() },
                onAddCurrentPageToReadingList = { addCurrentPageToList() },
                onPinCurrentPageToHomeScreen = { pinCurrentPage() }
            )

            BrowserAppOverlaysHost(
                overlay = overlay,
                viewModel = viewModel,
                activeTab = activeTab,
                tabs = tabs,
                bookmarks = bookmarks,
                history = history,
                downloads = downloads,
                shortcuts = shortcuts,
                readingList = readingList,
                recentlyClosed = recentlyClosed,
                recentSearches = recentSearches,
                settings = settings,
                accountState = accountState,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                includeBetaUpdates = includeBetaUpdates,
                downloadProgress = downloadProgress,
                etpBlockedCount = etpBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                credentials = credentials,
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onLaunchVoiceSearch = { launchVoiceSearch() },
                onAddCurrentPageToReadingList = { addCurrentPageToList() },
                isDesktopMode = isDesktopMode
            )

            BrowserAppDialogsAndSheetsHost(
                viewModel = viewModel,
                activeTab = activeTab,
                settings = settings,
                isDarkNow = isDarkNow,
                pendingPermission = pendingPermission,
                onRequestOsPermission = { perm, rememberDecision ->
                    if (perm.isBlank()) {
                        viewModel.answerPendingPermission(false, rememberDecision)
                    } else {
                        pendingOsPermission = perm to rememberDecision
                        runCatching { osPermissionLauncher.launch(perm) }
                            .onFailure {
                                pendingOsPermission = null
                                viewModel.answerPendingPermission(false, rememberDecision)
                            }
                    }
                },
                signInError = signInError,
                readingMode = readingMode,
                showPageInfo = showPageInfo,
                editingBookmark = editingBookmark,
                pendingPasswordCapture = pendingPasswordCapture,
                pendingHomeScreenShortcut = pendingHomeScreenShortcut
            )

            BrowserAppSnackbarHost(
                snackbarHostState = snackbarHostState,
                isDarkNow = isDarkNow,
                bottomPaddingDp = if (isBottomAddressBar && overlay == BrowserOverlay.None) 72 else 12
            )

            TvRemoteAndPointerHost(
                isTvMode = isTvMode,
                settings = settings,
                viewModel = viewModel,
                isWebPage = !activeTab.isNewTab,
                overlayIsNone = overlay == BrowserOverlay.None,
                headerBottomWindowY = webHeaderBottomWindowY,
                getActiveWebScrollY = {
                    GeckoSessionRegistry.getManaged(activeTab.id)?.scrollY ?: 0
                },
                onReturnFocusToHeader = {
                    runCatching { headerFocusRequester.requestFocus() }
                },
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = { overflowMenuExpanded = it },
                onNavigateBackInCurrentTab = { navigateBack() }
            )

            val viewingIncognitoContent = (overlay == BrowserOverlay.None && activeTab.isIncognito) ||
                (overlay is BrowserOverlay.Omnibox && activeTab.isIncognito) ||
                (overlay is BrowserOverlay.TabSwitcher && (overlay as BrowserOverlay.TabSwitcher).showIncognito)
            if (isIncognitoLocked && hasIncognitoTab && viewingIncognitoContent) {
                IncognitoLockOverlay(
                    incognitoTabCount = tabs.count { it.isIncognito },
                    onUnlocked = { viewModel.unlockIncognitoTabs() },
                    onSwitchToNormalTabs = { viewModel.switchToNormalTabFromIncognitoLock() }
                )
            }

            if (isAppLocked) {
                val unlockedProfiles = remember(allProfiles, appLockState) {
                    allProfiles.filterNot { appLockState.isProfileProtected(it.id) }
                }
                AppLockOverlay(
                    lockState = appLockState,
                    activeProfile = activeBrowserProfile,
                    unlockedProfiles = unlockedProfiles,
                    onVerifyPin = { pin -> viewModel.verifyAppLockPin(pin) },
                    onUnlockedByDeviceCredential = { viewModel.unlockAppLockViaDeviceCredential() },
                    onSwitchToUnlockedProfile = { profileId -> viewModel.switchBrowserProfile(profileId) }
                )
            }
        }
    }
}
