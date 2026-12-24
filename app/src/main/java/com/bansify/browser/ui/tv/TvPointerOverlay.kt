package com.bansify.browser.ui.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.TvPointerColor
import com.bansify.browser.data.TvPointerSize
import com.bansify.browser.data.TvPointerStyle
import com.bansify.browser.viewmodel.BrowserViewModel

/**
 * Hosts the zero-recomposition 60fps Virtual Pointer canvas on top of the root Compose tree
 * when Android TV mode is active. TV settings live inside Settings -> Device & display.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvRemoteAndPointerHost(
    isTvMode: Boolean,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    isWebPage: Boolean = false,
    overlayIsNone: Boolean = true,
    headerBottomWindowY: Float = 0f,
    getActiveWebScrollY: () -> Int = { 0 },
    onReturnFocusToHeader: () -> Unit = {},
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit
) {
    val controller = rememberTvPointerController(
        isTvMode = isTvMode,
        settings = settings,
        viewModel = viewModel,
        isWebPage = isWebPage,
        overlayIsNone = overlayIsNone,
        getActiveWebScrollY = getActiveWebScrollY,
        onReturnFocusToHeader = onReturnFocusToHeader,
        overflowMenuExpanded = overflowMenuExpanded,
        onOverflowMenuChange = onOverflowMenuChange,
        onNavigateBackInCurrentTab = onNavigateBackInCurrentTab
    )

    if (!isTvMode) return

    LaunchedEffect(headerBottomWindowY, controller.windowOffsetY) {
        controller.webTopBoundPx = if (headerBottomWindowY > 0f) {
            (headerBottomWindowY - controller.windowOffsetY).coerceAtLeast(0f)
        } else {
            0f
        }
    }

    // Reactive IME visibility sync so the virtual pointer pauses immediately when the TV keyboard opens.
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(imeVisible, settings.tvAutoPausePointerOnKeyboard, settings.tvPointerEnabled) {
        val paused = imeVisible && settings.tvAutoPausePointerOnKeyboard && settings.tvPointerEnabled
        controller.isImePaused = paused
        if (paused) {
            controller.exitHybridWebPointer()
        }
    }

    LaunchedEffect(isTvMode, settings.tvPointerEnabled, isWebPage, overlayIsNone, controller.isImePaused) {
        if (shouldDeactivateHybridPointer(
                isTvMode = isTvMode,
                pointerEnabled = settings.tvPointerEnabled,
                isNewTab = !isWebPage,
                overlayIsNone = overlayIsNone,
                isImePaused = controller.isImePaused
            )
        ) {
            controller.exitHybridWebPointer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                controller.updateViewport(
                    width = coords.size.width.toFloat(),
                    height = coords.size.height.toFloat(),
                    offsetX = pos.x,
                    offsetY = pos.y
                )
            }
    ) {
        // Virtual Pointer Canvas Overlay — strictly non-clickable so all injected touches hit UI below!
        if (shouldShowTvPointerOverlay(
                isTvMode = isTvMode,
                pointerEnabled = settings.tvPointerEnabled,
                isNewTab = !isWebPage,
                overlayIsNone = overlayIsNone,
                isHybridPointerActive = controller.isHybridPointerActive,
                isImePaused = controller.isImePaused
            )
        ) {
            TvVirtualPointerCanvas(
                controller = controller,
                style = settings.tvPointerStyle,
                size = settings.tvPointerSize,
                color = settings.tvPointerColor
            )
        }
    }
}

@Composable
private fun TvVirtualPointerCanvas(
    controller: TvPointerController,
    style: TvPointerStyle,
    size: TvPointerSize,
    color: TvPointerColor
) {
    val rippleProgress = remember { Animatable(1f) }
    LaunchedEffect(controller.clickRippleToken) {
        if (controller.clickRippleToken > 0) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, animationSpec = tween(260))
        }
    }

    AnimatedVisibility(
        visible = controller.isCursorVisible,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(320))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tv_virtual_pointer_canvas")
        ) {
            val x = controller.cursorX
            val y = controller.cursorY
            val pointerPx = size.sizeDp.dp.toPx()
            val pressScale = if (controller.isPressed) 0.88f else 1f
            val rProg = rippleProgress.value

            if (rProg < 1f) {
                val rippleRadius = pointerPx * (0.45f + rProg * 1.15f)
                drawCircle(
                    color = color.fillColor.copy(alpha = (1f - rProg) * 0.55f),
                    radius = rippleRadius,
                    center = Offset(x, y),
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            if (controller.edgeScrollDir != TvEdgeScrollDirection.NONE) {
                drawCircle(
                    color = color.fillColor.copy(alpha = 0.22f),
                    radius = pointerPx * 0.95f,
                    center = Offset(x, y)
                )
            }

            drawTvPointerGraphic(
                origin = Offset(x, y),
                pointerPx = pointerPx * pressScale,
                style = style,
                fillColor = color.fillColor,
                strokeColor = color.strokeColor
            )
        }
    }
}

internal fun DrawScope.drawTvPointerGraphic(
    origin: Offset,
    pointerPx: Float,
    style: TvPointerStyle,
    fillColor: Color,
    strokeColor: Color
) {
    val shadowOffset = Offset(2.dp.toPx(), 2.5.dp.toPx())
    val strokeW = (pointerPx * 0.085f).coerceIn(1.8.dp.toPx(), 3.6.dp.toPx())

    when (style) {
        TvPointerStyle.ARROW -> {
            fun arrowPath(base: Offset): Path = Path().apply {
                moveTo(base.x, base.y)
                lineTo(base.x, base.y + pointerPx * 0.94f)
                lineTo(base.x + pointerPx * 0.27f, base.y + pointerPx * 0.70f)
                lineTo(base.x + pointerPx * 0.45f, base.y + pointerPx * 1.05f)
                lineTo(base.x + pointerPx * 0.59f, base.y + pointerPx * 0.98f)
                lineTo(base.x + pointerPx * 0.42f, base.y + pointerPx * 0.64f)
                lineTo(base.x + pointerPx * 0.74f, base.y + pointerPx * 0.63f)
                close()
            }
            drawPath(arrowPath(origin + shadowOffset), color = Color.Black.copy(alpha = 0.34f))
            val main = arrowPath(origin)
            drawPath(main, color = fillColor)
            drawPath(
                path = main,
                color = strokeColor,
                style = Stroke(width = strokeW, join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }

        TvPointerStyle.RING -> {
            val radius = pointerPx * 0.42f
            drawCircle(Color.Black.copy(alpha = 0.30f), radius = radius + strokeW * 0.4f, center = origin + shadowOffset, style = Stroke(width = strokeW * 1.5f))
            drawCircle(strokeColor, radius = radius, center = origin, style = Stroke(width = strokeW * 1.6f))
            drawCircle(fillColor, radius = radius, center = origin, style = Stroke(width = strokeW))
            drawCircle(strokeColor, radius = pointerPx * 0.13f, center = origin)
            drawCircle(fillColor, radius = pointerPx * 0.09f, center = origin)
        }

        TvPointerStyle.DOT -> {
            val radius = pointerPx * 0.36f
            drawCircle(fillColor.copy(alpha = 0.24f), radius = radius * 1.55f, center = origin)
            drawCircle(Color.Black.copy(alpha = 0.32f), radius = radius, center = origin + shadowOffset)
            drawCircle(fillColor, radius = radius, center = origin)
            drawCircle(strokeColor, radius = radius, center = origin, style = Stroke(width = strokeW))
        }

        TvPointerStyle.CROSSHAIR -> {
            val arm = pointerPx * 0.46f
            val gap = pointerPx * 0.14f
            fun drawArms(center: Offset, c: Color, w: Float) {
                drawLine(c, Offset(center.x - arm, center.y), Offset(center.x - gap, center.y), w, StrokeCap.Round)
                drawLine(c, Offset(center.x + gap, center.y), Offset(center.x + arm, center.y), w, StrokeCap.Round)
                drawLine(c, Offset(center.x, center.y - arm), Offset(center.x, center.y - gap), w, StrokeCap.Round)
                drawLine(c, Offset(center.x, center.y + gap), Offset(center.x, center.y + arm), w, StrokeCap.Round)
            }
            drawArms(origin + shadowOffset, Color.Black.copy(alpha = 0.32f), strokeW * 1.7f)
            drawArms(origin, strokeColor, strokeW * 1.8f)
            drawArms(origin, fillColor, strokeW * 1.05f)
            drawCircle(strokeColor, radius = pointerPx * 0.09f, center = origin)
            drawCircle(fillColor, radius = pointerPx * 0.06f, center = origin)
        }
    }
}
