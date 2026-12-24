package com.bansify.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.ReaderTtsController
import com.bansify.browser.browser.ReaderTtsState
import com.bansify.browser.data.ReadingModeContent

private enum class ReaderPalette(val labelRes: Int, val bg: Color, val text: Color, val muted: Color) {
    DARK(R.string.reader_palette_dark, Color(0xFF161719), Color(0xFFE8EAED), Color(0xFF9AA0A6)),
    SEPIA(R.string.reader_palette_sepia, Color(0xFFF6EFE0), Color(0xFF33291E), Color(0xFF6B5D4D)),
    LIGHT(R.string.reader_palette_light, Color(0xFFFFFFFF), Color(0xFF1F1F1F), Color(0xFF5F6368))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingModeOverlay(
    content: ReadingModeContent,
    initialDark: Boolean,
    onClose: () -> Unit,
    enableTts: Boolean = true
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    var palette by remember { mutableStateOf(if (initialDark) ReaderPalette.DARK else ReaderPalette.LIGHT) }
    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var showAppearanceBar by remember { mutableStateOf(false) }
    var showListenBar by remember { mutableStateOf(false) }

    val ttsController = remember(content.url, content.paragraphs, enableTts) {
        if (enableTts && content.paragraphs.isNotEmpty()) {
            ReaderTtsController(context, content.paragraphs)
        } else {
            null
        }
    }
    DisposableEffect(ttsController) {
        onDispose { ttsController?.shutdown() }
    }
    val ttsState by (ttsController?.state?.collectAsState() ?: remember { mutableStateOf(ReaderTtsState()) })
    val listState = rememberLazyListState()

    LaunchedEffect(ttsState.currentIndex, ttsState.isPlaying) {
        if (ttsState.isPlaying && ttsState.currentIndex in content.paragraphs.indices) {
            listState.animateScrollToItem(ttsState.currentIndex + 1)
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.reading_mode_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text
                        )
                        Text(
                            text = content.domain,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted
                        )
                    }
                },
                actions = {
                    if (content.paragraphs.isNotEmpty() && enableTts) {
                        IconButton(
                            onClick = {
                                if (!showListenBar) {
                                    showListenBar = true
                                    ttsController?.togglePlayPause()
                                } else if (ttsState.isPlaying) {
                                    ttsController?.pause()
                                } else {
                                    ttsController?.togglePlayPause()
                                }
                            },
                            modifier = Modifier.testTag("reading_mode_listen_button")
                        ) {
                            Icon(
                                imageVector = if (ttsState.isPlaying) Icons.Default.Pause else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = stringResource(R.string.cd_reader_listen),
                                tint = if (showListenBar) MaterialTheme.colorScheme.primary else palette.text
                            )
                        }
                    }
                    IconButton(
                        onClick = { showAppearanceBar = !showAppearanceBar },
                        modifier = Modifier.testTag("reading_mode_appearance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FormatSize,
                            contentDescription = stringResource(R.string.cd_reading_appearance),
                            tint = palette.text
                        )
                    }
                    IconButton(
                        onClick = {
                            ttsController?.stop()
                            onClose()
                        },
                        modifier = Modifier.testTag("reading_mode_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close_reading_mode),
                            tint = palette.text
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg)
            )
        },
        bottomBar = {
            if (showListenBar && content.paragraphs.isNotEmpty() && enableTts) {
                ReaderAudioBar(
                    state = ttsState,
                    palette = palette,
                    onPlayPause = { ttsController?.togglePlayPause() },
                    onPrev = { ttsController?.skipPrevious() },
                    onNext = { ttsController?.skipNext() },
                    onCycleSpeed = { ttsController?.cycleSpeed() },
                    onStop = {
                        ttsController?.stop()
                        showListenBar = false
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(palette.bg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showAppearanceBar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReaderPalette.entries.forEach { option ->
                            FilterChip(
                                selected = palette == option,
                                onClick = { palette = option },
                                label = { Text(stringResource(option.labelRes)) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.reader_font_sample), fontSize = 13.sp, color = palette.muted)
                        Slider(
                            value = fontSizeSp,
                            onValueChange = { fontSizeSp = it },
                            valueRange = 14f..26f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        )
                        Text(stringResource(R.string.reader_font_sample), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = palette.text)
                    }
                }
                HorizontalDivider(color = palette.muted.copy(alpha = 0.25f))
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "header") {
                    Text(
                        text = content.title.ifBlank { content.domain },
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.text,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = content.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.25f))
                }

                if (content.paragraphs.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.reading_mode_empty_body),
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.6f).sp,
                            color = palette.muted
                        )
                    }
                } else {
                    itemsIndexed(content.paragraphs, key = { idx, _ -> "p_$idx" }) { index, paragraph ->
                        val isActive = showListenBar && ttsState.currentIndex == index
                        val highlightColor = if (isActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = if (palette == ReaderPalette.DARK) 0.20f else 0.12f)
                        } else {
                            Color.Transparent
                        }
                        Text(
                            text = paragraph,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.62f).sp,
                            color = palette.text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(highlightColor)
                                .clickable(enabled = enableTts && showListenBar) {
                                    ttsController?.playFrom(index)
                                }
                                .padding(horizontal = if (isActive) 10.dp else 0.dp, vertical = if (isActive) 6.dp else 2.dp)
                        )
                    }
                }

                item(key = "footer") { Spacer(modifier = Modifier.height(32.dp)) }
            }
        }
    }
}

@Composable
private fun ReaderAudioBar(
    state: ReaderTtsState,
    palette: ReaderPalette,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCycleSpeed: () -> Unit,
    onStop: () -> Unit
) {
    val barBg = when (palette) {
        ReaderPalette.DARK -> Color(0xFF23252A)
        ReaderPalette.SEPIA -> Color(0xFFECE2CE)
        ReaderPalette.LIGHT -> Color(0xFFF3F4F6)
    }
    Surface(
        color = barBg,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reader_tts_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (!state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (state.currentIndex >= 0) {
                        stringResource(
                            R.string.reader_tts_progress_fmt,
                            state.currentIndex + 1,
                            state.totalParagraphs
                        )
                    } else {
                        stringResource(R.string.reader_tts_ready)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onCycleSpeed,
                        modifier = Modifier.testTag("reader_tts_speed_button")
                    ) {
                        Text(
                            text = ReaderTtsController.formatSpeedLabel(state.speed),
                            fontWeight = FontWeight.SemiBold,
                            color = palette.text
                        )
                    }
                    IconButton(
                        onClick = onPrev,
                        modifier = Modifier.testTag("reader_tts_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_reader_prev_paragraph),
                            tint = palette.text
                        )
                    }
                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.testTag("reader_tts_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (state.isPlaying) R.string.cd_reader_pause else R.string.cd_reader_play
                            ),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.testTag("reader_tts_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = stringResource(R.string.cd_reader_next_paragraph),
                            tint = palette.text
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier.testTag("reader_tts_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.cd_reader_stop),
                            tint = palette.muted
                        )
                    }
                }
            }
        }
    }
}
