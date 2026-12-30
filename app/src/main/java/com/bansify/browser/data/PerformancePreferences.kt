package com.bansify.browser.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tuning profile controlling live GeckoView tab session limits, idle tab hibernation,
 * and optional low-end rendering relief.
 */
enum class PerformanceMode(val storageCode: String, val label: String) {
    AUTO("auto", "Auto"),
    BALANCED("balanced", "Balanced"),
    LITE_LOW_RAM("lite", "Lite"),
    MAX_PERFORMANCE("max", "Max");

    companion object {
        fun fromCode(raw: String?): PerformanceMode =
            entries.firstOrNull { it.storageCode.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

/**
 * Immutable snapshot of device-local performance tuning preferences.
 */
data class PerformanceConfig(
    val mode: PerformanceMode = PerformanceMode.AUTO,
    val autoSuspendIdleTabs: Boolean = true,
    val idleSuspendMinutes: Int = DEFAULT_IDLE_SUSPEND_MINUTES,
    val maxLiveTabsOverride: Int = 0,
    val reducedAmbientEffects: Boolean = false,
    val disableWebFontsInLite: Boolean = false,
    val pauseHeavyBackgroundMedia: Boolean = true,
    val collapseProcessesInLite: Boolean = true
) {
    companion object {
        const val DEFAULT_IDLE_SUSPEND_MINUTES = 5
        const val MIN_IDLE_SUSPEND_MINUTES = 1
        const val MAX_IDLE_SUSPEND_MINUTES = 30
        const val LOW_RAM_THRESHOLD_BYTES = 4_294_967_296L // 4 GiB

        /**
         * Returns true when Lite memory/rendering savings should be active for the current device.
         */
        fun resolveEffectiveLiteMode(
            config: PerformanceConfig,
            totalRamBytes: Long,
            isLowRamDevice: Boolean
        ): Boolean = when (config.mode) {
            PerformanceMode.LITE_LOW_RAM -> true
            PerformanceMode.AUTO -> isLowRamDevice || (totalRamBytes in 1L..LOW_RAM_THRESHOLD_BYTES)
            PerformanceMode.BALANCED, PerformanceMode.MAX_PERFORMANCE -> false
        }

        /**
         * Computes the live GeckoSession cap honoring user overrides and active [PerformanceMode].
         */
        fun resolveEffectiveSessionCapacity(
            config: PerformanceConfig,
            baseCapacity: Int,
            totalRamBytes: Long,
            isLowRamDevice: Boolean
        ): Int {
            val safeBase = baseCapacity.coerceIn(2, 12)
            if (config.maxLiveTabsOverride in 2..12) {
                return config.maxLiveTabsOverride
            }
            return when (config.mode) {
                PerformanceMode.LITE_LOW_RAM -> minOf(safeBase, 3).coerceAtLeast(2)
                PerformanceMode.AUTO -> {
                    if (isLowRamDevice || (totalRamBytes in 1L..LOW_RAM_THRESHOLD_BYTES)) {
                        minOf(safeBase, 4).coerceAtLeast(2)
                    } else {
                        safeBase
                    }
                }
                PerformanceMode.BALANCED -> safeBase
                PerformanceMode.MAX_PERFORMANCE -> maxOf(safeBase, 10).coerceAtMost(12)
            }
        }

        /**
         * Converts the idle suspension setting into milliseconds for `GeckoSessionRegistry`.
         */
        fun resolveIdleHibernationMs(config: PerformanceConfig): Long =
            config.idleSuspendMinutes
                .coerceIn(MIN_IDLE_SUSPEND_MINUTES, MAX_IDLE_SUSPEND_MINUTES)
                .toLong() * 60_000L

        /**
         * True when ambient decorative Canvas artwork should be skipped to save GPU/overdraw.
         */
        fun shouldReduceAmbientEffects(
            config: PerformanceConfig,
            totalRamBytes: Long,
            isLowRamDevice: Boolean
        ): Boolean = config.reducedAmbientEffects ||
            resolveEffectiveLiteMode(config, totalRamBytes, isLowRamDevice)
    }
}

/**
 * Real OS-reported PSS memory footprint for a single process belonging to Bansify Browser.
 */
data class ProcessRamInfo(
    val pid: Int,
    val label: String,
    val role: String,
    val pssMb: Int
) {
    companion object {
        const val ROLE_MAIN = "main"
        const val ROLE_CONTENT = "content"
        const val ROLE_GPU = "gpu"
        const val ROLE_EXTENSION = "extension"
        const val ROLE_MEDIA = "media"
        const val ROLE_OTHER = "other"
    }
}

/**
 * Snapshot of current RAM and GeckoView live/hibernated tab usage for Performance settings.
 */
data class DeviceRamSnapshot(
    val totalRamBytes: Long = 0L,
    val availableRamBytes: Long = 0L,
    val isLowRamDevice: Boolean = false,
    val liveSessionsCount: Int = 0,
    val liveSessionCapacity: Int = 0,
    val hibernatedStatesCount: Int = 0,
    val totalHibernations: Long = 0L,
    val warmServiceAppsCount: Int = 0,
    val appPssMb: Int = 0,
    val contentProcessPssMb: Int = 0,
    val processBreakdown: List<ProcessRamInfo> = emptyList()
) {
    val usedRamFraction: Float
        get() {
            if (totalRamBytes <= 0L) return 0f
            val used = (totalRamBytes - availableRamBytes).coerceAtLeast(0L)
            return (used.toFloat() / totalRamBytes.toFloat()).coerceIn(0f, 1f)
        }
}

/**
 * Device-local persistence for performance & low-end device settings (`bansify_performance_prefs`).
 * Excluded from cloud backup and device transfer. Pass `context = null` in pure JVM tests.
 */
class PerformancePreferences(context: Context? = null) {

    private val prefs: SharedPreferences? = context?.applicationContext?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _config = MutableStateFlow(load())
    val config: StateFlow<PerformanceConfig> = _config.asStateFlow()

    fun setMode(mode: PerformanceMode) = update { it.copy(mode = mode) }

    fun setAutoSuspendIdleTabs(enabled: Boolean) = update {
        it.copy(autoSuspendIdleTabs = enabled)
    }

    fun setIdleSuspendMinutes(minutes: Int) = update {
        it.copy(
            idleSuspendMinutes = minutes.coerceIn(
                PerformanceConfig.MIN_IDLE_SUSPEND_MINUTES,
                PerformanceConfig.MAX_IDLE_SUSPEND_MINUTES
            )
        )
    }

    fun setMaxLiveTabsOverride(count: Int) = update {
        val normalized = if (count <= 0) 0 else count.coerceIn(2, 12)
        it.copy(maxLiveTabsOverride = normalized)
    }

    fun setReducedAmbientEffects(enabled: Boolean) = update {
        it.copy(reducedAmbientEffects = enabled)
    }

    fun setDisableWebFontsInLite(enabled: Boolean) = update {
        it.copy(disableWebFontsInLite = enabled)
    }

    fun setPauseHeavyBackgroundMedia(enabled: Boolean) = update {
        it.copy(pauseHeavyBackgroundMedia = enabled)
    }

    fun setCollapseProcessesInLite(enabled: Boolean) = update {
        it.copy(collapseProcessesInLite = enabled)
    }

    fun resetToDefaults() {
        val defaults = PerformanceConfig()
        _config.value = defaults
        persist(defaults)
    }

    private fun update(transform: (PerformanceConfig) -> PerformanceConfig) {
        var snapshot = PerformanceConfig()
        _config.update { current ->
            val updated = transform(current)
            snapshot = updated
            updated
        }
        persist(snapshot)
    }

    private fun load(): PerformanceConfig {
        val store = prefs ?: return PerformanceConfig()
        return runCatching {
            val mode = PerformanceMode.fromCode(store.getString(KEY_MODE, null))
            val autoSuspend = store.getBoolean(KEY_AUTO_SUSPEND, true)
            val idleMinutes = store.getInt(
                KEY_IDLE_MINUTES,
                PerformanceConfig.DEFAULT_IDLE_SUSPEND_MINUTES
            ).coerceIn(
                PerformanceConfig.MIN_IDLE_SUSPEND_MINUTES,
                PerformanceConfig.MAX_IDLE_SUSPEND_MINUTES
            )
            val rawOverride = store.getInt(KEY_MAX_LIVE_OVERRIDE, 0)
            val maxOverride = if (rawOverride <= 0) 0 else rawOverride.coerceIn(2, 12)
            val reducedEffects = store.getBoolean(KEY_REDUCED_AMBIENT, false)
            val disableFonts = store.getBoolean(KEY_DISABLE_WEB_FONTS, false)
            val pauseMedia = store.getBoolean(KEY_PAUSE_BG_MEDIA, true)
            val collapseProcesses = store.getBoolean(KEY_COLLAPSE_PROCESSES_LITE, true)
            PerformanceConfig(
                mode = mode,
                autoSuspendIdleTabs = autoSuspend,
                idleSuspendMinutes = idleMinutes,
                maxLiveTabsOverride = maxOverride,
                reducedAmbientEffects = reducedEffects,
                disableWebFontsInLite = disableFonts,
                pauseHeavyBackgroundMedia = pauseMedia,
                collapseProcessesInLite = collapseProcesses
            )
        }.getOrDefault(PerformanceConfig())
    }

    private fun persist(config: PerformanceConfig) {
        val store = prefs ?: return
        runCatching {
            store.edit().apply {
                putString(KEY_MODE, config.mode.storageCode)
                putBoolean(KEY_AUTO_SUSPEND, config.autoSuspendIdleTabs)
                putInt(KEY_IDLE_MINUTES, config.idleSuspendMinutes)
                putInt(KEY_MAX_LIVE_OVERRIDE, config.maxLiveTabsOverride)
                putBoolean(KEY_REDUCED_AMBIENT, config.reducedAmbientEffects)
                putBoolean(KEY_DISABLE_WEB_FONTS, config.disableWebFontsInLite)
                putBoolean(KEY_PAUSE_BG_MEDIA, config.pauseHeavyBackgroundMedia)
                putBoolean(KEY_COLLAPSE_PROCESSES_LITE, config.collapseProcessesInLite)
            }.apply()
        }
    }

    companion object {
        const val PREFS_NAME = "bansify_performance_prefs"
        private const val KEY_MODE = "performance_mode"
        private const val KEY_AUTO_SUSPEND = "auto_suspend_idle_tabs"
        private const val KEY_IDLE_MINUTES = "idle_suspend_minutes"
        private const val KEY_MAX_LIVE_OVERRIDE = "max_live_tabs_override"
        private const val KEY_REDUCED_AMBIENT = "reduced_ambient_effects"
        private const val KEY_DISABLE_WEB_FONTS = "disable_web_fonts_in_lite"
        private const val KEY_PAUSE_BG_MEDIA = "pause_heavy_bg_media"
        private const val KEY_COLLAPSE_PROCESSES_LITE = "collapse_processes_in_lite"
    }
}
