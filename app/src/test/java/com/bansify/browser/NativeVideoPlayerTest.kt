package com.bansify.browser

import android.view.KeyEvent
import com.bansify.browser.ui.components.AbLoopState
import com.bansify.browser.ui.components.VideoAspectMode
import com.bansify.browser.ui.components.VideoKeyAction
import com.bansify.browser.ui.components.computeVideoLayoutDimensions
import com.bansify.browser.ui.components.formatRemainingMs
import com.bansify.browser.ui.components.formatSeekDeltaBadge
import com.bansify.browser.ui.components.formatSleepTimerShort
import com.bansify.browser.ui.components.formatSpeedLabel
import com.bansify.browser.ui.components.resolveHorizontalSeekDeltaMs
import com.bansify.browser.ui.components.resolveVerticalControlValue
import com.bansify.browser.ui.components.resolveVideoKeyAction
import com.bansify.browser.ui.components.stepPlaybackSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeVideoPlayerTest {

    @Test
    fun resolveHorizontalSeekDeltaMs_scalesAndClampsGracefully() {
        // Short clip clamps span to 30s minimum
        assertEquals(15_000, resolveHorizontalSeekDeltaMs(500f, 1000f, 10_000))
        // Long movie clamps span to 180s max
        assertEquals(90_000, resolveHorizontalSeekDeltaMs(500f, 1000f, 7_200_000))
        assertEquals(-90_000, resolveHorizontalSeekDeltaMs(-500f, 1000f, 7_200_000))
        // Extreme drag clamps to full span
        assertEquals(180_000, resolveHorizontalSeekDeltaMs(3000f, 1000f, 7_200_000))
        // Unknown duration falls back to 60s span
        assertEquals(30_000, resolveHorizontalSeekDeltaMs(500f, 1000f, 0))
        // Zero container width never crashes
        assertEquals(0, resolveHorizontalSeekDeltaMs(200f, 0f, 60_000))
    }

    @Test
    fun resolveVerticalControlValue_upIncreasesDownDecreasesAndClamps() {
        val increased = resolveVerticalControlValue(0.5f, -360f, 1000f)
        assertTrue(increased > 0.9f && increased <= 1.0f)
        val decreased = resolveVerticalControlValue(0.5f, 360f, 1000f)
        assertTrue(decreased < 0.1f && decreased >= 0.0f)
        assertEquals(1.0f, resolveVerticalControlValue(0.8f, -900f, 1000f), 0.001f)
        assertEquals(0.0f, resolveVerticalControlValue(0.2f, 900f, 1000f), 0.001f)
    }

    @Test
    fun computeVideoLayoutDimensions_handlesAllAspectModes() {
        // 1920x1080 video inside 2400x1080 ultrawide phone
        assertEquals(1920 to 1080, computeVideoLayoutDimensions(2400, 1080, 1920, 1080, VideoAspectMode.FIT))
        assertEquals(2400 to 1350, computeVideoLayoutDimensions(2400, 1080, 1920, 1080, VideoAspectMode.FILL))
        assertEquals(2400 to 1080, computeVideoLayoutDimensions(2400, 1080, 1920, 1080, VideoAspectMode.STRETCH))
        assertEquals(1920 to 1080, computeVideoLayoutDimensions(2400, 1080, 1000, 1000, VideoAspectMode.RATIO_16_9))
        assertEquals(1440 to 1080, computeVideoLayoutDimensions(2400, 1080, 1920, 1080, VideoAspectMode.RATIO_4_3))
    }

    @Test
    fun abLoopState_cyclesSetsAndTriggersLoopBack() {
        val initial = AbLoopState()
        assertFalse(initial.isActive)
        assertEquals("A-B", initial.badgeLabel)

        val withA = initial.cycleNext(10_000, 120_000)
        assertEquals(10_000, withA.pointAMs)
        assertNull(withA.pointBMs)
        assertEquals("A→", withA.badgeLabel)

        val withAB = withA.cycleNext(25_000, 120_000)
        assertTrue(withAB.isActive)
        assertFalse(withAB.shouldLoopBack(24_999))
        assertTrue(withAB.shouldLoopBack(25_000))
        assertTrue(withAB.shouldLoopBack(30_000))

        val cleared = withAB.cycleNext(26_000, 120_000)
        assertNull(cleared.pointAMs)
        assertNull(cleared.pointBMs)
        assertFalse(cleared.isActive)
    }

    @Test
    fun resolveVideoKeyAction_supportsDesktopTvAndLockGuard() {
        assertEquals(VideoKeyAction.TogglePlayPause, resolveVideoKeyAction(KeyEvent.KEYCODE_SPACE, false, false))
        assertEquals(VideoKeyAction.TogglePlayPause, resolveVideoKeyAction(KeyEvent.KEYCODE_K, false, false))
        assertEquals(VideoKeyAction.SeekBy(-15_000), resolveVideoKeyAction(KeyEvent.KEYCODE_DPAD_LEFT, false, false, 15_000))
        assertEquals(VideoKeyAction.SeekBy(15_000), resolveVideoKeyAction(KeyEvent.KEYCODE_DPAD_RIGHT, false, false, 15_000))
        assertEquals(VideoKeyAction.AdjustVolume(10), resolveVideoKeyAction(KeyEvent.KEYCODE_DPAD_UP, false, false))
        assertEquals(VideoKeyAction.AdjustVolume(-10), resolveVideoKeyAction(KeyEvent.KEYCODE_DPAD_DOWN, false, false))
        assertEquals(VideoKeyAction.ToggleMute, resolveVideoKeyAction(KeyEvent.KEYCODE_M, false, false))
        assertEquals(VideoKeyAction.StepSpeedDown, resolveVideoKeyAction(KeyEvent.KEYCODE_LEFT_BRACKET, false, false))
        assertEquals(VideoKeyAction.StepSpeedUp, resolveVideoKeyAction(KeyEvent.KEYCODE_RIGHT_BRACKET, false, false))
        assertEquals(VideoKeyAction.CycleAspect, resolveVideoKeyAction(KeyEvent.KEYCODE_A, false, false))
        assertEquals(VideoKeyAction.ToggleLoop, resolveVideoKeyAction(KeyEvent.KEYCODE_B, false, false))
        assertEquals(VideoKeyAction.ToggleOrientation, resolveVideoKeyAction(KeyEvent.KEYCODE_F, false, false))
        assertEquals(VideoKeyAction.JumpToFraction(0.5f), resolveVideoKeyAction(KeyEvent.KEYCODE_5, false, false))
        assertEquals(VideoKeyAction.ToggleLock, resolveVideoKeyAction(KeyEvent.KEYCODE_L, true, false))

        // While locked, non-unlock keys only reveal unlock pill
        assertEquals(VideoKeyAction.ToggleControls, resolveVideoKeyAction(KeyEvent.KEYCODE_SPACE, false, true))
        assertEquals(VideoKeyAction.ToggleLock, resolveVideoKeyAction(KeyEvent.KEYCODE_L, true, true))
        assertEquals(VideoKeyAction.BackOrUnlock, resolveVideoKeyAction(KeyEvent.KEYCODE_BACK, false, true))
        assertNull(resolveVideoKeyAction(KeyEvent.KEYCODE_Z, false, false))
    }

    @Test
    fun speedAndFormattingHelpers_produceExpectedOutput() {
        assertEquals(1.25f, stepPlaybackSpeed(1.0f, 1), 0.001f)
        assertEquals(0.75f, stepPlaybackSpeed(1.0f, -1), 0.001f)
        assertEquals(0.25f, stepPlaybackSpeed(0.25f, -1), 0.001f)
        assertEquals(3.0f, stepPlaybackSpeed(3.0f, 1), 0.001f)

        assertEquals("1x", formatSpeedLabel(1.0f))
        assertEquals("1.5x", formatSpeedLabel(1.5f))
        assertEquals("1.25x", formatSpeedLabel(1.25f))
        assertEquals("+10s", formatSeekDeltaBadge(10_000))
        assertEquals("-1:05", formatSeekDeltaBadge(-65_000))
        assertEquals("-1:30", formatRemainingMs(30_000, 120_000))
        assertEquals("Off", formatSleepTimerShort(0))
        assertEquals("1m", formatSleepTimerShort(1))
        assertEquals("15m", formatSleepTimerShort(900))
    }
}
