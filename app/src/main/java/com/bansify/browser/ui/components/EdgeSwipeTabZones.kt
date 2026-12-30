package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bansify.browser.browser.gecko.ScreenEdge
import com.bansify.browser.browser.gecko.isInwardEdgeSwipeTriggered
import com.bansify.browser.feedback.BansifyFeedback
import kotlin.math.abs

/**
 * Dual left/right edge inward-swipe overlays used to open the Tab Switcher from any tab or
 * return to the last active tab from the Tab Switcher without conflicting with card swipe-to-close
 * or vertical page scrolling in the center of the screen.
 */
@Composable
internal fun BoxScope.EdgeSwipeTabZones(
    enabled: Boolean,
    edgeWidth: Dp = 24.dp,
    heightFraction: Float = 0.72f,
    rightEdgeTestTag: String = "home_swipe_tab_switcher_zone",
    leftEdgeTestTag: String = "left_edge_swipe_tab_zone",
    onTrigger: () -> Unit
) {
    if (!enabled) return
    SingleEdgeSwipeZone(
        edge = ScreenEdge.LEFT,
        edgeWidth = edgeWidth,
        heightFraction = heightFraction,
        testTag = leftEdgeTestTag,
        modifier = Modifier.align(Alignment.CenterStart),
        onTrigger = onTrigger
    )
    SingleEdgeSwipeZone(
        edge = ScreenEdge.RIGHT,
        edgeWidth = edgeWidth,
        heightFraction = heightFraction,
        testTag = rightEdgeTestTag,
        modifier = Modifier.align(Alignment.CenterEnd),
        onTrigger = onTrigger
    )
}

@Composable
private fun SingleEdgeSwipeZone(
    edge: ScreenEdge,
    edgeWidth: Dp,
    heightFraction: Float,
    testTag: String,
    modifier: Modifier = Modifier,
    onTrigger: () -> Unit
) {
    var pullFraction by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxHeight(heightFraction)
            .width(edgeWidth)
            .pointerInput(edge, onTrigger) {
                val thresholdPx = 42.dp.toPx()
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Never hijack mouse drags over webpage vertical scrollbars on the right edge.
                    if (down.type == PointerType.Mouse) return@awaitEachGesture
                    var totalDx = 0f
                    var totalDy = 0f
                    var triggered = false
                    var lockedInward = false
                    pullFraction = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.isConsumed && !lockedInward) break

                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y

                        val absDx = abs(totalDx)
                        val absDy = abs(totalDy)
                        val movingInward = when (edge) {
                            ScreenEdge.RIGHT -> totalDx < 0f
                            ScreenEdge.LEFT -> totalDx > 0f
                        }

                        // Yield promptly to vertical scrolling or outward swipes.
                        if (!lockedInward && (absDy > touchSlop && absDy > absDx * 0.9f)) {
                            break
                        }
                        if (!lockedInward && absDx > touchSlop && movingInward && absDx > absDy * 1.2f) {
                            lockedInward = true
                        }
                        if (lockedInward && !triggered) {
                            change.consume()
                            pullFraction = (absDx / thresholdPx).coerceIn(0f, 1f)
                            if (isInwardEdgeSwipeTriggered(edge, totalDx, totalDy, thresholdPx)) {
                                triggered = true
                                pullFraction = 0f
                                BansifyFeedback.selection()
                                onTrigger()
                                break
                            }
                        }
                    }
                    pullFraction = 0f
                }
            }
            .testTag(testTag),
        contentAlignment = if (edge == ScreenEdge.LEFT) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        if (pullFraction > 0.08f) {
            val scale by animateFloatAsState(
                targetValue = (0.72f + 0.34f * pullFraction),
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "edge_swipe_arrow_scale"
            )
            val xOffsetDp = if (edge == ScreenEdge.LEFT) {
                (pullFraction * 18f).dp
            } else {
                (-pullFraction * 18f).dp
            }
            Surface(
                shape = CircleShape,
                color = if (pullFraction >= 0.9f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset(x = xOffsetDp)
                    .size(40.dp)
                    .scale(scale)
                    .alpha((pullFraction * 1.15f).coerceIn(0f, 1f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (edge == ScreenEdge.LEFT) {
                            Icons.AutoMirrored.Rounded.ArrowForward
                        } else {
                            Icons.AutoMirrored.Rounded.ArrowBack
                        },
                        contentDescription = "Swipe to switch tabs",
                        tint = if (pullFraction >= 0.9f) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
