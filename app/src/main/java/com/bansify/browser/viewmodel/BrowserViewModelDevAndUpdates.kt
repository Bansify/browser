package com.bansify.browser.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.WebView
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.UserAgentPreset
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.updater.UpdateChecker
import com.bansify.browser.updater.UpdateInstaller
import com.bansify.browser.updater.UpdateState
import java.io.File
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Developer Mode ---

fun BrowserViewModel.onApplicationVersionTapped() {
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

fun BrowserViewModel.setDeveloperOptionsMasterEnabled(enabled: Boolean) {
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

fun BrowserViewModel.setRemoteDebuggingEnabled(enabled: Boolean) {
    val allowed = enabled && settings.value.developerModeUnlocked && settings.value.developerOptionsEnabled
    runCatching { WebView.setWebContentsDebuggingEnabled(allowed) }
    updateSettings { it.copy(remoteDebuggingEnabled = allowed) }
}

fun BrowserViewModel.resetDeveloperSettings(onResetUserAgents: (List<BrowserTab>) -> Unit = {}) {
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
                customUserAgent = "",
                engineOverride = null
            )
        }
    }
    com.bansify.browser.browser.WebViewPool.active?.tabEngineOverrides?.clear()
    persistNormalTabs()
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

fun BrowserViewModel.onConsoleMessage(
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

fun BrowserViewModel.clearConsole() {
    consoleBuffer.clear()
    _consoleEntries.value = emptyList()
}

fun BrowserViewModel.evaluateConsoleSnippet(webView: WebView?, snippet: String) {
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

fun BrowserViewModel.onDevErrorLogged(
    tabId: String,
    type: DeveloperModeTools.DevErrorType,
    url: String,
    code: String,
    description: String,
    isMainFrame: Boolean
) {
    val tabTitle = _tabs.value.firstOrNull { it.id == tabId }?.title.orEmpty()
    val fullDescription = if (
        type == DeveloperModeTools.DevErrorType.CRASH &&
        tabTitle.isNotBlank() &&
        !description.contains(tabTitle)
    ) {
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

fun BrowserViewModel.clearDevErrors() {
    errorBuffer.clear()
    _devErrorEntries.value = emptyList()
}

fun BrowserViewModel.applyUserAgentToActiveTab(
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

// ---- Updates -------------------------------------------------------------

fun BrowserViewModel.setAutoCheckUpdates(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setAutoCheck(enabled) }
}

fun BrowserViewModel.setShowUpdatePopup(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setShowPopup(enabled) }
}

fun BrowserViewModel.checkForUpdatesOnLaunch() {
    viewModelScope.launch {
        val pending = updatePrefs.pendingApk()
        if (pending != null) {
            val (path, version) = pending
            val apk = File(path)
            if (apk.exists() && UpdateInstaller.verifySignature(getApplication(), apk)) {
                _updateState.value = UpdateState.ReadyToInstall(version, path)
                return@launch
            }
            updatePrefs.clearPendingApk()
        }
        if (autoCheckUpdates.value) checkForUpdates(silent = true)
    }
}

fun BrowserViewModel.checkForUpdates(silent: Boolean = false) {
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

fun BrowserViewModel.downloadUpdate() {
    val available = _updateState.value as? UpdateState.Available ?: return
    if (!com.bansify.browser.BuildConfig.SELF_UPDATE_ENABLED) {
        launchIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse(available.release.releasePageUrl))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return
    }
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

fun BrowserViewModel.installPendingUpdate() {
    val ready = _updateState.value as? UpdateState.ReadyToInstall ?: return
    val apk = File(ready.apkPath)
    if (!apk.exists()) {
        _updateState.value = UpdateState.Failed("The downloaded file is gone, download it again")
        viewModelScope.launch { updatePrefs.clearPendingApk() }
        return
    }
    if (!UpdateInstaller.canInstallPackages(getApplication())) {
        val pkgUri = Uri.parse("package:" + getApplication<Application>().packageName)
        launchIntent(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                pkgUri
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return
    }
    launchIntent(UpdateInstaller.installIntent(getApplication(), apk))
}

fun BrowserViewModel.openPlayListing() {
    val pkg = getApplication<Application>().packageName
    val market = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("market://details?id=$pkg")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!launchIntent(market)) {
        launchIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun BrowserViewModel.launchIntent(intent: Intent): Boolean =
    runCatching { getApplication<Application>().startActivity(intent) }.isSuccess

private fun BrowserViewModel.appVersionName(): String = runCatching {
    getApplication<Application>().packageManager
        .getPackageInfo(getApplication<Application>().packageName, 0).versionName
}.getOrNull().orEmpty().ifBlank { "1.0" }

private fun BrowserViewModel.installedVersionCode(): Long = runCatching {
    val info = getApplication<Application>().packageManager
        .getPackageInfo(getApplication<Application>().packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION") info.versionCode.toLong()
    }
}.getOrDefault(0L)
