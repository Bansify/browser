package com.bansify.browser.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.lifecycle.viewModelScope
import com.bansify.browser.BuildConfig
import com.bansify.browser.browser.WebNotificationManager
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.updater.RemoteRelease
import com.bansify.browser.updater.UpdateChecker
import com.bansify.browser.updater.UpdateInstaller
import com.bansify.browser.updater.UpdateState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- App Updates: check, download, install, skip/remind, connectivity retry ---

fun BrowserViewModel.setAutoCheckUpdates(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setAutoCheck(enabled) }
}

fun BrowserViewModel.setShowUpdatePopup(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setShowPopup(enabled) }
}

fun BrowserViewModel.setIncludeBetaUpdates(enabled: Boolean) {
    viewModelScope.launch {
        updatePrefs.setIncludeBetaUpdates(enabled)
        val currentState = _updateState.value
        val currentRelease = activeUpdateRelease()
        if (!enabled) {
            val cached = updatePrefs.readMeta().cachedRelease
            if (cached?.isPrerelease == true) {
                updatePrefs.clearCachedUpdateInfo()
            }
            if (currentRelease?.isPrerelease == true && currentState !is UpdateState.Downloading) {
                _showUpdateSheet.value = false
                _updateState.value = UpdateState.Idle
                checkForUpdates(silent = true)
            }
        } else if (currentState !is UpdateState.Downloading && currentState !is UpdateState.Checking) {
            checkForUpdates(silent = true)
        }
    }
}

fun BrowserViewModel.openUpdateSheet() {
    _showUpdateSheet.value = true
}

fun BrowserViewModel.dismissUpdateSheet() {
    _showUpdateSheet.value = false
}

fun BrowserViewModel.activeUpdateRelease(): RemoteRelease? = when (val s = _updateState.value) {
    is UpdateState.Available -> s.release
    is UpdateState.Downloading -> s.release
    is UpdateState.ReadyToInstall -> s.release
    is UpdateState.Failed -> s.release
    else -> null
}

fun BrowserViewModel.checkForUpdatesOnLaunch() {
    registerConnectivityUpdateRetryIfNeeded()
    viewModelScope.launch {
        val currentName = appVersionName()
        val currentCode = installedVersionCode().toInt()
        val now = System.currentTimeMillis()
        lastForegroundUpdateCheckMs = now
        updatePrefs.recordFirstInstallIfNeeded(now)

        val pendingRec = updatePrefs.pendingApkRecord()
        if (pendingRec != null) {
            val apk = File(pendingRec.path)
            val archiveCode = if (apk.exists()) UpdateInstaller.apkVersionCode(getApplication(), apk) else 0L
            val archiveName = if (apk.exists()) UpdateInstaller.apkVersionName(getApplication(), apk) else ""
            val isStillNewer = apk.exists() && (
                UpdateChecker.compareVersions(pendingRec.versionName, currentName) > 0 ||
                    (archiveName.isNotBlank() && UpdateChecker.compareVersions(archiveName, currentName) > 0) ||
                    archiveCode > currentCode
                )
            if (isStillNewer && UpdateInstaller.verifySignature(getApplication(), apk)) {
                _updateState.value = UpdateState.ReadyToInstall(
                    version = pendingRec.versionName,
                    apkPath = pendingRec.path,
                    release = pendingRec.release
                )
                if (showUpdatePopup.value) _showUpdateSheet.value = true
                return@launch
            } else {
                runCatching { if (apk.exists()) apk.delete() }
                updatePrefs.clearPendingApk()
            }
        }

        val meta = updatePrefs.readMeta()
        val cached = meta.cachedRelease
        val betaEnabled = meta.includeBetaUpdates
        if (cached != null && ((!betaEnabled && cached.isPrerelease) || !isReleaseNewerThanInstalled(cached, currentName, currentCode))) {
            updatePrefs.clearCachedUpdateInfo()
        }
        if (!autoCheckUpdates.value) return@launch

        if (!isNetworkAvailable()) {
            val validCached = cached?.takeIf {
                (betaEnabled || !it.isPrerelease) && isReleaseNewerThanInstalled(it, currentName, currentCode)
            }
            if (validCached != null) {
                _updateState.value = UpdateState.Available(
                    release = validCached,
                    fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication()),
                    isOfflineCached = true
                )
                if (showUpdatePopup.value) _showUpdateSheet.value = true
            }
            return@launch
        }

        loadBrowserAnnouncements(forceRefresh = false)
        checkForUpdates(silent = true)
    }
}

fun BrowserViewModel.onActivityResumed() {
    runCatching { pruneInactiveTabsIfEnabled() }
    val app = getApplication<Application>()
    if (pendingInstallAfterPermissionGrant && _updateState.value is UpdateState.ReadyToInstall) {
        if (UpdateInstaller.canInstallPackages(app)) {
            pendingInstallAfterPermissionGrant = false
            installPendingUpdate()
            return
        }
    }
    val now = System.currentTimeMillis()
    if (now - lastForegroundUpdateCheckMs > 4_000L) {
        when (_updateState.value) {
            is UpdateState.Available, is UpdateState.ReadyToInstall -> {
                lastForegroundUpdateCheckMs = now
                if (showUpdatePopup.value) _showUpdateSheet.value = true
            }
            else -> checkForUpdatesOnLaunch()
        }
    }
    runCatching { scheduleAutoSync(debounceMs = 2_000L, minIntervalMs = 5 * 60_000L) }
}

fun BrowserViewModel.checkForUpdates(silent: Boolean = false) {
    if (_updateState.value is UpdateState.Checking || _updateState.value is UpdateState.Downloading) return
    if (!updateCheckMutex.tryLock()) return
    viewModelScope.launch {
        try {
            _updateState.value = UpdateState.Checking
            val currentName = appVersionName()
            val currentCode = installedVersionCode().toInt()
            val now = System.currentTimeMillis()
            val meta = updatePrefs.readMeta()
            val betaEnabled = meta.includeBetaUpdates

            UpdateChecker.latest(
                currentVersion = currentName,
                currentVersionCode = currentCode,
                isDebugBuild = BuildConfig.DEBUG,
                includeBetaUpdates = betaEnabled
            ).onSuccess { release ->
                updatePrefs.recordCheckResult(release, now)
                if (release == null) {
                    _updateState.value = UpdateState.UpToDate(currentName)
                    _showUpdateSheet.value = false
                } else {
                    _updateState.value = UpdateState.Available(
                        release = release,
                        fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication())
                    )
                    runCatching {
                        WebNotificationManager.postUpdateAvailableNotification(
                            context = getApplication(),
                            release = release,
                            settings = settings.value
                        )
                    }
                    if (!silent || showUpdatePopup.value) {
                        BansifyFeedback.event(SoundEvent.UPDATE_AVAILABLE)
                        _showUpdateSheet.value = true
                    }
                }
            }.onFailure {
                val cached = meta.cachedRelease?.takeIf {
                    (betaEnabled || !it.isPrerelease) && isReleaseNewerThanInstalled(it, currentName, currentCode)
                }
                if (cached != null) {
                    _updateState.value = UpdateState.Available(
                        release = cached,
                        fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication()),
                        isOfflineCached = true
                    )
                    if (showUpdatePopup.value || !silent) _showUpdateSheet.value = true
                } else {
                    _updateState.value = if (silent) {
                        UpdateState.Idle
                    } else {
                        UpdateState.Failed("Could not reach the release server")
                    }
                }
            }
        } finally {
            updateCheckMutex.unlock()
        }
    }
}

fun BrowserViewModel.downloadUpdate() {
    val targetRelease = when (val s = _updateState.value) {
        is UpdateState.Available -> s.release
        is UpdateState.Failed -> s.release
        else -> null
    } ?: return

    if (!BuildConfig.SELF_UPDATE_ENABLED || targetRelease.apkUrl.isBlank()) {
        openUpdateOnGitHub(targetRelease.releasePageUrl)
        return
    }

    updateDownloadJob?.cancel()
    updateDownloadJob = viewModelScope.launch {
        _updateState.value = UpdateState.Downloading(
            progress = 0f,
            release = targetRelease,
            downloadedBytes = 0L,
            totalBytes = targetRelease.sizeBytes
        )
        UpdateInstaller.download(getApplication(), targetRelease) { progress, downloaded, total ->
            _updateState.value = UpdateState.Downloading(progress, targetRelease, downloaded, total)
        }.onSuccess { apk ->
            if (targetRelease.sizeBytes > 0L && apk.length() != targetRelease.sizeBytes) {
                apk.delete()
                _updateState.value = UpdateState.Failed("Downloaded file size mismatch (corrupt download). Tap Retry.", targetRelease)
                return@onSuccess
            }
            if (!UpdateInstaller.verifySignature(getApplication(), apk)) {
                apk.delete()
                _updateState.value = UpdateState.Failed("The downloaded APK failed its signature check.", targetRelease)
                return@onSuccess
            }
            val archiveCode = UpdateInstaller.apkVersionCode(getApplication(), apk)
            val archiveName = UpdateInstaller.apkVersionName(getApplication(), apk)
            val currentName = appVersionName()
            val isNewerArchive = archiveCode > installedVersionCode() ||
                UpdateChecker.compareVersions(targetRelease.versionName, currentName) > 0 ||
                (archiveName.isNotBlank() && UpdateChecker.compareVersions(archiveName, currentName) > 0)
            if (!isNewerArchive) {
                apk.delete()
                _updateState.value = UpdateState.Failed("That build is not newer than the installed one.", targetRelease)
                return@onSuccess
            }
            updatePrefs.rememberPendingApk(apk.absolutePath, targetRelease.versionName, targetRelease)
            BansifyFeedback.event(SoundEvent.UPDATE_READY)
            _updateState.value = UpdateState.ReadyToInstall(targetRelease.versionName, apk.absolutePath, targetRelease)
            installPendingUpdate()
        }.onFailure { err ->
            if (err is CancellationException) {
                _updateState.value = UpdateState.Available(targetRelease, UpdateInstaller.isInstalledFromPlay(getApplication()))
            } else {
                _updateState.value = UpdateState.Failed(
                    message = err.message?.takeIf { it.isNotBlank() } ?: "The download did not finish",
                    release = targetRelease
                )
            }
        }
    }
}

fun BrowserViewModel.cancelUpdateDownload() {
    val activeRel = activeUpdateRelease()
    updateDownloadJob?.cancel()
    updateDownloadJob = null
    _updateState.value = if (activeRel != null) {
        UpdateState.Available(activeRel, UpdateInstaller.isInstalledFromPlay(getApplication()))
    } else {
        UpdateState.Idle
    }
}

fun BrowserViewModel.installPendingUpdate() {
    val ready = _updateState.value as? UpdateState.ReadyToInstall ?: return
    val apk = File(ready.apkPath)
    if (!apk.exists()) {
        _updateState.value = UpdateState.Failed("The downloaded file is gone, download it again", ready.release)
        viewModelScope.launch { updatePrefs.clearPendingApk() }
        return
    }
    val app = getApplication<Application>()
    if (!UpdateInstaller.canInstallPackages(app)) {
        pendingInstallAfterPermissionGrant = true
        val pkgUri = Uri.parse("package:" + app.packageName)
        val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            buildManageUnknownAppSourcesIntent(pkgUri)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent(settingsIntent)) {
            showSnackbar("Allow installing updates from Bansify Browser — installation will resume automatically")
            return
        }
    }
    pendingInstallAfterPermissionGrant = false
    val installIntent = runCatching { UpdateInstaller.installIntent(app, apk) }.getOrNull()
    if (installIntent == null || !launchIntent(installIntent)) {
        showSnackbar("Unable to launch package installer on this device")
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun buildManageUnknownAppSourcesIntent(pkgUri: Uri): Intent =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun BrowserViewModel.skipUpdateVersion(release: RemoteRelease) {
    _showUpdateSheet.value = false
    viewModelScope.launch {
        updatePrefs.skipVersion(release.versionCode, release.versionName)
        showSnackbar("Skipped v${release.versionName.removePrefix("v")} — you'll be notified on the next release")
    }
}

fun BrowserViewModel.remindUpdateLater() {
    _showUpdateSheet.value = false
    viewModelScope.launch {
        updatePrefs.remindMeLater()
        showSnackbar("We'll remind you about this update in 24 hours")
    }
}

fun BrowserViewModel.openUpdateOnGitHub(releasePageUrl: String) {
    _showUpdateSheet.value = false
    createNewTab(url = releasePageUrl.ifBlank { "https://github.com/Bansify/browser/releases" }, isIncognito = false)
}

fun BrowserViewModel.openAboutThisUpdate(release: RemoteRelease) {
    _showUpdateSheet.value = false
    val cleanTag = release.versionName.removePrefix("v").trim()
    val announcement = release.toReleaseAnnouncement()
    _browserAnnouncements.update { current ->
        if (current.any { it.cleanTag.equals(cleanTag, ignoreCase = true) }) current else listOf(announcement) + current
    }
    _overlay.value = BrowserOverlay.BrowserAlerts(focusReleaseTag = cleanTag)
}

fun BrowserViewModel.openPlayListing() {
    val pkg = getApplication<Application>().packageName
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!launchIntent(market)) {
        launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun BrowserViewModel.isReleaseNewerThanInstalled(release: RemoteRelease, currentName: String, currentCode: Int): Boolean {
    val cmp = UpdateChecker.compareVersions(release.versionName, currentName.removePrefix("v"))
    return cmp > 0 || (cmp == 0 && release.versionCode > 0 && currentCode > 0 && release.versionCode > currentCode)
}

private fun BrowserViewModel.isNetworkAvailable(): Boolean = runCatching {
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(false)

private fun BrowserViewModel.registerConnectivityUpdateRetryIfNeeded() {
    if (connectivityCallbackRegistered) return
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModelScope.launch {
                val meta = updatePrefs.readMeta()
                if (autoCheckUpdates.value && !meta.isRateLimited(System.currentTimeMillis()) && _updateState.value is UpdateState.Idle) {
                    checkForUpdates(silent = true)
                }
            }
        }
    }
    connectivityCallbackRegistered = true
    runCatching {
        cm.registerDefaultNetworkCallback(callback)
        connectivityNetworkCallback = callback
    }.onFailure {
        connectivityCallbackRegistered = false
        connectivityNetworkCallback = null
    }
}

private fun BrowserViewModel.launchIntent(intent: Intent): Boolean =
    runCatching { getApplication<Application>().startActivity(intent) }.isSuccess

internal fun BrowserViewModel.appVersionName(): String = runCatching {
    getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0).versionName
}.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }

internal fun BrowserViewModel.installedVersionCode(): Long = runCatching {
    val info = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
    else @Suppress("DEPRECATION") info.versionCode.toLong()
}.getOrDefault(BuildConfig.VERSION_CODE.toLong())
