package com.bansify.browser.ui.tv

import android.app.Activity
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.viewmodel.BrowserViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class TvEdgeScrollDirection {
    NONE, UP, DOWN, LEFT, RIGHT
}

@Stable
class TvPointerController(
    private val scope: CoroutineScope
) {
    var cursorX by mutableFloatStateOf(480f)
    var cursorY by mutableFloatStateOf(270f)
    var viewportWidth by mutableFloatStateOf(0f)
    var viewportHeight by mutableFloatStateOf(0f)
    var windowOffsetX by mutableFloatStateOf(0f)
    var windowOffsetY by mutableFloatStateOf(0f)

    var isCursorVisible by mutableStateOf(false)
    var isHybridPointerActive by mutableStateOf(false)
    var webTopBoundPx by mutableFloatStateOf(0f)
    var isPressed by mutableStateOf(false)
    var clickRippleToken by mutableIntStateOf(0)
    var edgeScrollDir by mutableStateOf(TvEdgeScrollDirection.NONE)
    var isImePaused by mutableStateOf(false)
    var lastActivityMs by mutableLongStateOf(SystemClock.uptimeMillis())

    var holdUp by mutableStateOf(false)
    var holdDown by mutableStateOf(false)
    var holdLeft by mutableStateOf(false)
    var holdRight by mutableStateOf(false)
    internal var holdStartMs: Long = 0L

    private var longPressJob: Job? = null
    private var longPressTriggered = false
    private var centerDownConsumed = false
    private var initializedPosition = false
    private val scrollAccumulator = TvScrollAccumulator()
    private var pendingDownView: View? = null
    private var pendingDownTime: Long = 0L
    private var pendingDownX: Float = 0f
    private var pendingDownY: Float = 0f
    private var pendingUpRunnable: Runnable? = null

    fun updateViewport(width: Float, height: Float, offsetX: Float, offsetY: Float) {
        if (width <= 0f || height <= 0f) return
        viewportWidth = width
        viewportHeight = height
        windowOffsetX = offsetX
        windowOffsetY = offsetY
        if (!initializedPosition) {
            cursorX = width * 0.5f
            cursorY = height * 0.45f
            initializedPosition = true
        } else {
            cursorX = cursorX.coerceIn(0f, width)
            cursorY = cursorY.coerceIn(0f, height)
        }
    }

    fun clearHeldDirections() {
        holdUp = false
        holdDown = false
        holdLeft = false
        holdRight = false
        holdStartMs = 0L
        edgeScrollDir = TvEdgeScrollDirection.NONE
        isPressed = false
        centerDownConsumed = false
        longPressTriggered = false
        longPressJob?.cancel()
        longPressJob = null
        scrollAccumulator.reset()
        cancelPendingTouch()
    }

    fun wakeCursor() {
        lastActivityMs = SystemClock.uptimeMillis()
        isCursorVisible = true
    }

    fun enterHybridWebPointer(activity: Activity? = null, spawnOffsetPx: Float = 0f) {
        isHybridPointerActive = true
        if (viewportWidth > 0f && viewportHeight > 0f) {
            cursorX = viewportWidth * 0.5f
            cursorY = computeHybridPointerSpawnY(
                headerHeightPx = webTopBoundPx,
                viewportHeightPx = viewportHeight,
                spawnOffsetPx = spawnOffsetPx
            )
            initializedPosition = true
        }
        wakeCursor()
        dispatchHoverMove(activity)
    }

    fun exitHybridWebPointer() {
        isHybridPointerActive = false
        isCursorVisible = false
        clearHeldDirections()
    }

    fun hasActiveDirection(): Boolean = holdUp || holdDown || holdLeft || holdRight

    fun nudge(dx: Float, dy: Float, activity: Activity? = null) {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return
        val minY = if (isHybridPointerActive) webTopBoundPx.coerceIn(0f, viewportHeight) else 0f
        val nextX = (cursorX + dx).coerceIn(0f, viewportWidth)
        val nextY = (cursorY + dy).coerceIn(minY, viewportHeight)
        if (nextX != cursorX || nextY != cursorY) {
            cursorX = nextX
            cursorY = nextY
            dispatchHoverMove(activity)
        }
    }

    private fun cancelPendingTouch() {
        val view = pendingDownView
        val runnable = pendingUpRunnable
        if (view != null && runnable != null) {
            runCatching { view.removeCallbacks(runnable) }
            val now = SystemClock.uptimeMillis()
            runCatching {
                val cancelEvent = MotionEvent.obtain(
                    pendingDownTime, now, MotionEvent.ACTION_CANCEL,
                    pendingDownX, pendingDownY, 0
                ).apply {
                    source = InputDevice.SOURCE_TOUCHSCREEN
                }
                view.dispatchTouchEvent(cancelEvent)
                cancelEvent.recycle()
            }
        }
        pendingDownView = null
        pendingUpRunnable = null
    }

    private fun dispatchHoverMove(activity: Activity?) {
        val decorView = activity?.window?.decorView ?: return
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val now = SystemClock.uptimeMillis()
        runCatching {
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
            )
            val coords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    this.x = x
                    this.y = y
                }
            )
            val hover = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_HOVER_MOVE,
                1, props, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0
            )
            decorView.dispatchGenericMotionEvent(hover)
            hover.recycle()
        }
    }

    private fun dispatchTimedTouch(activity: Activity?, durationMs: Long) {
        val decorView = activity?.window?.decorView ?: return
        cancelPendingTouch()
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val downTime = SystemClock.uptimeMillis()
        runCatching {
            val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            decorView.dispatchTouchEvent(down)
            down.recycle()
        }
        pendingDownView = decorView
        pendingDownTime = downTime
        pendingDownX = x
        pendingDownY = y
        val upRunnable = Runnable {
            pendingDownView = null
            pendingUpRunnable = null
            runCatching {
                val upTime = SystemClock.uptimeMillis()
                val up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0).apply {
                    source = InputDevice.SOURCE_TOUCHSCREEN
                }
                decorView.dispatchTouchEvent(up)
                up.recycle()
            }
        }
        pendingUpRunnable = upRunnable
        decorView.postDelayed(upRunnable, durationMs)
    }

    fun dispatchTap(activity: Activity?) {
        dispatchTimedTouch(activity, durationMs = 32L)
    }

    fun dispatchLongPress(activity: Activity?) {
        dispatchTimedTouch(activity, durationMs = 620L)
    }

    fun dispatchScroll(activity: Activity?, dxPx: Float, dyPx: Float) {
        val step = scrollAccumulator.accumulate(dxPx, dyPx) ?: return
        sendScrollEvent(activity, step.hScrollUnits, step.vScrollUnits)
    }

    fun dispatchScrollImmediate(activity: Activity?, dxPx: Float, dyPx: Float) {
        scrollAccumulator.reset()
        sendScrollEvent(activity, -dxPx / 48f, -dyPx / 48f)
    }

    private fun sendScrollEvent(activity: Activity?, hUnits: Float, vUnits: Float) {
        if (hUnits == 0f && vUnits == 0f) return
        val decorView = activity?.window?.decorView ?: return
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val now = SystemClock.uptimeMillis()
        runCatching {
            val props = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    toolType = MotionEvent.TOOL_TYPE_MOUSE
                }
            )
            val coords = arrayOf(
                MotionEvent.PointerCoords().apply {
                    this.x = x
                    this.y = y
                    setAxisValue(MotionEvent.AXIS_VSCROLL, vUnits)
                    setAxisValue(MotionEvent.AXIS_HSCROLL, hUnits)
                }
            )
            val scrollEvent = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_SCROLL,
                1, props, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_MOUSE, 0
            )
            decorView.dispatchGenericMotionEvent(scrollEvent)
            scrollEvent.recycle()
        }
    }

    internal fun onCenterKeyDown(activity: Activity?) {
        wakeCursor()
        centerDownConsumed = true
        isPressed = true
        longPressTriggered = false
        clickRippleToken++
        longPressJob?.cancel()
        longPressJob = scope.launch {
            delay(520L)
            longPressTriggered = true
            BansifyFeedback.click()
            dispatchLongPress(activity)
        }
    }

    internal fun onCenterKeyUp(activity: Activity?): Boolean {
        if (!centerDownConsumed) return false
        centerDownConsumed = false
        isPressed = false
        longPressJob?.cancel()
        longPressJob = null
        if (!longPressTriggered) {
            BansifyFeedback.click()
            dispatchTap(activity)
        }
        longPressTriggered = false
        return true
    }

    internal inline fun handleDirectionKey(
        isDown: Boolean,
        isUp: Boolean,
        dx: Float,
        dy: Float,
        activity: Activity?,
        setHeld: (Boolean) -> Unit
    ) {
        if (isDown) {
            if (!hasActiveDirection()) holdStartMs = SystemClock.uptimeMillis()
            setHeld(true)
            wakeCursor()
            nudge(dx, dy, activity)
        } else if (isUp) {
            setHeld(false)
            if (!hasActiveDirection()) {
                holdStartMs = 0L
                edgeScrollDir = TvEdgeScrollDirection.NONE
                scrollAccumulator.reset()
            }
        }
    }
}

@Composable
internal fun rememberTvPointerController(
    isTvMode: Boolean,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    isWebPage: Boolean,
    overlayIsNone: Boolean,
    getActiveWebScrollY: () -> Int,
    onReturnFocusToHeader: () -> Unit,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit
): TvPointerController {
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { TvPointerController(scope) }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val density = LocalDensity.current
    val moving = controller.holdUp || controller.holdDown || controller.holdLeft || controller.holdRight

    // Event-driven 60fps virtual pointer physics — only wakes Choreographer while D-pad is held!
    LaunchedEffect(
        isTvMode,
        settings.tvPointerEnabled,
        settings.tvPointerSpeed,
        settings.tvPointerAcceleration,
        settings.tvEdgeScrollSpeed,
        controller.isHybridPointerActive,
        moving
    ) {
        if (!isTvMode || !settings.tvPointerEnabled || !controller.isHybridPointerActive || !moving) {
            controller.edgeScrollDir = TvEdgeScrollDirection.NONE
            return@LaunchedEffect
        }
        val basePxPerSec = with(density) { 420.dp.toPx() }
        val edgeZonePx = with(density) { 42.dp.toPx() }
        val scrollPxPerSec = with(density) { 680.dp.toPx() } * settings.tvEdgeScrollSpeed
        var lastFrameNs = 0L

        while (isActive && controller.hasActiveDirection()) {
            withFrameNanos { frameNs ->
                val dt = if (lastFrameNs == 0L) 0.016f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNs = frameNs

                val nowMs = SystemClock.uptimeMillis()
                val dirX = (if (controller.holdRight) 1f else 0f) - (if (controller.holdLeft) 1f else 0f)
                val dirY = (if (controller.holdDown) 1f else 0f) - (if (controller.holdUp) 1f else 0f)
                if (dirX == 0f && dirY == 0f) return@withFrameNanos

                controller.wakeCursor()
                val heldMs = (nowMs - controller.holdStartMs).coerceAtLeast(0L)
                val accel = if (settings.tvPointerAcceleration) {
                    val t = (heldMs / 650f).coerceIn(0f, 1f)
                    0.72f + (t * t * 1.65f)
                } else {
                    1.0f
                }
                val speed = basePxPerSec * settings.tvPointerSpeed * accel
                val norm = if (dirX != 0f && dirY != 0f) 0.7071f else 1f
                controller.nudge(dirX * speed * norm * dt, dirY * speed * norm * dt, activity)

                val w = controller.viewportWidth
                val h = controller.viewportHeight
                if (w > 0f && h > 0f) {
                    val topThresholdY = controller.webTopBoundPx.coerceIn(0f, h) + edgeZonePx
                    if (dirY < 0f && shouldExitHybridPointerOnTopEdge(
                            cursorY = controller.cursorY,
                            topEdgeThresholdY = topThresholdY,
                            webScrollY = getActiveWebScrollY()
                        )
                    ) {
                        BansifyFeedback.dialTick()
                        controller.exitHybridWebPointer()
                        onReturnFocusToHeader()
                        return@withFrameNanos
                    }
                    val edgeDx = when {
                        dirX < 0f && controller.cursorX <= edgeZonePx -> -scrollPxPerSec * dt
                        dirX > 0f && controller.cursorX >= w - edgeZonePx -> scrollPxPerSec * dt
                        else -> 0f
                    }
                    val edgeDy = when {
                        dirY < 0f && controller.cursorY <= topThresholdY -> -scrollPxPerSec * dt
                        dirY > 0f && controller.cursorY >= h - edgeZonePx -> scrollPxPerSec * dt
                        else -> 0f
                    }
                    controller.edgeScrollDir = when {
                        edgeDy < 0f -> TvEdgeScrollDirection.UP
                        edgeDy > 0f -> TvEdgeScrollDirection.DOWN
                        edgeDx < 0f -> TvEdgeScrollDirection.LEFT
                        edgeDx > 0f -> TvEdgeScrollDirection.RIGHT
                        else -> TvEdgeScrollDirection.NONE
                    }
                    if (edgeDx != 0f || edgeDy != 0f) {
                        controller.dispatchScroll(activity, edgeDx, edgeDy)
                    }
                }
            }
        }
    }

    // Zero-CPU idle auto-hide timer (replaces continuous idle 60fps Choreographer polling).
    LaunchedEffect(
        isTvMode,
        settings.tvPointerEnabled,
        settings.tvPointerAutoHideSec,
        controller.isHybridPointerActive,
        controller.isCursorVisible,
        controller.lastActivityMs,
        moving
    ) {
        if (!isTvMode || !settings.tvPointerEnabled || !controller.isHybridPointerActive) {
            controller.clearHeldDirections()
            return@LaunchedEffect
        }
        val hideSec = settings.tvPointerAutoHideSec
        if (hideSec <= 0 || !controller.isCursorVisible || moving) return@LaunchedEffect
        val elapsedMs = (SystemClock.uptimeMillis() - controller.lastActivityMs).coerceAtLeast(0L)
        val remainingMs = (hideSec * 1000L - elapsedMs).coerceAtLeast(0L)
        delay(remainingMs)
        if (!controller.hasActiveDirection()) {
            controller.isCursorVisible = false
        }
    }

    SideEffect {
        TvRemoteInputDispatcher.activeHandler = if (!isTvMode) {
            null
        } else {
            { event ->
                handleTvRemoteKeyEvent(
                    event = event,
                    controller = controller,
                    activity = activity,
                    settings = settings,
                    viewModel = viewModel,
                    isWebPage = isWebPage,
                    overlayIsNone = overlayIsNone,
                    getActiveWebScrollY = getActiveWebScrollY,
                    onReturnFocusToHeader = onReturnFocusToHeader,
                    overflowMenuExpanded = overflowMenuExpanded,
                    onOverflowMenuChange = onOverflowMenuChange,
                    onNavigateBackInCurrentTab = onNavigateBackInCurrentTab,
                    nudgeStepPx = with(density) { 10.dp.toPx() } * settings.tvPointerSpeed,
                    edgeZonePx = with(density) { 42.dp.toPx() },
                    spawnOffsetPx = with(density) { 44.dp.toPx() },
                    channelScrollPx = with(density) { 320.dp.toPx() } * settings.tvEdgeScrollSpeed
                )
            }
        }
        TvRemoteInputDispatcher.onHardwareMouseActivity = if (!isTvMode) {
            null
        } else {
            {
                if (controller.isHybridPointerActive) {
                    controller.exitHybridWebPointer()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.clearHeldDirections()
            TvRemoteInputDispatcher.activeHandler = null
            TvRemoteInputDispatcher.onHardwareMouseActivity = null
        }
    }

    return controller
}
