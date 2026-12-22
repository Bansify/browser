package com.bansify.browser

import android.content.ContextWrapper
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.tv.TvEdgeScrollDirection
import com.bansify.browser.ui.tv.TvPointerController
import com.bansify.browser.ui.tv.TvRemoteAction
import com.bansify.browser.ui.tv.TvScrollAccumulator
import com.bansify.browser.ui.tv.classifyTvHybridRemoteKey
import com.bansify.browser.ui.tv.classifyTvRemoteKey
import com.bansify.browser.ui.tv.computeHybridPointerSpawnY
import com.bansify.browser.ui.tv.findActivity
import com.bansify.browser.ui.tv.shouldDeactivateHybridPointer
import com.bansify.browser.ui.tv.shouldDefaultToDesktopSite
import com.bansify.browser.ui.tv.shouldExitHybridPointerOnTopEdge
import com.bansify.browser.ui.tv.shouldShowTvPointerOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit & Robolectric regression tests for Android TV mode:
 * desktop-default policy, fractional wheel scroll accumulation, remote key classification,
 * ContextWrapper unwrapping, and virtual pointer state safety.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TvModeHelpersTest {

    @Test
    fun shouldDefaultToDesktopSite_honorsGlobalAndTvToggle() {
        val neither = BrowserSettings(defaultDesktopSite = false, tvForceDesktopSite = false)
        assertFalse(shouldDefaultToDesktopSite(neither, isTvMode = false))
        assertFalse(shouldDefaultToDesktopSite(neither, isTvMode = true))

        val tvOnly = BrowserSettings(defaultDesktopSite = false, tvForceDesktopSite = true)
        assertFalse(shouldDefaultToDesktopSite(tvOnly, isTvMode = false))
        assertTrue(shouldDefaultToDesktopSite(tvOnly, isTvMode = true))

        val globalOnly = BrowserSettings(defaultDesktopSite = true, tvForceDesktopSite = false)
        assertTrue(shouldDefaultToDesktopSite(globalOnly, isTvMode = false))
        assertTrue(shouldDefaultToDesktopSite(globalOnly, isTvMode = true))

        val both = BrowserSettings(defaultDesktopSite = true, tvForceDesktopSite = true)
        assertTrue(shouldDefaultToDesktopSite(both, isTvMode = false))
        assertTrue(shouldDefaultToDesktopSite(both, isTvMode = true))
    }

    @Test
    fun scrollAccumulator_accumulatesSubThresholdDeltasAndEmitsCombinedStep() {
        val acc = TvScrollAccumulator(pxPerWheelStep = 48f, emitThresholdUnits = 0.65f)
        // 12px -> -0.25 wheel units (below 0.65 threshold)
        assertNull(acc.accumulate(0f, 12f))
        assertNull(acc.accumulate(0f, 12f))
        // Third frame hits -0.75 wheel units -> emits cleanly
        val step = acc.accumulate(0f, 12f)
        assertNotNull(step)
        assertEquals(0f, step!!.hScrollUnits, 0.001f)
        assertEquals(-0.75f, step.vScrollUnits, 0.001f)
        // Remainder cleared after emission
        assertNull(acc.accumulate(0f, 10f))
    }

    @Test
    fun scrollAccumulator_resetsRemainderOnDirectionReversalAndExplicitReset() {
        val acc = TvScrollAccumulator(pxPerWheelStep = 48f, emitThresholdUnits = 0.65f)
        assertNull(acc.accumulate(0f, 24f)) // -0.50
        // Reverse direction: must clear -0.50 instead of netting to 0
        assertNull(acc.accumulate(0f, -24f)) // +0.50
        val step = acc.accumulate(0f, -12f) // +0.75
        assertNotNull(step)
        assertEquals(0.75f, step!!.vScrollUnits, 0.001f)

        assertNull(acc.accumulate(24f, 0f))
        acc.reset()
        assertNull(acc.accumulate(12f, 0f))
    }

    @Test
    fun classifyTvRemoteKey_mapsAllTvShortcutsAndModeToggles() {
        assertEquals(TvRemoteAction.TOGGLE_POINTER_MODE, classifyTvRemoteKey(KeyEvent.KEYCODE_MENU, false, true, false))
        assertEquals(TvRemoteAction.TOGGLE_POINTER_MODE, classifyTvRemoteKey(KeyEvent.KEYCODE_INFO, false, false, true))
        assertEquals(TvRemoteAction.TOGGLE_POINTER_MODE, classifyTvRemoteKey(KeyEvent.KEYCODE_PROG_BLUE, false, true, false))
        assertEquals(TvRemoteAction.TOGGLE_POINTER_MODE, classifyTvRemoteKey(KeyEvent.KEYCODE_BUTTON_Y, false, true, false))

        assertEquals(TvRemoteAction.SCROLL_UP, classifyTvRemoteKey(KeyEvent.KEYCODE_CHANNEL_UP, false, false, false))
        assertEquals(TvRemoteAction.SCROLL_DOWN, classifyTvRemoteKey(KeyEvent.KEYCODE_CHANNEL_DOWN, false, false, false))
        assertEquals(TvRemoteAction.GO_BACK, classifyTvRemoteKey(KeyEvent.KEYCODE_MEDIA_REWIND, false, false, false))
        assertEquals(TvRemoteAction.GO_FORWARD, classifyTvRemoteKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, false, false, false))
        assertEquals(TvRemoteAction.OPEN_SEARCH, classifyTvRemoteKey(KeyEvent.KEYCODE_SEARCH, false, false, false))
        assertEquals(TvRemoteAction.TOGGLE_BOOKMARK, classifyTvRemoteKey(KeyEvent.KEYCODE_BOOKMARK, false, false, false))
        assertEquals(TvRemoteAction.TOGGLE_OVERFLOW_MENU, classifyTvRemoteKey(KeyEvent.KEYCODE_PROG_RED, false, false, false))
        assertEquals(TvRemoteAction.OPEN_TAB_SWITCHER, classifyTvRemoteKey(KeyEvent.KEYCODE_PROG_GREEN, false, false, false))
        assertEquals(TvRemoteAction.OPEN_TV_SETTINGS, classifyTvRemoteKey(KeyEvent.KEYCODE_PROG_YELLOW, false, false, false))
    }

    @Test
    fun classifyTvRemoteKey_yieldsDpadWhenImePausedOrPointerOffOrModified() {
        // Pointer ON, IME closed -> D-pad moves pointer & OK/Select clicks
        assertEquals(TvRemoteAction.POINTER_UP, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_UP, false, true, false))
        assertEquals(TvRemoteAction.POINTER_DOWN, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_DOWN, false, true, false))
        assertEquals(TvRemoteAction.POINTER_LEFT, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_LEFT, false, true, false))
        assertEquals(TvRemoteAction.POINTER_RIGHT, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_RIGHT, false, true, false))
        assertEquals(TvRemoteAction.POINTER_CLICK, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_CENTER, false, true, false))
        assertEquals(TvRemoteAction.POINTER_CLICK, classifyTvRemoteKey(KeyEvent.KEYCODE_BUTTON_SELECT, false, true, false))
        assertEquals(TvRemoteAction.POINTER_CLICK, classifyTvRemoteKey(KeyEvent.KEYCODE_ENTER, false, true, false))

        // IME paused -> D-pad & Enter pass through to TV keyboard
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_UP, false, true, true))
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_ENTER, false, true, true))

        // Pointer OFF (D-pad Focus mode) -> D-pad & Select pass through to Compose focus
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_RIGHT, false, false, false))
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_DPAD_CENTER, false, false, false))

        // System modifier -> always pass through
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_MENU, true, true, false))

        // Media volume / play-pause keys -> never hijacked
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_VOLUME_UP, false, true, false))
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_VOLUME_DOWN, false, true, false))
        assertEquals(TvRemoteAction.NONE, classifyTvRemoteKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, false, true, false))
    }

    @Test
    fun pointerController_clampsViewportNudgesSafelyAndGuardsOrphanCenterUp() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = TvPointerController(scope)
            controller.updateViewport(width = 1280f, height = 720f, offsetX = 0f, offsetY = 0f)
            assertEquals(640f, controller.cursorX, 0.5f)
            assertEquals(324f, controller.cursorY, 0.5f)

            controller.nudge(2000f, -900f)
            assertEquals(1280f, controller.cursorX, 0.001f)
            assertEquals(0f, controller.cursorY, 0.001f)

            // Orphan ACTION_UP without matching ACTION_DOWN must NOT synthesize a click
            assertFalse(controller.onCenterKeyUp(activity = null))

            controller.holdUp = true
            controller.holdRight = true
            controller.edgeScrollDir = TvEdgeScrollDirection.UP
            controller.isPressed = true
            controller.clearHeldDirections()
            assertFalse(controller.hasActiveDirection())
            assertEquals(TvEdgeScrollDirection.NONE, controller.edgeScrollDir)
            assertFalse(controller.isPressed)
            assertFalse(controller.onCenterKeyUp(activity = null))

            // Matching down -> up consumes cleanly
            controller.onCenterKeyDown(activity = null)
            assertTrue(controller.isPressed)
            assertTrue(controller.onCenterKeyUp(activity = null))
            assertFalse(controller.isPressed)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun findActivity_returnsNullForNonActivityWrappedApplicationContext() {
        val appContext = ApplicationProvider.getApplicationContext<android.content.Context>()
        val wrapped = ContextWrapper(ContextWrapper(appContext))
        assertNull(wrapped.findActivity())
    }

    @Test
    fun hybridRemoteKey_keepsDpadFocusOnHomeAndHeaderAndEntersOnDown() {
        // Home / non-webpage: D-pad stays native focus rings
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_DOWN, false, true, false, isWebPage = false, isHybridPointerActive = false)
        )
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_RIGHT, false, true, false, isWebPage = false, isHybridPointerActive = true)
        )

        // Webpage header state: only DPAD_DOWN enters hybrid pointer mode
        assertEquals(
            TvRemoteAction.ENTER_HYBRID_POINTER,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_DOWN, false, true, false, isWebPage = true, isHybridPointerActive = false)
        )
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_LEFT, false, true, false, isWebPage = true, isHybridPointerActive = false)
        )
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_RIGHT, false, true, false, isWebPage = true, isHybridPointerActive = false)
        )
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_CENTER, false, true, false, isWebPage = true, isHybridPointerActive = false)
        )

        // Webpage hybrid pointer active: all D-pad & OK drive pointer
        assertEquals(
            TvRemoteAction.POINTER_UP,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_UP, false, true, false, isWebPage = true, isHybridPointerActive = true)
        )
        assertEquals(
            TvRemoteAction.POINTER_CLICK,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_CENTER, false, true, false, isWebPage = true, isHybridPointerActive = true)
        )

        // Pure D-pad mode (pointerEnabled = false): DPAD_DOWN never activates pointer
        assertEquals(
            TvRemoteAction.NONE,
            classifyTvHybridRemoteKey(KeyEvent.KEYCODE_DPAD_DOWN, false, false, false, isWebPage = true, isHybridPointerActive = false)
        )
    }

    @Test
    fun hybridPointerPolicy_blocksHeaderExitUntilScrolledToTopAndClampsSpawn() {
        assertFalse(shouldExitHybridPointerOnTopEdge(cursorY = 120f, topEdgeThresholdY = 150f, webScrollY = 240))
        assertFalse(shouldExitHybridPointerOnTopEdge(cursorY = 220f, topEdgeThresholdY = 150f, webScrollY = 0))
        assertTrue(shouldExitHybridPointerOnTopEdge(cursorY = 120f, topEdgeThresholdY = 150f, webScrollY = 0))

        assertEquals(160f, computeHybridPointerSpawnY(headerHeightPx = 112f, viewportHeightPx = 1080f, spawnOffsetPx = 48f), 0.001f)
        assertEquals(719f, computeHybridPointerSpawnY(headerHeightPx = 800f, viewportHeightPx = 720f, spawnOffsetPx = 48f), 0.001f)

        assertFalse(shouldShowTvPointerOverlay(true, true, isNewTab = true, overlayIsNone = true, isHybridPointerActive = true, isImePaused = false))
        assertFalse(shouldShowTvPointerOverlay(true, true, isNewTab = false, overlayIsNone = false, isHybridPointerActive = true, isImePaused = false))
        assertFalse(shouldShowTvPointerOverlay(true, true, isNewTab = false, overlayIsNone = true, isHybridPointerActive = false, isImePaused = false))
        assertTrue(shouldShowTvPointerOverlay(true, true, isNewTab = false, overlayIsNone = true, isHybridPointerActive = true, isImePaused = false))

        assertTrue(shouldDeactivateHybridPointer(true, true, isNewTab = true, overlayIsNone = true, isImePaused = false))
        assertTrue(shouldDeactivateHybridPointer(true, true, isNewTab = false, overlayIsNone = false, isImePaused = false))
        assertTrue(shouldDeactivateHybridPointer(true, true, isNewTab = false, overlayIsNone = true, isImePaused = true))
        assertFalse(shouldDeactivateHybridPointer(true, true, isNewTab = false, overlayIsNone = true, isImePaused = false))
    }

    @Test
    fun hybridPointerController_enterAndExitClampsBelowHeader() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = TvPointerController(scope)
            controller.updateViewport(width = 1280f, height = 720f, offsetX = 0f, offsetY = 0f)
            controller.webTopBoundPx = 100f
            assertFalse(controller.isHybridPointerActive)
            assertFalse(controller.isCursorVisible)

            controller.enterHybridWebPointer(activity = null, spawnOffsetPx = 40f)
            assertTrue(controller.isHybridPointerActive)
            assertTrue(controller.isCursorVisible)
            assertEquals(640f, controller.cursorX, 0.001f)
            assertEquals(140f, controller.cursorY, 0.001f)

            // Cannot drift over header while hybrid mode is active
            controller.nudge(0f, -500f)
            assertEquals(100f, controller.cursorY, 0.001f)

            controller.exitHybridWebPointer()
            assertFalse(controller.isHybridPointerActive)
            assertFalse(controller.isCursorVisible)
        } finally {
            scope.cancel()
        }
    }
}
