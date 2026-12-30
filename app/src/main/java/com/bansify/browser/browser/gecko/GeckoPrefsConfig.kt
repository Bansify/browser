package com.bansify.browser.browser.gecko

import java.io.File
import kotlin.math.abs
import kotlin.math.exp

/**
 * Pure-Kotlin GeckoView startup preference YAML builder and mouse-wheel smooth-scroll tuning
 * helpers shared by [GeckoRuntimeProvider], [com.bansify.browser.ui.gecko.BansifyGeckoView], and
 * Compose desktop wheel handlers.
 *
 * Important: GeckoView reads the YAML file passed to `GeckoRuntimeSettings.Builder.configFilePath`
 * **once at `GeckoRuntime.create()` time**. Updating the file on disk while a runtime is already
 * live takes effect on the next cold process start (we intentionally avoid calling
 * `GeckoRuntimeProvider.shutdown()` mid-session because doing so destroys every open tab).
 *
 * Every pref emitted by [buildGeckoPrefsConfigYaml] was verified against the exact bundled
 * `geckoview-162.0.20261214154921.aar` (`jni/armeabi-v7a/libxul.so` and `assets/omni.ja`).
 * Desktop-only or unverified prefs (such as `browser.tabs.unloadOnLowMemory`) are intentionally
 * excluded; dynamic low-memory tab eviction is handled natively by `GeckoSessionRegistry`.
 */
/**
 * Named mouse-wheel smooth-scroll presets for A/B testing on Android TV / desktop-mode devices.
 *
 * Neither preset claims proven parity with Chromium or Brave — both are documented starting
 * points meant to be evaluated on physical hardware (e.g. Jio JMSB200A, 1080p@59Hz, DPR 1.1).
 *
 * Intentionally orthogonal to [com.bansify.browser.data.PerformanceMode] (which manages RAM caps,
 * tab hibernation, and ambient visual load rather than input scroll feel).
 */
enum class WheelScrollPreset {
    /**
     * Hypothesis preset: disables APZ MSD spring physics in favor of Gecko's deterministic
     * cubic-Bezier scroll animation (`ScrollAnimationBezierPhysics`) with tighter duration bounds,
     * lower velocity carry-over, and firmer stop deceleration for crisper, zero-overshoot stops.
     */
    CHROMIUM_LIKE,

    /**
     * Previous baseline preset: Gecko's Mass-Spring-Damper (`ScrollAnimationMSDPhysics`) tuning
     * preserved intact for quick A/B comparison or instant revert.
     */
    GECKO_MSD
}

object GeckoPrefsConfig {

    private const val MIN_WHEEL_STEP_DP = 64f
    private const val RECOMMENDED_WHEEL_STEP_DP = 104f
    private const val MAX_WHEEL_STEP_DP = 132f
    private const val CONFIG_FILE_NAME = "geckoview-prefs.yaml"

    /**
     * Devices reporting `isLowRamDevice` or total RAM <= 4 GiB (matching
     * `PerformanceConfig.LOW_RAM_THRESHOLD_BYTES`, covering 1.9–4 GB TV boxes, budget phones,
     * and entry tablets) enable the low-memory Gecko profile from the very first cold start.
     */
    const val LOW_MEMORY_PROFILE_THRESHOLD_BYTES = 4_294_967_296L

    /**
     * Devices reporting `isLowRamDevice` or total RAM <= 4 GiB skip eager GeckoRuntime / extension
     * warmup while sitting on Home so cold startup memory stays minimal until a site is opened.
     */
    const val LAZY_PREWARM_RAM_THRESHOLD_BYTES = 4_294_967_296L

    fun shouldUseLowMemoryProfile(totalRamBytes: Long, isLowRamDevice: Boolean): Boolean =
        isLowRamDevice || totalRamBytes in 1L..LOW_MEMORY_PROFILE_THRESHOLD_BYTES

    fun shouldSkipEagerPrewarm(totalRamBytes: Long, isLowRamDevice: Boolean): Boolean =
        isLowRamDevice || totalRamBytes in 1L..LAZY_PREWARM_RAM_THRESHOLD_BYTES

    /**
     * Computes the target GeckoView `PanZoomController` scroll factor (in device pixels per
     * wheel notch) from display [density], Android's [scaledVerticalScrollFactorPx], and the
     * theme's [listPreferredItemHeightPx].
     *
     * Prevents GeckoView's tiny `0.075f * densityDpi` (~12 dp) fallback when Material themes omit
     * `listPreferredItemHeight`, keeping discrete wheel travel crisp across Android TV, Desktop,
     * tablets, and phones.
     */
    fun computeGeckoWheelScrollFactorPx(
        density: Float,
        scaledVerticalScrollFactorPx: Float,
        listPreferredItemHeightPx: Float
    ): Float {
        val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val safeScaled = scaledVerticalScrollFactorPx.takeIf { it.isFinite() && it > 0f } ?: 0f
        val safeListHeight = listPreferredItemHeightPx.takeIf { it.isFinite() && it > 0f } ?: 0f
        val raw = maxOf(safeScaled, safeListHeight, RECOMMENDED_WHEEL_STEP_DP * safeDensity)
        val minPx = MIN_WHEEL_STEP_DP * safeDensity
        val maxPx = MAX_WHEEL_STEP_DP * safeDensity
        return raw.coerceIn(minPx, maxPx)
    }

    /**
     * Returns the GeckoView startup YAML configuration covering:
     * 1. Native APZ mouse-wheel smooth scrolling selected by [preset]
     *    (defaults to [WheelScrollPreset.CHROMIUM_LIKE] as a starting hypothesis for device testing).
     * 2. Hardware video decoding (MediaCodec on Android TV / set-top boxes).
     * 3. Process & eMMC write-interval tuning for constrained 1.9–2 GB RAM devices.
     *
     * When [lowMemoryProfile] is `true`, also emits GeckoView 162-verified memory-reduction prefs
     * (`fission.autostart: false`, disabling speculative `dom.ipc.processPrelaunch.enabled` and
     * idle `keepProcessesAlive.*` pinning, disabling BFCache `max_total_viewers`, capping decoded
     * image surface & media caches, and enabling idle JS heap compaction). High-RAM devices keep
     * default Fission site isolation and speculative prelaunch untouched.
     *
     * Intentionally omits:
     * - `browser.low_commit_space_threshold_mb` (keeps Gecko default 200; raising to 512 fired
     *   blunt global cache purges on 1.9 GB devices while `GeckoSessionRegistry` already scales
     *   live tab capacity from real `ActivityManager.MemoryInfo`).
     * - `browser.cache.memory.capacity` (keeps Gecko default -1 dynamic sizing; 65536 KiB was
     *   approx. neutral config noise on ~1.9 GB RAM).
     * - `apz.android.chrome_fling_physics.*` (Android touch-fling curve; no `.enabled` gate
     *   exists in GeckoView 162 `libxul.so`).
     * - `gfx.webrender.*` (hardware WebRender is already active by default),
     *   `gfx.canvas.accelerated` (risky GPU 2D canvas regressions on Mali-G31 MP2), and
     *   `browser.tabs.unloadOnLowMemory` (absent from GeckoView 162 `libxul.so` and `omni.ja`).
     * Makes zero changes to User-Agent, cookies, or ETP.
     */
    fun buildGeckoPrefsConfigYaml(
        preset: WheelScrollPreset = WheelScrollPreset.CHROMIUM_LIKE,
        lowMemoryProfile: Boolean = false
    ): String = buildString {
        appendLine("prefs:")
        when (preset) {
            WheelScrollPreset.CHROMIUM_LIKE -> {
                appendLine("  # --- Smooth mouse-wheel scrolling (CHROMIUM_LIKE: Bezier glide, momentum carry-over) ---")
                appendLine("  general.smoothScroll: true")
                appendLine("  general.smoothScroll.mouseWheel: true")
                appendLine("  general.smoothScroll.msdPhysics.enabled: false")
                appendLine("  general.smoothScroll.mouseWheel.durationMinMS: 140")
                appendLine("  general.smoothScroll.mouseWheel.durationMaxMS: 280")
                appendLine("  general.smoothScroll.durationToIntervalRatio: 200")
                appendLine("  general.smoothScroll.currentVelocityWeighting: \"0.25\"")
                appendLine("  general.smoothScroll.stopDecelerationWeighting: \"0.4\"")
            }

            WheelScrollPreset.GECKO_MSD -> {
                appendLine("  # --- Smooth mouse-wheel scrolling (GECKO_MSD baseline: APZ MSD spring physics) ---")
                appendLine("  general.smoothScroll: true")
                appendLine("  general.smoothScroll.mouseWheel: true")
                appendLine("  general.smoothScroll.mouseWheel.durationMinMS: 100")
                appendLine("  general.smoothScroll.mouseWheel.durationMaxMS: 220")
                appendLine("  general.smoothScroll.msdPhysics.enabled: true")
                appendLine("  general.smoothScroll.msdPhysics.continuousMotionMaxDeltaMS: 12")
                appendLine("  general.smoothScroll.msdPhysics.motionBeginSpringConstant: 600")
                appendLine("  general.smoothScroll.msdPhysics.regularSpringConstant: 650")
                appendLine("  general.smoothScroll.msdPhysics.slowdownSpringConstant: 250")
                appendLine("  general.smoothScroll.msdPhysics.slowdownMinDeltaMS: 25")
                appendLine("  general.smoothScroll.msdPhysics.slowdownMinDeltaRatio: \"1.3\"")
                appendLine("  general.smoothScroll.currentVelocityWeighting: \"0.25\"")
                appendLine("  general.smoothScroll.stopDecelerationWeighting: \"0.4\"")
            }
        }
        appendLine()
        appendLine("  # --- Hardware video decode (MediaCodec / 4K decode silicon) ---")
        appendLine("  media.hardware-video-decoding.enabled: true")
        appendLine("  media.hardware-video-decoding.force-enabled: true")
        appendLine()
        appendLine("  # --- Memory & eMMC pressure tuning (constrained RAM / TV boxes) ---")
        appendLine("  # Caps shared content processes from greprefs default 8 to 1.")
        appendLine("  dom.ipc.processCount: 1")
        if (lowMemoryProfile) {
            appendLine("  # Low-RAM / Lite profile: collapses cross-origin frames/tabs into the single content process.")
            appendLine("  fission.autostart: false")
            appendLine("  # Stops spawning an extra idle preallocated web process (~80-130 MB RSS) in the background.")
            appendLine("  dom.ipc.processPrelaunch.enabled: false")
            appendLine("  dom.ipc.keepProcessesAlive.web: 0")
            appendLine("  dom.ipc.keepProcessesAlive.privilegedabout: 0")
            appendLine("  # Releases dead page BFCache DOM/JS trees immediately instead of holding them 6 minutes.")
            appendLine("  browser.sessionhistory.max_total_viewers: 0")
            appendLine("  browser.sessionhistory.contentViewerTimeout: 30")
            appendLine("  browser.sessionhistory.max_entries: 15")
            appendLine("  browser.sessionstore.max_tabs_undo: 3")
            appendLine("  # Caps decoded image bitmaps, media memory buffers, and huge in-RAM cache entries.")
            appendLine("  image.mem.surfacecache.max_size_kb: 32768")
            appendLine("  image.mem.surfacecache.min_expiration_ms: 10000")
            appendLine("  media.memory_cache_max_size: 4096")
            appendLine("  media.memory_caches_combined_limit_kb: 16384")
            appendLine("  browser.cache.memory.max_entry_size: 2048")
            appendLine("  # Runs compacting GC after 15s of user inactivity to shrink SpiderMonkey heap.")
            appendLine("  javascript.options.compact_on_user_inactive: true")
            appendLine("  javascript.options.compact_on_user_inactive_delay: 15000")
        }
        appendLine("  # Raises GeckoViewSessionStore update interval from 10s default to 60s to reduce eMMC churn.")
        appendLine("  browser.sessionstore.interval: 60000")
    }

    /**
     * Writes [buildGeckoPrefsConfigYaml] into [filesDir] only when missing or outdated,
     * returning the absolute path on success or `null` if storage is unavailable.
     */
    fun ensurePrefsConfigFile(
        filesDir: File,
        preset: WheelScrollPreset = WheelScrollPreset.CHROMIUM_LIKE,
        lowMemoryProfile: Boolean = false
    ): String? {
        return runCatching {
            val target = File(filesDir, CONFIG_FILE_NAME)
            val content = buildGeckoPrefsConfigYaml(preset, lowMemoryProfile)
            val existing = if (target.isFile) runCatching { target.readText(Charsets.UTF_8) }.getOrNull() else null
            if (existing != content) {
                target.writeText(content, Charsets.UTF_8)
            }
            target.absolutePath
        }.getOrNull()
    }
}

/**
 * Continuous, target-accumulating mouse-wheel smoother for Compose scrollable lists (e.g. Home).
 *
 * Consecutive wheel ticks add into [remainingPx] instead of restarting a fixed-duration tween,
 * and a single display-synced loop drains it via exponential damping before exiting at idle.
 */
class SmoothWheelAccumulator(
    private val dampingRate: Float = 16f,
    private val settleThresholdPx: Float = 0.5f,
    private val maxQueuedPx: Float = 3600f
) {
    var remainingPx: Float = 0f
        private set

    val isActive: Boolean
        get() = abs(remainingPx) >= settleThresholdPx

    /** Adds a wheel delta in pixels, resetting backlog immediately on direction reversal. */
    fun addImpulse(deltaPx: Float) {
        if (!deltaPx.isFinite() || deltaPx == 0f) return
        if (remainingPx != 0f && (remainingPx > 0f) != (deltaPx > 0f)) {
            remainingPx = 0f
        }
        remainingPx = (remainingPx + deltaPx).coerceIn(-maxQueuedPx, maxQueuedPx)
    }

    /** Advances by [dtSeconds] and returns the pixel delta to dispatch this frame. */
    fun step(dtSeconds: Float): Float {
        if (!isActive) {
            remainingPx = 0f
            return 0f
        }
        val clampedDt = dtSeconds.coerceIn(1f / 240f, 0.05f)
        val fraction = (1f - exp(-dampingRate * clampedDt)).coerceIn(0f, 1f)
        val rawStep = remainingPx * fraction
        return if (abs(remainingPx - rawStep) < settleThresholdPx) {
            val finalStep = remainingPx
            remainingPx = 0f
            finalStep
        } else {
            remainingPx -= rawStep
            rawStep
        }
    }

    fun reset() {
        remainingPx = 0f
    }
}
