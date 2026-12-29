package com.bansify.browser.ui.tv

import android.app.Activity
import android.view.KeyEvent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.ServiceBackDispatcher
import com.bansify.browser.viewmodel.BrowserViewModel
import com.bansify.browser.viewmodel.openOverlay
import com.bansify.browser.viewmodel.showSnackbar
import com.bansify.browser.viewmodel.toggleBookmarkForActiveTab
import com.bansify.browser.viewmodel.updateSettings

/**
 * Activity-level Android TV remote & virtual pointer dispatcher.
 * Hooked inside [com.bansify.browser.MainActivity.dispatchKeyEvent] before browser views consume keys.
 */
object TvRemoteInputDispatcher {
    @Volatile
    var activeHandler: ((KeyEvent) -> Boolean)? = null

    @Volatile
    var onHardwareMouseActivity: (() -> Unit)? = null
}

/**
 * Pure classification of Android TV remote key codes for deterministic JVM unit testing.
 */
enum class TvRemoteAction {
    NONE,
    TOGGLE_POINTER_MODE,
    SCROLL_UP,
    SCROLL_DOWN,
    GO_BACK,
    GO_FORWARD,
    OPEN_SEARCH,
    TOGGLE_BOOKMARK,
    TOGGLE_OVERFLOW_MENU,
    OPEN_TAB_SWITCHER,
    OPEN_TV_SETTINGS,
    ENTER_HYBRID_POINTER,
    POINTER_UP,
    POINTER_DOWN,
    POINTER_LEFT,
    POINTER_RIGHT,
    POINTER_CLICK
}

fun classifyTvRemoteKey(
    keyCode: Int,
    hasSystemModifier: Boolean,
    pointerEnabled: Boolean,
    isImePaused: Boolean
): TvRemoteAction = classifyTvHybridRemoteKey(
    keyCode = keyCode,
    hasSystemModifier = hasSystemModifier,
    pointerEnabled = pointerEnabled,
    isImePaused = isImePaused,
    isWebPage = true,
    isHybridPointerActive = true
)

/**
 * Hybrid Android TV key classifier:
 * - On Home, overlays, and while IME is open: D-pad & OK stay native focus controls (`NONE`).
 * - On a webpage before entering pointer mode: `DPAD_DOWN` activates hybrid pointer mode;
 *   all other D-pad keys navigate the top header normally.
 * - On a webpage while hybrid pointer mode is active: D-pad & OK drive the virtual pointer
 *   (and `DPAD_UP` hands back to the header only once `scrollY <= 0`).
 */
fun classifyTvHybridRemoteKey(
    keyCode: Int,
    hasSystemModifier: Boolean,
    pointerEnabled: Boolean,
    isImePaused: Boolean,
    isWebPage: Boolean,
    isHybridPointerActive: Boolean
): TvRemoteAction {
    if (hasSystemModifier) return TvRemoteAction.NONE

    when (keyCode) {
        KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_INFO,
        KeyEvent.KEYCODE_PROG_BLUE,
        KeyEvent.KEYCODE_BUTTON_Y -> return TvRemoteAction.TOGGLE_POINTER_MODE

        KeyEvent.KEYCODE_CHANNEL_UP,
        KeyEvent.KEYCODE_PAGE_UP -> return TvRemoteAction.SCROLL_UP

        KeyEvent.KEYCODE_CHANNEL_DOWN,
        KeyEvent.KEYCODE_PAGE_DOWN -> return TvRemoteAction.SCROLL_DOWN

        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_NAVIGATE_PREVIOUS,
        KeyEvent.KEYCODE_BUTTON_B -> return TvRemoteAction.GO_BACK

        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_NAVIGATE_NEXT -> return TvRemoteAction.GO_FORWARD

        KeyEvent.KEYCODE_SEARCH,
        KeyEvent.KEYCODE_VOICE_ASSIST -> return TvRemoteAction.OPEN_SEARCH

        KeyEvent.KEYCODE_BOOKMARK -> return TvRemoteAction.TOGGLE_BOOKMARK
        KeyEvent.KEYCODE_PROG_RED -> return TvRemoteAction.TOGGLE_OVERFLOW_MENU
        KeyEvent.KEYCODE_PROG_GREEN -> return TvRemoteAction.OPEN_TAB_SWITCHER
        KeyEvent.KEYCODE_PROG_YELLOW -> return TvRemoteAction.OPEN_TV_SETTINGS
    }

    if (!pointerEnabled || isImePaused || !isWebPage) return TvRemoteAction.NONE

    if (!isHybridPointerActive) {
        return if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            TvRemoteAction.ENTER_HYBRID_POINTER
        } else {
            TvRemoteAction.NONE
        }
    }

    return when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> TvRemoteAction.POINTER_UP
        KeyEvent.KEYCODE_DPAD_DOWN -> TvRemoteAction.POINTER_DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> TvRemoteAction.POINTER_LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> TvRemoteAction.POINTER_RIGHT
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_SELECT -> TvRemoteAction.POINTER_CLICK
        else -> TvRemoteAction.NONE
    }
}

internal fun handleTvRemoteKeyEvent(
    event: KeyEvent,
    controller: TvPointerController,
    activity: Activity?,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    isWebPage: Boolean,
    overlayIsNone: Boolean,
    getActiveWebScrollY: () -> Int,
    onReturnFocusToHeader: () -> Unit,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit,
    nudgeStepPx: Float,
    edgeZonePx: Float,
    spawnOffsetPx: Float,
    channelScrollPx: Float
): Boolean {
    val hasModifier = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
    val isDown = event.action == KeyEvent.ACTION_DOWN
    val isUp = event.action == KeyEvent.ACTION_UP
    val decorView = activity?.window?.decorView
    val imeOpen = decorView != null &&
        ViewCompat.getRootWindowInsets(decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    val shouldPauseForIme = imeOpen && settings.tvAutoPausePointerOnKeyboard
    if (controller.isImePaused != shouldPauseForIme) {
        controller.isImePaused = shouldPauseForIme
        if (shouldPauseForIme) {
            controller.exitHybridWebPointer()
        }
    }

    val activeWebSurface = isWebPage && overlayIsNone
    if (!activeWebSurface && controller.isHybridPointerActive) {
        controller.exitHybridWebPointer()
    }

    val action = classifyTvHybridRemoteKey(
        keyCode = event.keyCode,
        hasSystemModifier = hasModifier,
        pointerEnabled = settings.tvPointerEnabled,
        isImePaused = controller.isImePaused,
        isWebPage = activeWebSurface,
        isHybridPointerActive = controller.isHybridPointerActive
    )

    // Always allow an already-started center press to conclude cleanly if IME popped mid-press,
    // and never synthesize a click for an orphan ACTION_UP coming from soft-keyboard Enter.
    if (action == TvRemoteAction.POINTER_CLICK) {
        if (isDown && event.repeatCount == 0) {
            controller.onCenterKeyDown(activity)
            return true
        } else if (isUp) {
            return controller.onCenterKeyUp(activity)
        }
        return true
    }

    if (action == TvRemoteAction.ENTER_HYBRID_POINTER) {
        if (isDown && event.repeatCount == 0) {
            BansifyFeedback.dialTick()
            controller.enterHybridWebPointer(activity, spawnOffsetPx)
            return true
        }
        return true
    }

    if (isDown && event.repeatCount == 0) {
        when (action) {
            TvRemoteAction.TOGGLE_POINTER_MODE -> {
                val nextPointer = !settings.tvPointerEnabled
                if (!nextPointer) {
                    controller.exitHybridWebPointer()
                } else if (activeWebSurface) {
                    controller.enterHybridWebPointer(activity, spawnOffsetPx)
                }
                BansifyFeedback.selection()
                viewModel.updateSettings { it.copy(tvPointerEnabled = nextPointer) }
                viewModel.showSnackbar(
                    if (nextPointer) "TV Hybrid Pointer ON (Down enters webpage)"
                    else "TV D-Pad Focus Mode ON (Press Menu for Hybrid)"
                )
                return true
            }
            TvRemoteAction.SCROLL_UP -> {
                controller.dispatchScrollImmediate(activity, 0f, -channelScrollPx)
                return true
            }
            TvRemoteAction.SCROLL_DOWN -> {
                controller.dispatchScrollImmediate(activity, 0f, channelScrollPx)
                return true
            }
            TvRemoteAction.GO_BACK -> {
                if (viewModel.overlay.value is BrowserOverlay.Service &&
                    ServiceBackDispatcher.activeBackHandler?.invoke() == true
                ) {
                    return true
                }
                onNavigateBackInCurrentTab()
                return true
            }
            TvRemoteAction.GO_FORWARD -> {
                GeckoSessionRegistry.goForward(viewModel.activeTab.value.id)
                return true
            }
            TvRemoteAction.OPEN_SEARCH -> {
                val tab = viewModel.activeTab.value
                viewModel.openOverlay(BrowserOverlay.Omnibox(if (tab.isNewTab) "" else tab.url))
                return true
            }
            TvRemoteAction.TOGGLE_BOOKMARK -> {
                if (!viewModel.activeTab.value.isNewTab) {
                    viewModel.toggleBookmarkForActiveTab()
                }
                return true
            }
            TvRemoteAction.TOGGLE_OVERFLOW_MENU -> {
                onOverflowMenuChange(!overflowMenuExpanded)
                return true
            }
            TvRemoteAction.OPEN_TAB_SWITCHER -> {
                val tab = viewModel.activeTab.value
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = tab.isIncognito))
                return true
            }
            TvRemoteAction.OPEN_TV_SETTINGS -> {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.TV_SETTINGS))
                return true
            }
            else -> Unit
        }
    }

    return when (action) {
        TvRemoteAction.POINTER_UP -> {
            if (isDown && shouldExitHybridPointerOnTopEdge(
                    cursorY = controller.cursorY,
                    topEdgeThresholdY = controller.webTopBoundPx + edgeZonePx,
                    webScrollY = getActiveWebScrollY()
                )
            ) {
                BansifyFeedback.dialTick()
                controller.exitHybridWebPointer()
                onReturnFocusToHeader()
                return true
            }
            controller.handleDirectionKey(isDown, isUp, 0f, -nudgeStepPx, activity) { controller.holdUp = it }
            true
        }
        TvRemoteAction.POINTER_DOWN -> {
            controller.handleDirectionKey(isDown, isUp, 0f, nudgeStepPx, activity) { controller.holdDown = it }
            true
        }
        TvRemoteAction.POINTER_LEFT -> {
            controller.handleDirectionKey(isDown, isUp, -nudgeStepPx, 0f, activity) { controller.holdLeft = it }
            true
        }
        TvRemoteAction.POINTER_RIGHT -> {
            controller.handleDirectionKey(isDown, isUp, nudgeStepPx, 0f, activity) { controller.holdRight = it }
            true
        }
        else -> false
    }
}
