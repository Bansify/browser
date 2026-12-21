package com.bansify.browser.viewmodel

import com.bansify.browser.R
import com.bansify.browser.browser.DeveloperModeTools
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.data.UserAgentPreset
import kotlinx.coroutines.flow.update
import org.json.JSONObject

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
        consoleBuffer.clear()
        errorBuffer.clear()
        _consoleEntries.value = emptyList()
        _devErrorEntries.value = emptyList()
        val next = settings.value.copy(
            developerOptionsEnabled = false,
            remoteDebuggingEnabled = false
        )
        GeckoRuntimeProvider.syncSettingsIfInitialized(next)
        updateSettings {
            it.copy(
                developerOptionsEnabled = false,
                remoteDebuggingEnabled = false
            )
        }
        showSnackbar(getString(R.string.dev_options_turned_off_snackbar))
    } else {
        val next = settings.value.copy(
            developerModeUnlocked = true,
            developerOptionsEnabled = true
        )
        GeckoRuntimeProvider.syncSettingsIfInitialized(next)
        updateSettings {
            it.copy(
                developerModeUnlocked = true,
                developerOptionsEnabled = true
            )
        }
    }
}

fun BrowserViewModel.setShowDeveloperToolsInMenu(show: Boolean) {
    updateSettings {
        it.copy(showDeveloperToolsInMenu = show)
    }
}

fun BrowserViewModel.setRemoteDebuggingEnabled(enabled: Boolean) {
    val allowed = enabled && settings.value.developerOptionsEnabled
    val next = settings.value.copy(remoteDebuggingEnabled = allowed)
    GeckoRuntimeProvider.syncSettingsIfInitialized(next)
    updateSettings { it.copy(remoteDebuggingEnabled = allowed) }
}

fun BrowserViewModel.resetDeveloperSettings(onResetUserAgents: (List<BrowserTab>) -> Unit = {}) {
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
    persistNormalTabs()
    onResetUserAgents(_tabs.value)

    val next = settings.value.copy(
        developerModeUnlocked = false,
        developerOptionsEnabled = false,
        showDeveloperToolsInMenu = false,
        remoteDebuggingEnabled = false
    )
    GeckoRuntimeProvider.syncSettingsIfInitialized(next)
    updateSettings {
        it.copy(
            developerModeUnlocked = false,
            developerOptionsEnabled = false,
            showDeveloperToolsInMenu = false,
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

fun BrowserViewModel.evaluateConsoleSnippet(snippet: String) {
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

    val session = GeckoSessionRegistry.getSession(tab.id)
    if (session == null || tab.isNewTab) {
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
                var __r = eval(${JSONObject.quote(clean)});
                if (typeof console !== "undefined" && console.log) {
                    console.log(__r);
                }
            } catch (__e) {
                if (typeof console !== "undefined" && console.error) {
                    console.error(__e && __e.stack ? __e.stack : String(__e));
                }
            }
        })();
    """.trimIndent()

    runCatching {
        session.loadUri("javascript:$wrappedJs")
    }.onSuccess {
        val resultEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.LOG,
            message = "< Executed in GeckoView page context",
            sourceId = "eval",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(resultEntry)
        _consoleEntries.value = consoleBuffer.snapshot()
    }.onFailure { err ->
        val errEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.ERROR,
            message = err.message ?: "Unable to dispatch JS snippet to GeckoView session",
            sourceId = "eval",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(errEntry)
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
