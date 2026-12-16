package com.bansify.browser.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.SafeBrowsingResponse
import androidx.annotation.RequiresApi
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Navigation, Tab Operations, Tab Groups, Permissions, Safe Browsing & WebView Callbacks ---

fun BrowserViewModel.allowAdsForActiveTab() {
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

fun BrowserViewModel.disallowAds(host: String) {
    viewModelScope.launch { sitePermissionStore.disallowAds(host) }
}

fun BrowserViewModel.clearAdBlockAllowlist() {
    viewModelScope.launch { sitePermissionStore.clearAdBlockAllowlist() }
}

private fun isSecureBrowserUrl(url: String): Boolean {
    return url.startsWith("https://", ignoreCase = true) ||
        com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(url) ||
        UrlUtils.isExtensionUrl(url) ||
        url.startsWith("about:", ignoreCase = true)
}

fun BrowserViewModel.openUrlInActiveTab(rawInput: String) {
    val trimmed = rawInput.trim()
    val currentSettings = settings.value
    val tab = activeTab.value

    if (!tab.isIncognito &&
        currentSettings.saveSearchHistory &&
        trimmed.isNotEmpty() &&
        trimmed != BrowserTab.NEW_TAB_URL &&
        !com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(trimmed) &&
        !UrlUtils.isInternalBrowserUrl(trimmed) &&
        !trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true) &&
        !trimmed.contains('.')
    ) {
        _recentSearches.update { prev ->
            listOf(trimmed) + prev.filterNot { it.equals(trimmed, ignoreCase = true) }
        }
    }

    val resolved = if (com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(trimmed)) {
        com.bansify.browser.browser.GeckoEngineController.ABOUT_GECKO_URL
    } else {
        UrlUtils.resolveInputToUrl(
            rawInput = trimmed,
            searchEngine = currentSettings.searchEngine,
            httpsFirst = currentSettings.httpsFirstEnabled,
            customTemplate = currentSettings.customSearchTemplate
        )
    }
    val forceGeckoForExtension = com.bansify.browser.BuildConfig.HAS_GECKOVIEW &&
        UrlUtils.isExtensionUrl(resolved)
    updateTab(tab.id) {
        it.copy(
            url = resolved,
            title = when {
                resolved == BrowserTab.NEW_TAB_URL -> getString(R.string.new_tab)
                com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
                else -> UrlUtils.extractDisplayHost(resolved)
            },
            engineOverride = if (forceGeckoForExtension) {
                com.bansify.browser.data.BrowserEngine.GECKOVIEW
            } else {
                it.engineOverride
            },
            isSecure = isSecureBrowserUrl(resolved),
            isLoading = resolved != BrowserTab.NEW_TAB_URL,
            progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0,
            lastAccessedAt = System.currentTimeMillis()
        )
    }
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    if (_pageError.value?.tabId == tab.id) {
        _pageError.value = null
    }
    clearTranslationState(tab.id)
    if (resolved != BrowserTab.NEW_TAB_URL) {
        _loadUrlCommands.tryEmit(tab.id to resolved)
    }
    persistNormalTabs()
}

fun BrowserViewModel.setEngineOverrideForActiveTab(
    overrideEngine: com.bansify.browser.data.BrowserEngine?
): BrowserTab {
    val tab = activeTab.value
    val updated = tab.copy(engineOverride = overrideEngine)
    updateTab(tab.id) { updated }
    persistNormalTabs()
    return updated
}

/**
 * Seamlessly switches a tab between Android WebView and Mozilla GeckoView mid-navigation when a
 * clicked link or redirect matches a configured per-site engine rule (and the tab is not pinned
 * via [BrowserTab.engineOverride]).
 */
fun BrowserViewModel.handoffTabEngineIfRuleMatches(
    tabId: String,
    url: String,
    currentEngine: com.bansify.browser.data.BrowserEngine
): Boolean {
    if (!com.bansify.browser.BuildConfig.HAS_GECKOVIEW) return false
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return false
    if (tab.isIncognito || tab.engineOverride != null) return false
    val currentSettings = settings.value
    if (currentSettings.siteEngineRules.isEmpty()) return false
    val desiredEngine = currentSettings.resolveEngineForUrl(url)
    if (desiredEngine == currentEngine) return false
    if (desiredEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW &&
        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.status.value ==
        com.bansify.browser.browser.gecko.GeckoRuntimeProvider.RuntimeStatus.FAILED
    ) {
        return false
    }
    com.bansify.browser.browser.gecko.EngineCookieSyncBridge.armEngineSwitchGate(desiredEngine)
    updateTab(tabId) {
        it.copy(
            url = url,
            title = UrlUtils.extractDisplayHost(url),
            isSecure = url.startsWith("https://", ignoreCase = true),
            isLoading = true,
            progress = 15,
            lastAccessedAt = System.currentTimeMillis()
        )
    }
    persistNormalTabs()
    viewModelScope.launch {
        try {
            if (desiredEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                com.bansify.browser.browser.gecko.GeckoRuntimeProvider.get(getApplication(), currentSettings)
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncWebViewToGeckoAndAwait(
                    extraUrls = listOf(url),
                    timeoutMs = 1_400L
                )
            } else {
                com.bansify.browser.browser.gecko.EngineCookieSyncBridge.syncGeckoToWebViewAndAwait(
                    timeoutMs = 1_400L
                )
            }
        } finally {
            com.bansify.browser.browser.gecko.EngineCookieSyncBridge.releaseEngineSwitchGate(desiredEngine)
        }
        _loadUrlCommands.tryEmit(tabId to url)
    }
    return true
}

fun BrowserViewModel.navigateHome() {
    val currentSettings = settings.value
    val target = if (currentSettings.useCustomHomepage && currentSettings.customHomepageUrl.isNotBlank()) {
        currentSettings.customHomepageUrl
    } else {
        BrowserTab.NEW_TAB_URL
    }
    openUrlInActiveTab(target)
}

fun BrowserViewModel.onSitePermissionRequest(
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
                val request = PendingSitePermission(
                    tabId = tabId,
                    origin = origin,
                    permission = permission,
                    onResult = onResult
                )
                if (_pendingPermission.value == null) {
                    BansifyFeedback.event(SoundEvent.PROMPT)
                    _pendingPermission.value = request
                } else {
                    pendingPermissionQueue.addLast(request)
                }
            }
        }
    }
}

internal fun BrowserViewModel.advancePendingPermissionQueue() {
    if (_pendingPermission.value != null || pendingPermissionQueue.isEmpty()) return
    val next = pendingPermissionQueue.removeFirst()
    viewModelScope.launch {
        val tabStillOpen = _tabs.value.any { it.id == next.tabId }
        if (!tabStillOpen) {
            runCatching { next.onResult(false) }
            advancePendingPermissionQueue()
            return@launch
        }
        val remembered = sitePermissionStore.decisionFor(next.origin, next.permission)
        when {
            remembered == true -> {
                runCatching { next.onResult(true) }
                advancePendingPermissionQueue()
            }
            remembered == false -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            !settings.value.sitePermissionPromptsEnabled -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            _pendingPermission.value == null -> {
                BansifyFeedback.event(SoundEvent.PROMPT)
                _pendingPermission.value = next
            }
            else -> {
                pendingPermissionQueue.addFirst(next)
            }
        }
    }
}

fun BrowserViewModel.answerPendingPermission(grant: Boolean, remember: Boolean) {
    val pending = _pendingPermission.value ?: return
    _pendingPermission.value = null
    if (remember) {
        viewModelScope.launch {
            sitePermissionStore.remember(pending.origin, pending.permission, grant)
            runCatching { pending.onResult(grant) }
            advancePendingPermissionQueue()
        }
    } else {
        runCatching { pending.onResult(grant) }
        advancePendingPermissionQueue()
    }
}

fun BrowserViewModel.forgetSitePermission(origin: String) {
    viewModelScope.launch { sitePermissionStore.forget(origin) }
}

fun BrowserViewModel.forgetAllSitePermissions() {
    viewModelScope.launch { sitePermissionStore.forgetAll() }
}

fun BrowserViewModel.onSafeBrowsingHit(
    tabId: String,
    url: String,
    threatType: Int,
    response: SafeBrowsingResponse
) {
    BansifyFeedback.event(SoundEvent.PROMPT)
    _safeBrowsingWarning.value = SafeBrowsingWarning(tabId, url, threatType, response)
}

@RequiresApi(Build.VERSION_CODES.O_MR1)
private fun applySafeBrowsingResponse(
    response: SafeBrowsingResponse,
    proceed: Boolean,
    showInterstitial: Boolean
) {
    if (proceed) {
        response.proceed(showInterstitial)
    } else {
        response.backToSafety(showInterstitial)
    }
}

fun BrowserViewModel.resolveSafeBrowsing(proceed: Boolean) {
    val warning = _safeBrowsingWarning.value ?: return
    _safeBrowsingWarning.value = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        runCatching {
            applySafeBrowsingResponse(
                response = warning.response,
                proceed = proceed,
                showInterstitial = true
            )
        }
    } else {
        if (proceed) {
            _loadUrlCommands.tryEmit(warning.tabId to warning.url)
        } else if (warning.tabId == _activeTabId.value) {
            openUrlInActiveTab(BrowserTab.NEW_TAB_URL)
        }
    }
}

fun BrowserViewModel.adoptPopupTab(
    tabId: String,
    isIncognito: Boolean,
    initialUrl: String = "about:blank",
    openerTabId: String? = null,
    engineOverride: com.bansify.browser.data.BrowserEngine? = null,
    initialTitle: String? = null,
    selectTab: Boolean = true
) {
    if (_tabs.value.any { it.id == tabId }) {
        if (selectTab) {
            _activeTabId.value = tabId
            _overlay.value = BrowserOverlay.None
        }
        return
    }
    val resolvedUrl = initialUrl.trim().ifBlank { "about:blank" }
    val popupTab = BrowserTab(
        id = tabId,
        url = resolvedUrl,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolvedUrl != "about:blank" -> UrlUtils.extractDisplayHost(resolvedUrl)
            else -> "Loading..."
        },
        isIncognito = isIncognito,
        isDesktopSite = settings.value.defaultDesktopSite,
        engineOverride = engineOverride,
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolvedUrl) || resolvedUrl == "about:blank",
        isLoading = true,
        progress = 10
    )
    _tabs.update { it + popupTab }
    if (selectTab) {
        _activeTabId.value = tabId
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.closePopupTab(tabId: String) {
    if (_tabs.value.any { it.id == tabId }) {
        closeTab(tabId, allowUndo = false)
    }
}

fun BrowserViewModel.onPageError(tabId: String, url: String, message: String, isSslError: Boolean) {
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

fun BrowserViewModel.dismissPageError() {
    _pageError.value = null
}

fun BrowserViewModel.onRendererGone(tabId: String, didCrash: Boolean) {
    if (_pageError.value?.tabId == tabId) _pageError.value = null
    val targetTab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val isActive = _activeTabId.value == tabId
    updateTab(tabId) {
        it.copy(
            isLoading = isActive && !it.isNewTab,
            progress = if (isActive && !it.isNewTab) 15 else 0
        )
    }
    if (isActive && !targetTab.isNewTab) {
        _loadUrlCommands.tryEmit(targetTab.id to targetTab.url)
    }
    val now = System.currentTimeMillis()
    if (isActive || now - lastOomSnackbarMs > 2_500L) {
        lastOomSnackbarMs = now
        showSnackbar(
            message = if (didCrash) {
                getString(R.string.snackbar_tab_crashed)
            } else {
                getString(R.string.snackbar_tab_out_of_memory)
            }
        )
    }
}

fun BrowserViewModel.createNewTab(
    url: String = BrowserTab.NEW_TAB_URL,
    isIncognito: Boolean = false,
    engineOverride: com.bansify.browser.data.BrowserEngine? = null,
    initialTitle: String? = null,
    selectTab: Boolean = true,
    openerTabId: String? = null
) {
    val currentSettings = settings.value
    val resolved = when {
        url == BrowserTab.NEW_TAB_URL -> BrowserTab.NEW_TAB_URL
        com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(url) ->
            com.bansify.browser.browser.GeckoEngineController.ABOUT_GECKO_URL
        else -> UrlUtils.resolveInputToUrl(
            url,
            currentSettings.searchEngine,
            currentSettings.httpsFirstEnabled,
            currentSettings.customSearchTemplate
        )
    }
    val effectiveEngineOverride = when {
        engineOverride != null -> engineOverride
        com.bansify.browser.BuildConfig.HAS_GECKOVIEW && UrlUtils.isExtensionUrl(resolved) ->
            com.bansify.browser.data.BrowserEngine.GECKOVIEW
        else -> null
    }
    val newTab = BrowserTab(
        url = resolved,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolved == BrowserTab.NEW_TAB_URL ->
                if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab)
            com.bansify.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
            else -> UrlUtils.extractDisplayHost(resolved)
        },
        isIncognito = isIncognito,
        isDesktopSite = currentSettings.defaultDesktopSite,
        engineOverride = effectiveEngineOverride,
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolved),
        isLoading = resolved != BrowserTab.NEW_TAB_URL,
        progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0
    )
    _tabs.update { it + newTab }
    if (selectTab) {
        _activeTabId.value = newTab.id
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
    }
    BansifyFeedback.event(SoundEvent.TAB_OPEN, isIncognito = isIncognito)
    if (resolved != BrowserTab.NEW_TAB_URL) {
        _loadUrlCommands.tryEmit(newTab.id to resolved)
    }
    persistNormalTabs()
}

fun BrowserViewModel.createGeckoTab(
    url: String = BrowserTab.NEW_TAB_URL,
    isIncognito: Boolean = false,
    initialTitle: String? = null,
    showEngineNotice: Boolean = false,
    openerTabId: String? = null
) {
    if (!com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
        createNewTab(
            url = url,
            isIncognito = isIncognito,
            initialTitle = initialTitle,
            openerTabId = openerTabId
        )
        return
    }
    val alreadyUsingGecko = settings.value.browserEngine == com.bansify.browser.data.BrowserEngine.GECKOVIEW ||
        activeTab.value.effectiveEngine(settings.value) == com.bansify.browser.data.BrowserEngine.GECKOVIEW
    createNewTab(
        url = url,
        isIncognito = isIncognito,
        engineOverride = com.bansify.browser.data.BrowserEngine.GECKOVIEW,
        initialTitle = initialTitle,
        openerTabId = openerTabId
    )
    if (showEngineNotice && !alreadyUsingGecko && !UrlUtils.isExtensionUrl(url)) {
        showSnackbar("Firefox (GeckoView) engine active for this tab")
    }
}

fun BrowserViewModel.reorderTab(fromTabId: String, toTabId: String) {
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

fun BrowserViewModel.selectTab(tabId: String) {
    if (_tabs.value.any { it.id == tabId }) {
        val leaving = _activeTabId.value
        if (leaving != tabId) {
            val leavingTab = _tabs.value.firstOrNull { it.id == leaving }
            if (leavingTab != null && !leavingTab.isNewTab) {
                if (leavingTab.effectiveEngine(settings.value) == com.bansify.browser.data.BrowserEngine.GECKOVIEW) {
                    com.bansify.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(leaving) { bmp ->
                        onThumbnailCaptured(leaving, bmp)
                    }
                } else {
                    WebViewPool.active?.captureThumbnail(leaving)
                }
            }
        }
        _activeTabId.value = tabId
        updateTab(tabId) { it.copy(lastAccessedAt = System.currentTimeMillis()) }
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
        persistNormalTabs()
    }
}

/**
 * Enforces [com.bansify.browser.data.BrowserSettings.autoCloseTabsDays] by closing inactive
 * background normal tabs older than the configured day threshold (never closing the active tab,
 * incognito tabs, or blank new tabs).
 */
fun BrowserViewModel.pruneInactiveTabsIfEnabled() {
    val days = settings.value.autoCloseTabsDays
    if (days <= 0) return
    val cutoff = System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
    val activeId = _activeTabId.value
    val currentTabs = _tabs.value
    val stale = currentTabs.filter { tab ->
        !tab.isIncognito &&
            !tab.isNewTab &&
            tab.id != activeId &&
            tab.lastAccessedAt in 1L until cutoff
    }
    if (stale.isEmpty()) return
    val staleIds = stale.map { it.id }.toSet()
    stale.forEach { tab ->
        _recentlyClosedTabs.update { list ->
            listOf(ClosedTab(title = tab.title, url = tab.url)) + list
        }
        cleanupClosedTabState(tab.id, isIncognito = false)
    }
    val remaining = currentTabs.filterNot { it.id in staleIds }
    _tabs.value = remaining.ifEmpty {
        listOf(BrowserTab(isIncognito = false, isDesktopSite = settings.value.defaultDesktopSite))
    }
    if (_tabs.value.none { it.id == _activeTabId.value }) {
        _activeTabId.value = _tabs.value.last().id
    }
    persistNormalTabs()
    showSnackbar("Auto-closed ${stale.size} inactive tab${if (stale.size == 1) "" else "s"}")
}

fun BrowserViewModel.switchAdjacentTab(direction: Int) {
    val current = activeTab.value
    val sameModeTabs = _tabs.value.filter { it.isIncognito == current.isIncognito }
    if (sameModeTabs.size <= 1) return
    val currentIndex = sameModeTabs.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
    val nextIndex = (currentIndex + direction + sameModeTabs.size) % sameModeTabs.size
    val target = sameModeTabs[nextIndex]
    if (target.id != current.id) {
        BansifyFeedback.selection()
        selectTab(target.id)
    }
}

internal fun BrowserViewModel.cleanupClosedTabState(tabId: String, isIncognito: Boolean) {
    clearTranslationState(tabId)
    _passwordFieldOrigins.update { it - tabId }
    _detectedVideos.update { it - tabId }
    if (_activeNativeVideoPlayer.value?.tabId == tabId) {
        _activeNativeVideoPlayer.value = null
    }
    if (_pageError.value?.tabId == tabId) {
        _pageError.value = null
    }
    if (pendingPermissionQueue.isNotEmpty()) {
        val iter = pendingPermissionQueue.iterator()
        while (iter.hasNext()) {
            val queued = iter.next()
            if (queued.tabId == tabId) {
                iter.remove()
                runCatching { queued.onResult(false) }
            }
        }
    }
    _pendingPermission.value?.let { pending ->
        if (pending.tabId == tabId) {
            _pendingPermission.value = null
            runCatching { pending.onResult(false) }
            advancePendingPermissionQueue()
        }
    }
    _safeBrowsingWarning.value?.let { warning ->
        if (warning.tabId == tabId) {
            _safeBrowsingWarning.value = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    applySafeBrowsingResponse(
                        response = warning.response,
                        proceed = false,
                        showInterstitial = false
                    )
                }
            }
        }
    }
    if (!isIncognito) {
        viewModelScope.launch(Dispatchers.IO) { thumbnails.delete(tabId) }
    }
    _destroyedTabIds.tryEmit(tabId)
}

fun BrowserViewModel.closeTab(tabId: String, allowUndo: Boolean = true) {
    val currentList = _tabs.value
    val target = currentList.firstOrNull { it.id == tabId } ?: return
    val remaining = currentList.filterNot { it.id == tabId }

    if (!target.isIncognito && !target.isNewTab) {
        _recentlyClosedTabs.update { list ->
            listOf(ClosedTab(title = target.title, url = target.url)) + list
        }
    }

    cleanupClosedTabState(tabId, target.isIncognito)

    if (remaining.isEmpty()) {
        val replacement = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(replacement)
        _activeTabId.value = replacement.id
    } else {
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            val opener = target.openerTabId?.let { openerId ->
                remaining.firstOrNull { it.id == openerId }
            }
            val sameMode = remaining.lastOrNull { it.isIncognito == target.isIncognito }
            _activeTabId.value = (opener ?: sameMode ?: remaining.last()).id
        }
    }

    if (allowUndo && !target.isNewTab && !target.isIncognito) {
        showSnackbar(
            message = getString(R.string.snackbar_closed_tab_fmt, target.title.take(28)),
            actionLabel = getString(R.string.undo),
            onAction = {
                val restoredTab = target.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    thumbnail = null,
                    isLoading = true,
                    progress = 10,
                    lastAccessedAt = System.currentTimeMillis()
                )
                _tabs.update { it + restoredTab }
                _activeTabId.value = restoredTab.id
                _loadUrlCommands.tryEmit(restoredTab.id to restoredTab.url)
                persistNormalTabs()
            }
        )
    }
    BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = target.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeAllTabs(incognitoOnly: Boolean) {
    val currentList = _tabs.value
    val toClose = currentList.filter { it.isIncognito == incognitoOnly }
    if (toClose.isNotEmpty()) {
        BansifyFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = incognitoOnly)
    }
    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list ->
                listOf(ClosedTab(title = tab.title, url = tab.url)) + list
            }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }

    val remaining = currentList.filter { it.isIncognito != incognitoOnly }
    if (remaining.isEmpty()) {
        val fresh = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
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

fun BrowserViewModel.toggleDesktopSiteForActiveTab(): Boolean {
    val tab = activeTab.value
    val newValue = !tab.isDesktopSite
    updateTab(tab.id) {
        it.copy(
            isDesktopSite = newValue,
            userAgentPreset = UserAgentPreset.DEFAULT
        )
    }
    persistNormalTabs()
    return newValue
}

fun BrowserViewModel.onWebPageStarted(tabId: String, url: String) {
    val trimmedUrl = url.trim()
    clearTranslationState(tabId)
    _detectedVideos.update { it - tabId }
    if (_pageError.value?.tabId == tabId) {
        _pageError.value = null
    }
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = nextUrl,
            isSecure = isSecureBrowserUrl(nextUrl),
            isLoading = true,
            progress = 15
        )
    }
}

fun BrowserViewModel.onWebPageFinished(
    tabId: String,
    url: String,
    title: String,
    canGoBack: Boolean,
    canGoForward: Boolean
) {
    val trimmedUrl = url.trim()
    val isTransientBlank = trimmedUrl.isBlank() ||
        trimmedUrl.equals("about:blank", ignoreCase = true) ||
        trimmedUrl == BrowserTab.NEW_TAB_URL
    val tab = _tabs.value.firstOrNull { it.id == tabId }
    updateTab(tabId) { current ->
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        val nextTitle = when {
            !isTransientBlank && title.isNotBlank() && !title.equals("about:blank", ignoreCase = true) -> title
            !isTransientBlank && UrlUtils.isExtensionUrl(nextUrl) && current.title.isNotBlank() && current.title != "Extension" ->
                current.title
            !isTransientBlank -> UrlUtils.extractDisplayHost(nextUrl)
            else -> current.title
        }
        current.copy(
            url = nextUrl,
            title = nextTitle,
            isSecure = isSecureBrowserUrl(nextUrl),
            isLoading = false,
            progress = 100,
            canGoBack = canGoBack,
            canGoForward = canGoForward
        )
    }
    if (!isTransientBlank && tab != null) {
        BansifyFeedback.event(SoundEvent.PAGE_LOADED, isIncognito = tab.isIncognito)
    }
    val shouldRecordHistory = !isTransientBlank &&
        !com.bansify.browser.browser.ExitDataCleaner.isExiting &&
        tab != null &&
        !tab.isIncognito &&
        settings.value.saveBrowsingHistory &&
        !UrlUtils.isInternalBrowserUrl(trimmedUrl) &&
        !trimmedUrl.startsWith("data:", ignoreCase = true)
    if (shouldRecordHistory) {
        viewModelScope.launch {
            if (com.bansify.browser.browser.ExitDataCleaner.isExiting) return@launch
            repository.recordHistory(title, trimmedUrl)
        }
    }
    if (!isTransientBlank && tab != null && !tab.isIncognito) {
        persistNormalTabs()
    }
}

fun BrowserViewModel.onWebProgressChanged(tabId: String, progress: Int) {
    updateTab(tabId) {
        it.copy(
            progress = progress,
            isLoading = progress in 1..99
        )
    }
}

fun BrowserViewModel.onWebTitleReceived(tabId: String, title: String) {
    updateTab(tabId) { it.copy(title = title) }
}

fun BrowserViewModel.onWebFaviconReceived(tabId: String, icon: Bitmap?) {
    if (icon != null) {
        updateTab(tabId) { it.copy(favicon = icon) }
    }
}

internal const val MAX_IN_MEMORY_THUMBNAILS = 8

fun BrowserViewModel.onThumbnailCaptured(tabId: String, bitmap: Bitmap) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val activeId = _activeTabId.value
    _tabs.update { list ->
        val updated = list.map { if (it.id == tabId) it.copy(thumbnail = bitmap) else it }
        val keepIds = updated
            .filter { it.thumbnail != null }
            .sortedByDescending {
                when (it.id) {
                    tabId, activeId -> Long.MAX_VALUE
                    else -> it.lastAccessedAt
                }
            }
            .take(MAX_IN_MEMORY_THUMBNAILS)
            .map { it.id }
            .toSet()
        updated.map { item ->
            if (item.thumbnail != null && item.id !in keepIds) {
                item.copy(thumbnail = null)
            } else {
                item
            }
        }
    }
    if (!tab.isIncognito) {
        viewModelScope.launch(Dispatchers.IO) { thumbnails.save(tabId, bitmap) }
    }
}

fun BrowserViewModel.onGeckoLocationChanged(
    tabId: String,
    url: String,
    canGoBack: Boolean,
    canGoForward: Boolean
) {
    val trimmedUrl = url.trim()
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val updatedUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = updatedUrl,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            isSecure = isSecureBrowserUrl(updatedUrl)
        )
    }
}

fun BrowserViewModel.onGeckoSecurityChanged(tabId: String, isSecure: Boolean) {
    updateTab(tabId) { it.copy(isSecure = isSecure) }
}
