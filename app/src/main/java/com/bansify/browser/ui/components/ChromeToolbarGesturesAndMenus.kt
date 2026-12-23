package com.bansify.browser.ui.components

import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.bansify.browser.feedback.BansifyFeedback
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull

internal data class MenuRowHitTarget(
    val bounds: Rect,
    val enabled: Boolean,
    val onAction: () -> Unit
)

/**
 * Pure hit-testing helper shared by [OverflowMenuDragCoordinator] and [TabQuickMenuDragCoordinator].
 * Returns null whenever [pointerPos] is outside [menuBounds], over a gap/divider, or on a disabled row.
 */
internal fun resolveMenuHitKey(
    pointerPos: Offset,
    menuBounds: Rect?,
    targets: Map<String, MenuRowHitTarget>
): String? {
    if (menuBounds == null || !menuBounds.contains(pointerPos)) return null
    for ((key, target) in targets) {
        if (target.enabled && target.bounds.contains(pointerPos)) {
            return key
        }
    }
    return null
}

/**
 * Converts a composable's root-relative bounds into physical screen coordinates.
 * Needed when hit-testing across Activity and Popup windows (e.g. [ChromeTabQuickMenuPopup]).
 */
internal fun LayoutCoordinates.boundsOnScreen(hostView: View): Rect {
    val rootBounds = boundsInRoot()
    val loc = IntArray(2)
    hostView.getLocationOnScreen(loc)
    return Rect(
        left = rootBounds.left + loc[0],
        top = rootBounds.top + loc[1],
        right = rootBounds.right + loc[0],
        bottom = rootBounds.bottom + loc[1]
    )
}

internal fun LayoutCoordinates.originOnScreen(hostView: View): Offset {
    val rootPos = positionInRoot()
    val loc = IntArray(2)
    hostView.getLocationOnScreen(loc)
    return Offset(rootPos.x + loc[0], rootPos.y + loc[1])
}

/**
 * Coordinates exact bounds-based drag-to-select between the 3-dot toolbar button and [ChromeOverflowMenu].
 * Both live in the Activity window root coordinate space (`boundsInRoot()`).
 */
internal object OverflowMenuDragCoordinator {
    var menuBoundsInRoot: Rect? = null
    private val rowTargets = LinkedHashMap<String, MenuRowHitTarget>()
    var highlightedRowKey by mutableStateOf<String?>(null)

    fun registerRow(key: String, bounds: Rect, enabled: Boolean, onAction: () -> Unit) {
        rowTargets[key] = MenuRowHitTarget(bounds = bounds, enabled = enabled, onAction = onAction)
    }

    fun unregisterRow(key: String) {
        rowTargets.remove(key)
        if (highlightedRowKey == key) {
            highlightedRowKey = null
        }
    }

    fun resolveHitKey(pointerRootPos: Offset): String? {
        return resolveMenuHitKey(pointerRootPos, menuBoundsInRoot, rowTargets)
    }

    fun triggerKey(key: String?): Boolean {
        val target = key?.let { rowTargets[it] }
        highlightedRowKey = null
        if (target != null && target.enabled) {
            target.onAction()
            return true
        }
        return false
    }

    fun clear() {
        highlightedRowKey = null
        menuBoundsInRoot = null
        rowTargets.clear()
    }
}

/**
 * Coordinates exact screen-coordinate drag-to-select between the Tab switcher button
 * and the Popup-window [ChromeTabQuickMenuPopup].
 */
internal object TabQuickMenuDragCoordinator {
    var menuBoundsOnScreen: Rect? = null
    private val rowTargets = LinkedHashMap<String, MenuRowHitTarget>()
    var highlightedRowKey by mutableStateOf<String?>(null)

    fun registerRow(key: String, boundsOnScreen: Rect, enabled: Boolean, onAction: () -> Unit) {
        rowTargets[key] = MenuRowHitTarget(bounds = boundsOnScreen, enabled = enabled, onAction = onAction)
    }

    fun unregisterRow(key: String) {
        rowTargets.remove(key)
        if (highlightedRowKey == key) {
            highlightedRowKey = null
        }
    }

    fun resolveHitKey(pointerScreenPos: Offset): String? {
        return resolveMenuHitKey(pointerScreenPos, menuBoundsOnScreen, rowTargets)
    }

    fun triggerKey(key: String?): Boolean {
        val target = key?.let { rowTargets[it] }
        highlightedRowKey = null
        if (target != null && target.enabled) {
            target.onAction()
            return true
        }
        return false
    }

    fun clear() {
        highlightedRowKey = null
        menuBoundsOnScreen = null
        rowTargets.clear()
    }
}

/**
 * Full-header horizontal swipe modifier matching Chrome Android:
 * - Observes pointer events across the entire toolbar (address bar, buttons, or blank space).
 * - Only engages when movement is clearly horizontal and no popup/overflow menu is open.
 * - Immediately yields vertical drags (3-dot pull-down, tab button slide, address bar vertical swipe)
 *   and quick taps cleanly to child handlers.
 */
internal fun Modifier.chromeHeaderHorizontalSwipe(
    key: Any?,
    enabled: Boolean,
    onHorizontalDragOffset: (Float) -> Unit,
    onHorizontalDragEnd: (totalDx: Float, velocityX: Float) -> Unit
): Modifier = pointerInput(key, enabled) {
    if (!enabled) return@pointerInput
    val touchSlop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var totalDx = 0f
        var totalDy = 0f
        var lockedHorizontal = false
        var abortedVertical = false
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) {
                if (lockedHorizontal) {
                    val vx = velocityTracker.calculateVelocity().x
                    onHorizontalDragEnd(totalDx, vx)
                }
                break
            }

            velocityTracker.addPosition(change.uptimeMillis, change.position)
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y

            if (abortedVertical) continue

            if (!lockedHorizontal) {
                val absX = abs(totalDx)
                val absY = abs(totalDy)
                if (absX > touchSlop && absX > absY * 1.15f) {
                    lockedHorizontal = true
                    change.consume()
                    onHorizontalDragOffset(totalDx)
                } else if (absY > touchSlop && absY >= absX * 1.05f) {
                    abortedVertical = true
                }
            } else {
                change.consume()
                onHorizontalDragOffset(totalDx)
            }
        }
    }
}

/**
 * Chrome-style unified gesture detector for the Address Bar pill:
 * - Single tap -> opens Omnibox.
 * - Long press (hold) -> opens Address Bar Context Menu (Copy link, Move to bottom/top, Paste & Go, etc.).
 * - Swipe Up / Down -> opens the Tab Switcher (all tabs view).
 * (Horizontal tab swiping is handled smoothly across the entire header by [chromeHeaderHorizontalSwipe].)
 */
internal fun Modifier.chromeAddressBarGestures(
    key: Any?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeOpenAllTabs: () -> Unit
): Modifier = pointerInput(key) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val verticalThresholdPx = 28.dp.toPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var dragging = false
        var longPressed = false
        var canceledByParent = false

        val earlyResult = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                if (change.isConsumed) {
                    canceledByParent = true
                    return@withTimeoutOrNull false
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                if (hypot(totalDx, totalDy) > touchSlop) {
                    dragging = true
                    if (abs(totalDy) > abs(totalDx)) {
                        change.consume()
                    }
                    return@withTimeoutOrNull false
                }
            }
            false
        }

        if (canceledByParent) {
            return@awaitEachGesture
        }

        if (earlyResult == null && !dragging) {
            longPressed = true
            BansifyFeedback.selection()
            onLongPress()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }

        if (earlyResult == true && !dragging && !longPressed) {
            BansifyFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            if (change.isConsumed) {
                canceledByParent = true
                break
            }
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y
            if (abs(totalDy) > abs(totalDx)) {
                change.consume()
            }
        }

        if (!canceledByParent && abs(totalDy) > abs(totalDx) && abs(totalDy) >= verticalThresholdPx) {
            BansifyFeedback.selection()
            onSwipeOpenAllTabs()
        }
    }
}

/**
 * Chrome-style gesture detector for Toolbar buttons (Tab Counter & 3-Dot Overflow):
 * - Single tap -> calls [onTap].
 * - When [openMenuOnImmediateDrag] is `true` (3-dot button):
 *   Hold OR immediate drag opens the menu and performs exact bounds hit-testing under the finger.
 *   Moving outside menu bounds immediately clears highlight and selects nothing on release.
 * - When [openMenuOnImmediateDrag] is `false` (Tab Switcher button — matches Chrome):
 *   Quick tap OR immediate vertical slide opens the Tab Switcher screen ([onImmediateVerticalSlide]).
 *   Holding past the long-press timeout opens the Tab Quick Options popup with exact screen-space hit-testing.
 */
internal fun Modifier.chromeHoldOrDragMenuTrigger(
    key: Any?,
    openMenuOnImmediateDrag: Boolean,
    anchorOriginProvider: () -> Offset,
    onTap: () -> Unit,
    onImmediateVerticalSlide: (() -> Unit)? = null,
    onOpenMenu: () -> Unit,
    resolveHitKey: (Offset) -> String?,
    onHighlightKeyChange: (String?) -> Unit,
    onSelectKey: (String) -> Unit
): Modifier = pointerInput(key, openMenuOnImmediateDrag) {
    val touchSlop = viewConfiguration.touchSlop * 0.85f
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var menuOpened = false
        var currentHighlight: String? = null
        var canceledByParent = false

        val earlyResult = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                if (change.isConsumed) {
                    canceledByParent = true
                    return@withTimeoutOrNull false
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                val dist = hypot(totalDx, totalDy)
                if (dist > touchSlop) {
                    if (openMenuOnImmediateDrag) {
                        if (abs(totalDy) >= abs(totalDx) * 0.65f) {
                            change.consume()
                            menuOpened = true
                            BansifyFeedback.selection()
                            onOpenMenu()
                            return@withTimeoutOrNull false
                        }
                        // Horizontal move before menu opens yields to full-header tab swipe.
                        canceledByParent = true
                        return@withTimeoutOrNull false
                    } else {
                        if (abs(totalDy) > abs(totalDx) * 1.05f) {
                            // Chrome Tab button behavior: immediate tap-and-slide opens Tab Switcher screen.
                            change.consume()
                            BansifyFeedback.selection()
                            (onImmediateVerticalSlide ?: onTap).invoke()
                            while (true) {
                                val rest = awaitPointerEvent(PointerEventPass.Main)
                                if (rest.changes.none { it.pressed }) break
                            }
                            canceledByParent = true
                            return@withTimeoutOrNull false
                        }
                        // Horizontal move yields to full-header tab swipe.
                        canceledByParent = true
                        return@withTimeoutOrNull false
                    }
                }
            }
            false
        }

        if (canceledByParent) {
            return@awaitEachGesture
        }

        if (earlyResult == true && !menuOpened) {
            BansifyFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        if (earlyResult == null && !menuOpened) {
            menuOpened = true
            BansifyFeedback.selection()
            onOpenMenu()
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            change.consume()

            val pointerGlobalPos = anchorOriginProvider() + change.position
            val nextHitKey = resolveHitKey(pointerGlobalPos)
            if (nextHitKey != currentHighlight) {
                currentHighlight = nextHitKey
                if (nextHitKey != null) {
                    BansifyFeedback.dialTick()
                }
                onHighlightKeyChange(nextHitKey)
            }
        }

        val finalKey = currentHighlight
        onHighlightKeyChange(null)
        if (finalKey != null) {
            BansifyFeedback.click()
            onSelectKey(finalKey)
        }
    }
}
