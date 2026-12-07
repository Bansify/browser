package com.bansify.browser.ui.tv

import android.app.Activity
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bansify.browser.browser.WebViewPool
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.viewmodel.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Activity-level Android TV remote & virtual pointer dispatcher.
 * Hooked inside [com.bansify.browser.MainActivity.dispatchKeyEvent] before WebView consumes keys.
 */
object TvRemoteInputDispatcher {
    @Volatile
    var activeHandler: ((KeyEvent) -> Boolean)? = null
}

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

    var isCursorVisible by mutableStateOf(true)
    var isPressed by mutableStateOf(false)
    var clickRippleToken by mutableIntStateOf(0)
    var edgeScrollDir by mutableStateOf(TvEdgeScrollDirection.NONE)
    var isImePaused by mutableStateOf(false)
    var lastActivityMs by mutableStateOf(SystemClock.uptimeMillis())

    internal var holdUp = false
    internal var holdDown = false
    internal var holdLeft = false
    internal var holdRight = false
    internal var holdStartMs = 0L

    private var longPressJob: Job? = null
    private var longPressTriggered = false
    private var initializedPosition = false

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
        longPressJob?.cancel()
        longPressJob = null
        longPressTriggered = false
    }

    fun wakeCursor() {
        lastActivityMs = SystemClock.uptimeMillis()
        isCursorVisible = true
    }

    fun hasActiveDirection(): Boolean = holdUp || holdDown || holdLeft || holdRight

    fun nudge(dx: Float, dy: Float) {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return
        cursorX = (cursorX + dx).coerceIn(0f, viewportWidth)
        cursorY = (cursorY + dy).coerceIn(0f, viewportHeight)
    }

    fun dispatchTap(activity: Activity?) {
        val decorView = activity?.window?.decorView ?: return
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        decorView.dispatchTouchEvent(down)
        decorView.postDelayed({
            val upTime = SystemClock.uptimeMillis()
            val up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            decorView.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }, 32L)
    }

    fun dispatchLongPress(activity: Activity?) {
        val decorView = activity?.window?.decorView ?: return
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        decorView.dispatchTouchEvent(down)
        decorView.postDelayed({
            val upTime = SystemClock.uptimeMillis()
            val up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            decorView.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }, 620L)
    }

    fun dispatchScroll(
        activity: Activity?,
        webViewPool: WebViewPool,
        viewModel: BrowserViewModel,
        dxPx: Float,
        dyPx: Float
    ) {
        val activeTab = viewModel.activeTab.value
        val overlay = viewModel.overlay.value
        if (overlay == BrowserOverlay.None && !activeTab.isNewTab) {
            val wv = webViewPool.getWebViewIfExists(activeTab.id)
            if (wv != null) {
                wv.scrollBy(dxPx.toInt(), dyPx.toInt())
                return
            }
        }
        val decorView = activity?.window?.decorView ?: return
        val x = windowOffsetX + cursorX
        val y = windowOffsetY + cursorY
        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            setAxisValue(MotionEvent.AXIS_VSCROLL, -dyPx / 48f)
            setAxisValue(MotionEvent.AXIS_HSCROLL, -dxPx / 48f)
        })
        val scrollEvent = MotionEvent.obtain(
            now, now, MotionEvent.ACTION_SCROLL,
            1, props, coords, 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_MOUSE, 0
        )
        decorView.dispatchGenericMotionEvent(scrollEvent)
        scrollEvent.recycle()
    }

    internal fun onCenterKeyDown(activity: Activity?) {
        wakeCursor()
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

    internal fun onCenterKeyUp(activity: Activity?) {
        isPressed = false
        longPressJob?.cancel()
        longPressJob = null
        if (!longPressTriggered) {
            BansifyFeedback.click()
            dispatchTap(activity)
        }
        longPressTriggered = false
    }
}

@Composable
internal fun rememberTvPointerController(
    isTvMode: Boolean,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit
): TvPointerController {
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { TvPointerController(scope) }
    val context = LocalContext.current
    val activity = context as? Activity
    val density = LocalDensity.current

    // 60fps virtual pointer physics & edge auto-scroll loop
    LaunchedEffect(
        isTvMode,
        settings.tvPointerEnabled,
        settings.tvPointerSpeed,
        settings.tvPointerAcceleration,
        settings.tvEdgeScrollSpeed,
        settings.tvPointerAutoHideSec
    ) {
        if (!isTvMode || !settings.tvPointerEnabled) {
            controller.clearHeldDirections()
            return@LaunchedEffect
        }
        val basePxPerSec = with(density) { 420.dp.toPx() }
        val edgeZonePx = with(density) { 42.dp.toPx() }
        val scrollPxPerSec = with(density) { 640.dp.toPx() } * settings.tvEdgeScrollSpeed
        var lastFrameNs = 0L

        while (isActive) {
            withFrameNanos { frameNs ->
                val dt = if (lastFrameNs == 0L) 0.016f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNs = frameNs

                val nowMs = SystemClock.uptimeMillis()
                val dirX = (if (controller.holdRight) 1f else 0f) - (if (controller.holdLeft) 1f else 0f)
                val dirY = (if (controller.holdDown) 1f else 0f) - (if (controller.holdUp) 1f else 0f)

                if (dirX != 0f || dirY != 0f) {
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
                    controller.nudge(dirX * speed * norm * dt, dirY * speed * norm * dt)

                    val w = controller.viewportWidth
                    val h = controller.viewportHeight
                    if (w > 0f && h > 0f) {
                        val edgeDx = when {
                            dirX < 0f && controller.cursorX <= edgeZonePx -> -scrollPxPerSec * dt
                            dirX > 0f && controller.cursorX >= w - edgeZonePx -> scrollPxPerSec * dt
                            else -> 0f
                        }
                        val edgeDy = when {
                            dirY < 0f && controller.cursorY <= edgeZonePx -> -scrollPxPerSec * dt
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
                            controller.dispatchScroll(activity, webViewPool, viewModel, edgeDx, edgeDy)
                        }
                    }
                } else {
                    controller.edgeScrollDir = TvEdgeScrollDirection.NONE
                    val hideSec = settings.tvPointerAutoHideSec
                    if (hideSec > 0 && controller.isCursorVisible && (nowMs - controller.lastActivityMs) > hideSec * 1000L) {
                        controller.isCursorVisible = false
                    }
                }
            }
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
                    webViewPool = webViewPool,
                    overflowMenuExpanded = overflowMenuExpanded,
                    onOverflowMenuChange = onOverflowMenuChange,
                    onNavigateBackInCurrentTab = onNavigateBackInCurrentTab,
                    nudgeStepPx = with(density) { 10.dp.toPx() } * settings.tvPointerSpeed,
                    channelScrollPx = with(density) { 320.dp.toPx() } * settings.tvEdgeScrollSpeed
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.clearHeldDirections()
            TvRemoteInputDispatcher.activeHandler = null
        }
    }

    return controller
}

private fun handleTvRemoteKeyEvent(
    event: KeyEvent,
    controller: TvPointerController,
    activity: Activity?,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    webViewPool: WebViewPool,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit,
    nudgeStepPx: Float,
    channelScrollPx: Float
): Boolean {
    // Let Ctrl/Alt hardware keyboard shortcuts fall through to BrowserShortcutDispatcher
    if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false

    val keyCode = event.keyCode
    val isDown = event.action == KeyEvent.ACTION_DOWN
    val isUp = event.action == KeyEvent.ACTION_UP

    // Dedicated TV Remote Buttons (work in BOTH Virtual Pointer & D-Pad Focus modes)
    if (isDown && event.repeatCount == 0) {
        when (keyCode) {
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_BUTTON_Y -> {
                val nextPointer = !settings.tvPointerEnabled
                controller.clearHeldDirections()
                BansifyFeedback.selection()
                viewModel.updateSettings { it.copy(tvPointerEnabled = nextPointer) }
                viewModel.showSnackbar(
                    if (nextPointer) "TV Virtual Pointer ON (Press Menu for D-Pad)"
                    else "TV D-Pad Focus Mode ON (Press Menu for Pointer)"
                )
                return true
            }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                controller.dispatchScroll(activity, webViewPool, viewModel, 0f, -channelScrollPx)
                return true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                controller.dispatchScroll(activity, webViewPool, viewModel, 0f, channelScrollPx)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_NAVIGATE_PREVIOUS -> {
                onNavigateBackInCurrentTab()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_NAVIGATE_NEXT -> {
                webViewPool.goForward(viewModel.activeTab.value.id)
                return true
            }
            KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_VOICE_ASSIST -> {
                val tab = viewModel.activeTab.value
                viewModel.openOverlay(BrowserOverlay.Omnibox(if (tab.isNewTab) "" else tab.url))
                return true
            }
            KeyEvent.KEYCODE_BOOKMARK -> {
                if (!viewModel.activeTab.value.isNewTab) {
                    viewModel.toggleBookmarkForActiveTab()
                }
                return true
            }
            KeyEvent.KEYCODE_PROG_RED -> {
                onOverflowMenuChange(!overflowMenuExpanded)
                return true
            }
            KeyEvent.KEYCODE_PROG_GREEN -> {
                val tab = viewModel.activeTab.value
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = tab.isIncognito))
                return true
            }
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.TV_SETTINGS))
                return true
            }
        }
    }

    if (!settings.tvPointerEnabled) return false

    // Auto-yield D-pad to the TV on-screen keyboard whenever IME is open
    val decorView = activity?.window?.decorView
    val imeOpen = decorView != null &&
        ViewCompat.getRootWindowInsets(decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    controller.isImePaused = imeOpen && settings.tvAutoPausePointerOnKeyboard
    if (controller.isImePaused) {
        if (controller.hasActiveDirection()) controller.clearHeldDirections()
        return false
    }

    // Virtual Pointer D-Pad directional movement & OK/Enter click injection
    when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> {
            if (isDown) {
                if (!controller.holdUp) {
                    if (!controller.hasActiveDirection()) controller.holdStartMs = SystemClock.uptimeMillis()
                    controller.holdUp = true
                    controller.wakeCursor()
                    controller.nudge(0f, -nudgeStepPx)
                }
            } else if (isUp) {
                controller.holdUp = false
                if (!controller.hasActiveDirection()) controller.holdStartMs = 0L
            }
            return true
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> {
            if (isDown) {
                if (!controller.holdDown) {
                    if (!controller.hasActiveDirection()) controller.holdStartMs = SystemClock.uptimeMillis()
                    controller.holdDown = true
                    controller.wakeCursor()
                    controller.nudge(0f, nudgeStepPx)
                }
            } else if (isUp) {
                controller.holdDown = false
                if (!controller.hasActiveDirection()) controller.holdStartMs = 0L
            }
            return true
        }
        KeyEvent.KEYCODE_DPAD_LEFT -> {
            if (isDown) {
                if (!controller.holdLeft) {
                    if (!controller.hasActiveDirection()) controller.holdStartMs = SystemClock.uptimeMillis()
                    controller.holdLeft = true
                    controller.wakeCursor()
                    controller.nudge(-nudgeStepPx, 0f)
                }
            } else if (isUp) {
                controller.holdLeft = false
                if (!controller.hasActiveDirection()) controller.holdStartMs = 0L
            }
            return true
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> {
            if (isDown) {
                if (!controller.holdRight) {
                    if (!controller.hasActiveDirection()) controller.holdStartMs = SystemClock.uptimeMillis()
                    controller.holdRight = true
                    controller.wakeCursor()
                    controller.nudge(nudgeStepPx, 0f)
                }
            } else if (isUp) {
                controller.holdRight = false
                if (!controller.hasActiveDirection()) controller.holdStartMs = 0L
            }
            return true
        }
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A -> {
            if (isDown && event.repeatCount == 0) {
                controller.onCenterKeyDown(activity)
            } else if (isUp) {
                controller.onCenterKeyUp(activity)
            }
            return true
        }
    }

    return false
}
