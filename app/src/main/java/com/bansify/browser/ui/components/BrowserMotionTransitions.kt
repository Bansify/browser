package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.bansify.browser.data.BrowserOverlay

/**
 * Stable transition key per overlay surface so internal sub-screen changes (such as navigating
 * inside Settings) never re-run the outer full-screen overlay enter animation.
 */
fun browserOverlayTransitionKey(overlay: BrowserOverlay): String = when (overlay) {
    BrowserOverlay.None -> "none"
    is BrowserOverlay.Omnibox -> "omnibox"
    is BrowserOverlay.TabSwitcher -> "tab_switcher"
    BrowserOverlay.Bookmarks -> "bookmarks"
    BrowserOverlay.History -> "history"
    BrowserOverlay.Downloads -> "downloads"
    BrowserOverlay.ReadingList -> "reading_list"
    BrowserOverlay.RecentTabs -> "recent_tabs"
    BrowserOverlay.DeleteBrowsingData -> "delete_browsing_data"
    is BrowserOverlay.Settings -> "settings"
    is BrowserOverlay.Service -> "service_${overlay.id.name}"
    is BrowserOverlay.BrowserAlerts -> "browser_alerts"
}

/**
 * Snappy, GPU-composited Chrome-style enter/exit transitions for full-screen browser overlays.
 */
fun AnimatedContentTransitionScope<BrowserOverlay>.browserOverlayContentTransform(): ContentTransform {
    val entering = targetState
    val exiting = initialState
    return when {
        entering is BrowserOverlay.TabSwitcher -> {
            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                scaleIn(tween(210, easing = FastOutSlowInEasing), initialScale = 0.94f)) togetherWith
                fadeOut(tween(130, easing = FastOutSlowInEasing))
        }

        exiting is BrowserOverlay.TabSwitcher && entering == BrowserOverlay.None -> {
            fadeIn(tween(130, easing = FastOutSlowInEasing)) togetherWith
                (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                    scaleOut(tween(170, easing = FastOutSlowInEasing), targetScale = 0.95f))
        }

        entering is BrowserOverlay.Omnibox -> {
            (fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(170, easing = FastOutSlowInEasing)) { -it / 18 }) togetherWith
                fadeOut(tween(100, easing = FastOutSlowInEasing))
        }

        exiting is BrowserOverlay.Omnibox -> {
            fadeIn(tween(120, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(120, easing = FastOutSlowInEasing))
        }

        entering == BrowserOverlay.None -> {
            fadeIn(tween(130, easing = FastOutSlowInEasing)) togetherWith
                (fadeOut(tween(155, easing = FastOutSlowInEasing)) +
                    slideOutHorizontally(tween(175, easing = FastOutSlowInEasing)) { it / 10 })
        }

        exiting == BrowserOverlay.None -> {
            (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(215, easing = FastOutSlowInEasing)) { it / 10 }) togetherWith
                fadeOut(tween(130, easing = FastOutSlowInEasing))
        }

        else -> {
            (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(195, easing = FastOutSlowInEasing)) { it / 14 }) togetherWith
                fadeOut(tween(130, easing = FastOutSlowInEasing))
        }
    }
}

/**
 * Lightweight canvas-color veil that smoothly fades away above the GeckoView `SurfaceView`
 * when opening a website from Home or switching tabs, softening abrupt surface punch-through
 * without applying alpha/scale directly to the underlying `SurfaceView`.
 */
@Composable
fun ViewportRevealVeil(
    transitionKey: Any,
    veilColor: Color,
    modifier: Modifier = Modifier
) {
    val alphaAnim = remember { Animatable(0f) }
    val hasSeenFirstKey = remember { mutableStateOf(false) }
    LaunchedEffect(transitionKey) {
        if (!hasSeenFirstKey.value) {
            hasSeenFirstKey.value = true
            return@LaunchedEffect
        }
        alphaAnim.snapTo(0.78f)
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
        )
    }
    val currentAlpha = alphaAnim.value
    if (currentAlpha > 0.01f) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { alpha = currentAlpha }
                .background(veilColor)
        )
    }
}

/**
 * Soft GPU-composited entrance wrapper for Home screens so switching from a webpage back to
 * Home feels fluid instead of snapping on a single frame.
 */
@Composable
fun HomeEntranceContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
        )
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                alpha = p
                val s = 0.985f + 0.015f * p
                scaleX = s
                scaleY = s
            }
    ) {
        content()
    }
}
