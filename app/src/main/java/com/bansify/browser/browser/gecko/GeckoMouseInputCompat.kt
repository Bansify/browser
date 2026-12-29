package com.bansify.browser.browser.gecko

import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import org.mozilla.geckoview.PanZoomController

/**
 * Hardware mouse compatibility helper for Mozilla GeckoView on Android TV and Android Desktop.
 *
 * GeckoView 162's `PanZoomController.treatMouseAsTouch()` lazily inspects
 * `UiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION` and caches
 * `private static Boolean sTreatMouseAsTouch = Boolean.TRUE` for the entire process. On Android TV
 * boxes — even when Bansify Browser is switched to Desktop mode — that forces every real hardware
 * mouse click/drag into touch emulation (drag-to-scroll, long-press-to-select, touch handles, and
 * broken scrollbar dragging).
 *
 * Setting `sTreatMouseAsTouch = Boolean.FALSE` restores real desktop mouse behavior inside Gecko
 * (click-and-drag text selection, scrollbar thumb dragging, hover, and secondary right-click
 * context menus) while keeping:
 * - Touchscreens (`TOOL_TYPE_FINGER`) on touch emulation and pull-to-refresh.
 * - Android TV remote virtual pointer taps/long-presses working cleanly, because
 *   `TvPointerController` dispatches those as `InputDevice.SOURCE_TOUCHSCREEN`.
 */
object GeckoMouseInputCompat {

    private const val TAG = "GeckoMouseInputCompat"
    private const val TREAT_MOUSE_AS_TOUCH_FIELD = "sTreatMouseAsTouch"

    private val desktopMouseModeApplied = AtomicBoolean(false)
    private val reflectionFailed = AtomicBoolean(false)

    /**
     * Pure classification of whether a pointer event originates from a hardware mouse rather than
     * a finger or synthetic TV-remote touch tap.
     */
    internal fun isHardwareMouseDescriptor(
        toolType: Int,
        isMouseSource: Boolean,
        isTouchscreenSource: Boolean
    ): Boolean {
        if (toolType == MotionEvent.TOOL_TYPE_MOUSE) return true
        if (toolType == MotionEvent.TOOL_TYPE_FINGER) return false
        return isMouseSource && !isTouchscreenSource
    }

    /**
     * Returns true when a quirky USB/Bluetooth mouse reports `SOURCE_MOUSE` with
     * `TOOL_TYPE_UNKNOWN`, so cloning it with `TOOL_TYPE_MOUSE` allows GeckoView's
     * `PanZoomController.onTouchEvent` to dispatch it to `handleMouseEvent`.
     */
    internal fun shouldNormalizeMouseToolType(
        toolType: Int,
        isMouseSource: Boolean,
        isTouchscreenSource: Boolean
    ): Boolean =
        toolType == MotionEvent.TOOL_TYPE_UNKNOWN &&
            isMouseSource &&
            !isTouchscreenSource

    /**
     * Pure policy determining whether an incoming generic motion event comes from a real physical
     * mouse (ignoring synthetic `deviceId <= 0` events dispatched by `TvPointerController`).
     */
    internal fun shouldDismissTvPointerOnMotionEvent(
        deviceId: Int,
        isMouseSource: Boolean,
        actionMasked: Int
    ): Boolean {
        if (deviceId <= 0 || !isMouseSource) return false
        return actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
            actionMasked == MotionEvent.ACTION_SCROLL ||
            actionMasked == MotionEvent.ACTION_BUTTON_PRESS
    }

    /**
     * Returns true if [event] represents a hardware mouse interaction.
     */
    fun isHardwareMouseEvent(event: MotionEvent): Boolean {
        if (event.pointerCount <= 0) return false
        return isHardwareMouseDescriptor(
            toolType = event.getToolType(0),
            isMouseSource = event.isFromSource(InputDevice.SOURCE_MOUSE),
            isTouchscreenSource = event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)
        )
    }

    /**
     * Returns true if [event] should be cloned with `TOOL_TYPE_MOUSE` before passing to GeckoView.
     */
    fun shouldNormalizeMouseToolType(event: MotionEvent): Boolean {
        if (event.pointerCount <= 0) return false
        return shouldNormalizeMouseToolType(
            toolType = event.getToolType(0),
            isMouseSource = event.isFromSource(InputDevice.SOURCE_MOUSE),
            isTouchscreenSource = event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)
        )
    }

    /**
     * Clones [event] with `TOOL_TYPE_MOUSE` for every pointer. Caller must call `recycle()`.
     */
    fun obtainWithMouseToolType(event: MotionEvent): MotionEvent {
        val count = event.pointerCount.coerceAtLeast(1)
        val properties = Array(count) { index ->
            MotionEvent.PointerProperties().also { props ->
                event.getPointerProperties(index, props)
                props.toolType = MotionEvent.TOOL_TYPE_MOUSE
            }
        }
        val coords = Array(count) { index ->
            MotionEvent.PointerCoords().also { c ->
                event.getPointerCoords(index, c)
            }
        }
        return MotionEvent.obtain(
            event.downTime,
            event.eventTime,
            event.action,
            count,
            properties,
            coords,
            event.metaState,
            event.buttonState,
            event.xPrecision,
            event.yPrecision,
            event.deviceId,
            event.edgeFlags,
            event.source,
            event.flags
        )
    }

    /**
     * Disables GeckoView's TV-only `PanZoomController.sTreatMouseAsTouch` override so real hardware
     * mice behave like desktop mice on Android TV boxes as well as Android Desktop.
     *
     * Idempotent and safe: falls back gracefully with a warning if a future GeckoView version
     * changes this internal field.
     */
    fun ensureDesktopMouseMode(): Boolean {
        if (desktopMouseModeApplied.get()) return true
        if (reflectionFailed.get()) return false
        return try {
            val field = PanZoomController::class.java.getDeclaredField(TREAT_MOUSE_AS_TOUCH_FIELD)
            field.isAccessible = true
            field.set(null, java.lang.Boolean.FALSE)
            desktopMouseModeApplied.set(true)
            true
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            reflectionFailed.set(true)
            Log.w(TAG, "Unable to disable GeckoView PanZoomController.$TREAT_MOUSE_AS_TOUCH_FIELD", t)
            false
        }
    }
}
