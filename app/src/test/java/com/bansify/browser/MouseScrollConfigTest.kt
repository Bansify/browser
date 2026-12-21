package com.bansify.browser

import com.bansify.browser.browser.gecko.MouseScrollConfig
import com.bansify.browser.browser.gecko.SmoothWheelAccumulator
import java.nio.file.Files
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseScrollConfigTest {

    @Test
    fun computeGeckoWheelScrollFactorPx_overridesTinyFallbackAndClampsBounds() {
        // Simulates GeckoView's 12dp fallback on a 2x display.
        val fromFallback = MouseScrollConfig.computeGeckoWheelScrollFactorPx(
            density = 2f,
            scaledVerticalScrollFactorPx = 0f,
            listPreferredItemHeightPx = 24f
        )
        assertEquals(208f, fromFallback, 0.01f) // 104dp * 2

        // Respects larger OS scroll factor up to the 132dp ceiling.
        val clampedHigh = MouseScrollConfig.computeGeckoWheelScrollFactorPx(
            density = 2f,
            scaledVerticalScrollFactorPx = 999f,
            listPreferredItemHeightPx = 128f
        )
        assertEquals(264f, clampedHigh, 0.01f) // 132dp * 2

        // Handles invalid/zero density gracefully without NaN.
        val safeDefault = MouseScrollConfig.computeGeckoWheelScrollFactorPx(
            density = Float.NaN,
            scaledVerticalScrollFactorPx = -5f,
            listPreferredItemHeightPx = 0f
        )
        assertEquals(104f, safeDefault, 0.01f)
    }

    @Test
    fun buildGeckoSmoothScrollConfigYaml_enablesMsdPhysicsWithQuotedFloats() {
        val yaml = MouseScrollConfig.buildGeckoSmoothScrollConfigYaml()
        assertTrue(yaml.startsWith("prefs:\n"))
        assertTrue(yaml.contains("general.smoothScroll: true"))
        assertTrue(yaml.contains("general.smoothScroll.mouseWheel: true"))
        assertTrue(yaml.contains("general.smoothScroll.msdPhysics.enabled: true"))
        assertTrue(yaml.contains("general.smoothScroll.msdPhysics.slowdownMinDeltaRatio: \"1.3\""))
        assertTrue(yaml.contains("general.smoothScroll.currentVelocityWeighting: \"0.25\""))
        assertTrue(yaml.contains("general.smoothScroll.stopDecelerationWeighting: \"0.4\""))
    }

    @Test
    fun ensureScrollConfigFile_writesValidYamlIdempotently() {
        val tmpDir = Files.createTempDirectory("bansify_scroll_cfg").toFile()
        try {
            val path = MouseScrollConfig.ensureScrollConfigFile(tmpDir)
            assertNotNull(path)
            val file = java.io.File(path!!)
            assertTrue(file.isFile)
            val firstContent = file.readText(Charsets.UTF_8)
            val firstModified = file.lastModified()

            val secondPath = MouseScrollConfig.ensureScrollConfigFile(tmpDir)
            assertEquals(path, secondPath)
            assertEquals(firstContent, file.readText(Charsets.UTF_8))
            assertEquals(firstModified, file.lastModified())
        } finally {
            tmpDir.deleteRecursively()
        }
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
}
