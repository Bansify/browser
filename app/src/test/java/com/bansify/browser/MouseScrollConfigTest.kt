package com.bansify.browser

import android.view.InputDevice
import android.view.MotionEvent
import com.bansify.browser.browser.gecko.GeckoMouseInputCompat
import com.bansify.browser.browser.gecko.GeckoPrefsConfig
import com.bansify.browser.browser.gecko.SmoothWheelAccumulator
import com.bansify.browser.browser.gecko.WheelScrollPreset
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
    fun buildGeckoPrefsConfigYaml_defaultChromiumLikePresetIncludesVerifiedPrefsAndOmitsRemovedOrUnsafeOnes() {
        val yaml = GeckoPrefsConfig.buildGeckoPrefsConfigYaml()
        val activeLines = yaml.lines().filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        assertTrue(yaml.startsWith("prefs:\n"))
        // CHROMIUM_LIKE default (Bezier glide with momentum carry-over across rapid ticks)
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll: true" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.mouseWheel: true" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.msdPhysics.enabled: false" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.mouseWheel.durationMinMS: 140" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.mouseWheel.durationMaxMS: 280" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.durationToIntervalRatio: 200" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.currentVelocityWeighting: \"0.25\"" })
        assertTrue(activeLines.any { it.trim() == "general.smoothScroll.stopDecelerationWeighting: \"0.4\"" })
        // Verified GeckoView 162 HW video decode & process/eMMC tuning
        assertTrue(activeLines.any { it.trim() == "media.hardware-video-decoding.enabled: true" })
        assertTrue(activeLines.any { it.trim() == "media.hardware-video-decoding.force-enabled: true" })
        assertTrue(activeLines.any { it.trim() == "dom.ipc.processCount: 1" })
        assertTrue(activeLines.any { it.trim() == "browser.sessionstore.interval: 60000" })
        // Removed in Part A (keep Gecko defaults) & explicitly omitted prefs
        assertFalse(activeLines.any { it.contains("browser.low_commit_space_threshold_mb") })
        assertFalse(activeLines.any { it.contains("browser.cache.memory.capacity") })
        assertFalse(activeLines.any { it.contains("apz.android.chrome_fling_physics") })
        assertFalse(activeLines.any { it.contains("gfx.webrender.") })
        assertFalse(activeLines.any { it.contains("gfx.canvas.accelerated") })
        assertFalse(activeLines.any { it.contains("browser.tabs.unloadOnLowMemory") })
    }

    @Test
    fun buildGeckoPrefsConfigYaml_geckoMsdPresetPreservesOriginal13ScrollPrefs() {
        val yaml = GeckoPrefsConfig.buildGeckoPrefsConfigYaml(WheelScrollPreset.GECKO_MSD)
        val activeLines = yaml.lines().filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        val expectedMsd = listOf(
            "general.smoothScroll: true",
            "general.smoothScroll.mouseWheel: true",
            "general.smoothScroll.mouseWheel.durationMinMS: 100",
            "general.smoothScroll.mouseWheel.durationMaxMS: 220",
            "general.smoothScroll.msdPhysics.enabled: true",
            "general.smoothScroll.msdPhysics.continuousMotionMaxDeltaMS: 12",
            "general.smoothScroll.msdPhysics.motionBeginSpringConstant: 600",
            "general.smoothScroll.msdPhysics.regularSpringConstant: 650",
            "general.smoothScroll.msdPhysics.slowdownSpringConstant: 250",
            "general.smoothScroll.msdPhysics.slowdownMinDeltaMS: 25",
            "general.smoothScroll.msdPhysics.slowdownMinDeltaRatio: \"1.3\"",
            "general.smoothScroll.currentVelocityWeighting: \"0.25\"",
            "general.smoothScroll.stopDecelerationWeighting: \"0.4\""
        )
        expectedMsd.forEach { pref ->
            assertTrue("Missing GECKO_MSD pref: $pref", activeLines.any { it.trim() == pref })
        }
        assertFalse(activeLines.any { it.contains("browser.low_commit_space_threshold_mb") })
        assertFalse(activeLines.any { it.contains("browser.cache.memory.capacity") })
        assertFalse(activeLines.any { it.contains("apz.android.chrome_fling_physics") })
    }

    @Test
    fun ensurePrefsConfigFile_writesGeckoViewPrefsYamlIdempotentlyAndUpdatesOnPresetChange() {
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

            val msdPath = GeckoPrefsConfig.ensurePrefsConfigFile(tmpDir, WheelScrollPreset.GECKO_MSD)
            assertEquals(path, msdPath)
            val msdContent = file.readText(Charsets.UTF_8)
            assertTrue(msdContent.contains("general.smoothScroll.msdPhysics.enabled: true"))
            assertFalse(firstContent == msdContent)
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
    fun lowMemoryProfile_disablesFissionAndCapsCachesOnLowRamDevices() {
        val twoGb = 2L * 1024L * 1024L * 1024L
        val fourGb = 4L * 1024L * 1024L * 1024L
        val eightGb = 8L * 1024L * 1024L * 1024L

        assertTrue(GeckoPrefsConfig.shouldUseLowMemoryProfile(twoGb, isLowRamDevice = false))
        assertTrue(GeckoPrefsConfig.shouldUseLowMemoryProfile(fourGb, isLowRamDevice = false))
        assertTrue(GeckoPrefsConfig.shouldUseLowMemoryProfile(eightGb, isLowRamDevice = true))
        assertFalse(GeckoPrefsConfig.shouldUseLowMemoryProfile(eightGb, isLowRamDevice = false))
        assertFalse(GeckoPrefsConfig.shouldUseLowMemoryProfile(0L, isLowRamDevice = false))

        assertTrue(GeckoPrefsConfig.shouldSkipEagerPrewarm(twoGb, isLowRamDevice = false))
        assertTrue(GeckoPrefsConfig.shouldSkipEagerPrewarm(fourGb, isLowRamDevice = false))
        assertTrue(GeckoPrefsConfig.shouldSkipEagerPrewarm(eightGb, isLowRamDevice = true))
        assertFalse(GeckoPrefsConfig.shouldSkipEagerPrewarm(eightGb, isLowRamDevice = false))
        assertFalse(GeckoPrefsConfig.shouldSkipEagerPrewarm(0L, isLowRamDevice = false))

        val defaultLines = GeckoPrefsConfig.buildGeckoPrefsConfigYaml()
            .lines()
            .filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        assertFalse(defaultLines.any { it.contains("fission.autostart") })
        assertFalse(defaultLines.any { it.contains("dom.ipc.processPrelaunch.enabled") })

        val lowRamLines = GeckoPrefsConfig.buildGeckoPrefsConfigYaml(lowMemoryProfile = true)
            .lines()
            .filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        assertTrue(lowRamLines.any { it.trim() == "fission.autostart: false" })
        assertTrue(lowRamLines.any { it.trim() == "dom.ipc.processCount: 1" })
        assertTrue(lowRamLines.any { it.trim() == "dom.ipc.processPrelaunch.enabled: false" })
        assertTrue(lowRamLines.any { it.trim() == "dom.ipc.keepProcessesAlive.web: 0" })
        assertTrue(lowRamLines.any { it.trim() == "dom.ipc.keepProcessesAlive.privilegedabout: 0" })
        assertTrue(lowRamLines.any { it.trim() == "browser.sessionhistory.max_total_viewers: 0" })
        assertTrue(lowRamLines.any { it.trim() == "browser.sessionhistory.contentViewerTimeout: 30" })
        assertTrue(lowRamLines.any { it.trim() == "browser.sessionhistory.max_entries: 15" })
        assertTrue(lowRamLines.any { it.trim() == "browser.sessionstore.max_tabs_undo: 3" })
        assertTrue(lowRamLines.any { it.trim() == "image.mem.surfacecache.max_size_kb: 32768" })
        assertTrue(lowRamLines.any { it.trim() == "image.mem.surfacecache.min_expiration_ms: 10000" })
        assertTrue(lowRamLines.any { it.trim() == "media.memory_cache_max_size: 4096" })
        assertTrue(lowRamLines.any { it.trim() == "media.memory_caches_combined_limit_kb: 16384" })
        assertTrue(lowRamLines.any { it.trim() == "browser.cache.memory.max_entry_size: 2048" })
        assertTrue(lowRamLines.any { it.trim() == "javascript.options.compact_on_user_inactive: true" })
        assertTrue(lowRamLines.any { it.trim() == "javascript.options.compact_on_user_inactive_delay: 15000" })
    }

    @Test
    fun selectBackgroundTabIdsToEvict_evictsMoreAggressivelyInLowRamMode() {
        val candidates = listOf("old" to 100L, "mid" to 200L, "recent" to 300L)
        // TRIM_MEMORY_RUNNING_CRITICAL = 15: default keeps 2 warm; low-RAM keeps 0 warm.
        assertEquals(
            listOf("old"),
            SessionSecurityAndPolicy.selectBackgroundTabIdsToEvict(15, candidates, isLowRamMode = false)
        )
        assertEquals(
            listOf("recent", "mid", "old"),
            SessionSecurityAndPolicy.selectBackgroundTabIdsToEvict(15, candidates, isLowRamMode = true)
        )
        // TRIM_MEMORY_BACKGROUND = 40: default keeps 2 warm; low-RAM keeps 1 warm.
        assertEquals(
            listOf("mid", "old"),
            SessionSecurityAndPolicy.selectBackgroundTabIdsToEvict(40, candidates, isLowRamMode = true)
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
