package com.bansify.browser.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bansify.browser.BuildConfig
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.ThumbnailStore
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoTranslationController
import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.data.AppLockState
import com.bansify.browser.data.AppLockStore
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.data.BansifyAccountProvider
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.BansifyServicesPreferences
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserPreferences
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.DiscoverFeedRepository
import com.bansify.browser.data.DiscoverFeedState
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.HomeWallpaperConfig
import com.bansify.browser.data.HomeWallpaperStore
import com.bansify.browser.data.InAppDocumentItem
import com.bansify.browser.data.LoginCaptureStateMachine
import com.bansify.browser.data.DeviceRamSnapshot
import com.bansify.browser.data.PasskeyEntity
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.PerformancePreferences
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.SavedAddressStore
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.SitePermissionStore
import com.bansify.browser.data.SiteViewOverride
import com.bansify.browser.data.SiteViewPreferencesStore
import com.bansify.browser.data.SnackbarEvent
import com.bansify.browser.data.StartupProfileMode
import com.bansify.browser.data.UsageInsightsStore
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncedRemoteTab
import com.bansify.browser.ui.components.DetectedWebVideo
import com.bansify.browser.ui.components.SplitViewState
import com.bansify.browser.ui.screens.ServiceGeckoSessionPool
import com.bansify.browser.ui.theme.detectAutoDeviceFormFactor
import com.bansify.browser.ui.tv.shouldDefaultToDesktopSite
import com.bansify.browser.updater.ReleaseAnnouncement
import com.bansify.browser.updater.ShizukuInstaller
import com.bansify.browser.updater.ShizukuStatus
import com.bansify.browser.updater.UpdateInstallMethod
import com.bansify.browser.updater.UpdatePreferences
import com.bansify.browser.updater.UpdateState
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    internal val database = BrowserDatabase.getInstance(application)
    internal val preferences = BrowserPreferences(application)
    internal val repository = BrowserRepository(database.browserDao(), preferences)
    internal val accountProvider: BansifyAccountProvider = RealBansifyAccountProvider(application)
    internal val syncEngine: SyncEngine by lazy { SyncEngine(getApplication(), repository) }
    internal val updatePrefs by lazy { UpdatePreferences(getApplication()) }
    internal val shizukuInstaller by lazy { ShizukuInstaller(getApplication()) }

    internal val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    internal val _showUpdateSheet = MutableStateFlow(false)
    val showUpdateSheet: StateFlow<Boolean> = _showUpdateSheet.asStateFlow()

    internal val _shizukuStatus = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val shizukuStatus: StateFlow<ShizukuStatus> = _shizukuStatus.asStateFlow()

    internal val _isInstallingWithShizuku = MutableStateFlow(false)
    val isInstallingWithShizuku: StateFlow<Boolean> = _isInstallingWithShizuku.asStateFlow()

    internal val updateCheckMutex = kotlinx.coroutines.sync.Mutex()
    internal var updateDownloadJob: Job? = null
    internal var shizukuInstallJob: Job? = null
    internal var connectivityCallbackRegistered: Boolean = false
    internal var connectivityNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    @Volatile
    internal var pendingInstallAfterPermissionGrant: Boolean = false

    @Volatile
    internal var pendingShizukuInstallAfterPermission: Boolean = false

    @Volatile
    internal var lastForegroundUpdateCheckMs: Long = 0L

    val autoCheckUpdates: StateFlow<Boolean> =
        updatePrefs.autoCheck
            .catch { emit(true) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val showUpdatePopup: StateFlow<Boolean> =
        updatePrefs.showPopup
            .catch { emit(true) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val includeBetaUpdates: StateFlow<Boolean> =
        updatePrefs.includeBetaUpdates
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val updateInstallMethod: StateFlow<UpdateInstallMethod> =
        updatePrefs.installMethod
            .catch { emit(UpdateInstallMethod.AUTO) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, UpdateInstallMethod.AUTO)

    internal val _browserAnnouncements = MutableStateFlow<List<ReleaseAnnouncement>>(emptyList())
    val browserAnnouncements: StateFlow<List<ReleaseAnnouncement>> =
        _browserAnnouncements.asStateFlow()

    internal val _isLoadingAnnouncements = MutableStateFlow(false)
    val isLoadingAnnouncements: StateFlow<Boolean> = _isLoadingAnnouncements.asStateFlow()

    internal val _announcementsError = MutableStateFlow<String?>(null)
    val announcementsError: StateFlow<String?> = _announcementsError.asStateFlow()

    internal val _isLoadingMoreAnnouncements = MutableStateFlow(false)
    val isLoadingMoreAnnouncements: StateFlow<Boolean> = _isLoadingMoreAnnouncements.asStateFlow()

    internal val _hasMoreAnnouncements = MutableStateFlow(false)
    val hasMoreAnnouncements: StateFlow<Boolean> = _hasMoreAnnouncements.asStateFlow()

    internal var announcementsCurrentPage: Int = 0

    val lastSeenReleaseTag: StateFlow<String> =
        updatePrefs.lastSeenReleaseTag
            .catch { emit("") }
            .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val hasUnreadBrowserAlerts: StateFlow<Boolean> = combine(
        _updateState,
        _browserAnnouncements,
        lastSeenReleaseTag,
        includeBetaUpdates
    ) { updState, releases, seenTag, betaEnabled ->
        when (updState) {
            is UpdateState.Available -> !updState.release.versionName.removePrefix("v").equals(seenTag, ignoreCase = true)
            is UpdateState.ReadyToInstall -> !updState.version.removePrefix("v").equals(seenTag, ignoreCase = true)
            else -> {
                val topTag = releases
                    .filter { betaEnabled || !it.isPrerelease }
                    .firstOrNull()
                    ?.cleanTag
                    .orEmpty()
                topTag.isNotBlank() &&
                    !topTag.equals(BuildConfig.VERSION_NAME.removePrefix("v"), ignoreCase = true) &&
                    !topTag.equals(seenTag, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Last preview of each tab, on disk, so the switcher survives a cold start. */
    internal val thumbnails by lazy { ThumbnailStore(getApplication()) }

    internal val discoverRepository by lazy {
        DiscoverFeedRepository(getApplication())
    }
    internal val _discoverState = MutableStateFlow(DiscoverFeedState())
    val discoverState: StateFlow<DiscoverFeedState> = _discoverState.asStateFlow()
    internal var discoverJob: Job? = null

    internal val _signInError = MutableStateFlow<String?>(null)

    /** Non-null while a sign-in failure should be shown; a snackbar was too easy to miss. */
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    /**
     * Tab that opened the Accounts consent page, persisted across activity/process death so
     * returning from the OAuth deep-link always closes the temporary consent tab.
     */
    internal var pendingAuthTabId: String?
        get() = preferences.getPendingAuthTabId()
        set(value) = preferences.setPendingAuthTabId(value)

    internal val _isSyncing = MutableStateFlow(false)
    internal var autoSyncJob: Job? = null

    @Volatile
    internal var lastAutoSyncAttemptMs: Long = 0L

    @Volatile
    internal var lastAuthExpiredNoticeMs: Long = 0L

    @Volatile
    internal var pendingSyncResync: Boolean = false

    @Volatile
    internal var pendingSyncManual: Boolean = false

    @Volatile
    internal var pendingSyncForceReuploadSettings: Boolean = false

    @Volatile
    internal var lastSyncFailed: Boolean = false

    @Volatile
    internal var isTvFormFactorActive: Boolean =
        detectAutoDeviceFormFactor(application, application.resources.configuration) ==
            DeviceFormFactor.ANDROID_TV

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val remoteTabs: StateFlow<List<SyncedRemoteTab>> =
        repository.activeProfileIdFlow
            .flatMapLatest { pid -> syncEngine.remoteTabsForProfile(pid) }
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal val _syncPinUiState = MutableStateFlow(SyncPinUiState())
    val syncPinUiState: StateFlow<SyncPinUiState> = _syncPinUiState.asStateFlow()

    val hasSyncMasterKey: StateFlow<Boolean> =
        ((accountProvider as? RealBansifyAccountProvider)?.hasSyncMasterKey
            ?: kotlinx.coroutines.flow.flowOf(false))
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val hasSyncPassphrase: StateFlow<Boolean> =
        ((accountProvider as? RealBansifyAccountProvider)?.hasSyncPassphrase
            ?: kotlinx.coroutines.flow.flowOf(false))
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val syncKeyUnreadable: StateFlow<Boolean> =
        ((accountProvider as? RealBansifyAccountProvider)?.syncKeyUnreadable
            ?: kotlinx.coroutines.flow.flowOf(false))
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    internal val _isIncognitoLocked = MutableStateFlow(false)
    val isIncognitoLocked: StateFlow<Boolean> = _isIncognitoLocked.asStateFlow()

    val accountState: StateFlow<BansifyAccountState> = combine(
        accountProvider.accountState.catch { emit(BansifyAccountState()) },
        _isSyncing
    ) { state, syncing ->
        state.copy(isSyncing = syncing)
    }.catch { emit(BansifyAccountState()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BansifyAccountState())

    internal val _onboardingOverride = MutableStateFlow<Boolean?>(null)
    internal val _isSettingsLoaded = MutableStateFlow(preferences.isOnboardingCompletedFast() != null)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val settings: StateFlow<BrowserSettings> = combine(
        repository.settings.catch { emit(preferences.readFastBootSettings()) },
        _onboardingOverride
    ) { stored, overrideCompleted ->
        _isSettingsLoaded.value = true
        if (overrideCompleted != null) stored.copy(onboardingCompleted = overrideCompleted) else stored
    }.catch {
        _isSettingsLoaded.value = true
        emit(preferences.readFastBootSettings())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, preferences.readFastBootSettings())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<ShortcutEntity>> = repository.shortcuts
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val credentials: StateFlow<List<CredentialEntity>> = repository.credentials
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val readingList: StateFlow<List<ReadingListEntity>> = repository.readingList
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val initialTab = BrowserTab(
        isDesktopSite = shouldDefaultToDesktopSite(settings.value, isTvFormFactorActive)
    )
    internal val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    internal val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id }
            ?: list.firstOrNull()
            ?: BrowserTab(isDesktopSite = shouldDefaultToDesktopSite(settings.value, isTvFormFactorActive))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, initialTab)

    internal val _recentlyClosedTabs = MutableStateFlow<List<ClosedTab>>(emptyList())
    val recentlyClosedTabs: StateFlow<List<ClosedTab>> = _recentlyClosedTabs.asStateFlow()

    internal val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    /**
     * Volatile in-memory log of non-incognito URLs visited during this process session so partial
     * time-range "Clear browsing data" still knows which hosts to clear even when
     * `saveBrowsingHistory` is disabled. Never persisted to disk or synced.
     */
    internal val sessionVisitedUrls = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val tabSerializedStates = java.util.concurrent.ConcurrentHashMap<String, String>()
    internal var persistTabsJob: Job? = null
    internal var profileSwitchJob: Job? = null

    internal val _overlay = MutableStateFlow<BrowserOverlay>(BrowserOverlay.None)
    val overlay: StateFlow<BrowserOverlay> = _overlay.asStateFlow()
    internal val overlayBackStack = OverlayBackStack()

    internal val _findInPage = MutableStateFlow(FindInPageState())
    val findInPage: StateFlow<FindInPageState> = _findInPage.asStateFlow()

    internal val _showPageInfoSheet = MutableStateFlow(false)
    val showPageInfoSheet: StateFlow<Boolean> = _showPageInfoSheet.asStateFlow()

    internal val profileStore = BrowserProfileStore(application)
    val profiles: StateFlow<List<BrowserProfile>> = profileStore.profiles
    val activeProfile: StateFlow<BrowserProfile> = profileStore.activeProfile
    val startupProfileMode: StateFlow<StartupProfileMode> = profileStore.startupProfileMode

    internal val appLockStore = AppLockStore(application)
    val appLockState: StateFlow<AppLockState> = appLockStore.state
    val isAppLocked: StateFlow<Boolean> = combine(
        appLockState,
        activeProfile
    ) { lock, profile ->
        lock.shouldShowLockOverlay(profile.id)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        appLockStore.state.value.shouldShowLockOverlay(profileStore.activeProfile.value.id)
    )

    internal val _showAppLockSettingsSheet = MutableStateFlow(false)
    val showAppLockSettingsSheet: StateFlow<Boolean> = _showAppLockSettingsSheet.asStateFlow()

    internal val homeWallpaperStore = HomeWallpaperStore(application)
    val homeWallpaperConfig: StateFlow<HomeWallpaperConfig> = homeWallpaperStore.config

    internal val _showHomeWallpaperSheet = MutableStateFlow(false)
    val showHomeWallpaperSheet: StateFlow<Boolean> = _showHomeWallpaperSheet.asStateFlow()

    internal val _showCommandPalette = MutableStateFlow(false)
    val showCommandPalette: StateFlow<Boolean> = _showCommandPalette.asStateFlow()

    internal val _previewLinkUrl = MutableStateFlow<String?>(null)
    val previewLinkUrl: StateFlow<String?> = _previewLinkUrl.asStateFlow()

    internal val _splitViewState = MutableStateFlow(SplitViewState())
    val splitViewState: StateFlow<SplitViewState> = _splitViewState.asStateFlow()

    val profileAccounts: StateFlow<Map<String, BansifyAccountState>> =
        ((accountProvider as? RealBansifyAccountProvider)?.profileAccountsFlow(profiles)
            ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
            .catch { emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    internal val addressStore = SavedAddressStore(application)
    val savedAddresses: StateFlow<List<SavedAddress>> = addressStore.addresses

    internal val _pendingDownloadConfirm = MutableStateFlow<PendingDownloadConfirmRequest?>(null)
    val pendingDownloadConfirm: StateFlow<PendingDownloadConfirmRequest?> = _pendingDownloadConfirm.asStateFlow()

    internal val _showProfileSwitcherSheet = MutableStateFlow(false)
    val showProfileSwitcherSheet: StateFlow<Boolean> = _showProfileSwitcherSheet.asStateFlow()

    internal val _showExtensionsToolbarSheet = MutableStateFlow(false)
    val showExtensionsToolbarSheet: StateFlow<Boolean> = _showExtensionsToolbarSheet.asStateFlow()

    internal val _activeInAppDocument = MutableStateFlow<InAppDocumentItem?>(null)
    val activeInAppDocument: StateFlow<InAppDocumentItem?> = _activeInAppDocument.asStateFlow()

    internal val _isStandaloneWebAppMode = MutableStateFlow(false)
    val isStandaloneWebAppMode: StateFlow<Boolean> = _isStandaloneWebAppMode.asStateFlow()

    internal val _readingModeContent = MutableStateFlow<ReadingModeContent?>(null)
    val readingModeContent: StateFlow<ReadingModeContent?> = _readingModeContent.asStateFlow()

    internal val translationController = GeckoTranslationController()
    internal val _translateSheetVisible = MutableStateFlow(false)
    val translateSheetVisible: StateFlow<Boolean> = _translateSheetVisible.asStateFlow()
    internal val _translationStates = MutableStateFlow<Map<String, TabTranslationState>>(emptyMap())
    val translationStates: StateFlow<Map<String, TabTranslationState>> = _translationStates.asStateFlow()
    val activeTranslationState: StateFlow<TabTranslationState?> =
        combine(_translationStates, _activeTabId) { map, tabId -> map[tabId] }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    internal val _translationEngineState = MutableStateFlow(TranslationEngineState())
    val translationEngineState: StateFlow<TranslationEngineState> = _translationEngineState.asStateFlow()
    internal val _pendingPairDownloadSizeBytes = MutableStateFlow(0L)
    val pendingPairDownloadSizeBytes: StateFlow<Long> = _pendingPairDownloadSizeBytes.asStateFlow()
    internal val _activeModelOperationLangs = MutableStateFlow<Set<String>>(emptySet())
    val activeModelOperationLangs: StateFlow<Set<String>> = _activeModelOperationLangs.asStateFlow()

    internal val _detectedVideos = MutableStateFlow<Map<String, DetectedWebVideo>>(emptyMap())
    val activeTabDetectedVideo: StateFlow<DetectedWebVideo?> =
        combine(_detectedVideos, _activeTabId) { map, tabId -> map[tabId] }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal val _activeNativeVideoPlayer = MutableStateFlow<DetectedWebVideo?>(null)
    val activeNativeVideoPlayer: StateFlow<DetectedWebVideo?> =
        _activeNativeVideoPlayer.asStateFlow()

    internal val _editingBookmark = MutableStateFlow<BookmarkEntity?>(null)
    val editingBookmark: StateFlow<BookmarkEntity?> = _editingBookmark.asStateFlow()

    internal val _pendingPasswordCapture = MutableStateFlow<PendingPasswordCapture?>(null)
    val pendingPasswordCapture: StateFlow<PendingPasswordCapture?> = _pendingPasswordCapture.asStateFlow()

    internal val loginCaptureStateMachine = LoginCaptureStateMachine()
    /** Ephemeral in-memory draft awaiting login-success outcome before prompting/auto-saving. */
    internal val awaitingPasswordDrafts = mutableMapOf<String, PendingPasswordCapture>()

    val passkeys: StateFlow<List<PasskeyEntity>> = repository.passkeys
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal val _passwordFieldOrigins = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Saved credentials matching the active tab's current origin when a password input is present. */
    val activeTabFillableCredentials: StateFlow<List<CredentialEntity>> = combine(
        _passwordFieldOrigins,
        _activeTabId,
        credentials
    ) { originMap, tabId, allCreds ->
        val origin = originMap[tabId].orEmpty()
        if (origin.isBlank()) emptyList() else allCreds.filter { it.origin.equals(origin, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val _pendingHomeScreenShortcut = MutableStateFlow<WebAppManifestInfo?>(null)
    val pendingHomeScreenShortcut: StateFlow<WebAppManifestInfo?> = _pendingHomeScreenShortcut.asStateFlow()

    internal val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    internal val _destroyedTabIds = Channel<String>(Channel.UNLIMITED)
    val destroyedTabIds = _destroyedTabIds.receiveAsFlow()

    internal val _loadUrlCommands = Channel<Pair<String, String>>(Channel.UNLIMITED)
    val loadUrlCommands = _loadUrlCommands.receiveAsFlow()

    internal val _osNotificationPermissionRequests = Channel<(Boolean) -> Unit>(Channel.UNLIMITED)
    val osNotificationPermissionRequests = _osNotificationPermissionRequests.receiveAsFlow()

    internal fun emitDestroyedTab(tabId: String) {
        _destroyedTabIds.trySend(tabId)
    }

    internal fun emitLoadUrl(tabId: String, url: String) {
        _loadUrlCommands.trySend(tabId to url)
    }

    internal val _pageError = MutableStateFlow<PageError?>(null)
    val pageError: StateFlow<PageError?> = _pageError.asStateFlow()

    // --- Developer Mode State (In-Memory Ring Buffers & Unlock Counter) ---
    internal val unlockCounter = DeveloperModeTools.UnlockCounter()
    internal val consoleBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.ConsoleEntry>(
        DeveloperModeTools.CONSOLE_BUFFER_CAPACITY
    )
    internal val errorBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.DevErrorEntry>(
        DeveloperModeTools.ERROR_LOG_BUFFER_CAPACITY
    )
    internal val consoleIdSeq = AtomicLong(1L)
    internal val errorIdSeq = AtomicLong(1L)

    internal val _consoleEntries = MutableStateFlow<List<DeveloperModeTools.ConsoleEntry>>(emptyList())
    val consoleEntries: StateFlow<List<DeveloperModeTools.ConsoleEntry>> = _consoleEntries.asStateFlow()

    internal val _devErrorEntries = MutableStateFlow<List<DeveloperModeTools.DevErrorEntry>>(emptyList())
    val devErrorEntries: StateFlow<List<DeveloperModeTools.DevErrorEntry>> = _devErrorEntries.asStateFlow()

    internal val sitePermissionStore = SitePermissionStore(getApplication())

    /** Remembered per-site decisions, newest first. */
    val sitePermissionDecisions: StateFlow<List<SitePermissionDecision>> =
        sitePermissionStore.decisions
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val siteViewPreferencesStore = SiteViewPreferencesStore(getApplication())
    val siteViewOverrides: StateFlow<Map<String, SiteViewOverride>> =
        siteViewPreferencesStore.overrides

    internal val bansifyServicesPreferences = BansifyServicesPreferences(getApplication())
    val bansifyServicesConfig: StateFlow<BansifyServicesConfig> =
        bansifyServicesPreferences.config
    internal val serviceSessionPool = ServiceGeckoSessionPool()
    val warmServiceAppsCount: StateFlow<Int> = serviceSessionPool.warmCount

    internal val performancePreferences = PerformancePreferences(getApplication())
    val performanceConfig: StateFlow<PerformanceConfig> =
        performancePreferences.config

    internal val usageInsightsStore = UsageInsightsStore(getApplication())
    val usageTrackingEnabled: StateFlow<Boolean> = usageInsightsStore.trackingEnabled
    val usageInsightsVersion: StateFlow<Long> = usageInsightsStore.version
    internal var usageHeartbeatJob: Job? = null
    @Volatile internal var lastUsageTickMs: Long = 0L
    @Volatile internal var isAppResumedForUsage: Boolean = false
    internal val _ramSnapshot = MutableStateFlow(DeviceRamSnapshot())
    val ramSnapshot: StateFlow<DeviceRamSnapshot> = _ramSnapshot.asStateFlow()
    internal val _appMemoryBreakdown = MutableStateFlow(AppMemoryBreakdown())
    val appMemoryBreakdown: StateFlow<AppMemoryBreakdown> =
        _appMemoryBreakdown.asStateFlow()

    internal val _showShareQrDialog = MutableStateFlow(false)
    val showShareQrDialog: StateFlow<Boolean> = _showShareQrDialog.asStateFlow()

    internal val _pendingWidgetVoiceSearch = MutableStateFlow(false)
    val pendingWidgetVoiceSearch: StateFlow<Boolean> = _pendingWidgetVoiceSearch.asStateFlow()

    fun setShareQrDialogVisible(visible: Boolean) {
        _showShareQrDialog.value = visible
    }

    fun requestWidgetVoiceSearch() {
        _pendingWidgetVoiceSearch.value = true
    }

    fun consumeWidgetVoiceSearch() {
        _pendingWidgetVoiceSearch.value = false
    }

    fun setSiteDesktopOverride(hostOrUrl: String, overrideValue: Boolean?) {
        siteViewPreferencesStore.setDesktopOverride(hostOrUrl, overrideValue)
        val tab = activeTab.value
        val host = SiteViewPreferencesStore.normalizeHostKey(hostOrUrl)
        val tabHost = SiteViewPreferencesStore.normalizeHostKey(tab.url)
        val targetDesktop = overrideValue ?: effectiveDefaultDesktopSite()
        if (host.isNotEmpty() && host == tabHost && tab.isDesktopSite != targetDesktop) {
            updateTab(tab.id) { it.copy(isDesktopSite = targetDesktop, userAgentPreset = UserAgentPreset.DEFAULT) }
            GeckoSessionRegistry.setDesktopSite(tab.id, targetDesktop)
            persistNormalTabs()
        }
    }

    fun setSiteForceDarkOverride(hostOrUrl: String, overrideValue: Boolean?) {
        siteViewPreferencesStore.setForceDarkOverride(hostOrUrl, overrideValue)
        EngineCookieSyncBridge.updateForceDarkOverrides(siteViewPreferencesStore.forceDarkOverridesMap())
    }

    internal val pendingPermissionQueue = ArrayDeque<PendingSitePermission>()
    internal val _pendingPermission = MutableStateFlow<PendingSitePermission?>(null)
    val pendingPermission: StateFlow<PendingSitePermission?> = _pendingPermission.asStateFlow()

    internal val pendingExternalAppQueue =
        ArrayDeque<GeckoSessionRegistry.PendingExternalAppRequest>()
    internal val _pendingExternalAppPrompt =
        MutableStateFlow<GeckoSessionRegistry.PendingExternalAppRequest?>(null)
    val pendingExternalAppPrompt: StateFlow<GeckoSessionRegistry.PendingExternalAppRequest?> =
        _pendingExternalAppPrompt.asStateFlow()

    internal var groupCounter = 1
    val groupColors = listOf(
        0xFF8AB4F8L, 0xFFF28B82L, 0xFFFDD663L, 0xFF81C995L, 0xFFC58AF9L, 0xFF78D9ECL
    )

    internal val _downloadProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<Long, Float>> = _downloadProgress.asStateFlow()

    internal val _downloadChipSavedVisible = MutableStateFlow(false)
    val downloadChipSavedVisible: StateFlow<Boolean> = _downloadChipSavedVisible.asStateFlow()
    internal var savedChipDismissJob: Job? = null

    @Volatile
    internal var isInitialTabsRestored: Boolean = false

    @Volatile
    internal var lastOomSnackbarMs: Long = 0L

    init {
        initializeBrowserViewModel(application)
    }

    internal fun getString(resId: Int, vararg formatArgs: Any): String {
        val app = getApplication<Application>()
        return if (formatArgs.isEmpty()) app.getString(resId) else app.getString(resId, *formatArgs)
    }

    internal fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    override fun onCleared() {
        cleanupOnCleared()
        super.onCleared()
    }
}
