package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.updater.ReleaseAnnouncement
import com.bansify.browser.updater.RemoteRelease
import com.bansify.browser.updater.UpdateChecker
import com.bansify.browser.updater.UpdateState
import kotlinx.coroutines.launch

// --- Release Announcements & Alerts Pagination ---

private const val RELEASES_PAGE_SIZE = 10

internal fun RemoteRelease.toReleaseAnnouncement(): ReleaseAnnouncement {
    val cleanTag = versionName.removePrefix("v").trim()
    val syntheticTitle = if (isPrerelease) {
        "Bansify Browser v$cleanTag (Beta)"
    } else {
        "Bansify Browser v$cleanTag"
    }
    val fallbackUrl = releasePageUrl.ifBlank {
        "https://github.com/Bansify/browser/releases/tag/v$cleanTag"
    }
    return ReleaseAnnouncement(
        tag = "v$cleanTag",
        title = syntheticTitle,
        body = releaseNotes.ifBlank { whatsChangedSummary },
        publishedAt = publishedAt,
        htmlUrl = fallbackUrl,
        isPrerelease = isPrerelease
    )
}

fun BrowserViewModel.loadBrowserAnnouncements(forceRefresh: Boolean = false) {
    if (_isLoadingAnnouncements.value) return
    if (!forceRefresh && _browserAnnouncements.value.isNotEmpty()) return
    viewModelScope.launch {
        _isLoadingAnnouncements.value = true
        _announcementsError.value = null
        UpdateChecker.releasesPage(page = 1, perPage = RELEASES_PAGE_SIZE, currentVersion = appVersionName())
            .onSuccess { pageResult ->
                val list = pageResult.releases
                val activeRel = activeUpdateRelease()
                val merged = if (activeRel != null) {
                    val cleanActive = activeRel.versionName.removePrefix("v").trim()
                    if (list.any { it.cleanTag.equals(cleanActive, ignoreCase = true) }) {
                        list
                    } else {
                        listOf(activeRel.toReleaseAnnouncement()) + list
                    }
                } else {
                    list
                }
                announcementsCurrentPage = pageResult.page
                _hasMoreAnnouncements.value = pageResult.hasMore
                _browserAnnouncements.value = merged
                _isLoadingAnnouncements.value = false
            }
            .onFailure { err ->
                _isLoadingAnnouncements.value = false
                if (_browserAnnouncements.value.isEmpty()) {
                    _announcementsError.value = err.message?.takeIf { it.isNotBlank() }
                        ?: "Could not load release notes right now."
                }
            }
    }
}

fun BrowserViewModel.loadMoreBrowserAnnouncements() {
    if (_isLoadingAnnouncements.value || _isLoadingMoreAnnouncements.value || !_hasMoreAnnouncements.value) return
    val nextPage = (announcementsCurrentPage + 1).coerceAtLeast(2)
    viewModelScope.launch {
        _isLoadingMoreAnnouncements.value = true
        UpdateChecker.releasesPage(page = nextPage, perPage = RELEASES_PAGE_SIZE, currentVersion = appVersionName())
            .onSuccess { pageResult ->
                val existingTags = _browserAnnouncements.value.map { it.cleanTag.lowercase() }.toHashSet()
                val fresh = pageResult.releases.filter { it.cleanTag.lowercase() !in existingTags }
                announcementsCurrentPage = pageResult.page
                _hasMoreAnnouncements.value = pageResult.hasMore
                if (fresh.isNotEmpty()) {
                    _browserAnnouncements.value = _browserAnnouncements.value + fresh
                }
                _isLoadingMoreAnnouncements.value = false
            }
            .onFailure { err ->
                _isLoadingMoreAnnouncements.value = false
                showSnackbar(
                    err.message?.takeIf { it.isNotBlank() } ?: "Could not load older releases."
                )
            }
    }
}

fun BrowserViewModel.markBrowserAlertsSeen() {
    val targetTag = when (val s = _updateState.value) {
        is UpdateState.Available -> s.release.versionName.removePrefix("v").trim()
        is UpdateState.ReadyToInstall -> s.version.removePrefix("v").trim()
        else -> _browserAnnouncements.value.firstOrNull()?.cleanTag
            ?: appVersionName().removePrefix("v").trim()
    }
    viewModelScope.launch {
        updatePrefs.markReleaseTagSeen(targetTag)
    }
}
