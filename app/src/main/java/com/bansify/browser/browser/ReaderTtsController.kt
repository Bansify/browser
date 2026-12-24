package com.bansify.browser.browser

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ReaderTtsState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val currentIndex: Int = -1,
    val totalParagraphs: Int = 0,
    val speed: Float = 1.0f,
    val errorMessage: String? = null
)

/**
 * Wraps Android's built-in offline [TextToSpeech] engine for Reading Mode narration.
 * Zero extra APK bloat and no network calls required.
 */
class ReaderTtsController(
    context: Context,
    private val paragraphs: List<String>
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(
        ReaderTtsState(totalParagraphs = paragraphs.size)
    )
    val state: StateFlow<ReaderTtsState> = _state.asStateFlow()

    @Volatile
    private var released = false

    @Volatile
    private var pendingAutoPlay = false

    @Volatile
    private var sessionToken = 0L

    private var tts: TextToSpeech? = null

    init {
        if (paragraphs.isNotEmpty()) {
            tts = try {
                TextToSpeech(appContext) { status ->
                    if (released) return@TextToSpeech
                    if (status == TextToSpeech.SUCCESS) {
                        configureEngine()
                        _state.update { it.copy(isReady = true, errorMessage = null) }
                        if (pendingAutoPlay) {
                            pendingAutoPlay = false
                            playFrom(0)
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isReady = false,
                                isPlaying = false,
                                isPaused = false,
                                errorMessage = "Text-to-speech engine is unavailable on this device."
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException || t is VirtualMachineError) throw t
                _state.update {
                    it.copy(
                        isReady = false,
                        errorMessage = "Text-to-speech engine could not be started."
                    )
                }
                null
            }
        }
    }

    private fun configureEngine() {
        val engine = tts ?: return
        runCatching {
            val langResult = engine.setLanguage(Locale.getDefault())
            if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                langResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                engine.setLanguage(Locale.US)
            }
        }
        runCatching { engine.setSpeechRate(_state.value.speed) }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val parsed = parseUtterance(utteranceId) ?: return
                if (released || parsed.first != sessionToken) return
                _state.update {
                    it.copy(
                        isPlaying = true,
                        isPaused = false,
                        currentIndex = parsed.second,
                        errorMessage = null
                    )
                }
            }

            override fun onDone(utteranceId: String?) {
                val parsed = parseUtterance(utteranceId) ?: return
                if (released || parsed.first != sessionToken) return
                val nextIndex = parsed.second + 1
                if (nextIndex < paragraphs.size) {
                    speakIndex(parsed.first, nextIndex)
                } else {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isPaused = false,
                            currentIndex = -1
                        )
                    }
                }
            }

            @Deprecated("Deprecated in API 21")
            override fun onError(utteranceId: String?) {
                handleSpeechError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleSpeechError(utteranceId)
            }
        })
    }

    private fun handleSpeechError(utteranceId: String?) {
        val parsed = parseUtterance(utteranceId) ?: return
        if (released || parsed.first != sessionToken) return
        _state.update {
            it.copy(
                isPlaying = false,
                isPaused = false,
                errorMessage = "Could not read this paragraph aloud."
            )
        }
    }

    fun togglePlayPause() {
        val snap = _state.value
        if (paragraphs.isEmpty()) return
        when {
            !snap.isReady -> {
                pendingAutoPlay = true
            }
            snap.isPlaying -> pause()
            snap.isPaused && snap.currentIndex in paragraphs.indices -> playFrom(snap.currentIndex)
            else -> playFrom(if (snap.currentIndex in paragraphs.indices) snap.currentIndex else 0)
        }
    }

    fun playFrom(index: Int) {
        if (released || paragraphs.isEmpty()) return
        val clamped = index.coerceIn(0, paragraphs.lastIndex)
        if (!_state.value.isReady) {
            pendingAutoPlay = true
            return
        }
        val token = ++sessionToken
        runCatching { tts?.stop() }
        _state.update {
            it.copy(
                isPlaying = true,
                isPaused = false,
                currentIndex = clamped,
                errorMessage = null
            )
        }
        speakIndex(token, clamped)
    }

    fun pause() {
        if (released) return
        sessionToken++
        runCatching { tts?.stop() }
        _state.update { it.copy(isPlaying = false, isPaused = it.currentIndex in paragraphs.indices) }
    }

    fun stop() {
        if (released) return
        pendingAutoPlay = false
        sessionToken++
        runCatching { tts?.stop() }
        _state.update { it.copy(isPlaying = false, isPaused = false, currentIndex = -1, errorMessage = null) }
    }

    fun skipPrevious() {
        if (paragraphs.isEmpty()) return
        val target = (_state.value.currentIndex - 1).coerceAtLeast(0)
        playFrom(target)
    }

    fun skipNext() {
        if (paragraphs.isEmpty()) return
        val target = (_state.value.currentIndex + 1).coerceAtMost(paragraphs.lastIndex)
        playFrom(target)
    }

    fun cycleSpeed() {
        val next = nextPlaybackSpeed(_state.value.speed)
        _state.update { it.copy(speed = next) }
        runCatching { tts?.setSpeechRate(next) }
        val snap = _state.value
        if (snap.isPlaying && snap.currentIndex in paragraphs.indices) {
            playFrom(snap.currentIndex)
        }
    }

    fun shutdown() {
        if (released) return
        released = true
        pendingAutoPlay = false
        sessionToken++
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    private fun speakIndex(token: Long, index: Int) {
        if (released || index !in paragraphs.indices) return
        val text = paragraphs[index].trim()
        if (text.isEmpty()) {
            if (index + 1 < paragraphs.size) {
                speakIndex(token, index + 1)
            } else {
                _state.update { it.copy(isPlaying = false, isPaused = false, currentIndex = -1) }
            }
            return
        }
        val params = Bundle()
        val utteranceId = "${token}_$index"
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    private fun parseUtterance(utteranceId: String?): Pair<Long, Int>? {
        val raw = utteranceId ?: return null
        val sep = raw.indexOf('_')
        if (sep <= 0) return null
        val token = raw.substring(0, sep).toLongOrNull() ?: return null
        val idx = raw.substring(sep + 1).toIntOrNull() ?: return null
        return token to idx
    }

    companion object {
        val SPEED_STEPS: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

        fun nextPlaybackSpeed(current: Float): Float {
            val idx = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
            return if (idx < 0 || idx == SPEED_STEPS.lastIndex) SPEED_STEPS.first() else SPEED_STEPS[idx + 1]
        }

        fun formatSpeedLabel(speed: Float): String = when {
            kotlin.math.abs(speed - 0.75f) < 0.05f -> "0.75x"
            kotlin.math.abs(speed - 1.0f) < 0.05f -> "1x"
            kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25x"
            kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5x"
            kotlin.math.abs(speed - 2.0f) < 0.05f -> "2x"
            else -> String.format(Locale.US, "%.2gx", speed)
        }
    }
}
