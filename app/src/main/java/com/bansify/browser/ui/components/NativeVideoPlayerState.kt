package com.bansify.browser.ui.components

import android.view.KeyEvent
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Volatile hook allowing [NativeVideoPlayerOverlay] to intercept hardware keyboard,
 * media keys, and Android TV D-pad remote events cleanly before browser shortcuts.
 */
@Volatile
var activeNativeVideoKeyHandler: ((KeyEvent) -> Boolean)? = null

enum class VideoAspectMode(val label: String, val shortLabel: String) {
    FIT("Fit screen", "FIT"),
    FILL("Fill / Crop", "FILL"),
    STRETCH("Stretch", "STR"),
    RATIO_16_9("16:9", "16:9"),
    RATIO_4_3("4:3", "4:3");

    fun next(): VideoAspectMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class VideoGestureKind {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME
}

enum class VideoSheetType {
    NONE,
    SPEED,
    AUDIO_AND_TIMER,
    DISPLAY_AND_CONTROLS
}

sealed interface VideoKeyAction {
    data object TogglePlayPause : VideoKeyAction
    data class SeekBy(val deltaMs: Int) : VideoKeyAction
    data class AdjustVolume(val deltaPercent: Int) : VideoKeyAction
    data object ToggleMute : VideoKeyAction
    data object StepSpeedDown : VideoKeyAction
    data object StepSpeedUp : VideoKeyAction
    data object CycleAspect : VideoKeyAction
    data object ToggleOrientation : VideoKeyAction
    data object ToggleLock : VideoKeyAction
    data object ToggleLoop : VideoKeyAction
    data object ToggleControls : VideoKeyAction
    data class JumpToFraction(val fraction: Float) : VideoKeyAction
    data object BackOrUnlock : VideoKeyAction
}

data class AbLoopState(
    val pointAMs: Int? = null,
    val pointBMs: Int? = null
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs

    val badgeLabel: String
        get() = when {
            isActive -> "A-B"
            pointAMs != null -> "A→"
            else -> "A-B"
        }

    fun shouldLoopBack(currentPosMs: Int): Boolean {
        val a = pointAMs ?: return false
        val b = pointBMs ?: return false
        return b > a && currentPosMs >= b
    }

    fun cycleNext(currentPosMs: Int, durationMs: Int): AbLoopState = when {
        pointAMs == null -> AbLoopState(pointAMs = currentPosMs.coerceAtLeast(0), pointBMs = null)
        pointBMs == null -> {
            val a = pointAMs
            if (currentPosMs > a + 500) {
                AbLoopState(pointAMs = a, pointBMs = currentPosMs)
            } else if (durationMs > a + 1_000) {
                AbLoopState(pointAMs = a, pointBMs = (a + 10_000).coerceAtMost(durationMs))
            } else {
                AbLoopState()
            }
        }
        else -> AbLoopState()
    }
}

val VIDEO_SPEED_PRESETS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
val VIDEO_SEEK_STEP_OPTIONS_MS = listOf(5_000, 10_000, 15_000, 30_000)
val VIDEO_AUDIO_BOOST_OPTIONS = listOf(100, 125, 150, 200)
val VIDEO_SLEEP_TIMER_OPTIONS_MIN = listOf(0, 15, 30, 45, 60)

fun formatSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return when {
        abs(rounded - rounded.toInt()) < 0.005f -> "${rounded.toInt()}x"
        abs((rounded * 10f) - (rounded * 10f).toInt()) < 0.01f -> String.format(Locale.US, "%.1fx", rounded)
        else -> String.format(Locale.US, "%.2fx", rounded)
    }
}

fun formatSeekDeltaBadge(deltaMs: Int): String {
    val sign = if (deltaMs >= 0) "+" else "-"
    val sec = abs(deltaMs) / 1000
    val m = sec / 60
    val s = sec % 60
    return if (m > 0) String.format(Locale.US, "%s%d:%02d", sign, m, s) else "$sign${s}s"
}

/**
 * Computes MX Player-style horizontal drag seek delta. Scales gracefully for short clips
 * and long movies alike (full container width sweeps up to ~90s or full clip if shorter).
 */
fun resolveHorizontalSeekDeltaMs(
    totalDragXPx: Float,
    containerWidthPx: Float,
    durationMs: Int
): Int {
    if (containerWidthPx <= 1f) return 0
    val fraction = (totalDragXPx / containerWidthPx).coerceIn(-1f, 1f)
    val spanMs = if (durationMs > 0) {
        durationMs.coerceIn(30_000, 180_000)
    } else {
        60_000
    }
    return (fraction * spanMs).roundToInt()
}

/**
 * Adjusts a normalized 0..1 vertical control value (volume or brightness).
 * Dragging UP (`deltaYPx < 0`) increases the value; dragging DOWN decreases it.
 */
fun resolveVerticalControlValue(
    startValue: Float,
    totalDragYPx: Float,
    containerHeightPx: Float
): Float {
    if (containerHeightPx <= 1f) return startValue.coerceIn(0f, 1f)
    val sensitivity = 0.72f
    val delta = (-totalDragYPx / (containerHeightPx * sensitivity))
    return (startValue + delta).coerceIn(0f, 1f)
}

/**
 * Computes target `(width, height)` in pixels for the inner video surface inside a container
 * `(containerW, containerH)` given natural video size `(videoW, videoH)` and [VideoAspectMode].
 */
fun computeVideoLayoutDimensions(
    containerW: Int,
    containerH: Int,
    videoW: Int,
    videoH: Int,
    mode: VideoAspectMode
): Pair<Int, Int> {
    if (containerW <= 0 || containerH <= 0) return containerW to containerH
    if (mode == VideoAspectMode.STRETCH) return containerW to containerH

    val naturalRatio = if (videoW > 0 && videoH > 0) {
        videoW.toFloat() / videoH.toFloat()
    } else {
        16f / 9f
    }
    val targetRatio = when (mode) {
        VideoAspectMode.FIT, VideoAspectMode.FILL -> naturalRatio
        VideoAspectMode.RATIO_16_9 -> 16f / 9f
        VideoAspectMode.RATIO_4_3 -> 4f / 3f
        VideoAspectMode.STRETCH -> containerW.toFloat() / containerH.toFloat()
    }
    val containerRatio = containerW.toFloat() / containerH.toFloat()
    return if (mode == VideoAspectMode.FILL) {
        if (targetRatio > containerRatio) {
            (containerH * targetRatio).roundToInt() to containerH
        } else {
            containerW to (containerW / targetRatio).roundToInt()
        }
    } else {
        if (targetRatio > containerRatio) {
            containerW to (containerW / targetRatio).roundToInt()
        } else {
            (containerH * targetRatio).roundToInt() to containerH
        }
    }
}

/**
 * Maps Desktop keyboard, media keys, and Android TV D-pad events into player actions.
 */
fun resolveVideoKeyAction(
    keyCode: Int,
    isShiftPressed: Boolean,
    isScreenLocked: Boolean,
    seekStepMs: Int = 10_000
): VideoKeyAction? {
    if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
        return VideoKeyAction.BackOrUnlock
    }
    if (isScreenLocked) {
        return if (keyCode == KeyEvent.KEYCODE_L && isShiftPressed) {
            VideoKeyAction.ToggleLock
        } else {
            VideoKeyAction.ToggleControls
        }
    }
    return when (keyCode) {
        KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_K,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> VideoKeyAction.TogglePlayPause
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE -> VideoKeyAction.TogglePlayPause
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_J,
        KeyEvent.KEYCODE_MEDIA_REWIND -> VideoKeyAction.SeekBy(-seekStepMs)
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_L -> if (isShiftPressed) VideoKeyAction.ToggleLock else VideoKeyAction.SeekBy(seekStepMs)
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> VideoKeyAction.SeekBy(seekStepMs)
        KeyEvent.KEYCODE_DPAD_UP -> VideoKeyAction.AdjustVolume(10)
        KeyEvent.KEYCODE_DPAD_DOWN -> VideoKeyAction.AdjustVolume(-10)
        KeyEvent.KEYCODE_M -> VideoKeyAction.ToggleMute
        KeyEvent.KEYCODE_LEFT_BRACKET -> VideoKeyAction.StepSpeedDown
        KeyEvent.KEYCODE_RIGHT_BRACKET -> VideoKeyAction.StepSpeedUp
        KeyEvent.KEYCODE_A -> VideoKeyAction.CycleAspect
        KeyEvent.KEYCODE_F,
        KeyEvent.KEYCODE_R -> VideoKeyAction.ToggleOrientation
        KeyEvent.KEYCODE_B -> VideoKeyAction.ToggleLoop
        KeyEvent.KEYCODE_0 -> VideoKeyAction.JumpToFraction(0f)
        KeyEvent.KEYCODE_1 -> VideoKeyAction.JumpToFraction(0.1f)
        KeyEvent.KEYCODE_2 -> VideoKeyAction.JumpToFraction(0.2f)
        KeyEvent.KEYCODE_3 -> VideoKeyAction.JumpToFraction(0.3f)
        KeyEvent.KEYCODE_4 -> VideoKeyAction.JumpToFraction(0.4f)
        KeyEvent.KEYCODE_5 -> VideoKeyAction.JumpToFraction(0.5f)
        KeyEvent.KEYCODE_6 -> VideoKeyAction.JumpToFraction(0.6f)
        KeyEvent.KEYCODE_7 -> VideoKeyAction.JumpToFraction(0.7f)
        KeyEvent.KEYCODE_8 -> VideoKeyAction.JumpToFraction(0.8f)
        KeyEvent.KEYCODE_9 -> VideoKeyAction.JumpToFraction(0.9f)
        else -> null
    }
}

fun stepPlaybackSpeed(currentSpeed: Float, direction: Int): Float {
    val closestIdx = VIDEO_SPEED_PRESETS.indices.minByOrNull { abs(VIDEO_SPEED_PRESETS[it] - currentSpeed) } ?: 3
    val targetIdx = (closestIdx + direction).coerceIn(0, VIDEO_SPEED_PRESETS.lastIndex)
    return VIDEO_SPEED_PRESETS[targetIdx]
}

fun formatRemainingMs(currentPosMs: Int, durationMs: Int): String {
    if (durationMs <= 0) return "-0:00"
    val rem = (durationMs - currentPosMs).coerceAtLeast(0)
    return "-${formatVideoDurationMs(rem)}"
}

fun formatSleepTimerShort(secondsLeft: Int): String {
    if (secondsLeft <= 0) return "Off"
    val mins = (secondsLeft + 59) / 60
    return "${mins}m"
}
