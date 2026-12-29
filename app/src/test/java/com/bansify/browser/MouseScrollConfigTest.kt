package com.bansify.browser

import android.view.InputDevice
import android.view.MotionEvent
import com.bansify.browser.browser.gecko.GeckoMouseInputCompat
import com.bansify.browser.browser.gecko.GeckoPrefsConfig
import com.bansify.browser.browser.gecko.SmoothWheelAccumulator
import com.bansify.browser.browser.gecko.session.SessionSecurityAndPolicy
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.tv.shouldDefaultToDesktopSite
import java.nio.file.Files
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.geckoview.PanZoomController

class MouseScrollConfigTest {

    @Test
    fun computeGeckoWheelScrollFactorPx_overridesTinyFallbackAndClampsBounds() {
        // Simulates GeckoView's 12dp fallback on a 2x display.
        val fromFallback = GeckoPrefsConfig.computeGeckoWheelScrollFactorPx(
            density = 2f,
            scaledVerticalScrollFactorPx = 0f,
            listPreferredItemHeightPx = 24f
        )
        assertEquals(208f, fromFallback, 0.01f) // 104dp * 2

        // Respects larger OS scroll factor up to the 132dp ceiling.
        val clampedHigh = GeckoPrefsConfig.computeGeckoWheelScrollFactorPx(
            density = 2f,
            scaledVerticalScrollFactorPx = 999f,
            listPreferredItemHeightPx = 128f
        )
        assertEquals(264f, clampedHigh, 0.01f) // 132dp * 2

        // Handles invalid/zero density gracefully without NaN.
        val safeDefault = GeckoPrefsConfig.computeGeckoWheelScrollFactorPx(
            density = Float.NaN,
            scaledVerticalScrollFactorPx = -5f,
            listPreferredItemHeightPx = 0f
        )
        assertEquals(104f, safeDefault, 0.01f)
    }

    @Test
    fun buildGeckoPrefsConfigYaml_includesVerifiedPrefsAndOmitsUnsafeOrDeadOnes() {
        val yaml = GeckoPrefsConfig.buildGeckoPrefsConfigYaml()
        assertTrue(yaml.startsWith("prefs:\n"))
        // Smooth scroll MSD physics
        assertTrue(yaml.contains("general.smoothScroll: true"))
        assertTrue(yaml.contains("general.smoothScroll.mouseWheel: true"))
        assertTrue(yaml.contains("general.smoothScroll.msdPhysics.enabled: true"))
        assertTrue(yaml.contains("general.smoothScroll.msdPhysics.slowdownMinDeltaRatio: \"1.3\""))
        assertTrue(yaml.contains("general.smoothScroll.currentVelocityWeighting: \"0.25\""))
        assertTrue(yaml.contains("general.smoothScroll.stopDecelerationWeighting: \"0.4\""))
        // Verified GeckoView 162 HW video decode & memory/eMMC tuning
        assertTrue(yaml.contains("media.hardware-video-decoding.enabled: true"))
        assertTrue(yaml.contains("media.hardware-video-decoding.force-enabled: true"))
        assertTrue(yaml.contains("dom.ipc.processCount: 1"))
        assertTrue(yaml.contains("browser.sessionstore.interval: 60000"))
        assertTrue(yaml.contains("browser.cache.memory.capacity: 65536"))
        assertTrue(yaml.contains("browser.low_commit_space_threshold_mb: 512"))
        // Explicitly omitted (WebRender already on; GPU 2D canvas opt-in; desktop-only unload pref absent)
        assertFalse(yaml.lines().any { !it.trimStart().startsWith("#") && it.contains("gfx.webrender.") })
        assertFalse(yaml.lines().any { !it.trimStart().startsWith("#") && it.contains("gfx.canvas.accelerated") })
        assertFalse(yaml.lines().any { !it.trimStart().startsWith("#") && it.contains("browser.tabs.unloadOnLowMemory") })
    }

    @Test
    fun ensurePrefsConfigFile_writesGeckoViewPrefsYamlIdempotently() {
        val tmpDir = Files.createTempDirectory("bansify_prefs_cfg").toFile()
        try {
            val path = GeckoPrefsConfig.ensurePrefsConfigFile(tmpDir)
            assertNotNull(path)
            val file = java.io.File(path!!)
            assertEquals("geckoview-prefs.yaml", file.name)
            assertTrue(file.isFile)
            val firstContent = file.readText(Charsets.UTF_8)
            val firstModified = file.lastModified()

            val secondPath = GeckoPrefsConfig.ensurePrefsConfigFile(tmpDir)
            assertEquals(path, secondPath)
            assertEquals(firstContent, file.readText(Charsets.UTF_8))
            assertEquals(firstModified, file.lastModified())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun resolvePressureAdjustedSessionCapacity_reactsToLowAvailableRam() {
        val twoGb = 2L * 1024L * 1024L * 1024L
        // Healthy free RAM keeps base cap.
        assertEquals(
            4,
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = 4,
                totalRamBytes = twoGb,
                availableRamBytes = 900L * 1024L * 1024L,
                isLowMemory = false
            )
        )
        // Below 25% free drops to 3.
        assertEquals(
            3,
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = 4,
                totalRamBytes = twoGb,
                availableRamBytes = 420L * 1024L * 1024L,
                isLowMemory = false
            )
        )
        // Below 15% free or <256 MiB drops to 2.
        assertEquals(
            2,
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = 4,
                totalRamBytes = twoGb,
                availableRamBytes = 200L * 1024L * 1024L,
                isLowMemory = false
            )
        )
        // Android lowMemory flag forces minimum floor of 2.
        assertEquals(
            2,
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = 6,
                totalRamBytes = 4L * twoGb,
                availableRamBytes = 2L * twoGb,
                isLowMemory = true
            )
        )
        // Unknown RAM preserves base cap.
        assertEquals(
            4,
            SessionSecurityAndPolicy.resolvePressureAdjustedSessionCapacity(
                baseCapacity = 4,
                totalRamBytes = 0L,
                availableRamBytes = 0L,
                isLowMemory = false
            )
        )
    }

    @Test
    fun shouldDefaultToDesktopSite_defaultsTrueOnTvWithoutChangingPhoneBehavior() {
        val defaults = BrowserSettings()
        assertFalse(shouldDefaultToDesktopSite(defaults, isTvMode = false))
        assertTrue(shouldDefaultToDesktopSite(defaults, isTvMode = true))
        assertFalse(shouldDefaultToDesktopSite(defaults.copy(tvForceDesktopSite = false), isTvMode = true))
        assertTrue(shouldDefaultToDesktopSite(defaults.copy(defaultDesktopSite = true, tvForceDesktopSite = false), isTvMode = false))
    }

    @Test
    fun smoothWheelAccumulator_accumulatesAndDrainsSmoothly() {
        val acc = SmoothWheelAccumulator()
        assertFalse(acc.isActive)
        assertEquals(0f, acc.step(1f / 60f), 0.001f)

        acc.addImpulse(100f)
        acc.addImpulse(100f)
        assertTrue(acc.isActive)
        assertEquals(200f, acc.remainingPx, 0.01f)

        var totalMoved = 0f
        var frames = 0
        while (acc.isActive && frames < 120) {
            val delta = acc.step(1f / 60f)
            assertTrue(delta > 0f)
            totalMoved += delta
            frames++
        }
        assertFalse(acc.isActive)
        assertEquals(200f, totalMoved, 0.01f)
        assertTrue("Expected multi-frame glide, got $frames frames", frames in 5..60)
    }

    @Test
    fun smoothWheelAccumulator_resetsBacklogOnDirectionReversal() {
        val acc = SmoothWheelAccumulator()
        acc.addImpulse(300f)
        acc.addImpulse(-120f)
        assertEquals(-120f, acc.remainingPx, 0.01f)
        assertTrue(abs(acc.step(1f / 60f)) > 0f)
        assertTrue(acc.remainingPx < 0f)
    }

    @Test
    fun ensureDesktopMouseMode_disablesPanZoomControllerTvTouchOverride() {
        val field = PanZoomController::class.java.getDeclaredField("sTreatMouseAsTouch")
        field.isAccessible = true
        field.set(null, java.lang.Boolean.TRUE)

        assertTrue(GeckoMouseInputCompat.ensureDesktopMouseMode())
        assertEquals(java.lang.Boolean.FALSE, field.get(null))
    }

    @Test
    fun isHardwareMouseDescriptor_distinguishesMouseFromFingerAndTvTap() {
        assertTrue(
            GeckoMouseInputCompat.isHardwareMouseDescriptor(
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
                isMouseSource = true,
                isTouchscreenSource = false
            )
        )
        assertTrue(
            GeckoMouseInputCompat.isHardwareMouseDescriptor(
                toolType = MotionEvent.TOOL_TYPE_UNKNOWN,
                isMouseSource = true,
                isTouchscreenSource = false
            )
        )
        assertFalse(
            GeckoMouseInputCompat.isHardwareMouseDescriptor(
                toolType = MotionEvent.TOOL_TYPE_FINGER,
                isMouseSource = true,
                isTouchscreenSource = true
            )
        )
        assertFalse(
            GeckoMouseInputCompat.isHardwareMouseDescriptor(
                toolType = MotionEvent.TOOL_TYPE_UNKNOWN,
                isMouseSource = true,
                isTouchscreenSource = true
            )
        )
    }

    @Test
    fun shouldNormalizeMouseToolType_targetsOnlyUnknownMouseSourceEvents() {
        assertTrue(
            GeckoMouseInputCompat.shouldNormalizeMouseToolType(
                toolType = MotionEvent.TOOL_TYPE_UNKNOWN,
                isMouseSource = true,
                isTouchscreenSource = false
            )
        )
        assertFalse(
            GeckoMouseInputCompat.shouldNormalizeMouseToolType(
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
                isMouseSource = true,
                isTouchscreenSource = false
            )
        )
        assertFalse(
            GeckoMouseInputCompat.shouldNormalizeMouseToolType(
                toolType = MotionEvent.TOOL_TYPE_FINGER,
                isMouseSource = false,
                isTouchscreenSource = true
            )
        )
    }

    @Test
    fun shouldDismissTvPointerOnMotionEvent_ignoresSyntheticPointerEvents() {
        // Synthetic events from TvPointerController use deviceId = 0.
        assertFalse(
            GeckoMouseInputCompat.shouldDismissTvPointerOnMotionEvent(
                deviceId = 0,
                isMouseSource = true,
                actionMasked = MotionEvent.ACTION_HOVER_MOVE
            )
        )
        assertFalse(
            GeckoMouseInputCompat.shouldDismissTvPointerOnMotionEvent(
                deviceId = 3,
                isMouseSource = false,
                actionMasked = MotionEvent.ACTION_HOVER_MOVE
            )
        )
        assertTrue(
            GeckoMouseInputCompat.shouldDismissTvPointerOnMotionEvent(
                deviceId = 3,
                isMouseSource = true,
                actionMasked = MotionEvent.ACTION_HOVER_MOVE
            )
        )
        assertTrue(
            GeckoMouseInputCompat.shouldDismissTvPointerOnMotionEvent(
                deviceId = InputDevice.SOURCE_MOUSE, // positive device id stand-in
                isMouseSource = true,
                actionMasked = MotionEvent.ACTION_SCROLL
            )
        )
    }
}
