package com.bansify.browser.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.ThumbnailStore
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.AppProcessMemoryMonitor
import com.bansify.browser.browser.gecko.GeckoFaviconFetcher
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.DeviceRamSnapshot
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.PerformanceMode
import com.bansify.browser.data.UsageReportSnapshot
import com.bansify.browser.data.UsageTimeframe
import com.bansify.browser.ui.theme.BansifySimpleThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val USAGE_HEARTBEAT_INTERVAL_MS = 5_000L

/**
 * Applies [config] to GeckoSessionRegistry, GeckoRuntimeProvider, and Compose ambient drawing.
 */
fun BrowserViewModel.syncPerformanceConfigToEngine(config: PerformanceConfig) {
    val deviceMem = readDeviceMemoryBasics()
    val isLite = PerformanceConfig.resolveEffectiveLiteMode(
        config = config,
        totalRamBytes = deviceMem.first,
        isLowRamDevice = deviceMem.second
    )
    GeckoSessionRegistry.applyPerformanceConfig(config)
    GeckoSessionRegistry.lowMemoryTrimEnabled = isLite
    GeckoRuntimeProvider.disableWebFontsInLite = isLite && config.disableWebFontsInLite
    BansifySimpleThemeMode.reducedAmbientEffects = PerformanceConfig.shouldReduceAmbientEffects(
        config = config,
        totalRamBytes = deviceMem.first,
        isLowRamDevice = deviceMem.second
    )
    serviceSessionPool.cacheDisabledByLowMemory = isLite
    if (isLite) {
        serviceSessionPool.trimTo(0)
    }
    runCatching {
        getApplication<Application>()
            .getSharedPreferences("bansify_boot_cache", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("low_memory_fission_off", isLite && config.collapseProcessesInLite)
            .apply()
    }
    refreshRamSnapshot()
}

fun BrowserViewModel.isEffectiveLiteModeActive(): Boolean {
    val deviceMem = readDeviceMemoryBasics()
    return PerformanceConfig.resolveEffectiveLiteMode(
        config = performanceConfig.value,
        totalRamBytes = deviceMem.first,
        isLowRamDevice = deviceMem.second
    )
}

fun BrowserViewModel.setPerformanceMode(mode: PerformanceMode) {
    performancePreferences.setMode(mode)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setAutoSuspendIdleTabs(enabled: Boolean) {
    performancePreferences.setAutoSuspendIdleTabs(enabled)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setIdleSuspendMinutes(minutes: Int) {
    performancePreferences.setIdleSuspendMinutes(minutes)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setMaxLiveTabsOverride(count: Int) {
    performancePreferences.setMaxLiveTabsOverride(count)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setReducedAmbientEffects(enabled: Boolean) {
    performancePreferences.setReducedAmbientEffects(enabled)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setDisableWebFontsInLite(enabled: Boolean) {
    performancePreferences.setDisableWebFontsInLite(enabled)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setPauseHeavyBackgroundMedia(enabled: Boolean) {
    performancePreferences.setPauseHeavyBackgroundMedia(enabled)
    syncPerformanceConfigToEngine(performanceConfig.value)
}

fun BrowserViewModel.setCollapseProcessesInLite(enabled: Boolean) {
    performancePreferences.setCollapseProcessesInLite(enabled)
    syncPerformanceConfigToEngine(performanceConfig.value)
    showSnackbar("Restart Bansify to apply process isolation change")
}

fun BrowserViewModel.resetPerformanceConfig() {
    performancePreferences.resetToDefaults()
    syncPerformanceConfigToEngine(performanceConfig.value)
    showSnackbar(getString(R.string.perf_reset_done_msg))
}

/**
 * Hibernates all detached, non-playing background tabs and trims warm Bansify Service sessions
 * without losing open tab URLs or saved state.
 */
fun BrowserViewModel.freeUpRamNow() {
    val activeId = activeTab.value.id
    val freedTabs = GeckoSessionRegistry.trimAllBackgroundSessions(activeTabId = activeId)
    val warmBefore = serviceSessionPool.warmCount.value
    serviceSessionPool.clearAll()
    runCatching { ThumbnailStore.trimMemory() }
    runCatching { GeckoFaviconFetcher.clearCache() }
    val freedTotal = freedTabs + warmBefore
    refreshRamSnapshot()
    val msg = if (freedTotal > 0) {
        getString(R.string.perf_ram_freed_fmt, freedTotal)
    } else {
        getString(R.string.perf_ram_already_clean)
    }
    showSnackbar(msg)
}

/**
 * Refreshes live RAM usage + GeckoView session counts for the Performance screen.
 */
fun BrowserViewModel.refreshRamSnapshot() {
    val app = getApplication<Application>()
    val telemetry = GeckoSessionRegistry.getTelemetrySnapshot()
    val breakdown = runCatching {
        AppProcessMemoryMonitor.snapshot(
            context = app,
            tabs = _tabs.value,
            activeTabId = _activeTabId.value
        )
    }.getOrDefault(AppMemoryBreakdown())
    _appMemoryBreakdown.value = breakdown
    val snapshot = runCatching {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        DeviceRamSnapshot(
            totalRamBytes = info.totalMem,
            availableRamBytes = info.availMem,
            isLowRamDevice = am?.isLowRamDevice == true,
            liveSessionsCount = telemetry.liveSessionsCount,
            liveSessionCapacity = telemetry.liveSessionCapacity,
            hibernatedStatesCount = telemetry.hibernatedStatesCount,
            totalHibernations = telemetry.totalHibernations,
            warmServiceAppsCount = serviceSessionPool.warmCount.value,
            appPssMb = breakdown.totalAppPssMb,
            contentProcessPssMb = breakdown.contentProcessPssMb,
            processBreakdown = breakdown.processes
        )
    }.getOrDefault(
        DeviceRamSnapshot(
            liveSessionsCount = telemetry.liveSessionsCount,
            liveSessionCapacity = telemetry.liveSessionCapacity,
            hibernatedStatesCount = telemetry.hibernatedStatesCount,
            totalHibernations = telemetry.totalHibernations,
            warmServiceAppsCount = serviceSessionPool.warmCount.value,
            appPssMb = breakdown.totalAppPssMb,
            contentProcessPssMb = breakdown.contentProcessPssMb,
            processBreakdown = breakdown.processes
        )
    )
    _ramSnapshot.value = snapshot
}

private fun BrowserViewModel.readDeviceMemoryBasics(): Pair<Long, Boolean> {
    val app = getApplication<Application>()
    return runCatching {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        info.totalMem to (am?.isLowRamDevice == true)
    }.getOrDefault(0L to false)
}

/**
 * Starts the lightweight foreground screen-time heartbeat (5s cadence, pauses on Incognito,
 * internal URLs, backgrounded app, or screen off).
 */
fun BrowserViewModel.startUsageTracking() {
    isAppResumedForUsage = true
    lastUsageTickMs = System.currentTimeMillis()
    if (usageHeartbeatJob?.isActive == true) return
    usageHeartbeatJob = viewModelScope.launch(Dispatchers.Default) {
        try {
            while (isActive && isAppResumedForUsage) {
                delay(USAGE_HEARTBEAT_INTERVAL_MS)
                if (!isAppResumedForUsage) break
                recordUsageHeartbeatNow()
            }
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
        }
    }
}

/**
 * Flushes the final elapsed foreground interval and stops the heartbeat timer.
 */
fun BrowserViewModel.pauseUsageTracking() {
    if (isAppResumedForUsage) {
        recordUsageHeartbeatNow()
    }
    isAppResumedForUsage = false
    usageHeartbeatJob?.cancel()
    usageHeartbeatJob = null
    usageInsightsStore.flush()
}

private fun BrowserViewModel.recordUsageHeartbeatNow() {
    val now = System.currentTimeMillis()
    val prev = lastUsageTickMs
    lastUsageTickMs = now
    if (prev <= 0L) return
    val delta = now - prev
    if (delta <= 0L) return
    val app = getApplication<Application>()
    val isInteractive = runCatching {
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isInteractive != false
    }.getOrDefault(true)
    if (!isInteractive) return
    val tab = activeTab.value
    if (tab.isIncognito || tab.isNewTab || UrlUtils.isInternalBrowserUrl(tab.url)) return
    usageInsightsStore.recordHeartbeat(
        url = tab.url,
        isIncognito = tab.isIncognito,
        deltaMs = delta
    )
}

fun BrowserViewModel.setUsageTrackingEnabled(enabled: Boolean) {
    usageInsightsStore.setTrackingEnabled(enabled)
}

fun BrowserViewModel.clearUsageInsights() {
    usageInsightsStore.clearAll()
    showSnackbar(getString(R.string.usage_reset_done_msg))
}

fun BrowserViewModel.buildUsageReport(timeframe: UsageTimeframe): UsageReportSnapshot =
    usageInsightsStore.buildReport(timeframe)
