package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.ui.screens.settings.BansifyTokens
import kotlin.math.abs

private val CinemaSheetBg = Color(0xFF17181E)
private val CinemaChipBg = Color(0xFF262832)

/**
 * Dark-cinema modal bottom sheets for Bansify Pro Video Player:
 * - Playback speed (0.25x–3.0x slider + presets)
 * - Audio, Volume Boost (up to 200%) & Sleep Timer
 * - Aspect ratio, Double-tap seek step, A-B Repeat, Loop, and Keyboard/TV legend
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeVideoSettingsSheet(
    sheetType: VideoSheetType,
    playbackSpeed: Float,
    volumePercent: Int,
    audioBoostPercent: Int,
    supportsAudioBoost: Boolean,
    isMuted: Boolean,
    sleepTimerMinutes: Int,
    sleepSecondsLeft: Int,
    aspectMode: VideoAspectMode,
    seekStepMs: Int,
    isLoopEnabled: Boolean,
    abLoop: AbLoopState,
    currentPosMs: Int,
    onSelectSpeed: (Float) -> Unit,
    onVolumePercentChange: (Int) -> Unit,
    onSelectAudioBoost: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onSelectAspectMode: (VideoAspectMode) -> Unit,
    onSelectSeekStepMs: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onSetAbPointA: () -> Unit,
    onSetAbPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onResetZoom: () -> Unit,
    onDismiss: () -> Unit
) {
    if (sheetType == VideoSheetType.NONE) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CinemaSheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("native_video_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (sheetType) {
                VideoSheetType.SPEED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Speed, contentDescription = null, tint = BansifyTokens.DarkPrimary)
                            Text("Playback speed", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        TextButton(onClick = { onSelectSpeed(1.0f) }) {
                            Text("Reset 1x", color = BansifyTokens.DarkPrimary)
                        }
                    }

                    Text(
                        text = formatSpeedLabel(playbackSpeed),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = BansifyTokens.DarkPrimary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Slider(
                        value = playbackSpeed.coerceIn(0.25f, 3.0f),
                        onValueChange = { raw ->
                            val snapped = (raw * 20f).toInt() / 20f
                            onSelectSpeed(snapped.coerceIn(0.25f, 3.0f))
                        },
                        valueRange = 0.25f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = BansifyTokens.DarkPrimary,
                            activeTrackColor = BansifyTokens.DarkPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("native_video_speed_slider")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VIDEO_SPEED_PRESETS.forEach { preset ->
                            val selected = abs(preset - playbackSpeed) < 0.03f
                            CinemaOptionChip(
                                label = formatSpeedLabel(preset),
                                selected = selected,
                                onClick = { onSelectSpeed(preset) }
                            )
                        }
                    }
                    Text(
                        text = "Tip: Press & hold anywhere on the video for instant 2x speed.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }

                VideoSheetType.AUDIO_AND_TIMER -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = BansifyTokens.DarkPrimary
                        )
                        Text("Audio, boost & timer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Volume: ${if (isMuted) 0 else volumePercent}%", fontSize = 13.5.sp, color = Color.White)
                        TextButton(onClick = onToggleMute) {
                            Text(if (isMuted) "Unmute" else "Mute", color = BansifyTokens.DarkPrimary)
                        }
                    }
                    Slider(
                        value = (if (isMuted) 0 else volumePercent).toFloat(),
                        onValueChange = { onVolumePercentChange(it.toInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = BansifyTokens.DarkPrimary,
                            activeTrackColor = BansifyTokens.DarkPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = if (supportsAudioBoost) {
                            "Audio boost (loudness enhancer)"
                        } else {
                            "Audio boost (available on direct/local video streams)"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = if (supportsAudioBoost) 0.92f else 0.55f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VIDEO_AUDIO_BOOST_OPTIONS.forEach { boost ->
                            CinemaOptionChip(
                                label = "$boost%",
                                selected = audioBoostPercent == boost,
                                enabled = supportsAudioBoost,
                                onClick = { onSelectAudioBoost(boost) }
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = BansifyTokens.DarkPrimary, modifier = Modifier.size(18.dp))
                            Text("Sleep timer", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                        }
                        if (sleepSecondsLeft > 0) {
                            Text(
                                text = "${formatVideoDurationMs(sleepSecondsLeft * 1000)} left",
                                fontSize = 12.sp,
                                color = BansifyTokens.DarkPrimary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VIDEO_SLEEP_TIMER_OPTIONS_MIN.forEach { mins ->
                            CinemaOptionChip(
                                label = if (mins == 0) "Off" else "${mins}m",
                                selected = sleepTimerMinutes == mins,
                                onClick = { onSelectSleepTimer(mins) }
                            )
                        }
                    }
                }

                VideoSheetType.DISPLAY_AND_CONTROLS -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.AspectRatio, contentDescription = null, tint = BansifyTokens.DarkPrimary)
                        Text("Display & playback", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoAspectMode.entries.forEach { mode ->
                            CinemaOptionChip(
                                label = mode.label,
                                selected = aspectMode == mode,
                                onClick = { onSelectAspectMode(mode) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.TouchApp, contentDescription = null, tint = BansifyTokens.DarkPrimary, modifier = Modifier.size(18.dp))
                            Text("Double-tap seek step", fontSize = 13.5.sp, color = Color.White)
                        }
                        TextButton(onClick = onResetZoom) {
                            Text("Reset zoom", color = BansifyTokens.DarkPrimary, fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VIDEO_SEEK_STEP_OPTIONS_MS.forEach { step ->
                            CinemaOptionChip(
                                label = "${step / 1000}s",
                                selected = seekStepMs == step,
                                onClick = { onSelectSeekStepMs(step) }
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Repeat, contentDescription = null, tint = BansifyTokens.DarkPrimary, modifier = Modifier.size(18.dp))
                            Text("Loop video", fontSize = 14.sp, color = Color.White)
                        }
                        Switch(checked = isLoopEnabled, onCheckedChange = { onToggleLoop() })
                    }

                    Text(
                        text = "A-B repeat (loop any scene)",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CinemaOptionChip(
                            label = abLoop.pointAMs?.let { "A: ${formatVideoDurationMs(it)}" } ?: "Set A (${formatVideoDurationMs(currentPosMs)})",
                            selected = abLoop.pointAMs != null,
                            onClick = onSetAbPointA
                        )
                        CinemaOptionChip(
                            label = abLoop.pointBMs?.let { "B: ${formatVideoDurationMs(it)}" } ?: "Set B",
                            selected = abLoop.pointBMs != null,
                            onClick = onSetAbPointB
                        )
                        if (abLoop.pointAMs != null || abLoop.pointBMs != null) {
                            CinemaOptionChip(
                                label = "Clear",
                                selected = false,
                                onClick = onClearAbLoop
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Keys/TV: Space/K Play · ←/→/J/L Seek · ↑/↓ Vol · [ / ] Speed · A Fit · B Loop · M Mute · F Rotate · 0–9 Jump",
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.65f),
                            lineHeight = 16.sp
                        )
                    }
                }

                VideoSheetType.NONE -> Unit
            }
        }
    }
}

@Composable
private fun CinemaOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> CinemaChipBg.copy(alpha = 0.45f)
        selected -> BansifyTokens.DarkPrimary.copy(alpha = 0.24f)
        else -> CinemaChipBg
    }
    val borderColor = when {
        !enabled -> Color.White.copy(alpha = 0.06f)
        selected -> BansifyTokens.DarkPrimary
        else -> Color.White.copy(alpha = 0.14f)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        modifier = Modifier
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    !enabled -> Color.White.copy(alpha = 0.35f)
                    selected -> BansifyTokens.DarkPrimary
                    else -> Color.White.copy(alpha = 0.9f)
                }
            )
        }
    }
}
