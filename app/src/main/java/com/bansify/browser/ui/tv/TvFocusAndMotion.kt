package com.bansify.browser.ui.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.ui.theme.LocalDeviceFormFactor
import kotlin.math.abs

/**
 * Unwraps [ContextWrapper] chains (e.g. `ContextThemeWrapper` created by Compose or themes)
 * so Android TV touch/scroll injection always finds the hosting [Activity].
 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Pure policy resolving whether a newly opened tab should default to desktop layout.
 * Honors both the global [BrowserSettings.defaultDesktopSite] toggle and the TV-specific
 * [BrowserSettings.tvForceDesktopSite] toggle while Android TV mode is active.
 */
fun shouldDefaultToDesktopSite(
    settings: BrowserSettings,
    isTvMode: Boolean
): Boolean = settings.defaultDesktopSite || (isTvMode && settings.tvForceDesktopSite)

/**
 * Pure policy controlling whether the Android TV virtual pointer overlay should be rendered.
 * In hybrid navigation mode, the pointer stays hidden on Home, overlays, and IME input,
 * and appears only on an active webpage after the user enters webpage navigation (`DPAD_DOWN`).
 */
fun shouldShowTvPointerOverlay(
    isTvMode: Boolean,
    pointerEnabled: Boolean,
    isNewTab: Boolean,
    overlayIsNone: Boolean,
    isHybridPointerActive: Boolean,
    isImePaused: Boolean
): Boolean = isTvMode &&
    pointerEnabled &&
    !isImePaused &&
    !isNewTab &&
    overlayIsNone &&
    isHybridPointerActive

/**
 * Pure policy indicating when hybrid pointer mode must automatically deactivate and hand
 * D-pad control back to native Compose focus rings.
 */
fun shouldDeactivateHybridPointer(
    isTvMode: Boolean,
    pointerEnabled: Boolean,
    isNewTab: Boolean,
    overlayIsNone: Boolean,
    isImePaused: Boolean
): Boolean = !isTvMode || !pointerEnabled || isNewTab || !overlayIsNone || isImePaused

/**
 * Returns true only when the pointer is at the top boundary of the webpage AND the webpage
 * has finished scrolling all the way back to the top (`scrollY <= 0`).
 */
fun shouldExitHybridPointerOnTopEdge(
    cursorY: Float,
    topEdgeThresholdY: Float,
    webScrollY: Int
): Boolean = cursorY <= topEdgeThresholdY && webScrollY <= 0

/**
 * Computes the safe initial Y position when entering a webpage from the header via `DPAD_DOWN`,
 * placing the pointer clearly below the toolbar inside the webpage viewport.
 */
fun computeHybridPointerSpawnY(
    headerHeightPx: Float,
    viewportHeightPx: Float,
    spawnOffsetPx: Float
): Float {
    if (viewportHeightPx <= 0f) return 0f
    val maxY = (viewportHeightPx - 1f).coerceAtLeast(0f)
    val minY = headerHeightPx.coerceIn(0f, maxY)
    return (minY + spawnOffsetPx.coerceAtLeast(0f)).coerceIn(minY, maxY)
}

/**
 * Accumulates sub-pixel / fractional wheel deltas across 60fps frames before dispatching a
 * mouse-wheel `ACTION_SCROLL` event.
 *
 * GeckoView's `PanZoomController` and Android `LazyColumn` quantize or drop tiny per-frame
 * deltas (~0.2 wheel units at 16ms). Retaining the remainder ensures smooth, consistent edge
 * auto-scrolling on budget TV boxes.
 */
class TvScrollAccumulator(
    private val pxPerWheelStep: Float = 48f,
    private val emitThresholdUnits: Float = 0.65f
) {
    private var remainderX: Float = 0f
    private var remainderY: Float = 0f

    data class WheelStep(val hScrollUnits: Float, val vScrollUnits: Float)

    fun accumulate(dxPx: Float, dyPx: Float): WheelStep? {
        if (dxPx == 0f && dyPx == 0f) return null
        val stepPx = pxPerWheelStep.coerceAtLeast(1f)
        val deltaXUnits = -dxPx / stepPx
        val deltaYUnits = -dyPx / stepPx

        if (deltaXUnits != 0f && remainderX != 0f && (deltaXUnits > 0f) != (remainderX > 0f)) {
            remainderX = 0f
        }
        if (deltaYUnits != 0f && remainderY != 0f && (deltaYUnits > 0f) != (remainderY > 0f)) {
            remainderY = 0f
        }

        remainderX += deltaXUnits
        remainderY += deltaYUnits

        val emitX = if (abs(remainderX) >= emitThresholdUnits) {
            val v = remainderX
            remainderX = 0f
            v
        } else {
            0f
        }
        val emitY = if (abs(remainderY) >= emitThresholdUnits) {
            val v = remainderY
            remainderY = 0f
            v
        } else {
            0f
        }

        return if (emitX != 0f || emitY != 0f) WheelStep(emitX, emitY) else null
    }

    fun reset() {
        remainderX = 0f
        remainderY = 0f
    }
}

/**
 * Adds a crisp 10-foot Android TV D-pad focus border and gentle scale lift when focused in
 * [DeviceFormFactor.ANDROID_TV] mode. Completely inert on phones, tablets, and desktop.
 */
fun Modifier.tvFocusRing(
    shape: Shape,
    accentColor: Color? = null,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled || LocalDeviceFormFactor.current != DeviceFormFactor.ANDROID_TV) {
        return@composed this
    }
    var hasFocus by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (hasFocus) 1.04f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tv_focus_scale"
    )
    val ringColor = accentColor ?: MaterialTheme.colorScheme.primary
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .onFocusChanged { hasFocus = it.hasFocus }
        .then(
            if (hasFocus) {
                Modifier.border(width = 2.4.dp, color = ringColor, shape = shape)
            } else {
                Modifier
            }
        )
}
