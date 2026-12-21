package com.bansify.browser

import com.bansify.browser.browser.gecko.ScreenEdge
import com.bansify.browser.browser.gecko.computeThumbnailCropPlan
import com.bansify.browser.browser.gecko.isInwardEdgeSwipeTriggered
import com.bansify.browser.browser.gecko.isLightArgbColor
import com.bansify.browser.browser.gecko.pickDominantBottomEdgeColor
import com.bansify.browser.data.BrowserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests covering distortion-free tab thumbnail cropping, webpage bottom navigation
 * bar color sampling/contrast, and non-conflicting inward edge-swipe classification.
 */
class UiPolishHelpersTest {

    @Test
    fun thumbnailCropPlan_tall20by9PhoneCropsTopWithoutSquishing() {
        val plan = computeThumbnailCropPlan(rawWidth = 1080, rawHeight = 2400, targetMaxWidth = 440, maxAspectRatio = 1.5f)
        assertEquals(1080, plan.cropWidth)
        assertEquals(1620, plan.cropHeight)
        val cropRatio = plan.cropHeight.toFloat() / plan.cropWidth.toFloat()
        val targetRatio = plan.targetHeight.toFloat() / plan.targetWidth.toFloat()
        assertEquals(cropRatio, targetRatio, 0.01f)
    }

    @Test
    fun thumbnailCropPlan_landscapeImagePreservesExactAspectRatio() {
        val plan = computeThumbnailCropPlan(rawWidth = 1920, rawHeight = 1080, targetMaxWidth = 440, maxAspectRatio = 1.5f)
        assertEquals(1920, plan.cropWidth)
        assertEquals(1080, plan.cropHeight)
        val rawRatio = 1080f / 1920f
        val targetRatio = plan.targetHeight.toFloat() / plan.targetWidth.toFloat()
        assertEquals(rawRatio, targetRatio, 0.01f)
    }

    @Test
    fun pickDominantBottomEdgeColor_ignoresTransparentAndUsesMedianRgb() {
        assertNull(pickDominantBottomEdgeColor(intArrayOf()))
        assertNull(pickDominantBottomEdgeColor(intArrayOf(0x00FFFFFF, 0x80123456.toInt())))

        val white = 0xFFFFFFFF.toInt()
        val dark = 0xFF131318.toInt()
        val picked = pickDominantBottomEdgeColor(intArrayOf(0x00000000, white, white, white, dark))
        assertNotNull(picked)
        assertEquals(white, picked)

        val pickedDark = pickDominantBottomEdgeColor(intArrayOf(dark, dark, dark, white, 0x00FFFFFF))
        assertEquals(dark, pickedDark)
    }

    @Test
    fun isLightArgbColor_classifiesNavIconContrastCorrectly() {
        assertTrue(isLightArgbColor(0xFFFFFFFF.toInt()))
        assertTrue(isLightArgbColor(0xFFF3F4F6.toInt()))
        assertFalse(isLightArgbColor(0xFF000000.toInt()))
        assertFalse(isLightArgbColor(0xFF131318.toInt()))
    }

    @Test
    fun edgeSwipeTrigger_requiresInwardHorizontalDominantDrag() {
        // Right edge requires leftward (-dx) drag
        assertTrue(isInwardEdgeSwipeTriggered(ScreenEdge.RIGHT, totalDx = -80f, totalDy = 10f, thresholdPx = 60f))
        assertFalse(isInwardEdgeSwipeTriggered(ScreenEdge.RIGHT, totalDx = 80f, totalDy = 0f, thresholdPx = 60f))
        assertFalse(isInwardEdgeSwipeTriggered(ScreenEdge.RIGHT, totalDx = -40f, totalDy = 0f, thresholdPx = 60f))
        assertFalse(isInwardEdgeSwipeTriggered(ScreenEdge.RIGHT, totalDx = -70f, totalDy = 65f, thresholdPx = 60f))

        // Left edge requires rightward (+dx) drag
        assertTrue(isInwardEdgeSwipeTriggered(ScreenEdge.LEFT, totalDx = 80f, totalDy = -12f, thresholdPx = 60f))
        assertFalse(isInwardEdgeSwipeTriggered(ScreenEdge.LEFT, totalDx = -80f, totalDy = 0f, thresholdPx = 60f))
        assertFalse(isInwardEdgeSwipeTriggered(ScreenEdge.LEFT, totalDx = 70f, totalDy = 70f, thresholdPx = 60f))
    }

    @Test
    fun browserSettings_edgeSwipeTabsDefaultsToTrue() {
        assertTrue(BrowserSettings().edgeSwipeTabsEnabled)
    }
}
