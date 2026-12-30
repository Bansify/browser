package com.bansify.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.ui.screens.settings.BansifyTokens
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * MX Player-grade gesture surface sitting above the video surface:
 * - Single tap: toggle controls (or show Unlock pill when locked)
 * - Double tap left/right third: cumulative -step / +step seek with animated chevron arc
 * - Double tap center: instant play/pause flash
 * - Long press hold: instant 2.0x speed boost (restores original speed on release)
 * - Horizontal drag: live timestamp seek preview (commits on release)
 * - Vertical drag left half: screen brightness (0..100%)
 * - Vertical drag right half: volume (0..100%, with boost readout)
 * - Two-finger pinch: video zoom (1.0x..3.0x)
 * - Desktop mouse wheel: volume (Shift+wheel: seek ±5s)
 */
@Composable
internal fun NativeVideoGestureLayer(
    isScreenLocked: Boolean,
    enablePinchZoom: Boolean,
    currentPosMs: Int,
    durationMs: Int,
    currentVolumeNorm: Float,
    currentBrightnessNorm: Float,
    onSingleTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onHoldSpeedStart: () -> Unit,
    onHoldSpeedEnd: () -> Unit,
    onSeekPreview: (targetMs: Int, deltaMs: Int) -> Unit,
    onSeekCommit: (targetMs: Int) -> Unit,
    onVolumeAdjust: (normalized: Float) -> Unit,
    onBrightnessAdjust: (normalized: Float) -> Unit,
    onGestureEnd: () -> Unit,
    onPinchZoomDelta: (zoomFactor: Float) -> Unit,
    onWheelVolumeDelta: (deltaPercent: Int) -> Unit,
    onWheelSeekDelta: (deltaMs: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var activeGesture by remember { mutableStateOf(VideoGestureKind.NONE) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    var totalDy by remember { mutableFloatStateOf(0f) }
    var dragBasePosMs by remember { mutableStateOf(0) }
    var dragBaseVol by remember { mutableFloatStateOf(currentVolumeNorm) }
    var dragBaseBright by remember { mutableFloatStateOf(currentBrightnessNorm) }
    var holdingSpeed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            // Desktop mouse wheel: volume (Shift + wheel: fine seek)
            .pointerInput(isScreenLocked) {
                if (isScreenLocked) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.type == PointerEventType.Scroll) {
                            val change = event.changes.firstOrNull() ?: continue
                            val dy = change.scrollDelta.y
                            if (abs(dy) > 0.01f) {
                                change.consume()
                                if (event.keyboardModifiers.isShiftPressed) {
                                    onWheelSeekDelta(if (dy > 0f) -5_000 else 5_000)
                                } else {
                                    onWheelVolumeDelta(if (dy > 0f) -5 else 5)
                                }
                            }
                        }
                    }
                }
            }
            // Pinch-to-zoom (two fingers only; never blocks single-finger swipes)
            .pointerInput(isScreenLocked, enablePinchZoom) {
                if (isScreenLocked || !enablePinchZoom) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (abs(zoom - 1f) > 0.01f) {
                                onPinchZoomDelta(zoom)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            // Tap, double-tap (left/center/right), and long-press 2x hold
            .pointerInput(isScreenLocked) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { offset ->
                        if (isScreenLocked) {
                            onSingleTap()
                            return@detectTapGestures
                        }
                        val w = containerSize.width.coerceAtLeast(1)
                        when {
                            offset.x < w * 0.34f -> onDoubleTapLeft()
                            offset.x > w * 0.66f -> onDoubleTapRight()
                            else -> onDoubleTapCenter()
                        }
                    },
                    onLongPress = {
                        if (!isScreenLocked) {
                            holdingSpeed = true
                            onHoldSpeedStart()
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (holdingSpeed) {
                            holdingSpeed = false
                            onHoldSpeedEnd()
                        }
                    }
                )
            }
            // Single-finger horizontal seek & vertical brightness/volume drags
            .pointerInput(isScreenLocked, durationMs, currentPosMs, currentVolumeNorm, currentBrightnessNorm) {
                if (isScreenLocked) return@pointerInput
                detectDragGestures(
                    onDragStart = { start ->
                        if (holdingSpeed) {
                            holdingSpeed = false
                            onHoldSpeedEnd()
                        }
                        dragStartX = start.x
                        totalDx = 0f
                        totalDy = 0f
                        activeGesture = VideoGestureKind.NONE
                        dragBasePosMs = currentPosMs
                        dragBaseVol = currentVolumeNorm
                        dragBaseBright = currentBrightnessNorm
                    },
                    onDrag = { change, dragAmount ->
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        val w = containerSize.width.toFloat().coerceAtLeast(1f)
                        val h = containerSize.height.toFloat().coerceAtLeast(1f)

                        if (activeGesture == VideoGestureKind.NONE) {
                            val threshold = 18f
                            if (abs(totalDx) > threshold || abs(totalDy) > threshold) {
                                activeGesture = if (abs(totalDx) > abs(totalDy) * 1.15f) {
                                    VideoGestureKind.SEEK
                                } else if (dragStartX < w * 0.5f) {
                                    VideoGestureKind.BRIGHTNESS
                                } else {
                                    VideoGestureKind.VOLUME
                                }
                            }
                        }

                        when (activeGesture) {
                            VideoGestureKind.SEEK -> {
                                change.consume()
                                val deltaMs = resolveHorizontalSeekDeltaMs(totalDx, w, durationMs)
                                val upper = if (durationMs > 0) durationMs else (dragBasePosMs + deltaMs).coerceAtLeast(0)
                                val target = (dragBasePosMs + deltaMs).coerceIn(0, upper)
                                onSeekPreview(target, target - dragBasePosMs)
                            }
                            VideoGestureKind.BRIGHTNESS -> {
                                change.consume()
                                val next = resolveVerticalControlValue(dragBaseBright, totalDy, h)
                                onBrightnessAdjust(next)
                            }
                            VideoGestureKind.VOLUME -> {
                                change.consume()
                                val next = resolveVerticalControlValue(dragBaseVol, totalDy, h)
                                onVolumeAdjust(next)
                            }
                            VideoGestureKind.NONE -> Unit
                        }
                    },
                    onDragEnd = {
                        if (activeGesture == VideoGestureKind.SEEK) {
                            val w = containerSize.width.toFloat().coerceAtLeast(1f)
                            val deltaMs = resolveHorizontalSeekDeltaMs(totalDx, w, durationMs)
                            val upper = if (durationMs > 0) durationMs else (dragBasePosMs + deltaMs).coerceAtLeast(0)
                            val target = (dragBasePosMs + deltaMs).coerceIn(0, upper)
                            onSeekCommit(target)
                        }
                        activeGesture = VideoGestureKind.NONE
                        onGestureEnd()
                    },
                    onDragCancel = {
                        activeGesture = VideoGestureKind.NONE
                        onGestureEnd()
                    }
                )
            }
            .testTag("native_video_gesture_layer")
    )
}

/**
 * Floating HUD feedback badges for MX-style gestures:
 * - Brightness / Volume vertical gauge pill
 * - Seek delta + exact preview timestamp pill
 * - Double-tap rewind/forward arc overlays
 * - Hold-for-2x glowing speed pill
 * - Screen lock floating unlock pill
 */
@Composable
internal fun NativeVideoHudOverlays(
    activeGesture: VideoGestureKind,
    brightnessPercent: Int,
    volumePercent: Int,
    audioBoostPercent: Int,
    isMuted: Boolean,
    seekPreviewTargetMs: Int,
    seekPreviewDeltaMs: Int,
    doubleTapSeekDeltaMs: Int,
    doubleTapIsLeft: Boolean,
    showCenterPlayFlash: Boolean,
    isPlaying: Boolean,
    isHoldingBoostSpeed: Boolean,
    zoomScale: Float,
    isScreenLocked: Boolean,
    showUnlockPill: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Hold-for-2x top pill
        AnimatedVisibility(
            visible = isHoldingBoostSpeed,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .border(1.dp, BansifyTokens.DarkPrimary.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .testTag("native_video_hold_2x_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "2x speed",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = BansifyTokens.DarkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Brightness / Volume vertical gauge pill
        AnimatedVisibility(
            visible = activeGesture == VideoGestureKind.BRIGHTNESS || activeGesture == VideoGestureKind.VOLUME,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(
                    if (activeGesture == VideoGestureKind.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd
                )
                .padding(horizontal = 36.dp)
        ) {
            val isBright = activeGesture == VideoGestureKind.BRIGHTNESS
            val displayPercent = if (isBright) brightnessPercent else if (isMuted) 0 else volumePercent
            val effectiveBoost = if (!isBright && audioBoostPercent > 100 && !isMuted) {
                ((volumePercent * audioBoostPercent) / 100f).roundToInt()
            } else {
                displayPercent
            }
            val barColor = if (!isBright && audioBoostPercent > 100 && !isMuted) {
                Color(0xFFFFB74D)
            } else {
                BansifyTokens.DarkPrimary
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.74f),
                modifier = Modifier
                    .width(142.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .testTag(if (isBright) "native_video_brightness_hud" else "native_video_volume_hud")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isBright -> Icons.Default.BrightnessHigh
                            isMuted || volumePercent == 0 -> Icons.AutoMirrored.Filled.VolumeOff
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = null,
                        tint = barColor,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "$effectiveBoost%",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { (displayPercent / 100f).coerceIn(0f, 1f) },
                        color = barColor,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }

        // Horizontal seek preview badge
        AnimatedVisibility(
            visible = activeGesture == VideoGestureKind.SEEK,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .testTag("native_video_seek_hud")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatVideoDurationMs(seekPreviewTargetMs),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "[ ${formatSeekDeltaBadge(seekPreviewDeltaMs)} ]",
                        color = BansifyTokens.DarkPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Double-tap left / right cumulative ripple badge
        AnimatedVisibility(
            visible = doubleTapSeekDeltaMs != 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (doubleTapIsLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxWidth(0.36f)
                .fillMaxHeight(0.65f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(
                        if (doubleTapIsLeft) {
                            RoundedCornerShape(topEnd = 160.dp, bottomEnd = 160.dp)
                        } else {
                            RoundedCornerShape(topStart = 160.dp, bottomStart = 160.dp)
                        }
                    )
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (doubleTapIsLeft) Icons.Default.FastRewind else Icons.Default.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatSeekDeltaBadge(doubleTapSeekDeltaMs),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Double-tap center play/pause flash
        AnimatedVisibility(
            visible = showCenterPlayFlash,
            enter = fadeIn() + scaleIn(initialScale = 0.75f),
            exit = fadeOut() + scaleOut(targetScale = 1.15f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        // Active pinch-zoom indicator
        if (abs(zoomScale - 1f) > 0.04f && activeGesture == VideoGestureKind.NONE) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.66f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 66.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fx zoom", zoomScale),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Floating Unlock button when Screen Lock is enabled
        AnimatedVisibility(
            visible = isScreenLocked && showUnlockPill,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier
                    .border(1.dp, BansifyTokens.DarkPrimary.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onUnlock)
                    .testTag("native_video_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Tap to unlock controls",
                        tint = BansifyTokens.DarkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Locked · Tap to unlock",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
