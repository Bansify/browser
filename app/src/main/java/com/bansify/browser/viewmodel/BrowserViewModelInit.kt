package com.bansify.browser.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.viewModelScope
import com.bansify.browser.BuildConfig
import com.bansify.browser.browser.BansifyCrashGuardian
import com.bansify.browser.browser.ExitDataCleaner
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.SitePermission
import com.bansify.browser.feedback.BansifyFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun BrowserViewModel.initializeBrowserViewModel(application: Application) {
    runCatching { BansifyCrashGuardian.install(application) }
    runCatching { BansifyFeedback.init(application) }
    runCatching {
        WebNotificationManager.init(application, settings.value)
    }
    runCatching {
        syncPerformanceConfigToEngine(performanceConfig.value)
    }
    GeckoSessionRegistry.onMemoryTrimCallback = { level ->
        when {
            level == GeckoSessionRegistry.TRIM_THRESHOLD_RUNNING_CRITICAL ||
                level >= GeckoSessionRegistry.TRIM_THRESHOLD_BACKGROUND ||
                isEffectiveLiteModeActive() -> serviceSessionPool.clearAll()
            level >= GeckoSessionRegistry.TRIM_THRESHOLD_RUNNING_LOW -> serviceSessionPool.trimTo(1)
        }
    }
    runCatching {
        if (BuildConfig.SELF_UPDATE_ENABLED) {
            shizukuInstaller.registerLifecycleListeners(
                onStatusChanged = { refreshShizukuStatus() },
                onPermissionResult = { granted ->
                    refreshShizukuStatus()
                    if (pendingShizukuInstallAfterPermission) {
                        pendingShizukuInstallAfterPermission = false
                        if (granted) {
                            installPendingUpdate()
                        } else {
                            showSnackbar("Shizuku permission denied. Switch update method or allow in Shizuku.")
                        }
                    }
                }
            )
            refreshShizukuStatus()
        }
    }
    repository.setActiveProfile(activeProfile.value.id)
    addressStore.setActiveProfile(activeProfile.value.id)
    GeckoSessionRegistry.activeProfileId = activeProfile.value.id
    (accountProvider as? RealBansifyAccountProvider)?.setActiveProfile(activeProfile.value.id)
    viewModelScope.launch {
        settings.collect { currentSettings ->
            WebNotificationManager.updateSettings(currentSettings)
        }
    }
    viewModelScope.launch {
        sitePermissionDecisions.collect { decisions ->
            val blocked = decisions
                .filter { it.permission == SitePermission.NOTIFICATIONS && !it.granted }
                .map { it.origin }
                .toSet()
            WebNotificationManager.updateBlockedHosts(blocked)
        }
    }
    viewModelScope.launch {
        profileAccounts.collect { accountMap ->
            accountMap.forEach { (profileId, acc) ->
                if (acc.isSignedIn && acc.displayName.isNotBlank()) {
                    profileStore.syncAccountNameToProfile(profileId, acc.displayName)
                }
            }
        }
    }
    watchDownloads()
    viewModelScope.launch(BansifyCrashGuardian.coroutineExceptionHandler("VM_INIT")) {
        runCatching { repository.ensureDefaultShortcuts(activeProfile.value.id) }
            .onFailure { BansifyCrashGuardian.recordNonFatal("SEED_SHORTCUTS", it, application) }

        val safeBootActive = BansifyCrashGuardian.consumeSafeRecoveryBootFlag()
        val wipeSavedTabsAfterCrash = BansifyCrashGuardian.consumeSafeModeWipeTabsFlag(application)
        if (safeBootActive || wipeSavedTabsAfterCrash) {
            BrowserProfileStore.clearAllSavedTabsSync(application)
            runCatching { database.browserDao().clearAllSavedTabsEveryProfile() }
                .onFailure { BansifyCrashGuardian.recordNonFatal("SAFE_MODE_WIPE_TABS", it, application) }
        }
        if (safeBootActive) {
            isInitialTabsRestored = true
            showSnackbar("Safe Recovery Mode: started with a clean tab after previous crash")
            return@launch
        }

        // Ensure any pending Clear Data on Exit cleanup finishes before restoring saved tabs.
        runCatching {
            ExitDataCleaner.runStartupRecoveryCleanupIfNeeded(application)
        }

        val saved = runCatching { repository.loadSavedTabs(activeProfile.value.id) }
            .onFailure { BansifyCrashGuardian.recordNonFatal("LOAD_SAVED_TABS", it, application) }
            .getOrDefault(emptyList())

        val restoredStateMap = saved.mapNotNull { entity ->
            entity.sessionStateJson?.takeIf { it.isNotBlank() }?.let { entity.tabId to it }
        }.toMap()
        if (restoredStateMap.isNotEmpty()) {
            tabSerializedStates.putAll(restoredStateMap)
            GeckoSessionRegistry.restoreSerializedStates(restoredStateMap)
        }

        val restoredFromRoom = saved.map {
            BrowserTab(
                id = it.tabId,
                url = it.url,
                title = it.title,
                isIncognito = false,
                isPinned = it.isPinned,
                isDesktopSite = it.isDesktopSite,
                groupName = it.groupName,
                groupColor = it.groupColor,
                isSecure = it.url.startsWith("https://", ignoreCase = true),
                lastAccessedAt = it.lastAccessedAt
            )
        }

        val restored = if (restoredFromRoom.isNotEmpty()) {
            restoredFromRoom
        } else {
            runCatching {
                profileStore.loadTabsForProfile(activeProfile.value.id)
                    .filter { !it.isIncognito }
            }.getOrDefault(emptyList())
        }

        if (restored.isNotEmpty()) {
            val restoredIds = restored.map { it.id }.toSet()
            val startupExtraTabs = _tabs.value.filter { tab ->
                tab.id !in restoredIds && (!tab.isNewTab || tab.isIncognito)
            }
            val merged = restored + startupExtraTabs
            _tabs.value = merged
            _activeTabId.value = startupExtraTabs.lastOrNull()?.id
                ?: restored.maxByOrNull { it.lastAccessedAt }?.id
                ?: restored.last().id
            isInitialTabsRestored = true
            pruneInactiveTabsIfEnabled()
            persistNormalTabs()
            launch(Dispatchers.IO) {
                val activeId = _activeTabId.value
                val recentTabs = merged
                    .filter { !it.isNewTab && !it.isIncognito }
                    .sortedByDescending { if (it.id == activeId) Long.MAX_VALUE else it.lastAccessedAt }
                    .take(24)
                val thumbMap = recentTabs.mapNotNull { tab ->
                    val bmp = runCatching { thumbnails.loadWithFallback(tab.id, tab.url) }.getOrNull()
                    if (bmp != null) tab.id to bmp else null
                }.toMap()
                if (thumbMap.isNotEmpty()) {
                    _tabs.update { current ->
                        current.map { tab ->
                            val bmp = thumbMap[tab.id]
                            if (bmp != null && tab.thumbnail == null) tab.copy(thumbnail = bmp) else tab
                        }
                    }
                }
                runCatching { thumbnails.prune(merged.map { it.id }.toSet()) }
            }
        } else {
            isInitialTabsRestored = true
        }
    }
}

fun BrowserViewModel.lockIncognitoTabsIfEnabled() {
    if (settings.value.lockIncognitoOnLeave && _tabs.value.any { it.isIncognito }) {
        _isIncognitoLocked.value = true
    }
}

fun BrowserViewModel.unlockIncognitoTabs() {
    _isIncognitoLocked.value = false
}

fun BrowserViewModel.switchToNormalTabFromIncognitoLock() {
    val normalTab = _tabs.value.lastOrNull { !it.isIncognito }
    if (normalTab != null) {
        _activeTabId.value = normalTab.id
        _overlay.value = BrowserOverlay.None
    } else {
        val fresh = BrowserTab(
            isIncognito = false,
            isDesktopSite = effectiveDefaultDesktopSite()
        )
        _tabs.update { it + fresh }
        _activeTabId.value = fresh.id
        _overlay.value = BrowserOverlay.None
        persistNormalTabs()
    }
}

internal fun BrowserViewModel.onSessionStatePersisted(tabId: String, serializedState: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId }
    if (tab != null && tab.isIncognito) return
    if (serializedState.isBlank()) return
    tabSerializedStates[tabId] = serializedState
    persistNormalTabs()
}

internal fun BrowserViewModel.persistNormalTabs() {
    if (!isInitialTabsRestored || ExitDataCleaner.isExiting) return
    persistTabsJob?.cancel()
    persistTabsJob = viewModelScope.launch(Dispatchers.IO) {
        if (ExitDataCleaner.isExiting) return@launch
        val current = _tabs.value
        val profileId = activeProfile.value.id
        val validIds = current.filter { !it.isIncognito }.map { it.id }.toSet()
        tabSerializedStates.keys.retainAll(validIds)
        val liveExported = GeckoSessionRegistry
            .exportSerializedSessionStates(validIds)
        val combinedStates = HashMap<String, String>(tabSerializedStates.size + liveExported.size).apply {
            putAll(tabSerializedStates)
            putAll(liveExported)
        }
        tabSerializedStates.putAll(combinedStates)
        runCatching { profileStore.saveTabsForProfile(profileId, current) }
        runCatching { repository.persistOpenTabs(current, profileId, combinedStates) }
    }
}

internal fun BrowserViewModel.cleanupOnCleared() {
    val cb = connectivityNetworkCallback
    if (cb != null) {
        connectivityNetworkCallback = null
        connectivityCallbackRegistered = false
        runCatching {
            val cm = getApplication<Application>()
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        }
    }
    _pendingPermission.value?.let { pending ->
        _pendingPermission.value = null
        runCatching { pending.onResult(false) }
    }
    while (pendingPermissionQueue.isNotEmpty()) {
        val queued = pendingPermissionQueue.removeFirst()
        runCatching { queued.onResult(false) }
    }
    _pendingExternalAppPrompt.value = null
    pendingExternalAppQueue.clear()
    GeckoSessionRegistry.onMemoryTrimCallback = null
    runCatching { shizukuInstaller.unregisterListeners() }
    runCatching { serviceSessionPool.clearAll() }
    runCatching { pauseUsageTracking() }
    shizukuInstallJob?.cancel()
    autoSyncJob?.cancel()
    persistTabsJob?.cancel()
    profileSwitchJob?.cancel()
}
