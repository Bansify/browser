package com.bansify.browser.browser.gecko

import java.io.File
import kotlin.math.abs
import kotlin.math.exp

/**
 * Pure-Kotlin mouse-wheel & smooth-scroll tuning helpers shared by GeckoView initialization,
 * [com.bansify.browser.ui.gecko.BansifyGeckoView], and Compose desktop wheel handlers.
 *
 * Uses Gecko's native Mass-Spring-Damper (MSD) APZ smooth-scroll physics (matching Firefox
 * Desktop / Android Desktop behavior) instead of cancelling and restarting UI-thread animations
 * on each wheel tick.
 */
object MouseScrollConfig {

    private const val MIN_WHEEL_STEP_DP = 64f
    private const val RECOMMENDED_WHEEL_STEP_DP = 104f
    private const val MAX_WHEEL_STEP_DP = 132f
    private const val CONFIG_FILE_NAME = "geckoview-scroll-config.yaml"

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
     * Returns the minimal GeckoView YAML configuration enabling native APZ MSD smooth scrolling
     * for mouse wheels (zero changes to User-Agent, cookies, ETP, or web compatibility).
     */
    fun buildGeckoSmoothScrollConfigYaml(): String = buildString {
        appendLine("prefs:")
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

    /**
     * Writes [buildGeckoSmoothScrollConfigYaml] into [filesDir] only when missing or outdated,
     * returning the absolute path on success or `null` if storage is unavailable.
     */
    fun ensureScrollConfigFile(filesDir: File): String? {
        return runCatching {
            val target = File(filesDir, CONFIG_FILE_NAME)
            val content = buildGeckoSmoothScrollConfigYaml()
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
