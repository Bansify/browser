package com.bansify.browser.viewmodel

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.bansify.browser.data.InAppDocumentItem
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.SitePermission
import com.bansify.browser.ui.components.DetectedWebVideo
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

/** A download awaiting user filename confirmation when "Ask where to save" is enabled. */
data class PendingDownloadConfirmRequest(
    val suggestedFileName: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long,
    val onConfirm: (String) -> Unit,
    val onCancel: () -> Unit
)

fun BrowserViewModel.saveAddress(address: SavedAddress) {
    addressStore.saveAddress(address)
    val accountId = accountState.value.userId
    val profileId = activeProfile.value.id
    viewModelScope.launch {
        syncEngine.clearPendingAutofillDeletion(address.id, accountId, profileId)
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
    showSnackbar("Saved address")
}

fun BrowserViewModel.deleteAddress(id: String) {
    addressStore.deleteAddress(id)
    val accountId = accountState.value.userId
    val profileId = activeProfile.value.id
    viewModelScope.launch {
        syncEngine.recordAutofillDeleted(id, accountId, profileId)
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
    showSnackbar("Address removed")
}

fun BrowserViewModel.requestDownloadConfirmation(request: PendingDownloadConfirmRequest) {
    _pendingDownloadConfirm.value?.let { prev -> runCatching { prev.onCancel() } }
    _pendingDownloadConfirm.value = request
}

fun BrowserViewModel.confirmPendingDownload(finalFileName: String) {
    val pending = _pendingDownloadConfirm.value ?: return
    _pendingDownloadConfirm.value = null
    runCatching { pending.onConfirm(finalFileName) }
}

fun BrowserViewModel.cancelPendingDownload() {
    val pending = _pendingDownloadConfirm.value ?: return
    _pendingDownloadConfirm.value = null
    runCatching { pending.onCancel() }
}

fun BrowserViewModel.setExtensionsToolbarSheetVisible(visible: Boolean) {
    _showExtensionsToolbarSheet.value = visible
}

fun BrowserViewModel.openInAppDocument(doc: InAppDocumentItem) {
    _activeInAppDocument.value = doc
}

fun BrowserViewModel.closeInAppDocument() {
    _activeInAppDocument.value = null
}

fun BrowserViewModel.setStandaloneWebAppMode(enabled: Boolean) {
    _isStandaloneWebAppMode.value = enabled
}

fun BrowserViewModel.onWebVideoDetected(tabId: String, videoUrl: String, title: String) {
    val cleanUrl = videoUrl.trim()
    if (cleanUrl.isBlank()) return
    val tabTitle = title.ifBlank { _tabs.value.firstOrNull { it.id == tabId }?.title.orEmpty() }
    _detectedVideos.update { current ->
        current + (tabId to DetectedWebVideo(tabId, cleanUrl, tabTitle))
    }
}

fun BrowserViewModel.dismissDetectedVideoForTab(tabId: String) {
    _detectedVideos.update { it - tabId }
}

fun BrowserViewModel.openNativeVideoPlayer(video: DetectedWebVideo) {
    _activeNativeVideoPlayer.value = video
}

fun BrowserViewModel.closeNativeVideoPlayer() {
    _activeNativeVideoPlayer.value = null
}

fun BrowserViewModel.requestOsNotificationPermission(onResult: (Boolean) -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        onResult(true)
        return
    }
    val granted = ContextCompat.checkSelfPermission(
        getApplication(),
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) {
        onResult(true)
    } else {
        _osNotificationPermissionRequests.trySend(onResult)
    }
}
