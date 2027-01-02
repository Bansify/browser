package com.bansify.browser.viewmodel

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.ReadingListEntity
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.WebAppManifestInfo
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// --- Reading List (Offline-Capable), Add to Home Screen & Multiple Browser Profiles ---

fun BrowserViewModel.addActiveTabToReadingList(extractedTitle: String, paragraphs: List<String>) {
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

fun BrowserViewModel.openReadingListItemOffline(item: ReadingListEntity) {
    viewModelScope.launch {
        if (!item.isRead) repository.setReadingListItemRead(item.id, true)
    }
    _overlay.value = BrowserOverlay.None
    val paragraphs = item.articleText.split("\n\n").map { it.trim() }.filter { it.isNotBlank() }
    if (paragraphs.isNotEmpty()) {
        _readingModeContent.value = ReadingModeContent(item.title, item.domain, item.url, paragraphs)
    } else {
        openUrlInActiveTab(item.url)
    }
}

fun BrowserViewModel.toggleReadingListItemRead(item: ReadingListEntity) {
    viewModelScope.launch { repository.setReadingListItemRead(item.id, !item.isRead) }
}

fun BrowserViewModel.deleteReadingListItem(id: Long) {
    viewModelScope.launch {
        repository.deleteReadingListItem(id)
        BansifyFeedback.event(SoundEvent.BOOKMARK_REMOVE)
        showSnackbar(getString(R.string.snackbar_removed_from_reading_list))
    }
}

private fun encodeThumbnailBase64(bitmap: Bitmap?): String {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return ""
    return runCatching {
        val scaled = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrDefault("")
}

fun BrowserViewModel.showAddToHomeScreenSheet(info: WebAppManifestInfo) {
    _pendingHomeScreenShortcut.value = info
}

fun BrowserViewModel.dismissAddToHomeScreenSheet() {
    _pendingHomeScreenShortcut.value = null
}

fun BrowserViewModel.setProfileSwitcherVisible(visible: Boolean) {
    _showProfileSwitcherSheet.value = visible
}

private fun BrowserViewModel.resetTabUiStateForProfileTransition(): BrowserTab {
    isInitialTabsRestored = false
    tabSerializedStates.clear()
    GeckoSessionRegistry.clearAllSerializedStates()
    val placeholder = BrowserTab(isDesktopSite = effectiveDefaultDesktopSite())
    _tabs.value = listOf(placeholder)
    _activeTabId.value = placeholder.id
    _pageError.value = null
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    _passwordFieldOrigins.value = emptyMap()
    _detectedVideos.value = emptyMap()
    return placeholder
}

private suspend fun BrowserViewModel.restoreTabsForProfile(
    profileId: String,
    transitionPlaceholder: BrowserTab?
) {
    val savedRows = runCatching { repository.loadSavedTabs(profileId) }.getOrDefault(emptyList())
    val restoredStateMap = savedRows.mapNotNull { entity ->
        entity.sessionStateJson?.takeIf { it.isNotBlank() }?.let { entity.tabId to it }
    }.toMap()
    if (restoredStateMap.isNotEmpty()) {
        tabSerializedStates.putAll(restoredStateMap)
        GeckoSessionRegistry.restoreSerializedStates(restoredStateMap)
    }
    val roomTabs = savedRows.map {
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
    val loadedTabs = roomTabs.ifEmpty {
        profileStore.loadTabsForProfile(profileId).ifEmpty {
            listOf(BrowserTab(isDesktopSite = effectiveDefaultDesktopSite()))
        }
    }
    transitionPlaceholder?.let { emitDestroyedTab(it.id) }
    _tabs.value = loadedTabs
    val nextActive = loadedTabs.maxByOrNull { it.lastAccessedAt } ?: loadedTabs.last()
    _activeTabId.value = nextActive.id
    if (!nextActive.isNewTab && nextActive.url.isNotBlank()) {
        emitLoadUrl(nextActive.id, nextActive.url)
    }
    runCatching { repository.ensureDefaultShortcuts(profileId) }
    runCatching { profileStore.saveTabsForProfile(profileId, loadedTabs) }
    runCatching { repository.persistOpenTabs(loadedTabs, profileId, restoredStateMap) }
    isInitialTabsRestored = true
}

fun BrowserViewModel.switchBrowserProfile(
    profileId: String,
    startSignInAfterSwitch: Boolean = false
) {
    val currentProfile = activeProfile.value
    if (currentProfile.id == profileId) {
        if (startSignInAfterSwitch) startBansifySignIn()
        return
    }
    persistTabsJob?.cancel()
    persistTabsJob = null
    profileSwitchJob?.cancel()

    val currentTabs = _tabs.value
    val outgoingValidIds = currentTabs.filter { !it.isIncognito }.map { it.id }.toSet()
    val outgoingStates = HashMap<String, String>().apply {
        putAll(tabSerializedStates.filterKeys { it in outgoingValidIds })
        putAll(GeckoSessionRegistry.exportSerializedSessionStates(outgoingValidIds))
    }
    profileStore.saveTabsForProfile(currentProfile.id, currentTabs)

    val knownUrlsForCookies = buildList {
        currentTabs.filter { !it.isIncognito && !it.isNewTab }.forEach { add(it.url) }
        bookmarks.value.forEach { add(it.url) }
        shortcuts.value.forEach { add(it.url) }
        history.value.take(60).forEach { add(it.url) }
    }

    currentTabs.forEach { tab -> emitDestroyedTab(tab.id) }
    val transitionPlaceholder = resetTabUiStateForProfileTransition()

    val target = profileStore.selectProfile(profileId)
    GeckoSessionRegistry.activeProfileId = target.id
    repository.setActiveProfile(target.id)
    addressStore.setActiveProfile(target.id)
    (accountProvider as? RealBansifyAccountProvider)?.setActiveProfile(target.id)

    profileSwitchJob = viewModelScope.launch {
        try {
            runCatching { repository.persistOpenTabs(currentTabs, currentProfile.id, outgoingStates) }
            profileStore.swapCookieJarToProfile(
                outgoingProfileId = currentProfile.id,
                targetProfileId = target.id,
                knownUrls = knownUrlsForCookies
            )
            restoreTabsForProfile(target.id, transitionPlaceholder)
            val displayName = profileAccounts.value[target.id]
                ?.takeIf { it.isSignedIn && it.displayName.isNotBlank() }
                ?.displayName
                ?: target.name
            showSnackbar("Switched to $displayName")
            if (startSignInAfterSwitch) startBansifySignIn()
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w("BrowserViewModel", "Failed switching profile", t)
            isInitialTabsRestored = true
        }
    }
}

fun BrowserViewModel.createAndSwitchBrowserProfile(
    name: String,
    badgeLabel: String = "",
    colorHex: Long,
    startSignInAfterCreate: Boolean = false
) {
    val created = profileStore.addProfile(name, badgeLabel, colorHex)
    switchBrowserProfile(created.id, startSignInAfterSwitch = startSignInAfterCreate)
}

fun BrowserViewModel.renameBrowserProfile(profileId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isBlank()) return
    profileStore.renameProfile(profileId, clean)
    showSnackbar("Profile renamed to $clean")
}

fun BrowserViewModel.deleteBrowserProfile(profileId: String) {
    val wasActive = activeProfile.value.id == profileId
    val outgoingTabs = _tabs.value
    val provider = accountProvider as? RealBansifyAccountProvider
    val transitionPlaceholder = if (wasActive) {
        persistTabsJob?.cancel()
        persistTabsJob = null
        profileSwitchJob?.cancel()
        outgoingTabs.forEach { tab -> emitDestroyedTab(tab.id) }
        resetTabUiStateForProfileTransition()
    } else {
        null
    }

    val fallback = profileStore.deleteProfile(profileId)
    appLockStore.removeProfile(profileId)
    if (wasActive) {
        GeckoSessionRegistry.activeProfileId = fallback.id
        repository.setActiveProfile(fallback.id)
        addressStore.setActiveProfile(fallback.id)
        provider?.setActiveProfile(fallback.id)
    }
    GeckoRuntimeProvider.clearDataForSessionContext(profileId)

    val job = viewModelScope.launch {
        try {
            runCatching { provider?.clearProfileAccount(profileId) }
            runCatching { repository.clearProfileData(profileId) }
            runCatching { addressStore.clearProfile(profileId) }
            runCatching { syncEngine.clearProfileSyncData(profileId) }
            if (wasActive) {
                profileStore.swapCookieJarToProfile(
                    outgoingProfileId = null,
                    targetProfileId = fallback.id,
                    knownUrls = emptyList()
                )
                restoreTabsForProfile(fallback.id, transitionPlaceholder)
            }
            showSnackbar("Profile removed")
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w("BrowserViewModel", "Failed deleting profile", t)
            if (wasActive) isInitialTabsRestored = true
        }
    }
    if (wasActive) profileSwitchJob = job
}
