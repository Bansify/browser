package com.bansify.browser.ui.components

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens

@Composable
internal fun NativeVideoControlsOverlay(
    visible: Boolean,
    title: String,
    sourceBadge: String,
    activity: Activity?,
    playbackSpeed: Float,
    aspectMode: VideoAspectMode,
    seekStepMs: Int,
    audioBoostPercent: Int,
    sleepSecondsLeft: Int,
    isLoopEnabled: Boolean,
    abLoop: AbLoopState,
    isPlaying: Boolean,
    isMuted: Boolean,
    isScrubbing: Boolean,
    scrubFraction: Float,
    bufferedFraction: Float,
    currentPosMs: Int,
    durationMs: Int,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onCycleAspect: () -> Unit,
    onCycleSeekStep: () -> Unit,
    onCycleAbLoop: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleOrientation: () -> Unit,
    onLockScreen: () -> Unit,
    onClose: () -> Unit,
    onSeekByMs: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(210)),
        modifier = Modifier.fillMaxSize()
    ) {
        val statusParts = buildList {
            add(sourceBadge)
            if (abLoop.isActive) add("A-B")
            else if (abLoop.pointAMs != null) add("A→")
            if (isLoopEnabled) add("LOOP")
            if (audioBoostPercent > 100) add("${audioBoostPercent}% BOOST")
            if (sleepSecondsLeft > 0) add("Sleep ${formatSleepTimerShort(sleepSecondsLeft)}")
        }
        val subtitleText = statusParts.joinToString(" · ")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.82f),
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.16f),
                            Color.Black.copy(alpha = 0.30f),
                            Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { BansifyFeedback.click(); onClose() },
                            modifier = Modifier.testTag("native_video_close_button")
                        ) {
                            Icon(Icons.Default.Close, stringResource(R.string.cd_native_video_close), tint = Color.White)
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(BansifyTokens.DarkPrimary.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.SmartDisplay, null, tint = BansifyTokens.DarkPrimary, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.ifBlank { stringResource(R.string.native_video_player_title) },
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                color = if (audioBoostPercent > 100 || abLoop.isActive) VideoBoostAmber else Color.White.copy(alpha = 0.72f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { BansifyFeedback.click(); onLockScreen() },
                            modifier = Modifier.testTag("native_video_lock_button")
                        ) {
                            Icon(Icons.Default.Lock, "Lock controls", tint = Color.White)
                        }
                        IconButton(
                            onClick = { BansifyFeedback.click(); onOpenAudioSheet() },
                            modifier = Modifier.testTag("native_video_audio_button")
                        ) {
                            Icon(
                                Icons.Outlined.GraphicEq,
                                "Audio boost and sleep timer",
                                tint = if (audioBoostPercent > 100 || sleepSecondsLeft > 0) VideoBoostAmber else Color.White
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                            IconButton(
                                onClick = {
                                    BansifyFeedback.click()
                                    runCatching {
                                        val params = PictureInPictureParams.Builder()
                                            .setAspectRatio(Rational(16, 9))
                                            .build()
                                        activity.enterPictureInPictureMode(params)
                                    }
                                },
                                modifier = Modifier.testTag("native_video_pip_button")
                            ) {
                                Icon(Icons.Outlined.OpenInNew, "Picture-in-Picture", tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = { BansifyFeedback.click(); onOpenDisplaySheet() },
                            modifier = Modifier.testTag("native_video_more_button")
                        ) {
                            Icon(Icons.Outlined.Tune, "Display and playback settings", tint = Color.White)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerQuickChip(Icons.Outlined.Speed, formatSpeedLabel(playbackSpeed), playbackSpeed != 1.0f, onOpenSpeedSheet, "native_video_speed_button")
                    PlayerQuickChip(Icons.Outlined.AspectRatio, aspectMode.shortLabel, aspectMode != VideoAspectMode.FIT, onCycleAspect, "native_video_aspect_button")
                    PlayerQuickChip(Icons.Outlined.Repeat, abLoop.badgeLabel, abLoop.pointAMs != null, onCycleAbLoop, "native_video_ab_loop_button")
                    PlayerQuickChip(Icons.Outlined.Repeat, "Loop", isLoopEnabled, onToggleLoop, "native_video_loop_button")
                    PlayerQuickChip(Icons.Outlined.TouchApp, "${seekStepMs / 1000}s", seekStepMs != 10_000, onCycleSeekStep, "native_video_step_button")
                    PlayerQuickChip(
                        Icons.Outlined.GraphicEq,
                        if (audioBoostPercent > 100) "$audioBoostPercent%" else "Boost",
                        audioBoostPercent > 100,
                        onOpenAudioSheet,
                        "native_video_boost_chip",
                        VideoBoostAmber
                    )
                    PlayerQuickChip(Icons.Outlined.Bedtime, if (sleepSecondsLeft > 0) formatSleepTimerShort(sleepSecondsLeft) else "Timer", sleepSecondsLeft > 0, onOpenAudioSheet, "native_video_sleep_chip")
                    PlayerQuickChip(
                        if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if (isMuted) "Muted" else "Sound",
                        isMuted,
                        onToggleMute,
                        "native_video_mute_button"
                    )
                    PlayerQuickChip(Icons.Default.ScreenRotation, "Rotate", false, onToggleOrientation, "native_video_rotate_button")
                }
            }

            val stepSec = seekStepMs / 1000
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                TransportCircleButton(Icons.Default.FastRewind, "-${stepSec}s", stringResource(R.string.cd_native_video_rewind), false, { onSeekByMs(-seekStepMs) }, "native_video_rewind_button")
                TransportCircleButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, stringResource(R.string.cd_native_video_play_pause), true, onTogglePlayPause, "native_video_play_pause_button")
                TransportCircleButton(Icons.Default.FastForward, "+${stepSec}s", stringResource(R.string.cd_native_video_forward), false, { onSeekByMs(seekStepMs) }, "native_video_forward_button")
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val sliderVal = if (isScrubbing) scrubFraction.coerceIn(0f, 1f)
                else if (durationMs > 0) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                val displayPos = if (isScrubbing && durationMs > 0) (scrubFraction * durationMs).toInt() else currentPosMs

                if (isScrubbing && durationMs > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .border(1.dp, BansifyTokens.DarkPrimary.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = "${formatVideoDurationMs(displayPos)} / ${formatVideoDurationMs(durationMs)}",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 10.dp)) {
                        val barH = 4.dp.toPx()
                        val barY = (size.height - barH) / 2f
                        val buf = bufferedFraction.coerceIn(0f, 1f)
                        if (buf > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.36f),
                                topLeft = Offset(0f, barY),
                                size = Size(size.width * buf, barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                            )
                        }
                        if (durationMs > 0) {
                            abLoop.pointAMs?.let { aMs ->
                                drawRect(VideoBoostAmber, Offset(((aMs.toFloat() / durationMs).coerceIn(0f, 1f)) * size.width - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
                            }
                            abLoop.pointBMs?.let { bMs ->
                                drawRect(VideoBoostAmber, Offset(((bMs.toFloat() / durationMs).coerceIn(0f, 1f)) * size.width - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
                            }
                        }
                    }

                    Slider(
                        value = sliderVal,
                        onValueChange = onScrubChange,
                        onValueChangeFinished = onScrubFinished,
                        colors = SliderDefaults.colors(
                            thumbColor = BansifyTokens.DarkPrimary,
                            activeTrackColor = BansifyTokens.DarkPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("native_video_seek_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatVideoDurationMs(displayPos), color = Color.White.copy(alpha = 0.92f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (showRemainingTime) formatRemainingMs(displayPos, durationMs) else formatVideoDurationMs(durationMs),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleRemainingTime)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("native_video_duration_toggle")
                    )
                }
            }
        }
    }
}
