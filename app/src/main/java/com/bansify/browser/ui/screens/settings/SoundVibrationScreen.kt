package com.bansify.browser.ui.screens.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.BansifyHaptics
import com.bansify.browser.feedback.HapticPattern
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-featured "Sound & vibration" sub-screen rendered inside SettingsSubScreenContent.
 * Provides master toggles, "how much" volume & vibration intensity sliders with live dial ticks,
 * quick profile presets, waveform haptic testers, per-category toggles, and a 19-event interactive
 * Sound & Haptic Studio with live preview buttons.
 */
@Composable
fun SoundVibrationSettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val chipBg = if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest

    val soundPercent = (settings.soundVolume.coerceIn(0f, 1f) * 100f).roundToInt()
    val hapticPercent = (settings.hapticIntensity.coerceIn(0.15f, 1f) * 100f).roundToInt()

    var lastSoundStep by remember { mutableIntStateOf(soundPercent / 5) }
    var lastHapticStep by remember { mutableIntStateOf(hapticPercent / 5) }

    val enabledCategoriesCount = remember(settings) {
        listOf(
            settings.soundClick,
            settings.soundScroll,
            settings.soundDialTick,
            settings.soundTabEvents,
            settings.soundBookmarkEvents,
            settings.soundDownloadEvents,
            settings.soundPullRefresh,
            settings.soundPageLoaded,
            settings.soundAccountUpdates
        ).count { it }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // --- Section 1: Quick Profiles & Live Status ---
        SoundSectionLabel("QUICK PROFILES", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 1,
            pastel = BansifyPastelPalette.Purple,
            artSeed = 31,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.GraphicEq,
                        pastel = BansifyPastelPalette.Purple
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tactile feedback profile",
                            color = onSurface,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$enabledCategoriesCount of 9 categories active • ${if (settings.soundEnabled) "Sound $soundPercent%" else "Sound Muted"} • ${if (settings.hapticEnabled) "Haptics $hapticPercent%" else "Haptics Off"}",
                            color = onVariant,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfilePresetChip(
                        label = "Balanced (Default)",
                        selected = settings.soundEnabled && settings.hapticEnabled &&
                            abs(settings.soundVolume - 0.70f) < 0.04f &&
                            abs(settings.hapticIntensity - 0.80f) < 0.04f &&
                            !settings.soundPageLoaded,
                        pastel = BansifyPastelPalette.Purple,
                        testTag = "sound_preset_balanced",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 0.70f,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.80f,
                                    soundClick = true,
                                    soundScroll = true,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = false,
                                    soundAccountUpdates = true
                                )
                            }
                            BansifyFeedback.preview(SoundEvent.SIGN_IN_OK, settings.copy(soundVolume = 0.70f, hapticIntensity = 0.80f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Gentle & Quiet",
                        selected = settings.soundEnabled &&
                            settings.soundVolume <= 0.40f &&
                            !settings.soundScroll,
                        pastel = BansifyPastelPalette.Mint,
                        testTag = "sound_preset_gentle",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 0.35f,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.45f,
                                    soundClick = true,
                                    soundScroll = false,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = false,
                                    soundAccountUpdates = true
                                )
                            }
                            BansifyFeedback.preview(SoundEvent.CLICK, settings.copy(soundVolume = 0.35f, hapticIntensity = 0.45f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Full Tactile (100%)",
                        selected = settings.soundEnabled && settings.hapticEnabled &&
                            settings.soundVolume >= 0.95f &&
                            settings.hapticIntensity >= 0.95f &&
                            settings.soundPageLoaded,
                        pastel = BansifyPastelPalette.Peach,
                        testTag = "sound_preset_full",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = true,
                                    soundVolume = 1.0f,
                                    hapticEnabled = true,
                                    hapticIntensity = 1.0f,
                                    soundClick = true,
                                    soundScroll = true,
                                    soundDialTick = true,
                                    soundTabEvents = true,
                                    soundBookmarkEvents = true,
                                    soundDownloadEvents = true,
                                    soundPullRefresh = true,
                                    soundPageLoaded = true,
                                    soundAccountUpdates = true
                                )
                            }
                            BansifyFeedback.preview(SoundEvent.BOOKMARK_ADD, settings.copy(soundVolume = 1.0f, hapticIntensity = 1.0f))
                        }
                    )
                    ProfilePresetChip(
                        label = "Haptics Only",
                        selected = !settings.soundEnabled && settings.hapticEnabled,
                        pastel = BansifyPastelPalette.Cyan,
                        testTag = "sound_preset_haptics_only",
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    soundEnabled = false,
                                    hapticEnabled = true,
                                    hapticIntensity = 0.85f
                                )
                            }
                            BansifyFeedback.previewHaptic(HapticPattern.SUCCESS, settings.copy(hapticEnabled = true, hapticIntensity = 0.85f))
                        }
                    )
                }
            }
        }

        // --- Section 2: Master Sound & Volume ("How much") ---
        SoundSectionLabel("SOUND EFFECTS & VOLUME", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 2,
            pastel = BansifyPastelPalette.Purple,
            artSeed = 32,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !settings.soundEnabled
                        onUpdateSettings { it.copy(soundEnabled = next) }
                        if (next) {
                            BansifyFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true))
                        } else {
                            BansifyFeedback.previewHaptic(HapticPattern.SELECTION, settings)
                        }
                    }
                    .testTag("switch_sound_enabled")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = if (settings.soundEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                    pastel = if (settings.soundEnabled) BansifyPastelPalette.Purple else BansifyPastelPalette.Rose
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Browser sound effects",
                        color = onSurface,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (settings.soundEnabled) {
                            "Playing synthesized UI clicks, scroll ticks & event cues"
                        } else {
                            "All browser UI sounds are muted"
                        },
                        color = onVariant,
                        fontSize = 12.5.sp
                    )
                }
                BansifyPillSwitch(
                    checked = settings.soundEnabled,
                    onCheckedChange = { next ->
                        onUpdateSettings { it.copy(soundEnabled = next) }
                        if (next) {
                            BansifyFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true))
                        }
                    }
                )
            }
        }

        ExpressiveGroupedCard(
            index = 1,
            totalCount = 2,
            pastel = BansifyPastelPalette.Purple,
            artSeed = 32,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sound volume level",
                            color = onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Adjust how loud clicks, ticks, and chimes play (${soundLevelDescription(soundPercent)})",
                            color = onVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(BansifyPastelPalette.Purple.container)
                                .padding(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$soundPercent%",
                                color = BansifyPastelPalette.Purple.onContainer,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowerPreviewButton(
                            pastel = BansifyPastelPalette.Purple,
                            testTag = "test_sound_volume_button",
                            onClick = {
                                BansifyFeedback.preview(SoundEvent.BOOKMARK_ADD, settings)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StepCircleButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Decrease sound volume",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.soundVolume - 0.10f).coerceIn(0f, 1f)
                            onUpdateSettings { it.copy(soundVolume = next, soundEnabled = next > 0f) }
                            BansifyFeedback.preview(SoundEvent.DIAL_TICK, settings.copy(soundVolume = next))
                        }
                    )
                    Slider(
                        value = settings.soundVolume.coerceIn(0f, 1f),
                        onValueChange = { raw ->
                            val quantized = (raw * 20f).roundToInt() / 20f
                            val step = (quantized * 20f).roundToInt()
                            onUpdateSettings {
                                it.copy(
                                    soundVolume = quantized,
                                    soundEnabled = if (quantized > 0f) true else it.soundEnabled
                                )
                            }
                            if (step != lastSoundStep) {
                                lastSoundStep = step
                                BansifyFeedback.dialTick(settings.copy(soundVolume = quantized, soundEnabled = true))
                            }
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slider_sound_volume")
                    )
                    StepCircleButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Increase sound volume",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.soundVolume + 0.10f).coerceIn(0f, 1f)
                            onUpdateSettings { it.copy(soundVolume = next, soundEnabled = true) }
                            BansifyFeedback.preview(SoundEvent.DIAL_TICK, settings.copy(soundVolume = next, soundEnabled = true))
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25 to 0.25f, 50 to 0.50f, 70 to 0.70f, 100 to 1.00f).forEach { (pct, value) ->
                        val isSelected = settings.soundEnabled && abs(settings.soundVolume - value) < 0.03f
                        QuickPercentPill(
                            label = "$pct%",
                            selected = isSelected,
                            pastel = BansifyPastelPalette.Purple,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onUpdateSettings { it.copy(soundEnabled = true, soundVolume = value) }
                                BansifyFeedback.preview(SoundEvent.CLICK, settings.copy(soundEnabled = true, soundVolume = value))
                            }
                        )
                    }
                }
            }
        }

        // --- Section 3: Master Vibration & Intensity ("How much") ---
        SoundSectionLabel("VIBRATION & HAPTICS INTENSITY", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 2,
            pastel = BansifyPastelPalette.Peach,
            artSeed = 33,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !settings.hapticEnabled
                        onUpdateSettings { it.copy(hapticEnabled = next) }
                        if (next) {
                            BansifyFeedback.previewHaptic(
                                HapticPattern.SUCCESS,
                                settings.copy(hapticEnabled = true)
                            )
                        }
                    }
                    .testTag("switch_haptic_enabled")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Vibration,
                    pastel = if (settings.hapticEnabled) BansifyPastelPalette.Peach else BansifyPastelPalette.Rose
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vibration & haptic waveforms",
                        color = onSurface,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (settings.hapticEnabled) {
                            "Crisp micro-pulses on taps, switches, pull-to-refresh & alerts"
                        } else {
                            "All browser vibrations are turned off"
                        },
                        color = onVariant,
                        fontSize = 12.5.sp
                    )
                }
                BansifyPillSwitch(
                    checked = settings.hapticEnabled,
                    onCheckedChange = { next ->
                        onUpdateSettings { it.copy(hapticEnabled = next) }
                        if (next) {
                            BansifyFeedback.previewHaptic(
                                HapticPattern.SUCCESS,
                                settings.copy(hapticEnabled = true)
                            )
                        }
                    }
                )
            }
        }

        ExpressiveGroupedCard(
            index = 1,
            totalCount = 2,
            pastel = BansifyPastelPalette.Peach,
            artSeed = 33,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vibration strength",
                            color = onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Scale motor amplitude for taps and multi-pulse waveforms (${hapticLevelDescription(hapticPercent)})",
                            color = onVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(BansifyTokens.FullShape)
                            .background(BansifyPastelPalette.Peach.container)
                            .padding(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$hapticPercent%",
                            color = BansifyPastelPalette.Peach.onContainer,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StepCircleButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Decrease vibration strength",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.hapticIntensity - 0.10f).coerceIn(0.15f, 1f)
                            onUpdateSettings { it.copy(hapticIntensity = next, hapticEnabled = true) }
                            BansifyFeedback.previewHaptic(
                                HapticPattern.SELECTION,
                                settings.copy(hapticIntensity = next, hapticEnabled = true)
                            )
                        }
                    )
                    Slider(
                        value = settings.hapticIntensity.coerceIn(0.15f, 1f),
                        onValueChange = { raw ->
                            val quantized = (raw * 20f).roundToInt() / 20f
                            val step = (quantized * 20f).roundToInt()
                            onUpdateSettings {
                                it.copy(
                                    hapticIntensity = quantized,
                                    hapticEnabled = true
                                )
                            }
                            if (step != lastHapticStep) {
                                lastHapticStep = step
                                BansifyFeedback.previewHaptic(
                                    HapticPattern.LIGHT,
                                    settings.copy(hapticIntensity = quantized, hapticEnabled = true)
                                )
                            }
                        },
                        valueRange = 0.15f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slider_haptic_intensity")
                    )
                    StepCircleButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Increase vibration strength",
                        chipBg = chipBg,
                        tint = onSurface,
                        onClick = {
                            val next = (settings.hapticIntensity + 0.10f).coerceIn(0.15f, 1f)
                            onUpdateSettings { it.copy(hapticIntensity = next, hapticEnabled = true) }
                            BansifyFeedback.previewHaptic(
                                HapticPattern.SELECTION,
                                settings.copy(hapticIntensity = next, hapticEnabled = true)
                            )
                        }
                    )
                }

                Text(
                    text = "Tap a waveform below to test at $hapticPercent% intensity:",
                    color = onVariant,
                    fontSize = 11.5.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Light (10ms)" to HapticPattern.LIGHT,
                        "Select (16ms)" to HapticPattern.SELECTION,
                        "Success (2x)" to HapticPattern.SUCCESS,
                        "Warning (2x)" to HapticPattern.WARNING,
                        "Error (3x)" to HapticPattern.ERROR
                    ).forEach { (label, pattern) ->
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(chipBg)
                                .border(
                                    width = 1.dp,
                                    color = BansifyPastelPalette.Peach.onContainer.copy(alpha = 0.15f),
                                    shape = BansifyTokens.FullShape
                                )
                                .clickable {
                                    BansifyFeedback.previewHaptic(
                                        pattern = pattern,
                                        settingsOverride = settings.copy(hapticEnabled = true)
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // --- Section 4: System & Incognito Behavior ---
        SoundSectionLabel("BEHAVIOR & PRIVACY", accent)

        ExpressiveGroupedCard(
            index = 0,
            totalCount = 2,
            pastel = BansifyPastelPalette.Cyan,
            artSeed = 34,
            modifier = Modifier.fillMaxWidth()
        ) {
            SoundToggleRowContent(
                title = "Follow system touch sounds",
                subtitle = "Mute browser sounds automatically when Android system Touch Sounds are turned off",
                icon = Icons.Outlined.Tune,
                pastel = BansifyPastelPalette.Cyan,
                checked = settings.followSystemTouchSounds,
                testTag = "switch_respect_system_sounds",
                onCheckedChange = { next ->
                    onUpdateSettings { it.copy(followSystemTouchSounds = next) }
                }
            )
        }

        ExpressiveGroupedCard(
            index = 1,
            totalCount = 2,
            pastel = BansifyPastelPalette.Cyan,
            artSeed = 34,
            modifier = Modifier.fillMaxWidth()
        ) {
            SoundToggleRowContent(
                title = "Play in Incognito mode",
                subtitle = "Allow UI sounds and haptics while browsing in private Incognito tabs",
                icon = Icons.Outlined.Security,
                pastel = BansifyPastelPalette.Blue,
                checked = settings.soundInIncognito,
                testTag = "switch_sound_incognito",
                onCheckedChange = { next ->
                    onUpdateSettings { it.copy(soundInIncognito = next) }
                }
            )
        }

        // --- Section 5: Per-Category Controls ---
        SoundSectionLabel("INTERACTION & EVENT CATEGORIES", accent)

        data class CategoryItem(
            val title: String,
            val subtitle: String,
            val icon: ImageVector,
            val pastel: BansifyPastelPair,
            val checked: Boolean,
            val previewEvent: SoundEvent,
            val testTag: String,
            val onToggle: (Boolean) -> Unit
        )

        val categories = listOf(
            CategoryItem(
                title = "Touch clicks",
                subtitle = "Toolbar buttons, pill switches, menu actions & cards",
                icon = Icons.Outlined.TouchApp,
                pastel = BansifyPastelPalette.Purple,
                checked = settings.soundClick,
                previewEvent = SoundEvent.CLICK,
                testTag = "switch_cat_click",
                onToggle = { next -> onUpdateSettings { it.copy(soundClick = next) } }
            ),
            CategoryItem(
                title = "Scroll & swipe ticks",
                subtitle = "Soft mechanical tick every 120 dp on web pages, Home, Settings & tabs",
                icon = Icons.Outlined.SwapVert,
                pastel = BansifyPastelPalette.Cyan,
                checked = settings.soundScroll,
                previewEvent = SoundEvent.SCROLL_PAGE,
                testTag = "switch_cat_scroll",
                onToggle = { next -> onUpdateSettings { it.copy(soundScroll = next) } }
            ),
            CategoryItem(
                title = "Slider & dial ticks",
                subtitle = "Micro-notches when dragging zoom, DPI, or volume sliders",
                icon = Icons.Outlined.Tune,
                pastel = BansifyPastelPalette.Blue,
                checked = settings.soundDialTick,
                previewEvent = SoundEvent.DIAL_TICK,
                testTag = "switch_cat_dial",
                onToggle = { next -> onUpdateSettings { it.copy(soundDialTick = next) } }
            ),
            CategoryItem(
                title = "Tab open & close",
                subtitle = "Rising two-note whoosh on new tab, falling cue when closing tabs",
                icon = Icons.Outlined.Tab,
                pastel = BansifyPastelPalette.Mint,
                checked = settings.soundTabEvents,
                previewEvent = SoundEvent.TAB_OPEN,
                testTag = "switch_cat_tabs",
                onToggle = { next -> onUpdateSettings { it.copy(soundTabEvents = next) } }
            ),
            CategoryItem(
                title = "Bookmarks & reading list",
                subtitle = "Bright chime when adding or removing bookmarks and saved pages",
                icon = Icons.Outlined.BookmarkBorder,
                pastel = BansifyPastelPalette.Peach,
                checked = settings.soundBookmarkEvents,
                previewEvent = SoundEvent.BOOKMARK_ADD,
                testTag = "switch_cat_bookmarks",
                onToggle = { next -> onUpdateSettings { it.copy(soundBookmarkEvents = next) } }
            ),
            CategoryItem(
                title = "Downloads",
                subtitle = "Audio cues when file downloads start, complete, or fail",
                icon = Icons.Outlined.Download,
                pastel = BansifyPastelPalette.Cyan,
                checked = settings.soundDownloadEvents,
                previewEvent = SoundEvent.DOWNLOAD_END,
                testTag = "switch_cat_downloads",
                onToggle = { next -> onUpdateSettings { it.copy(soundDownloadEvents = next) } }
            ),
            CategoryItem(
                title = "Pull to refresh & reload",
                subtitle = "Tactile pop when arming pull-to-refresh or reloading a page",
                icon = Icons.Outlined.Refresh,
                pastel = BansifyPastelPalette.Purple,
                checked = settings.soundPullRefresh,
                previewEvent = SoundEvent.PULL_REFRESH,
                testTag = "switch_cat_pull_refresh",
                onToggle = { next -> onUpdateSettings { it.copy(soundPullRefresh = next) } }
            ),
            CategoryItem(
                title = "Page loaded chime",
                subtitle = "Subtle harmonic breath when a webpage finishes loading",
                icon = Icons.Outlined.Language,
                pastel = BansifyPastelPalette.Rose,
                checked = settings.soundPageLoaded,
                previewEvent = SoundEvent.PAGE_LOADED,
                testTag = "switch_cat_page_loaded",
                onToggle = { next -> onUpdateSettings { it.copy(soundPageLoaded = next) } }
            ),
            CategoryItem(
                title = "Account, sync, prompts & updates",
                subtitle = "Chimes for Bansify sign-in, cloud sync, permission prompts & app updates",
                icon = Icons.Outlined.NotificationsActive,
                pastel = BansifyPastelPalette.Mint,
                checked = settings.soundAccountUpdates,
                previewEvent = SoundEvent.SIGN_IN_OK,
                testTag = "switch_cat_account_updates",
                onToggle = { next -> onUpdateSettings { it.copy(soundAccountUpdates = next) } }
            )
        )

        categories.forEachIndexed { idx, item ->
            ExpressiveGroupedCard(
                index = idx,
                totalCount = categories.size,
                pastel = BansifyPastelPalette.Mint,
                artSeed = 35,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !item.checked
                            item.onToggle(next)
                            if (next) {
                                BansifyFeedback.preview(item.previewEvent, settings)
                            }
                        }
                        .testTag(item.testTag)
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressivePastelIconBadge(
                        icon = item.icon,
                        pastel = item.pastel
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            color = onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = item.subtitle,
                            color = onVariant,
                            fontSize = 12.2.sp
                        )
                    }
                    FlowerPreviewButton(
                        pastel = item.pastel,
                        onClick = { BansifyFeedback.preview(item.previewEvent, settings) }
                    )
                    BansifyPillSwitch(
                        checked = item.checked,
                        onCheckedChange = { next ->
                            item.onToggle(next)
                            if (next) {
                                BansifyFeedback.preview(item.previewEvent, settings)
                            }
                        }
                    )
                }
            }
        }

        // --- Section 6: Sound & Haptic Catalogue (All 19 Bundled Cues with Live Preview) ---
        SoundSectionLabel("SOUND & HAPTIC STUDIO (19 BUNDLED CUES)", accent)

        val allEvents = SoundEvent.entries
        allEvents.forEachIndexed { idx, event ->
            val eventPastel = BansifyPastelPalette[idx % BansifyPastelPalette.size]
            val isEventActive = settings.soundEnabled && event.isCategoryEnabled(settings)
            ExpressiveGroupedCard(
                index = idx,
                totalCount = allEvents.size,
                pastel = BansifyPastelPalette.Rose,
                artSeed = 36,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { BansifyFeedback.preview(event, settings) }
                        .testTag("sound_preview_${event.fileName}")
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressivePastelIconBadge(
                        icon = iconForSoundEvent(event),
                        pastel = eventPastel,
                        size = 38.dp,
                        iconSize = 19.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = event.displayName,
                                color = onSurface,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .clip(BansifyTokens.FullShape)
                                    .background(chipBg)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (event.defaultHaptic == null) {
                                        "AUDIO ONLY"
                                    } else {
                                        "HAPTIC: ${event.defaultHaptic.name}"
                                    },
                                    color = onVariant,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = "${event.description} • ${if (isEventActive) "Active" else "Muted"}",
                            color = onVariant,
                            fontSize = 12.sp
                        )
                    }
                    FlowerPreviewButton(
                        pastel = eventPastel,
                        onClick = { BansifyFeedback.preview(event, settings) }
                    )
                }
            }
        }

        // --- Section 7: Reset to Defaults ---
        Spacer(modifier = Modifier.height(8.dp))
        ExpressiveGroupedCard(
            index = 0,
            totalCount = 1,
            pastel = BansifyPastelPalette.Blue,
            artSeed = 37,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val defaults = BrowserSettings()
                        onUpdateSettings {
                            it.copy(
                                soundEnabled = defaults.soundEnabled,
                                soundVolume = defaults.soundVolume,
                                hapticEnabled = defaults.hapticEnabled,
                                hapticIntensity = defaults.hapticIntensity,
                                followSystemTouchSounds = defaults.followSystemTouchSounds,
                                soundInIncognito = defaults.soundInIncognito,
                                soundClick = defaults.soundClick,
                                soundScroll = defaults.soundScroll,
                                soundDialTick = defaults.soundDialTick,
                                soundTabEvents = defaults.soundTabEvents,
                                soundBookmarkEvents = defaults.soundBookmarkEvents,
                                soundDownloadEvents = defaults.soundDownloadEvents,
                                soundPullRefresh = defaults.soundPullRefresh,
                                soundPageLoaded = defaults.soundPageLoaded,
                                soundAccountUpdates = defaults.soundAccountUpdates
                            )
                        }
                        BansifyFeedback.preview(SoundEvent.SIGN_IN_OK, defaults)
                    }
                    .testTag("reset_sound_vibration_defaults")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.RestartAlt,
                    pastel = BansifyPastelPalette.Blue
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Restore default sound & vibration settings",
                        color = onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Reset volume to 70%, vibration to 80%, and re-enable standard browser cues",
                        color = onVariant,
                        fontSize = 12.2.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundSectionLabel(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun SoundToggleRowContent(
    title: String,
    subtitle: String,
    icon: ImageVector,
    pastel: BansifyPastelPair,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                BansifyFeedback.selection()
                onCheckedChange(!checked)
            }
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressivePastelIconBadge(
            icon = icon,
            pastel = pastel
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = onVariant,
                fontSize = 12.2.sp
            )
        }
        BansifyPillSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun FlowerPreviewButton(
    pastel: BansifyPastelPair,
    onClick: () -> Unit,
    testTag: String = ""
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val fill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.85f)
    val stroke = if (isDark) pastel.container.copy(alpha = 0.30f) else pastel.onContainer.copy(alpha = 0.16f)
    val tint = if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .size(36.dp)
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val flower = buildScallop12Path(size)
            drawPath(path = flower, color = fill)
            drawPath(path = flower, color = stroke, style = Stroke(width = 1.1.dp.toPx()))
        }
        Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = "Preview sound and vibration",
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun StepCircleButton(
    icon: ImageVector,
    contentDescription: String,
    chipBg: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(chipBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun QuickPercentPill(
    label: String,
    selected: Boolean,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bg = if (selected) {
        pastel.container
    } else {
        if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val fg = if (selected) {
        pastel.onContainer
    } else {
        if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ProfilePresetChip(
    label: String,
    selected: Boolean,
    pastel: BansifyPastelPair,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bg = if (selected) {
        pastel.container
    } else {
        if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHighest
    }
    val fg = if (selected) {
        pastel.onContainer
    } else {
        if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    }
    val borderColor = if (selected) {
        pastel.onContainer.copy(alpha = 0.25f)
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .clip(BansifyTokens.FullShape)
            .background(bg)
            .border(1.dp, borderColor, BansifyTokens.FullShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun soundLevelDescription(percent: Int): String = when {
    percent == 0 -> "Muted"
    percent <= 35 -> "Subtle"
    percent <= 75 -> "Balanced"
    else -> "Crisp & Clear"
}

private fun hapticLevelDescription(percent: Int): String = when {
    percent <= 35 -> "Gentle pulse"
    percent <= 75 -> "Balanced"
    else -> "Strong tactile"
}

private fun iconForSoundEvent(event: SoundEvent): ImageVector = when (event) {
    SoundEvent.CLICK -> Icons.Outlined.TouchApp
    SoundEvent.SCROLL_PAGE, SoundEvent.SCROLL_HORIZONTAL -> Icons.Outlined.SwapVert
    SoundEvent.DIAL_TICK -> Icons.Outlined.Tune
    SoundEvent.TAB_OPEN, SoundEvent.TAB_CLOSE -> Icons.Outlined.Tab
    SoundEvent.BOOKMARK_ADD, SoundEvent.BOOKMARK_REMOVE -> Icons.Outlined.BookmarkBorder
    SoundEvent.DOWNLOAD_START, SoundEvent.DOWNLOAD_END, SoundEvent.DOWNLOAD_FAIL -> Icons.Outlined.Download
    SoundEvent.PULL_ARMED, SoundEvent.PULL_REFRESH -> Icons.Outlined.Refresh
    SoundEvent.PAGE_LOADED -> Icons.Outlined.Language
    SoundEvent.SIGN_IN_OK, SoundEvent.SIGN_IN_FAIL -> Icons.Outlined.AccountCircle
    SoundEvent.UPDATE_AVAILABLE, SoundEvent.UPDATE_READY -> Icons.Outlined.CheckCircle
    SoundEvent.PROMPT -> Icons.Outlined.NotificationsActive
}
