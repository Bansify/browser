package com.bansify.browser.browser

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * WebView subclass that tracks whether Chromium's compositor actually clamped at the top
 * boundary (`clampedY && scrollY <= 0`) during the current touch gesture. This prevents
 * pull-to-refresh from firing inside nested scrollable DOM elements (`overflow-y: auto`),
 * custom JS touch handlers (`preventDefault()`), or whenever `scrollY > 0`.
 */
class PullAwareWebView(context: Context) : WebView(context) {

    @Volatile
    var allowBackgroundMediaPlayback: Boolean = true

    @Volatile
    internal var topClampedInCurrentGesture: Boolean = false

    @Volatile
    internal var scrolledDownInCurrentGesture: Boolean = false

    fun resetPullGestureTracking() {
        topClampedInCurrentGesture = false
        scrolledDownInCurrentGesture = scrollY > 0 || canScrollVertically(-1)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (allowBackgroundMediaPlayback && visibility != android.view.View.VISIBLE) {
            super.onWindowVisibilityChanged(android.view.View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onOverScrolled(
        scrollX: Int,
        scrollY: Int,
        clampedX: Boolean,
        clampedY: Boolean
    ) {
        super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
        if (scrollY > 0) {
            scrolledDownInCurrentGesture = true
            topClampedInCurrentGesture = false
        } else if (clampedY && !scrolledDownInCurrentGesture) {
            topClampedInCurrentGesture = true
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (t > 0) {
            scrolledDownInCurrentGesture = true
            topClampedInCurrentGesture = false
        }
    }
}

/**
 * Custom [FrameLayout] hosting the active [WebView] and intercepting only deliberate
 * downward pull-to-refresh gestures started at the very top of the page.
 */
internal class PullRefreshWebViewLayout(context: Context) : FrameLayout(context) {

    private val touchSlop: Float = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val density: Float = context.resources.displayMetrics.density
    val triggerDistancePx: Float = 96f * density
    private val maxPullDistancePx: Float = 156f * density

    var onPullChanged: ((pullPx: Float, armed: Boolean) -> Unit)? = null
    var onRefreshTriggered: (() -> Unit)? = null

    private var downX: Float = 0f
    private var downY: Float = 0f
    private var dragOriginY: Float = 0f
    private var eligibleForPull: Boolean = false
    private var isBeingDragged: Boolean = false
    private var currentPullPx: Float = 0f
    private var wasArmedInGesture: Boolean = false

    override fun dispatchApplyWindowInsets(insets: android.view.WindowInsets): android.view.WindowInsets {
        // Compose Scaffold already pads for statusBars, navigationBars, and bottom/top toolbars.
        // Consuming here prevents Chromium WebView from adding duplicate bottom/top safe-area padding.
        return insets
    }

    private fun activeWebView(): WebView? =
        if (childCount > 0) getChildAt(0) as? WebView else null

    private fun isWebViewStrictlyAtTop(wv: WebView): Boolean {
        if (wv.scrollY > 0 || wv.canScrollVertically(-1)) return false
        if (wv is PullAwareWebView && wv.scrolledDownInCurrentGesture) return false
        return true
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        val wv = activeWebView() ?: return false

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isBeingDragged = false
                currentPullPx = 0f
                wasArmedInGesture = false
                downX = ev.x
                downY = ev.y
                if (wv is PullAwareWebView) {
                    wv.resetPullGestureTracking()
                }
                eligibleForPull = ev.pointerCount == 1 &&
                    wv.scrollY == 0 &&
                    !wv.canScrollVertically(-1)
                onPullChanged?.invoke(0f, false)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                eligibleForPull = false
                isBeingDragged = false
                currentPullPx = 0f
                onPullChanged?.invoke(0f, false)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!eligibleForPull) return false
                if (ev.pointerCount > 1 || !isWebViewStrictlyAtTop(wv)) {
                    eligibleForPull = false
                    return false
                }

                val dx = ev.x - downX
                val dy = ev.y - downY

                // Cancel eligibility immediately if the user scrolls down the page or swipes horizontally
                if (dy < -touchSlop * 0.4f || (abs(dx) > touchSlop && abs(dx) * 1.25f > dy)) {
                    eligibleForPull = false
                    return false
                }

                val topOverscrollConfirmed = if (wv is PullAwareWebView) {
                    wv.topClampedInCurrentGesture
                } else {
                    true
                }

                // Require a clear vertical downward pull and confirmed top boundary
                if (topOverscrollConfirmed &&
                    dy > touchSlop * 1.75f &&
                    dy > abs(dx) * 1.6f &&
                    isWebViewStrictlyAtTop(wv)
                ) {
                    isBeingDragged = true
                    dragOriginY = ev.y
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                eligibleForPull = false
                isBeingDragged = false
            }
        }
        return isBeingDragged
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!isBeingDragged) return super.onTouchEvent(ev)

        val wv = activeWebView()
        if (wv == null || !isWebViewStrictlyAtTop(wv)) {
            resetPullState()
            return false
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val rawDelta = (ev.y - dragOriginY).coerceAtLeast(0f)
                currentPullPx = (rawDelta * 0.48f).coerceIn(0f, maxPullDistancePx)
                val armed = currentPullPx >= triggerDistancePx
                if (armed && !wasArmedInGesture) {
                    wasArmedInGesture = true
                    BansifyFeedback.event(SoundEvent.PULL_ARMED)
                } else if (!armed && wasArmedInGesture) {
                    wasArmedInGesture = false
                }
                onPullChanged?.invoke(currentPullPx, armed)
                return true
            }

            MotionEvent.ACTION_UP -> {
                val trigger = currentPullPx >= triggerDistancePx
                resetPullState()
                if (trigger) {
                    onRefreshTriggered?.invoke()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                resetPullState()
                return true
            }
        }
        return true
    }

    private fun resetPullState() {
        eligibleForPull = false
        isBeingDragged = false
        currentPullPx = 0f
        wasArmedInGesture = false
        onPullChanged?.invoke(0f, false)
    }
}

/**
 * Hosts the active [WebView] inside [PullRefreshWebViewLayout] with a Chrome-style
 * circular pull-to-refresh indicator using [BansifyTokens].
 */
@Composable
internal fun PullRefreshWebViewHost(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    webViewPool: WebViewPool,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val density = LocalDensity.current
    val triggerPx = with(density) { 96.dp.toPx() }
    val hiddenOffsetPx = with(density) { (-48).dp.toPx() }
    val restingRefreshOffsetPx = with(density) { 28.dp.toPx() }

    var livePullPx by remember(activeTab.id) { mutableFloatStateOf(0f) }
    var isArmed by remember(activeTab.id) { mutableStateOf(false) }
    var isRefreshingSpinner by remember(activeTab.id) { mutableStateOf(false) }
    val animatedOffsetPx = remember(activeTab.id) { Animatable(hiddenOffsetPx) }

    LaunchedEffect(livePullPx, isRefreshingSpinner) {
        if (isRefreshingSpinner) {
            animatedOffsetPx.animateTo(
                targetValue = restingRefreshOffsetPx,
                animationSpec = tween(durationMillis = 180)
            )
            delay(550)
            isRefreshingSpinner = false
            animatedOffsetPx.animateTo(
                targetValue = hiddenOffsetPx,
                animationSpec = tween(durationMillis = 200)
            )
        } else if (livePullPx > 0f) {
            val targetY = (hiddenOffsetPx + livePullPx).coerceAtMost(with(density) { 74.dp.toPx() })
            animatedOffsetPx.snapTo(targetY)
        } else {
            animatedOffsetPx.animateTo(
                targetValue = hiddenOffsetPx,
                animationSpec = tween(durationMillis = 180)
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PullRefreshWebViewLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { container ->
                container.onPullChanged = { pullPx, armed ->
                    livePullPx = pullPx
                    isArmed = armed
                }
                container.onRefreshTriggered = {
                    isRefreshingSpinner = true
                    onRefresh()
                }
                val targetWebView = webViewPool.getOrCreateWebView(activeTab, settings)
                if (targetWebView is PullAwareWebView) {
                    targetWebView.allowBackgroundMediaPlayback = settings.backgroundMediaPlaybackEnabled
                }
                if (container.childCount != 1 || container.getChildAt(0) !== targetWebView) {
                    container.removeAllViews()
                    (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                    container.addView(
                        targetWebView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        val currentOffset = animatedOffsetPx.value
        if (currentOffset > hiddenOffsetPx + 2f || isRefreshingSpinner) {
            val progress = (livePullPx / triggerPx.coerceAtLeast(1f)).coerceIn(0f, 1.25f)
            val badgeBg = if (isDark) BansifyTokens.DarkContainerHighest else Color.White
            val accentColor = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
            val borderColor = if (isArmed || isRefreshingSpinner) {
                accentColor.copy(alpha = 0.55f)
            } else {
                accentColor.copy(alpha = 0.20f)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(x = 0, y = currentOffset.roundToInt()) }
                    .size(42.dp)
                    .graphicsLayer {
                        val scale = if (isRefreshingSpinner) 1f else (0.7f + 0.3f * progress.coerceIn(0f, 1f))
                        scaleX = scale
                        scaleY = scale
                        alpha = if (isRefreshingSpinner) 1f else (0.35f + 0.65f * progress.coerceIn(0f, 1f))
                    }
                    .shadow(elevation = 6.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(1.2.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isRefreshingSpinner) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = if (isArmed) accentColor else accentColor.copy(alpha = 0.78f),
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                rotationZ = progress * 240f
                            }
                    )
                }
            }
        }
    }
}
