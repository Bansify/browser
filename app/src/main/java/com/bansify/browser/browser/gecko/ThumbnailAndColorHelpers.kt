package com.bansify.browser.browser.gecko

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure crop-then-scale plan for tab thumbnails so tall portrait screens (19.5:9 / 20:9 / 21:9)
 * are top-cropped instead of squished vertically when rendered inside Tab Switcher cards.
 */
data class ThumbnailCropPlan(
    val cropWidth: Int,
    val cropHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int
)

fun computeThumbnailCropPlan(
    rawWidth: Int,
    rawHeight: Int,
    targetMaxWidth: Int = 440,
    maxAspectRatio: Float = 1.5f
): ThumbnailCropPlan {
    val safeW = max(1, rawWidth)
    val safeH = max(1, rawHeight)
    val maxCropH = max(1, (safeW * maxAspectRatio).toInt())
    val cropH = min(safeH, maxCropH)
    val scale = (targetMaxWidth.toFloat() / safeW.toFloat()).coerceIn(0.24f, 0.65f)
    val targetW = max(1, (safeW * scale).toInt())
    val targetH = max(1, (cropH * scale).toInt())
    return ThumbnailCropPlan(
        cropWidth = safeW,
        cropHeight = cropH,
        targetWidth = targetW,
        targetHeight = targetH
    )
}

/**
 * Computes a representative opaque ARGB background color from sampled pixels along the bottom
 * strip of a rendered webpage (ignoring nearly transparent pixels). Returns `null` when empty.
 */
fun pickDominantBottomEdgeColor(samplesArgb: IntArray): Int? {
    val opaque = samplesArgb.filter { ((it ushr 24) and 0xFF) >= 200 }
    if (opaque.isEmpty()) return null
    val rs = opaque.map { (it ushr 16) and 0xFF }.sorted()
    val gs = opaque.map { (it ushr 8) and 0xFF }.sorted()
    val bs = opaque.map { it and 0xFF }.sorted()
    val mid = rs.size / 2
    val r = rs[mid]
    val g = gs[mid]
    val b = bs[mid]
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Returns `true` when [argb] is bright enough to warrant dark system navigation bar icons.
 */
fun isLightArgbColor(argb: Int): Boolean {
    val r = ((argb ushr 16) and 0xFF) / 255.0
    val g = ((argb ushr 8) and 0xFF) / 255.0
    val b = (argb and 0xFF) / 255.0
    val luminance = (0.2126 * r) + (0.7152 * g) + (0.0722 * b)
    return luminance >= 0.52
}

/**
 * Pure gesture classifier for inward edge swipes that open/close the Tab Switcher without
 * conflicting with horizontal swipe-to-dismiss on Tab Switcher cards or vertical scrolling.
 */
enum class ScreenEdge { LEFT, RIGHT }

fun isInwardEdgeSwipeTriggered(
    edge: ScreenEdge,
    totalDx: Float,
    totalDy: Float,
    thresholdPx: Float
): Boolean {
    val absDx = abs(totalDx)
    val absDy = abs(totalDy)
    if (absDx < thresholdPx || absDx <= absDy * 1.45f) return false
    return when (edge) {
        ScreenEdge.RIGHT -> totalDx <= -thresholdPx
        ScreenEdge.LEFT -> totalDx >= thresholdPx
    }
}
