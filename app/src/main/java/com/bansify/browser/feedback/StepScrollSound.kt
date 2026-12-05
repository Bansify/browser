package com.bansify.browser.feedback

import android.webkit.WebView
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Emits [event] once per [stepDp] of vertical scroll travel (default 120.dp).
 *
 * The accumulator lives in `remember`, so a fast fling ticks at a steady physical rate
 * and slows down audibly rather than firing on every frame.
 */
fun Modifier.stepScrollSound(
    event: SoundEvent = SoundEvent.SCROLL_PAGE,
    enabled: Boolean = true,
    stepDp: Dp = 120.dp
): Modifier = composed {
    val stepPx = with(LocalDensity.current) { stepDp.toPx() }.coerceAtLeast(1f)
    val travelled = remember(stepPx) { floatArrayOf(0f) }
    val connection = remember(stepPx, event, enabled) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!enabled) return Offset.Zero
                val dy = abs(consumed.y)
                if (dy > 0.5f) {
                    travelled[0] += dy
                    while (travelled[0] >= stepPx) {
                        travelled[0] -= stepPx
                        BansifySounds.play(
                            event = event,
                            settings = BansifyFeedback.currentSettings,
                            isIncognito = BansifyFeedback.isIncognitoActive
                        )
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                travelled[0] = 0f
                return super.onPostFling(consumed, available)
            }
        }
    }
    nestedScroll(connection)
}

/**
 * Emits [event] once per [stepDp] of horizontal scroll travel (default 120.dp),
 * used for horizontal carousels, tab strips, and filter rows.
 */
fun Modifier.horizontalStepScrollSound(
    event: SoundEvent = SoundEvent.SCROLL_HORIZONTAL,
    enabled: Boolean = true,
    stepDp: Dp = 120.dp
): Modifier = composed {
    val stepPx = with(LocalDensity.current) { stepDp.toPx() }.coerceAtLeast(1f)
    val travelled = remember(stepPx) { floatArrayOf(0f) }
    val connection = remember(stepPx, event, enabled) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!enabled) return Offset.Zero
                val dx = abs(consumed.x)
                if (dx > 0.5f) {
                    travelled[0] += dx
                    while (travelled[0] >= stepPx) {
                        travelled[0] -= stepPx
                        BansifySounds.play(
                            event = event,
                            settings = BansifyFeedback.currentSettings,
                            isIncognito = BansifyFeedback.isIncognitoActive
                        )
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                travelled[0] = 0f
                return super.onPostFling(consumed, available)
            }
        }
    }
    nestedScroll(connection)
}

/**
 * Attaches a distance-stepped scroll listener to a [WebView] so scrolling any web page
 * ticks once per [stepDp] of vertical travel without allocating inside the scroll callback.
 */
fun WebView.attachWebViewStepScrollSound(stepDp: Float = 120f) {
    val density = resources.displayMetrics.density.coerceAtLeast(1f)
    val stepPx = (stepDp * density).coerceAtLeast(1f)
    var accumulatedY = 0f
    var accumulatedX = 0f
    setOnScrollChangeListener { _, scrollX, scrollY, oldScrollX, oldScrollY ->
        val dy = abs(scrollY - oldScrollY).toFloat()
        val dx = abs(scrollX - oldScrollX).toFloat()
        if (dy > 0.5f) {
            accumulatedY += dy
            if (accumulatedY >= stepPx) {
                accumulatedY %= stepPx
                BansifySounds.play(
                    event = SoundEvent.SCROLL_PAGE,
                    settings = BansifyFeedback.currentSettings,
                    isIncognito = BansifyFeedback.isIncognitoActive
                )
            }
        }
        if (dx > 0.5f && dx > dy) {
            accumulatedX += dx
            if (accumulatedX >= stepPx) {
                accumulatedX %= stepPx
                BansifySounds.play(
                    event = SoundEvent.SCROLL_HORIZONTAL,
                    settings = BansifyFeedback.currentSettings,
                    isIncognito = BansifyFeedback.isIncognitoActive
                )
            }
        }
    }
}
