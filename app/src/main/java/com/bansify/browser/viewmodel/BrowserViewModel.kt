package com.bansify.browser.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.SafeBrowsingResponse
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.PageTranslationState
import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.SupportedTranslationLanguage
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.ThumbnailStore
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.BansifyAccountProvider
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserPreferences
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.HistoryEntity
import com.bansify.browser.data.JsDialogState
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.PendingPasswordCapture
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionDecision
import com.bansify.browser.data.SitePermissionStore
import com.bansify.browser.updater.UpdateChecker
import com.bansify.browser.updater.UpdateInstaller
import com.bansify.browser.updater.UpdatePreferences
import com.bansify.browser.updater.UpdateState
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.data.SnackbarEvent
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.TimeRange
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val database = BrowserDatabase.getInstance(application)
    private val preferences = BrowserPreferences(application)
    private val repository = BrowserRepository(database.browserDao(), preferences)
    private val accountProvider: BansifyAccountProvider = RealBansifyAccountProvider(application)
    private val syncEngine: SyncEngine by lazy { SyncEngine(getApplication(), repository) }
    private val updatePrefs by lazy { UpdatePreferences(getApplication()) }

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    val autoCheckUpdates: StateFlow<Boolean> =
        updatePrefs.autoCheck.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val showUpdatePopup: StateFlow<Boolean> =
        updatePrefs.showPopup.stateIn(viewModelScope, SharingStarted.Eagerly, true)


    /** Last preview of each tab, on disk, so the switcher survives a cold start. */
    private val thumbnails by lazy { ThumbnailStore(getApplication()) }

    private val _signInError = MutableStateFlow<String?>(null)

    /** Non-null while a sign-in failure should be shown; a snackbar was too easy to miss. */
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    fun dismissSignInError() {
        _signInError.value = null
    }

    /** Tab that opened the Accounts consent page, so it can be closed when we come back. */
    private var pendingAuthTabId: String? = null

    private val _isSyncing = MutableStateFlow(false)

    val accountState: StateFlow<BansifyAccountState> = combine(
        accountProvider.accountState,
        _isSyncing
    ) { state, syncing ->
        state.copy(isSyncing = syncing)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BansifyAccountState()
    )

    val settings: StateFlow<BrowserSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BrowserSettings()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val history: StateFlow<List<HistoryEntity>> = repository.history.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val shortcuts: StateFlow<List<ShortcutEntity>> = repository.shortcuts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val credentials: StateFlow<List<CredentialEntity>> = repository.credentials.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val readingList: StateFlow<List<ReadingListEntity>> = repository.readingList.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val initialTab = BrowserTab()
    private val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: BrowserTab()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = initialTab
    )

    private val _recentlyClosedTabs = MutableStateFlow<List<ClosedTab>>(emptyList())
    val recentlyClosedTabs: StateFlow<List<ClosedTab>> = _recentlyClosedTabs.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _overlay = MutableStateFlow<BrowserOverlay>(BrowserOverlay.None)
    val overlay: StateFlow<BrowserOverlay> = _overlay.asStateFlow()

    private val _findInPage = MutableStateFlow(FindInPageState())
    val findInPage: StateFlow<FindInPageState> = _findInPage.asStateFlow()

    private val _jsDialog = MutableStateFlow<JsDialogState?>(null)
    val jsDialog: StateFlow<JsDialogState?> = _jsDialog.asStateFlow()

    private val _showPageInfoSheet = MutableStateFlow(false)
    val showPageInfoSheet: StateFlow<Boolean> = _showPageInfoSheet.asStateFlow()

    private val _showTranslateSheet = MutableStateFlow(false)
    val showTranslateSheet: StateFlow<Boolean> = _showTranslateSheet.asStateFlow()

    private val _showQrScannerSheet = MutableStateFlow(false)
    val showQrScannerSheet: StateFlow<Boolean> = _showQrScannerSheet.asStateFlow()

    private val _translationStates = MutableStateFlow<Map<String, PageTranslationState>>(emptyMap())

    val activeTabTranslationState: StateFlow<PageTranslationState> = combine(
        _translationStates,
        _activeTabId
    ) { states, tabId ->
        states[tabId] ?: PageTranslationState(tabId = tabId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PageTranslationState(tabId = initialTab.id)
    )

    private val _readingModeContent = MutableStateFlow<ReadingModeContent?>(null)
    val readingModeContent: StateFlow<ReadingModeContent?> = _readingModeContent.asStateFlow()

    private val _editingBookmark = MutableStateFlow<BookmarkEntity?>(null)
    val editingBookmark: StateFlow<BookmarkEntity?> = _editingBookmark.asStateFlow()

    private val _pendingPasswordCapture = MutableStateFlow<PendingPasswordCapture?>(null)
    val pendingPasswordCapture: StateFlow<PendingPasswordCapture?> = _pendingPasswordCapture.asStateFlow()

    private val _passwordFieldOrigins = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Saved credentials matching the active tab's current origin when a password input is present. */
    val activeTabFillableCredentials: StateFlow<List<CredentialEntity>> = combine(
        _passwordFieldOrigins,
        _activeTabId,
        credentials
    ) { originMap, tabId, allCreds ->
        val origin = originMap[tabId].orEmpty()
        if (origin.isBlank()) {
            emptyList()
        } else {
            allCreds.filter { it.origin.equals(origin, ignoreCase = true) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private val _pendingHomeScreenShortcut = MutableStateFlow<WebAppManifestInfo?>(null)
    val pendingHomeScreenShortcut: StateFlow<WebAppManifestInfo?> = _pendingHomeScreenShortcut.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _destroyedTabIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val destroyedTabIds = _destroyedTabIds.asSharedFlow()

    private val _loadUrlCommands = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val loadUrlCommands = _loadUrlCommands.asSharedFlow()

    private val _pageError = MutableStateFlow<PageError?>(null)
    val pageError: StateFlow<PageError?> = _pageError.asStateFlow()

    // --- Developer Mode State (In-Memory Ring Buffers & Unlock Counter) ---
    private val unlockCounter = DeveloperModeTools.UnlockCounter()
    private val consoleBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.ConsoleEntry>(
        DeveloperModeTools.CONSOLE_BUFFER_CAPACITY
    )
    private val errorBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.DevErrorEntry>(
        DeveloperModeTools.ERROR_LOG_BUFFER_CAPACITY
    )
    private val consoleIdSeq = AtomicLong(1L)
    private val errorIdSeq = AtomicLong(1L)

    private val _consoleEntries = MutableStateFlow<List<DeveloperModeTools.ConsoleEntry>>(emptyList())
    val consoleEntries: StateFlow<List<DeveloperModeTools.ConsoleEntry>> = _consoleEntries.asStateFlow()

    private val _devErrorEntries = MutableStateFlow<List<DeveloperModeTools.DevErrorEntry>>(emptyList())
    val devErrorEntries: StateFlow<List<DeveloperModeTools.DevErrorEntry>> = _devErrorEntries.asStateFlow()

    private val sitePermissionStore = SitePermissionStore(getApplication())

    /** Remembered per-site decisions, newest first. */
    val sitePermissionDecisions: StateFlow<List<SitePermissionDecision>> =
        sitePermissionStore.decisions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Hard cap so a tab-hoarding session cannot exhaust memory; the WebView renderer dies first. */
    private val MAX_TABS = 25

    /** Hosts where the user turned ad blocking off. */
    val adBlockAllowlist: StateFlow<Set<String>> =
        sitePermissionStore.adBlockAllowlist.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun allowAdsForActiveTab() {
        val host = runCatching { Uri.parse(activeTab.value.url).host }
            .getOrNull()
            .orEmpty()
        if (host.isBlank()) {
            showSnackbar(getString(R.string.snackbar_no_site_to_allow))
            return
        }
        viewModelScope.launch {
            sitePermissionStore.allowAds(host)
            showSnackbar(getString(R.string.snackbar_ads_allowed_fmt, host))
        }
    }

    fun disallowAds(host: String) {
        viewModelScope.launch { sitePermissionStore.disallowAds(host) }
    }

    fun clearAdBlockAllowlist() {
        viewModelScope.launch { sitePermissionStore.clearAdBlockAllowlist() }
    }

    private val _pendingPermission = MutableStateFlow<PendingSitePermission?>(null)
    val pendingPermission: StateFlow<PendingSitePermission?> = _pendingPermission.asStateFlow()

    private val _safeBrowsingWarning = MutableStateFlow<SafeBrowsingWarning?>(null)
    val safeBrowsingWarning: StateFlow<SafeBrowsingWarning?> = _safeBrowsingWarning.asStateFlow()

    private var groupCounter = 1
    val groupColors = listOf(
        0xFF8AB4F8L,
        0xFFF28B82L,
        0xFFFDD663L,
        0xFF81C995L,
        0xFFC58AF9L,
        0xFF78D9ECL
    )

    init {
        BansifyFeedback.init(application)
        watchDownloads()
        viewModelScope.launch {
            repository.ensureDefaultShortcuts()
            val saved = repository.loadSavedTabs()
            if (saved.isNotEmpty()) {
                val restored = saved.map {
                    BrowserTab(
                        id = it.tabId,
                        url = it.url,
                        title = it.title,
                        isIncognito = false,
                        isDesktopSite = it.isDesktopSite,
                        groupName = it.groupName,
                        groupColor = it.groupColor,
                        isSecure = it.url.startsWith("https://", ignoreCase = true),
                        lastAccessedAt = it.lastAccessedAt
                    )
                }
                _tabs.value = restored
                _activeTabId.value = restored.last().id
                launch(Dispatchers.IO) {
                    val thumbMap = restored.associate { tab ->
                        tab.id to runCatching { thumbnails.load(tab.id) }.getOrNull()
                    }
                    _tabs.update { current ->
                        current.map { tab ->
                            val bmp = thumbMap[tab.id]
                            if (bmp != null && tab.thumbnail == null) tab.copy(thumbnail = bmp) else tab
                        }
                    }
                    runCatching { thumbnails.prune(restored.map { it.id }.toSet()) }
                }
            }
        }
    }

    private fun getString(resId: Int, vararg formatArgs: Any): String {
        val app = getApplication<Application>()
        return if (formatArgs.isEmpty()) app.getString(resId) else app.getString(resId, *formatArgs)
    }

    // --- Navigation & Tab Operations ---

    fun openUrlInActiveTab(rawInput: String) {
        val trimmed = rawInput.trim()
        val currentSettings = settings.value
        val tab = activeTab.value

        // Record query in recent searches if it's a search query (not a direct URL) in non-Incognito mode
        if (!tab.isIncognito &&
            trimmed.isNotEmpty() &&
            trimmed != BrowserTab.NEW_TAB_URL &&
            !trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.contains('.')
        ) {
            _recentSearches.update { prev ->
                (listOf(trimmed) + prev.filterNot { it.equals(trimmed, ignoreCase = true) }).take(15)
            }
        }

        val resolved = UrlUtils.resolveInputToUrl(
            rawInput = trimmed,
            searchEngine = currentSettings.searchEngine,
            httpsFirst = currentSettings.httpsFirstEnabled,
            customTemplate = currentSettings.customSearchTemplate
        )
        updateTab(tab.id) {
            it.copy(
                url = resolved,
                title = if (resolved == BrowserTab.NEW_TAB_URL) getString(R.string.new_tab) else UrlUtils.extractDisplayHost(resolved),
                isSecure = resolved.startsWith("https://", ignoreCase = true),
                isLoading = resolved != BrowserTab.NEW_TAB_URL,
                progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0,
                lastAccessedAt = System.currentTimeMillis()
            )
        }
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
        clearTranslationState(tab.id)
        if (resolved != BrowserTab.NEW_TAB_URL) {
            _loadUrlCommands.tryEmit(tab.id to resolved)
        }
        persistNormalTabs()
    }

    fun navigateHome() {
        val currentSettings = settings.value
        val target = if (currentSettings.useCustomHomepage && currentSettings.customHomepageUrl.isNotBlank()) {
            currentSettings.customHomepageUrl
        } else {
            BrowserTab.NEW_TAB_URL
        }
        openUrlInActiveTab(target)
    }

    // --- Site permissions -------------------------------------------------

    /**
     * A page asked for camera, microphone or location. A remembered decision answers straight
     * away; otherwise the user gets a dialog. If prompts are switched off everything is denied.
     */
    fun onSitePermissionRequest(
        tabId: String,
        origin: String,
        permission: SitePermission,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val remembered = sitePermissionStore.decisionFor(origin, permission)
            when {
                remembered == true -> onResult(true)
                remembered == false -> onResult(false)
                !settings.value.sitePermissionPromptsEnabled -> onResult(false)
                else -> {
                    BansifyFeedback.event(SoundEvent.PROMPT)
                    _pendingPermission.value = PendingSitePermission(
                        tabId = tabId,
                        origin = origin,
                        permission = permission,
                        onResult = onResult
                    )
                }
            }
        }
    }

    fun answerPendingPermission(grant: Boolean, remember: Boolean) {
        val pending = _pendingPermission.value ?: return
        _pendingPermission.value = null
        if (remember) {
            viewModelScope.launch {
                sitePermissionStore.remember(pending.origin, pending.permission, grant)
            }
        }
        pending.onResult(grant)
    }

    fun forgetSitePermission(origin: String) {
        viewModelScope.launch { sitePermissionStore.forget(origin) }
    }

    fun forgetAllSitePermissions() {
        viewModelScope.launch { sitePermissionStore.forgetAll() }
    }

    // --- Safe Browsing -----------------------------------------------------

    fun onSafeBrowsingHit(
        tabId: String,
        url: String,
        threatType: Int,
        response: SafeBrowsingResponse
    ) {
        BansifyFeedback.event(SoundEvent.PROMPT)
        _safeBrowsingWarning.value = SafeBrowsingWarning(tabId, url, threatType, response)
    }

    /** [proceed] = the user chose to load the flagged page anyway. */
    fun resolveSafeBrowsing(proceed: Boolean) {
        val warning = _safeBrowsingWarning.value ?: return
        _safeBrowsingWarning.value = null
        runCatching {
            if (proceed) warning.response.proceed(true) else warning.response.backToSafety(true)
        }
    }

    /**
     * A site called window.open(). The WebView already exists in the pool under [tabId] and is
     * loading the popup, so this only adds the tab entry the UI needs to show it.
     */
    fun adoptPopupTab(tabId: String, isIncognito: Boolean) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            return
        }
        val popupTab = BrowserTab(
            id = tabId,
            url = BrowserTab.NEW_TAB_URL,
            title = getString(R.string.new_tab),
            isIncognito = isIncognito,
            isSecure = true,
            isLoading = true,
            progress = 5
        )
        _tabs.update { it + popupTab }
        _activeTabId.value = tabId
        _overlay.value = BrowserOverlay.None
    }

    /** Main-frame failure (network or blocked certificate) for the active tab. */
    fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean) {
        _tabs.update { tabs ->
            tabs.map { if (it.id == tabId) it.copy(isLoading = false, progress = 100) else it }
        }
        _pageError.value = PageError(
            tabId = tabId,
            url = url,
            message = message,
            isSslError = isSslError
        )
    }

    fun dismissPageError() {
        _pageError.value = null
    }

    /** The renderer for this tab died; the WebView is already destroyed, so drop the tab. */
    fun onRendererGone(tabId: String, didCrash: Boolean) {
        if (_pageError.value?.tabId == tabId) _pageError.value = null
        closeTab(tabId, allowUndo = false)
        showSnackbar(
            message = if (didCrash) {
                getString(R.string.snackbar_tab_crashed)
            } else {
                getString(R.string.snackbar_tab_out_of_memory)
            }
        )
    }

    fun createNewTab(url: String = BrowserTab.NEW_TAB_URL, isIncognito: Boolean = false) {
        if (_tabs.value.size >= MAX_TABS) {
            showSnackbar(
                message = getString(R.string.snackbar_tab_limit_reached_fmt, MAX_TABS),
                actionLabel = getString(R.string.tabs),
                onAction = { openOverlay(BrowserOverlay.TabSwitcher()) }
            )
            return
        }
        val currentSettings = settings.value
        val resolved = if (url == BrowserTab.NEW_TAB_URL) {
            BrowserTab.NEW_TAB_URL
        } else {
            UrlUtils.resolveInputToUrl(
                url,
                currentSettings.searchEngine,
                currentSettings.httpsFirstEnabled,
                currentSettings.customSearchTemplate
            )
        }
        val newTab = BrowserTab(
            url = resolved,
            title = if (resolved == BrowserTab.NEW_TAB_URL) {
                if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab)
            } else {
                UrlUtils.extractDisplayHost(resolved)
            },
            isIncognito = isIncognito,
            isDesktopSite = currentSettings.defaultDesktopSite,
            isSecure = resolved.startsWith("https://", ignoreCase = true),
            isLoading = resolved != BrowserTab.NEW_TAB_URL,
            progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0
        )
        _tabs.update { it + newTab }
        _activeTabId.value = newTab.id
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
        BansifyFeedback.event(SoundEvent.TAB_OPEN, isIncognito = isIncognito)
        if (resolved != BrowserTab.NEW_TAB_URL) {
            _loadUrlCommands.tryEmit(newTab.id to resolved)
        }
        persistNormalTabs()
    }

    fun addActiveTabToNewGroup() {
        val tab = activeTab.value
        val existingNames = _tabs.value.mapNotNull { it.groupName }.toSet()
        var candidateLabel = getString(R.string.tab_group_name_fmt, groupCounter)
        while (existingNames.contains(candidateLabel)) {
            groupCounter++
            candidateLabel = getString(R.string.tab_group_name_fmt, groupCounter)
        }
        val color = groupColors[(groupCounter - 1) % groupColors.size]
        groupCounter++
        updateTab(tab.id) {
            it.copy(groupName = candidateLabel, groupColor = color)
        }
        persistNormalTabs()
        showSnackbar(
            message = getString(R.string.snackbar_added_to_group_fmt, candidateLabel),
            actionLabel = getString(R.string.action_view_tabs),
            onAction = { openOverlay(BrowserOverlay.TabSwitcher(showIncognito = tab.isIncognito)) }
        )
    }

    fun assignTabToGroup(tabId: String, groupName: String, groupColor: Long? = null) {
        val cleanName = groupName.trim()
        if (cleanName.isBlank()) return
        val resolvedColor = groupColor
            ?: _tabs.value.firstOrNull { it.groupName == cleanName }?.groupColor
            ?: groupColors[(groupCounter - 1) % groupColors.size]
        updateTab(tabId) {
            it.copy(groupName = cleanName, groupColor = resolvedColor)
        }
        persistNormalTabs()
    }

    fun createTabGroupWithTabs(tabIds: List<String>, groupName: String, groupColor: Long) {
        val cleanName = groupName.trim()
        if (cleanName.isBlank() || tabIds.isEmpty()) return
        val targetSet = tabIds.toSet()
        _tabs.update { list ->
            list.map { tab ->
                if (targetSet.contains(tab.id)) {
                    tab.copy(groupName = cleanName, groupColor = groupColor)
                } else {
                    tab
                }
            }
        }
        persistNormalTabs()
    }

    fun renameTabGroup(oldName: String, newName: String, isIncognito: Boolean) {
        val cleanNew = newName.trim()
        if (cleanNew.isBlank() || cleanNew == oldName) return
        _tabs.update { list ->
            list.map { tab ->
                if (tab.isIncognito == isIncognito && tab.groupName == oldName) {
                    tab.copy(groupName = cleanNew)
                } else {
                    tab
                }
            }
        }
        persistNormalTabs()
    }

    fun recolorTabGroup(groupName: String, newColor: Long, isIncognito: Boolean) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                    tab.copy(groupColor = newColor)
                } else {
                    tab
                }
            }
        }
        persistNormalTabs()
    }

    fun removeTabFromGroup(tabId: String) {
        updateTab(tabId) { it.copy(groupName = null, groupColor = null) }
        persistNormalTabs()
    }

    fun ungroupAllInGroup(groupName: String, isIncognito: Boolean) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                    tab.copy(groupName = null, groupColor = null)
                } else {
                    tab
                }
            }
        }
        persistNormalTabs()
    }

    fun closeTabGroup(groupName: String, isIncognito: Boolean) {
        val toClose = _tabs.value.filter { it.isIncognito == isIncognito && it.groupName == groupName }
        if (toClose.isEmpty()) return
        val closeIds = toClose.map { it.id }.toSet()
        toClose.forEach { tab ->
            if (!tab.isIncognito && !tab.isNewTab) {
                _recentlyClosedTabs.update { list ->
                    (listOf(ClosedTab(title = tab.title, url = tab.url)) + list).take(25)
                }
            }
            clearTranslationState(tab.id)
            _passwordFieldOrigins.update { it - tab.id }
            _destroyedTabIds.tryEmit(tab.id)
        }
        val remaining = _tabs.value.filterNot { closeIds.contains(it.id) }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab(isIncognito = false)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (closeIds.contains(_activeTabId.value)) {
                val sameMode = remaining.lastOrNull { it.isIncognito == isIncognito }
                _activeTabId.value = (sameMode ?: remaining.last()).id
            }
        }
        persistNormalTabs()
    }

    fun reorderTab(fromTabId: String, toTabId: String) {
        if (fromTabId == toTabId) return
        _tabs.update { current ->
            val fromIndex = current.indexOfFirst { it.id == fromTabId }
            val toIndex = current.indexOfFirst { it.id == toTabId }
            if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
                current
            } else {
                val mutable = current.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                mutable
            }
        }
        persistNormalTabs()
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            // Capture the page we are leaving, so its card keeps a real preview.
            val leaving = _activeTabId.value
            if (leaving != tabId) WebViewPool.active?.captureThumbnail(leaving)
            _activeTabId.value = tabId
            updateTab(tabId) { it.copy(lastAccessedAt = System.currentTimeMillis()) }
            _overlay.value = BrowserOverlay.None
            _findInPage.value = FindInPageState()
            _readingModeContent.value = null
            persistNormalTabs()
        }
    }

    fun closeTab(tabId: String, allowUndo: Boolean = true) {
        val currentList = _tabs.value
        val target = currentList.firstOrNull { it.id == tabId } ?: return
        val remaining = currentList.filterNot { it.id == tabId }

        if (!target.isIncognito && !target.isNewTab) {
            _recentlyClosedTabs.update { list ->
                (listOf(ClosedTab(title = target.title, url = target.url)) + list).take(25)
            }
        }

        clearTranslationState(tabId)
        if (!target.isIncognito) {
            viewModelScope.launch(Dispatchers.IO) { thumbnails.delete(tabId) }
        }
        _destroyedTabIds.tryEmit(tabId)

        if (remaining.isEmpty()) {
            val replacement = BrowserTab(isIncognito = false)
            _tabs.value = listOf(replacement)
            _activeTabId.value = replacement.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val sameMode = remaining.lastOrNull { it.isIncognito == target.isIncognito }
                _activeTabId.value = (sameMode ?: remaining.last()).id
            }
        }

        if (allowUndo && !target.isNewTab && !target.isIncognito) {
            showSnackbar(
                message = getString(R.string.snackbar_closed_tab_fmt, target.title.take(28)),
                actionLabel = getString(R.string.undo),
                onAction = { createNewTab(url = target.url, isIncognito = false) }
            )
        }
        BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = target.isIncognito)
        persistNormalTabs()
    }

    fun closeAllTabs(incognitoOnly: Boolean) {
        val currentList = _tabs.value
        val toClose = currentList.filter { it.isIncognito == incognitoOnly }
        if (toClose.isNotEmpty()) {
            BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = incognitoOnly)
        }
        toClose.forEach { tab ->
            if (!tab.isIncognito && !tab.isNewTab) {
                _recentlyClosedTabs.update { list ->
                    (listOf(ClosedTab(title = tab.title, url = tab.url)) + list).take(25)
                }
            }
            clearTranslationState(tab.id)
            _destroyedTabIds.tryEmit(tab.id)
        }

        val remaining = currentList.filter { it.isIncognito != incognitoOnly }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab(isIncognito = false)
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
            _overlay.value = BrowserOverlay.None
        } else {
            _tabs.value = remaining
            if (remaining.none { it.id == _activeTabId.value }) {
                _activeTabId.value = remaining.last().id
            }
        }

        showSnackbar(
            if (incognitoOnly) {
                getString(R.string.snackbar_closed_all_incognito_tabs)
            } else {
                getString(R.string.snackbar_closed_all_tabs)
            }
        )
        persistNormalTabs()
    }

    fun toggleDesktopSiteForActiveTab(): Boolean {
        val tab = activeTab.value
        val newValue = !tab.isDesktopSite
        updateTab(tab.id) { it.copy(isDesktopSite = newValue) }
        persistNormalTabs()
        return newValue
    }

    // --- QR Code Scanner, Translate & Reading Mode ---

    fun setQrScannerVisible(visible: Boolean) {
        _showQrScannerSheet.value = visible
    }

    fun setTranslateSheetVisible(visible: Boolean) {
        _showTranslateSheet.value = visible
    }

    fun prepareTranslateSheet(webView: WebView?) {
        val tab = activeTab.value
        if (tab.isNewTab) return
        _showTranslateSheet.value = true
        if (webView == null || !settings.value.javascriptEnabled) return

        updateTranslationState(tab.id) {
            it.copy(isDetecting = true, errorMessage = null)
        }
        viewModelScope.launch {
            val rawPayload = runCatching {
                PageTranslator.evaluateJs(webView, PageTranslator.COLLECT_TEXT_NODES_JS)
            }.getOrNull()
            val extracted = PageTranslator.parseExtractedPayload(rawPayload)
            val detected = PageTranslator.detectLanguageCode(extracted.sample, extracted.langAttr)
            val defaultTarget = if (detected == "hi") "en" else "hi"
            updateTranslationState(tab.id) { current ->
                current.copy(
                    detectedLanguageCode = detected,
                    targetLanguageCode = if (current.isTranslated) current.targetLanguageCode else defaultTarget,
                    isDetecting = false,
                    totalCount = extracted.texts.size
                )
            }
        }
    }

    fun selectTranslationTargetLanguage(targetCode: String) {
        val tabId = activeTab.value.id
        updateTranslationState(tabId) {
            it.copy(targetLanguageCode = targetCode, errorMessage = null)
        }
    }

    fun translateActivePageOnDevice(webView: WebView?, targetLangCode: String) {
        val tab = activeTab.value
        if (tab.isNewTab) return
        if (!settings.value.javascriptEnabled) {
            updateTranslationState(tab.id) {
                it.copy(errorMessage = getString(R.string.translate_js_disabled_message))
            }
            return
        }
        if (webView == null) {
            updateTranslationState(tab.id) {
                it.copy(errorMessage = getString(R.string.translate_no_active_page_error))
            }
            return
        }

        val targetLang = SupportedTranslationLanguage.fromCode(targetLangCode)
        if (targetLang != null && !targetLang.isOnDeviceModelSupported) {
            updateTranslationState(tab.id) {
                it.copy(
                    targetLanguageCode = targetLangCode,
                    errorMessage = getString(
                        R.string.translate_model_unsupported_error_fmt,
                        targetLang.englishName
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            updateTranslationState(tab.id) {
                it.copy(
                    targetLanguageCode = targetLangCode,
                    isDetecting = false,
                    isDownloadingModel = true,
                    isTranslating = false,
                    errorMessage = null
                )
            }

            val rawPayload = runCatching {
                PageTranslator.evaluateJs(webView, PageTranslator.COLLECT_TEXT_NODES_JS)
            }.getOrNull()
            val extracted = PageTranslator.parseExtractedPayload(rawPayload)
            if (extracted.texts.isEmpty()) {
                updateTranslationState(tab.id) {
                    it.copy(
                        isDownloadingModel = false,
                        isTranslating = false,
                        errorMessage = getString(R.string.translate_no_text_found_error)
                    )
                }
                return@launch
            }

            val detectedSource = PageTranslator.detectLanguageCode(extracted.sample, extracted.langAttr)
            val sourceForModel = if (detectedSource.equals(targetLangCode, ignoreCase = true)) {
                if (targetLangCode.equals("en", ignoreCase = true)) "hi" else "en"
            } else {
                detectedSource
            }

            val translator = PageTranslator.createTranslator(sourceForModel, targetLangCode)
            if (translator == null) {
                updateTranslationState(tab.id) {
                    it.copy(
                        isDownloadingModel = false,
                        isTranslating = false,
                        errorMessage = getString(
                            R.string.translate_model_unsupported_error_fmt,
                            targetLang?.englishName ?: targetLangCode
                        )
                    )
                }
                return@launch
            }

            try {
                val downloadResult = runCatching {
                    PageTranslator.downloadModelIfNeeded(translator)
                }
                if (downloadResult.isFailure) {
                    updateTranslationState(tab.id) {
                        it.copy(
                            isDownloadingModel = false,
                            isTranslating = false,
                            errorMessage = getString(R.string.translate_model_download_failed)
                        )
                    }
                    return@launch
                }

                val texts = extracted.texts
                updateTranslationState(tab.id) {
                    it.copy(
                        detectedLanguageCode = detectedSource,
                        isDownloadingModel = false,
                        isTranslating = true,
                        translatedCount = 0,
                        totalCount = texts.size,
                        errorMessage = null
                    )
                }

                val batchSize = 20
                var startIndex = 0
                while (startIndex < texts.size) {
                    val end = (startIndex + batchSize).coerceAtMost(texts.size)
                    val slice = texts.subList(startIndex, end)
                    val translatedBatch = slice.map { segment ->
                        runCatching { PageTranslator.translateText(translator, segment) }
                            .getOrDefault(segment)
                    }
                    val applyScript = PageTranslator.buildApplyTranslationsBatchJs(
                        startIndex = startIndex,
                        translatedBatch = translatedBatch
                    )
                    runCatching { PageTranslator.evaluateJs(webView, applyScript) }
                    startIndex = end
                    updateTranslationState(tab.id) {
                        it.copy(translatedCount = startIndex)
                    }
                }

                val targetDisplay = targetLang?.englishName ?: targetLangCode
                updateTranslationState(tab.id) {
                    it.copy(
                        isTranslating = false,
                        isTranslated = true,
                        translatedCount = texts.size
                    )
                }
                _showTranslateSheet.value = false
                showSnackbar(
                    message = getString(R.string.snackbar_page_translated_fmt, targetDisplay),
                    actionLabel = getString(R.string.translate_show_original),
                    onAction = { restoreOriginalPage(webView) }
                )
            } finally {
                runCatching { translator.close() }
            }
        }
    }

    fun restoreOriginalPage(webView: WebView?) {
        val tab = activeTab.value
        if (webView == null) return
        viewModelScope.launch {
            runCatching {
                PageTranslator.evaluateJs(webView, PageTranslator.RESTORE_ORIGINAL_JS)
            }
            updateTranslationState(tab.id) {
                it.copy(
                    isTranslated = false,
                    isTranslating = false,
                    isDownloadingModel = false,
                    translatedCount = 0,
                    errorMessage = null
                )
            }
            _showTranslateSheet.value = false
            showSnackbar(getString(R.string.snackbar_restored_original_page))
        }
    }

    @Deprecated("Replaced by on-device ML Kit translation via translateActivePageOnDevice")
    fun translateActivePage(targetLangCode: String, targetLangName: String) {
        val tab = activeTab.value
        _showTranslateSheet.value = false
        if (tab.isNewTab) return
        val encoded = URLEncoder.encode(tab.url, "UTF-8")
        val translateUrl = "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
        openUrlInActiveTab(translateUrl)
        showSnackbar(getString(R.string.snackbar_page_translated_fmt, targetLangName))
    }

    private fun updateTranslationState(
        tabId: String,
        transform: (PageTranslationState) -> PageTranslationState
    ) {
        _translationStates.update { map ->
            val current = map[tabId] ?: PageTranslationState(tabId = tabId)
            map + (tabId to transform(current))
        }
    }

    private fun clearTranslationState(tabId: String) {
        _translationStates.update { it - tabId }
    }

    fun showReadingMode(content: ReadingModeContent) {
        _readingModeContent.value = content
    }

    fun closeReadingMode() {
        _readingModeContent.value = null
    }

    // --- WebView Callback Handlers ---

    fun onWebPageStarted(tabId: String, url: String) {
        clearTranslationState(tabId)
        updateTab(tabId) {
            it.copy(
                url = url,
                isSecure = url.startsWith("https://", ignoreCase = true),
                isLoading = true,
                progress = 15
            )
        }
    }

    fun onWebPageFinished(
        tabId: String,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        updateTab(tabId) {
            it.copy(
                url = url,
                title = title.ifBlank { UrlUtils.extractDisplayHost(url) },
                isSecure = url.startsWith("https://", ignoreCase = true),
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        if (tab != null) {
            BansifyFeedback.event(SoundEvent.PAGE_LOADED, isIncognito = tab.isIncognito)
        }
        if (tab != null && !tab.isIncognito) {
            viewModelScope.launch {
                repository.recordHistory(title, url)
            }
            persistNormalTabs()
        }
    }

    fun onWebProgressChanged(tabId: String, progress: Int) {
        updateTab(tabId) {
            it.copy(
                progress = progress,
                isLoading = progress in 1..99
            )
        }
    }

    fun onWebTitleReceived(tabId: String, title: String) {
        updateTab(tabId) { it.copy(title = title) }
    }

    fun onWebFaviconReceived(tabId: String, icon: Bitmap?) {
        if (icon != null) {
            updateTab(tabId) { it.copy(favicon = icon) }
        }
    }

    fun onThumbnailCaptured(tabId: String, bitmap: Bitmap) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        updateTab(tabId) { it.copy(thumbnail = bitmap) }
        // Incognito previews must never touch disk.
        if (!tab.isIncognito) {
            viewModelScope.launch(Dispatchers.IO) { thumbnails.save(tabId, bitmap) }
        }
    }

    fun onDownloadRecorded(
        fileName: String,
        url: String,
        mimeType: String,
        sizeBytes: Long,
        localPath: String,
        managerId: Long = -1L
    ) {
        viewModelScope.launch {
            val rowId = repository.insertDownload(
                DownloadEntity(
                    fileName = fileName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                    status = if (managerId >= 0) "Downloading" else "Completed",
                    localPath = localPath,
                    managerId = managerId
                )
            )
            if (managerId >= 0) {
                BansifyFeedback.event(SoundEvent.DOWNLOAD_START)
                // Immediately seed progress so the toolbar download chip appears within <1s
                _downloadProgress.update { it + (rowId to 0.02f) }
                showSnackbar(
                    message = getString(R.string.snackbar_downloading_fmt, fileName),
                    actionLabel = getString(R.string.action_view),
                    onAction = { openOverlay(BrowserOverlay.Downloads) }
                )
            } else {
                BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
                triggerDownloadSavedChip()
                showSnackbar(
                    message = getString(R.string.snackbar_saved_fmt, fileName),
                    actionLabel = getString(R.string.action_view),
                    onAction = { openOverlay(BrowserOverlay.Downloads) }
                )
            }
        }
    }

    // --- Downloads: live progress, cancel, retry, open, share ----------------

    private val _downloadProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<Long, Float>> = _downloadProgress.asStateFlow()

    private val _downloadChipSavedVisible = MutableStateFlow(false)
    val downloadChipSavedVisible: StateFlow<Boolean> = _downloadChipSavedVisible.asStateFlow()
    private var savedChipDismissJob: Job? = null

    private fun triggerDownloadSavedChip() {
        savedChipDismissJob?.cancel()
        savedChipDismissJob = viewModelScope.launch {
            _downloadChipSavedVisible.value = true
            delay(3000)
            _downloadChipSavedVisible.value = false
        }
    }

    private val downloadManager: DownloadManager?
        get() = getApplication<Application>()
            .getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    /**
     * Polls DownloadManager every 500ms while anything is downloading, so the toolbar download chip
     * and the Downloads screen show live percentage and flip to "Saved" / "Completed" on finish.
     */
    private fun watchDownloads() {
        viewModelScope.launch {
            val finishedStatuses = mutableMapOf<Long, String>()
            while (true) {
                delay(500)
                val active = runCatching { repository.getActiveDownloads() }.getOrDefault(emptyList())
                if (active.isEmpty()) {
                    if (_downloadProgress.value.isNotEmpty()) _downloadProgress.value = emptyMap()
                    continue
                }
                val dm = downloadManager ?: continue
                val progress = mutableMapOf<Long, Float>()
                active.forEach { row ->
                    runCatching {
                        dm.query(DownloadManager.Query().setFilterById(row.managerId)).use { cursor ->
                            if (cursor == null || !cursor.moveToFirst()) return@use
                            val total = cursor.getLong(
                                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            )
                            val done = cursor.getLong(
                                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            )
                            val statusCode = cursor.getInt(
                                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                            )
                            when (statusCode) {
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    if (finishedStatuses[row.id] != "Completed") {
                                        finishedStatuses[row.id] = "Completed"
                                        BansifyFeedback.event(SoundEvent.DOWNLOAD_END)
                                        triggerDownloadSavedChip()
                                        viewModelScope.launch {
                                            repository.updateDownloadStatus(
                                                row.id,
                                                "Completed",
                                                if (total > 0) total else done,
                                                row.localPath
                                            )
                                            showSnackbar(getString(R.string.snackbar_downloaded_fmt, row.fileName))
                                        }
                                    }
                                }
                                DownloadManager.STATUS_FAILED -> {
                                    if (finishedStatuses[row.id] != "Failed") {
                                        finishedStatuses[row.id] = "Failed"
                                        BansifyFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                                        viewModelScope.launch {
                                            repository.updateDownloadStatus(row.id, "Failed", done, row.localPath)
                                            showSnackbar(getString(R.string.snackbar_download_failed_fmt, row.fileName))
                                        }
                                    }
                                }
                                else -> {
                                    progress[row.id] =
                                        if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0.05f
                                }
                            }
                        }
                    }
                }
                _downloadProgress.value = progress
            }
        }
    }

    fun cancelDownload(id: Long) {
        viewModelScope.launch {
            val row = repository.getDownloadById(id) ?: return@launch
            if (row.managerId >= 0) runCatching { downloadManager?.remove(row.managerId) }
            repository.deleteDownload(id)
            _downloadProgress.update { it - id }
            showSnackbar(getString(R.string.snackbar_download_cancelled))
        }
    }

    fun retryDownload(id: Long) {
        viewModelScope.launch {
            val row = repository.getDownloadById(id) ?: return@launch
            val dm = downloadManager ?: return@launch
            val newId = runCatching {
                dm.enqueue(
                    DownloadManager.Request(Uri.parse(row.url)).apply {
                        setMimeType(row.mimeType)
                        setTitle(row.fileName)
                        setDescription(getString(R.string.download_manager_description))
                        setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                        )
                        setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS,
                            row.fileName
                        )
                    }
                )
            }.getOrNull()
            if (newId == null) {
                showSnackbar(getString(R.string.snackbar_download_restart_failed))
                return@launch
            }
            repository.updateDownloadManagerId(id, newId, "Downloading")
            _downloadProgress.update { it + (id to 0.02f) }
            showSnackbar(getString(R.string.snackbar_retrying_fmt, row.fileName))
        }
    }

    fun openDownloadedFile(id: Long) {
        viewModelScope.launch {
            val row = repository.getDownloadById(id) ?: return@launch
            val file = File(row.localPath)
            if (row.localPath.isBlank() || !file.exists()) {
                showSnackbar(getString(R.string.snackbar_file_missing))
                return@launch
            }
            val app = getApplication<Application>()
            val uri = runCatching {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            }.getOrNull()
            if (uri == null) {
                showSnackbar(getString(R.string.snackbar_cannot_open_file))
                return@launch
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, row.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { app.startActivity(intent) }
                .onFailure { showSnackbar(getString(R.string.snackbar_no_app_for_file)) }
        }
    }

    fun shareDownloadedFile(id: Long) {
        viewModelScope.launch {
            val row = repository.getDownloadById(id) ?: return@launch
            val app = getApplication<Application>()
            val file = File(row.localPath)
            val uri = if (row.localPath.isNotBlank() && file.exists()) {
                runCatching {
                    FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                }.getOrNull()
            } else {
                null
            }
            val intent = if (uri != null) {
                Intent(Intent.ACTION_SEND).apply {
                    type = row.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, row.fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, row.url)
                }
            }
            runCatching {
                app.startActivity(
                    Intent.createChooser(intent, getString(R.string.share))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { showSnackbar(getString(R.string.snackbar_nothing_to_share)) }
        }
    }

    // --- Overlays & UI States ---

    fun openOverlay(overlay: BrowserOverlay) {
        // The switcher is about to show the active tab's card, so refresh its preview first.
        if (overlay is BrowserOverlay.TabSwitcher) {
            WebViewPool.active?.captureThumbnail(_activeTabId.value)
        }
        _overlay.value = overlay
    }

    fun closeOverlay() {
        _overlay.value = BrowserOverlay.None
    }

    fun navigateSettingsSubScreen(subScreen: SettingsSubScreen) {
        _overlay.value = BrowserOverlay.Settings(subScreen)
    }

    fun navigateSettingsBack() {
        val current = _overlay.value
        if (current is BrowserOverlay.Settings) {
            when (current.subScreen) {
                SettingsSubScreen.MAIN -> _overlay.value = BrowserOverlay.None
                SettingsSubScreen.SAFE_BROWSING,
                SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                    _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.PRIVACY_SECURITY)
                }
                SettingsSubScreen.THEME,
                SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                    _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.APPEARANCE)
                }
                SettingsSubScreen.DEV_REMOTE_DEBUGGING,
                SettingsSubScreen.DEV_JS_CONSOLE,
                SettingsSubScreen.DEV_PAGE_SOURCE,
                SettingsSubScreen.DEV_DEVICE_WEBVIEW_INFO,
                SettingsSubScreen.DEV_USER_AGENT,
                SettingsSubScreen.DEV_SITE_DATA,
                SettingsSubScreen.DEV_ERROR_LOG -> {
                    _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS)
                }
                else -> _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
            }
        } else {
            _overlay.value = BrowserOverlay.None
        }
    }

    fun setPageInfoVisible(visible: Boolean) {
        _showPageInfoSheet.value = visible
    }

    fun setFindInPageActive(active: Boolean) {
        _findInPage.value = if (active) FindInPageState(isActive = true) else FindInPageState()
    }

    fun updateFindQuery(query: String) {
        _findInPage.update { it.copy(query = query) }
    }

    fun updateFindResults(activeOrdinal: Int, total: Int) {
        _findInPage.update { it.copy(activeMatchOrdinal = activeOrdinal, numberOfMatches = total) }
    }

    fun showJsDialog(dialog: JsDialogState?) {
        _jsDialog.value = dialog
    }

    fun showSnackbar(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _snackbarEvents.tryEmit(SnackbarEvent(message, actionLabel, onAction))
    }

    // --- Bookmarks ---

    fun toggleBookmarkForActiveTab() {
        val tab = activeTab.value
        if (tab.isNewTab) return
        viewModelScope.launch {
            val existing = repository.getBookmarkByUrl(tab.url)
            if (existing != null) {
                repository.deleteBookmark(existing.id)
                BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
                showSnackbar(getString(R.string.snackbar_bookmark_removed))
            } else {
                val id = repository.addBookmark(tab.title, tab.url)
                val inserted = BookmarkEntity(id = id, title = tab.title, url = tab.url)
                BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
                showSnackbar(
                    message = getString(R.string.snackbar_bookmarked),
                    actionLabel = getString(R.string.edit),
                    onAction = { _editingBookmark.value = inserted }
                )
            }
        }
    }

    fun startEditingBookmark(bookmark: BookmarkEntity?) {
        _editingBookmark.value = bookmark
    }

    fun saveBookmark(id: Long, title: String, url: String, folder: String) {
        viewModelScope.launch {
            if (id == 0L) {
                repository.addBookmark(title, url, folder)
                BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
                showSnackbar(getString(R.string.snackbar_bookmark_added))
            } else {
                repository.updateBookmark(BookmarkEntity(id = id, title = title, url = url, folder = folder))
                showSnackbar(getString(R.string.snackbar_bookmark_updated))
            }
            _editingBookmark.value = null
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(id)
            BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
            showSnackbar(getString(R.string.snackbar_bookmark_deleted))
        }
    }

    // --- History & Downloads & Shortcuts ---

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
        }
    }

    fun deleteDownload(id: Long) {
        viewModelScope.launch {
            repository.deleteDownload(id)
            showSnackbar(getString(R.string.snackbar_download_removed))
        }
    }

    fun addShortcut(title: String, url: String) {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        viewModelScope.launch {
            repository.addShortcut(
                title = title.ifBlank { UrlUtils.extractDisplayHost(normalized) },
                url = normalized,
                accentColor = UrlUtils.colorForDomain(normalized)
            )
            showSnackbar(getString(R.string.snackbar_shortcut_added))
        }
    }

    fun updateShortcut(shortcut: ShortcutEntity) {
        viewModelScope.launch {
            repository.updateShortcut(shortcut)
            showSnackbar(getString(R.string.snackbar_shortcut_updated))
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch {
            repository.deleteShortcut(id)
            showSnackbar(getString(R.string.snackbar_shortcut_removed))
        }
    }

    // --- Settings & Clear Browsing Data ---

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun toggleIncognitoBlockThirdPartyCookies(block: Boolean) {
        updateSettings {
            it.copy(
                thirdPartyCookiePolicy = if (block) {
                    ThirdPartyCookiePolicy.BLOCK_INCOGNITO
                } else {
                    ThirdPartyCookiePolicy.ALLOW
                }
            )
        }
    }

    fun clearBrowsingData(
        timeRange: TimeRange,
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        closeOpenTabs: Boolean,
        onClearWebViewCache: () -> Unit
    ) {
        viewModelScope.launch {
            if (clearHistory) {
                repository.clearHistory(timeRange)
                _recentSearches.value = emptyList()
            }
            if (clearCookies) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
            if (clearCache) {
                onClearWebViewCache()
            }
            if (clearSiteData) {
                WebStorage.getInstance().deleteAllData()
            }
            if (closeOpenTabs) {
                closeAllTabs(incognitoOnly = false)
            }
            _overlay.value = BrowserOverlay.None
            showSnackbar(getString(R.string.snackbar_cleared_browsing_data))
        }
    }

    fun clearSiteDataForActiveSite(onClearWebViewCache: () -> Unit) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        onClearWebViewCache()
        _showPageInfoSheet.value = false
        showSnackbar(getString(R.string.snackbar_cookies_site_data_cleared))
    }

    // --- Bansify Account & Sync ---

    /**
     * Opens the Bansify Accounts consent page inside the browser itself. The redirect comes
     * back through the custom scheme and lands in [handleBansifyAuthCallback].
     */
    fun startBansifySignIn() {
        val provider = accountProvider as? RealBansifyAccountProvider ?: return
        viewModelScope.launch {
            runCatching { provider.beginSignIn() }
                .onSuccess { url ->
                    createNewTab(url = url, isIncognito = false)
                    // The consent page ends by navigating to a custom scheme, which a WebView
                    // cannot load: the tab would sit on "Signing in..." forever. Remember it
                    // so the callback can close it.
                    pendingAuthTabId = activeTab.value.id
                    showSnackbar(getString(R.string.snackbar_bansify_signin_started))
                }
                .onFailure { showSnackbar(getString(R.string.snackbar_bansify_signin_failed)) }
        }
    }

    /** Called from MainActivity when accounts.bansify.com redirects back to this app. */
    fun handleBansifyAuthCallback(uri: android.net.Uri) {
        val provider = accountProvider as? RealBansifyAccountProvider ?: return
        viewModelScope.launch {
            val result = provider.completeSignIn(uri)
            // Close the consent tab either way: on success it is finished, on failure it
            // would only re-open a dead page.
            val authTab = pendingAuthTabId
            pendingAuthTabId = null
            if (authTab != null && tabs.value.any { it.id == authTab }) {
                closeTab(authTab, allowUndo = false)
            }
            result
                .onSuccess {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                    showSnackbar(getString(R.string.snackbar_signed_in_account))
                }
                .onFailure { error ->
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    // A snackbar was too easy to miss and collapsed every failure into one
                    // string. Show the class name as well, because some exceptions carry no
                    // message at all, plus the app version so the report is actionable.
                    val message = error.message?.trim().orEmpty()
                    val kind = error::class.java.simpleName.ifBlank { "Error" }
                    val detail = if (message.isBlank()) kind else "$kind: $message"
                    _signInError.value = detail.take(300)
                    showSnackbar(getString(R.string.snackbar_bansify_signin_failed))
                }
        }
    }

    fun signInBansifyAccount(displayName: String, email: String, avatarColorHex: Long = 0xFF1A73E8L) {
        viewModelScope.launch {
            accountProvider.signIn(displayName, email, avatarColorHex)
            BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
            showSnackbar(getString(R.string.snackbar_signed_in_account))
        }
    }

    fun updateBansifyProfile(displayName: String, email: String, avatarColorHex: Long) {
        viewModelScope.launch {
            accountProvider.updateProfile(displayName, email, avatarColorHex)
            showSnackbar(getString(R.string.snackbar_profile_updated))
        }
    }

    fun signOutBansifyAccount() {
        viewModelScope.launch {
            accountProvider.signOut()
            showSnackbar(getString(R.string.snackbar_signed_out_account))
        }
    }

    fun updateBansifySync(transform: (BansifyAccountState) -> BansifyAccountState) {
        viewModelScope.launch {
            accountProvider.updateSyncPreferences(transform)
        }
    }

    fun triggerManualSync() {
        if (!accountState.value.isSignedIn || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val provider = accountProvider as? RealBansifyAccountProvider
                val token = provider?.accessToken()
                if (token.isNullOrBlank()) {
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    showSnackbar(getString(R.string.snackbar_sync_failed))
                } else {
                    val summary = syncEngine.sync(token, deviceName = "Bansify Browser").getOrNull()
                    if (summary == null) {
                        BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                        showSnackbar(getString(R.string.snackbar_sync_failed))
                    } else {
                        // Record the timestamp only after a successful round-trip.
                        provider.performSync()
                        BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                        val activeCount = accountState.value.activeSyncCategoriesCount
                        showSnackbar(getString(R.string.snackbar_sync_complete_fmt, activeCount))
                    }
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // --- Local Password Manager (AES-GCM Keystore) ---

    fun onPasswordFieldDetected(tabId: String, origin: String, hasPasswordField: Boolean) {
        _passwordFieldOrigins.update { current ->
            if (hasPasswordField && origin.isNotBlank()) {
                current + (tabId to origin)
            } else {
                current - tabId
            }
        }
    }

    fun onPasswordCaptureSubmitted(
        tabId: String,
        origin: String,
        username: String,
        plainPassword: String
    ) {
        if (!settings.value.saveFormDataEnabled) return
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        if (tab?.isIncognito == true) return
        val cleanOrigin = PasswordCrypto.extractOrigin(origin)
        if (cleanOrigin.isBlank() || plainPassword.isBlank()) return

        viewModelScope.launch {
            val existing = repository.getCredentialByOriginAndUsername(cleanOrigin, username)
            if (existing != null) {
                val existingPlain = PasswordCrypto.decrypt(existing.passwordCipher, existing.iv)
                if (existingPlain == plainPassword) {
                    // Already stored with identical password; do not prompt again.
                    return@launch
                }
            }
            _pendingPasswordCapture.value = PendingPasswordCapture(
                origin = cleanOrigin,
                username = username,
                plainPassword = plainPassword,
                existingCredentialId = existing?.id
            )
        }
    }

    fun confirmSavePendingPassword(
        editedUsername: String,
        editedPassword: String? = null
    ) {
        val pending = _pendingPasswordCapture.value ?: return
        _pendingPasswordCapture.value = null
        val finalUsername = editedUsername.trim()
        val finalPassword = editedPassword?.takeIf { it.isNotBlank() } ?: pending.plainPassword
        viewModelScope.launch {
            val encrypted = PasswordCrypto.encrypt(finalPassword)
            val existing = if (pending.existingCredentialId != null) {
                credentials.value.firstOrNull { it.id == pending.existingCredentialId }
            } else {
                repository.getCredentialByOriginAndUsername(pending.origin, finalUsername)
            }
            if (existing != null) {
                repository.updateCredential(
                    existing.copy(
                        username = finalUsername,
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64,
                        createdAt = System.currentTimeMillis()
                    )
                )
                showSnackbar(getString(R.string.snackbar_password_updated))
            } else {
                repository.insertCredential(
                    CredentialEntity(
                        origin = pending.origin,
                        username = finalUsername,
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64
                    )
                )
                showSnackbar(getString(R.string.snackbar_password_saved))
            }
        }
    }

    fun dismissPendingPasswordCapture() {
        _pendingPasswordCapture.value = null
    }

    fun saveManualCredential(id: Long, origin: String, username: String, plainPassword: String) {
        val cleanOrigin = PasswordCrypto.extractOrigin(
            if (origin.startsWith("http://", ignoreCase = true) ||
                origin.startsWith("https://", ignoreCase = true)
            ) {
                origin
            } else {
                "https://$origin"
            }
        )
        if (cleanOrigin.isBlank() || plainPassword.isBlank()) return
        viewModelScope.launch {
            val encrypted = PasswordCrypto.encrypt(plainPassword)
            if (id == 0L) {
                val existing = repository.getCredentialByOriginAndUsername(cleanOrigin, username.trim())
                if (existing != null) {
                    repository.updateCredential(
                        existing.copy(
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    repository.insertCredential(
                        CredentialEntity(
                            origin = cleanOrigin,
                            username = username.trim(),
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64
                        )
                    )
                }
                showSnackbar(getString(R.string.snackbar_password_saved))
            } else {
                repository.updateCredential(
                    CredentialEntity(
                        id = id,
                        origin = cleanOrigin,
                        username = username.trim(),
                        passwordCipher = encrypted.cipherBase64,
                        iv = encrypted.ivBase64,
                        createdAt = System.currentTimeMillis()
                    )
                )
                showSnackbar(getString(R.string.snackbar_password_updated))
            }
        }
    }

    fun deleteCredential(id: Long) {
        viewModelScope.launch {
            repository.deleteCredential(id)
            showSnackbar(getString(R.string.snackbar_password_deleted))
        }
    }

    fun deleteAllCredentials() {
        viewModelScope.launch {
            repository.deleteAllCredentials()
            showSnackbar(getString(R.string.snackbar_all_passwords_deleted))
        }
    }

    // --- Reading List (Offline-Capable) ---

    fun addActiveTabToReadingList(extractedTitle: String, paragraphs: List<String>) {
        val tab = activeTab.value
        if (tab.isNewTab) return
        val resolvedTitle = extractedTitle.trim().ifBlank { tab.title.ifBlank { tab.url } }
        val domain = UrlUtils.extractShortDomain(tab.url).ifBlank { tab.url }
        val articleText = paragraphs.joinToString("\n\n")
        val thumbBase64 = encodeThumbnailBase64(tab.thumbnail ?: tab.favicon)

        viewModelScope.launch {
            val existing = repository.getReadingListByUrl(tab.url)
            if (existing != null) {
                repository.updateReadingListItem(
                    existing.copy(
                        title = resolvedTitle,
                        domain = domain,
                        articleText = articleText.ifBlank { existing.articleText },
                        thumbnailBase64 = thumbBase64.ifBlank { existing.thumbnailBase64 },
                        savedAt = System.currentTimeMillis()
                    )
                )
            } else {
                repository.insertReadingListItem(
                    ReadingListEntity(
                        title = resolvedTitle,
                        url = tab.url,
                        domain = domain,
                        articleText = articleText,
                        thumbnailBase64 = thumbBase64,
                        isRead = false
                    )
                )
            }
            BansifyFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(
                message = getString(R.string.snackbar_added_to_reading_list),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.ReadingList) }
            )
        }
    }

    fun openReadingListItemOffline(item: ReadingListEntity) {
        viewModelScope.launch {
            if (!item.isRead) {
                repository.setReadingListItemRead(item.id, true)
            }
        }
        _overlay.value = BrowserOverlay.None
        val paragraphs = item.articleText
            .split("\n\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (paragraphs.isNotEmpty()) {
            _readingModeContent.value = ReadingModeContent(
                title = item.title,
                domain = item.domain,
                url = item.url,
                paragraphs = paragraphs
            )
        } else {
            openUrlInActiveTab(item.url)
        }
    }

    fun toggleReadingListItemRead(item: ReadingListEntity) {
        viewModelScope.launch {
            repository.setReadingListItemRead(item.id, !item.isRead)
        }
    }

    fun deleteReadingListItem(id: Long) {
        viewModelScope.launch {
            repository.deleteReadingListItem(id)
            BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
            showSnackbar(getString(R.string.snackbar_removed_from_reading_list))
        }
    }

    private fun encodeThumbnailBase64(bitmap: Bitmap?): String {
        if (bitmap == null) return ""
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    // --- Add to Home Screen (Honest PWA-Lite) ---

    fun showAddToHomeScreenSheet(info: WebAppManifestInfo) {
        _pendingHomeScreenShortcut.value = info
    }

    fun dismissAddToHomeScreenSheet() {
        _pendingHomeScreenShortcut.value = null
    }

    // --- Developer Mode ---

    /**
     * Called when the user taps "Application version" in Settings -> About.
     * 7 taps within 5 seconds unlocks Developer Mode.
     */
    fun onApplicationVersionTapped() {
        val currentSettings = settings.value
        val alreadyUnlocked = currentSettings.developerModeUnlocked && currentSettings.developerOptionsEnabled
        when (val result = unlockCounter.recordTap(System.currentTimeMillis(), alreadyUnlocked)) {
            DeveloperModeTools.UnlockCounter.TapResult.AlreadyUnlocked -> {
                showSnackbar(getString(R.string.dev_mode_already_unlocked_snackbar))
            }
            DeveloperModeTools.UnlockCounter.TapResult.Silent -> Unit
            is DeveloperModeTools.UnlockCounter.TapResult.Countdown -> {
                val remaining = result.remainingTaps
                val msg = if (remaining == 1) {
                    getString(R.string.dev_mode_tap_countdown_one)
                } else {
                    getString(R.string.dev_mode_tap_countdown_many_fmt, remaining)
                }
                showSnackbar(msg)
            }
            DeveloperModeTools.UnlockCounter.TapResult.Unlocked -> {
                updateSettings {
                    it.copy(
                        developerModeUnlocked = true,
                        developerOptionsEnabled = true
                    )
                }
                showSnackbar(getString(R.string.dev_mode_unlocked_snackbar))
            }
        }
    }

    /**
     * Master switch at the top of Developer Options.
     * Turning it off hides the entry in Settings, disables remote debugging, and clears in-memory logs.
     */
    fun setDeveloperOptionsMasterEnabled(enabled: Boolean) {
        if (!enabled) {
            runCatching { WebView.setWebContentsDebuggingEnabled(false) }
            consoleBuffer.clear()
            errorBuffer.clear()
            _consoleEntries.value = emptyList()
            _devErrorEntries.value = emptyList()
            unlockCounter.reset()
            updateSettings {
                it.copy(
                    developerOptionsEnabled = false,
                    developerModeUnlocked = false,
                    remoteDebuggingEnabled = false
                )
            }
            _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
            showSnackbar(getString(R.string.dev_options_turned_off_snackbar))
        } else {
            updateSettings {
                it.copy(
                    developerModeUnlocked = true,
                    developerOptionsEnabled = true
                )
            }
        }
    }

    /**
     * Toggles WebView.setWebContentsDebuggingEnabled(true/false) and persists it in DataStore.
     */
    fun setRemoteDebuggingEnabled(enabled: Boolean) {
        val allowed = enabled && settings.value.developerModeUnlocked && settings.value.developerOptionsEnabled
        runCatching { WebView.setWebContentsDebuggingEnabled(allowed) }
        updateSettings { it.copy(remoteDebuggingEnabled = allowed) }
    }

    /**
     * Red "Reset developer settings" action at the bottom of Developer Options.
     * Clears every developer preference, disables remote debugging, clears logs,
     * resets per-tab User-Agent overrides, and locks Developer Mode again.
     */
    fun resetDeveloperSettings(onResetUserAgents: (List<BrowserTab>) -> Unit = {}) {
        runCatching { WebView.setWebContentsDebuggingEnabled(false) }
        consoleBuffer.clear()
        errorBuffer.clear()
        _consoleEntries.value = emptyList()
        _devErrorEntries.value = emptyList()
        unlockCounter.reset()

        _tabs.update { list ->
            list.map {
                it.copy(
                    userAgentPreset = UserAgentPreset.DEFAULT,
                    customUserAgent = ""
                )
            }
        }
        onResetUserAgents(_tabs.value)

        updateSettings {
            it.copy(
                developerModeUnlocked = false,
                developerOptionsEnabled = false,
                remoteDebuggingEnabled = false
            )
        }
        _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
        showSnackbar(getString(R.string.dev_reset_completed_snackbar))
    }

    fun onConsoleMessage(
        tabId: String,
        level: DeveloperModeTools.ConsoleLevel,
        message: String,
        sourceId: String,
        lineNumber: Int
    ) {
        val entry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tabId,
            level = level,
            message = message,
            sourceId = sourceId,
            lineNumber = lineNumber,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(entry)
        _consoleEntries.value = consoleBuffer.snapshot()
    }

    fun clearConsole() {
        consoleBuffer.clear()
        _consoleEntries.value = emptyList()
    }

    fun evaluateConsoleSnippet(webView: WebView?, snippet: String) {
        val clean = snippet.trim()
        if (clean.isEmpty()) return
        val tab = activeTab.value
        val cmdEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.LOG,
            message = "> $clean",
            sourceId = "console",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(cmdEntry)
        _consoleEntries.value = consoleBuffer.snapshot()

        if (webView == null || tab.isNewTab) {
            val errEntry = DeveloperModeTools.ConsoleEntry(
                id = consoleIdSeq.getAndIncrement(),
                tabId = tab.id,
                level = DeveloperModeTools.ConsoleLevel.ERROR,
                message = getString(R.string.dev_console_no_active_page),
                sourceId = "console",
                lineNumber = 1,
                timestampMs = System.currentTimeMillis()
            )
            consoleBuffer.add(errEntry)
            _consoleEntries.value = consoleBuffer.snapshot()
            return
        }

        // Wrap in try/catch inside JS so syntax or runtime errors are returned cleanly alongside console errors.
        val wrappedJs = """
            (function() {
                try {
                    var __r = eval(${org.json.JSONObject.quote(clean)});
                    if (__r === undefined) return "undefined";
                    if (__r === null) return "null";
                    if (typeof __r === "object") {
                        try { return JSON.stringify(__r, null, 2); } catch (_) { return String(__r); }
                    }
                    return String(__r);
                } catch (__e) {
                    return "__BANSIFY_JS_ERR__:" + (__e && __e.stack ? __e.stack : String(__e));
                }
            })();
        """.trimIndent()

        viewModelScope.launch {
            val raw = runCatching { PageTranslator.evaluateJs(webView, wrappedJs) }.getOrNull()
            val decoded = DeveloperModeTools.decodeJsEvalResult(raw)
            val isErr = decoded.startsWith("__BANSIFY_JS_ERR__:")
            val text = if (isErr) decoded.removePrefix("__BANSIFY_JS_ERR__:") else "< $decoded"
            val resultEntry = DeveloperModeTools.ConsoleEntry(
                id = consoleIdSeq.getAndIncrement(),
                tabId = tab.id,
                level = if (isErr) DeveloperModeTools.ConsoleLevel.ERROR else DeveloperModeTools.ConsoleLevel.LOG,
                message = text,
                sourceId = "eval",
                lineNumber = 1,
                timestampMs = System.currentTimeMillis()
            )
            consoleBuffer.add(resultEntry)
            _consoleEntries.value = consoleBuffer.snapshot()
        }
    }

    fun onDevErrorLogged(
        tabId: String,
        type: DeveloperModeTools.DevErrorType,
        url: String,
        code: String,
        description: String,
        isMainFrame: Boolean
    ) {
        val tabTitle = _tabs.value.firstOrNull { it.id == tabId }?.title.orEmpty()
        val fullDescription = if (type == DeveloperModeTools.DevErrorType.CRASH && tabTitle.isNotBlank()) {
            "$description ($tabTitle)"
        } else {
            description
        }
        val entry = DeveloperModeTools.DevErrorEntry(
            id = errorIdSeq.getAndIncrement(),
            tabId = tabId,
            type = type,
            url = url,
            code = code,
            description = fullDescription,
            isMainFrame = isMainFrame,
            timestampMs = System.currentTimeMillis()
        )
        errorBuffer.add(entry)
        _devErrorEntries.value = errorBuffer.snapshot()
    }

    fun clearDevErrors() {
        errorBuffer.clear()
        _devErrorEntries.value = emptyList()
    }

    /**
     * Applies a User-Agent preset or custom UA string to the active tab immediately,
     * without prompting to reload.
     */
    fun applyUserAgentToActiveTab(
        preset: UserAgentPreset,
        customUserAgent: String,
        onApplied: (BrowserTab) -> Unit
    ) {
        val tab = activeTab.value
        val trimmedCustom = customUserAgent.trim()
        if (preset == UserAgentPreset.CUSTOM && !UserAgentUtils.isValidCustomUserAgent(trimmedCustom)) {
            showSnackbar(getString(R.string.dev_ua_custom_invalid_error))
            return
        }
        val updated = tab.copy(
            userAgentPreset = preset,
            customUserAgent = if (preset == UserAgentPreset.CUSTOM) trimmedCustom else tab.customUserAgent
        )
        updateTab(tab.id) { updated }
        onApplied(updated)
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    private fun persistNormalTabs() {
        val current = _tabs.value
        viewModelScope.launch {
            repository.persistOpenTabs(current)
        }
    }

    // ---- Updates -------------------------------------------------------------

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { updatePrefs.setAutoCheck(enabled) }
    }

    fun setShowUpdatePopup(enabled: Boolean) {
        viewModelScope.launch { updatePrefs.setShowPopup(enabled) }
    }

    /** Runs on every app open: silent, and only surfaces something when action is possible. */
    fun checkForUpdatesOnLaunch() {
        viewModelScope.launch {
            val pending = updatePrefs.pendingApk()
            if (pending != null) {
                val (path, version) = pending
                val apk = java.io.File(path)
                if (apk.exists() && UpdateInstaller.verifySignature(getApplication(), apk)) {
                    _updateState.value = UpdateState.ReadyToInstall(version, path)
                    return@launch
                }
                updatePrefs.clearPendingApk()
            }
            if (autoCheckUpdates.value) checkForUpdates(silent = true)
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_updateState.value is UpdateState.Checking) return
        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            val current = appVersionName()
            UpdateChecker.latest(current)
                .onSuccess { release ->
                    _updateState.value = if (release == null) {
                        UpdateState.UpToDate(current)
                    } else {
                        BansifyFeedback.event(SoundEvent.UPDATE_AVAILABLE)
                        UpdateState.Available(release, UpdateInstaller.isInstalledFromPlay(getApplication()))
                    }
                }
                .onFailure {
                    _updateState.value = if (silent) UpdateState.Idle else UpdateState.Failed("Could not reach the release server")
                }
        }
    }

    fun downloadUpdate() {
        val available = _updateState.value as? UpdateState.Available ?: return
        viewModelScope.launch {
            _updateState.value = UpdateState.Downloading(0f)
            UpdateInstaller.download(getApplication(), available.release) { progress ->
                _updateState.value = UpdateState.Downloading(progress)
            }.onSuccess { apk ->
                if (!UpdateInstaller.verifySignature(getApplication(), apk)) {
                    apk.delete()
                    _updateState.value = UpdateState.Failed("The downloaded file failed its signature check")
                    return@onSuccess
                }
                if (UpdateInstaller.apkVersionCode(getApplication(), apk) <= installedVersionCode()) {
                    apk.delete()
                    _updateState.value = UpdateState.Failed("That build is not newer than the installed one")
                    return@onSuccess
                }
                updatePrefs.rememberPendingApk(apk.absolutePath, available.release.versionName)
                BansifyFeedback.event(SoundEvent.UPDATE_READY)
                _updateState.value = UpdateState.ReadyToInstall(available.release.versionName, apk.absolutePath)
            }.onFailure {
                _updateState.value = UpdateState.Failed("The download did not finish")
            }
        }
    }

    /** Opens the system installer, asking for unknown-source permission first when needed. */
    fun installPendingUpdate() {
        val ready = _updateState.value as? UpdateState.ReadyToInstall ?: return
        val apk = java.io.File(ready.apkPath)
        if (!apk.exists()) {
            _updateState.value = UpdateState.Failed("The downloaded file is gone, download it again")
            viewModelScope.launch { updatePrefs.clearPendingApk() }
            return
        }
        if (!UpdateInstaller.canInstallPackages(getApplication())) {
            val pkgUri = android.net.Uri.parse("package:" + getApplication<Application>().packageName)
            launchIntent(
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    pkgUri
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        launchIntent(UpdateInstaller.installIntent(getApplication(), apk))
    }

    fun openPlayListing() {
        val pkg = getApplication<Application>().packageName
        val market = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("market://details?id=$pkg")
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!launchIntent(market)) {
            launchIntent(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun launchIntent(intent: android.content.Intent): Boolean =
        runCatching { getApplication<Application>().startActivity(intent) }.isSuccess

    private fun appVersionName(): String = runCatching {
        getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0).versionName
    }.getOrNull().orEmpty().ifBlank { "1.0" }

    private fun installedVersionCode(): Long = runCatching {
        val info = getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }
    }.getOrDefault(0L)

}

/** A main-frame load failure shown over the page instead of a blank screen. */
data class PageError(
    val tabId: String,
    val url: String,
    val message: String,
    val isSslError: Boolean
)

/** A permission request waiting for the user's answer. */
data class PendingSitePermission(
    val tabId: String,
    val origin: String,
    val permission: SitePermission,
    val onResult: (Boolean) -> Unit
)

/** Safe Browsing flagged a page; the user decides whether to continue. */
data class SafeBrowsingWarning(
    val tabId: String,
    val url: String,
    val threatType: Int,
    val response: SafeBrowsingResponse
)
