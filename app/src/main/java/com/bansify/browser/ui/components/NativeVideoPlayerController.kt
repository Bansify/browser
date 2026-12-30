package com.bansify.browser.ui.components

import android.app.Activity
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Plain engine-binding collaborator for [NativeVideoPlayerOverlay] encapsulating
 * direct `VideoView`/`MediaPlayer`/`LoudnessEnhancer` operations, hardware volume/brightness,
 * aspect layout resizing, and `EngineCookieSyncBridge` DOM video fallback commands.
 */
internal class NativeVideoPlaybackController(
    private val activity: Activity?,
    private val audioManager: AudioManager?,
    private val maxStreamVol: Int,
    private val useDirectVideoView: Boolean,
    private val activeTabId: String,
    private val activePageUrl: String,
    private val activeTabIncognito: Boolean,
    private val bridgeScope: CoroutineScope
) {
    var containerRef: FrameLayout? = null
    var videoViewRef: VideoView? = null
    var mediaPlayerRef: MediaPlayer? = null
    var isMediaPrepared: Boolean = false
    var hasPlaybackError: Boolean = false
    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun applyVideoSurfaceLayout(mode: VideoAspectMode, videoWidth: Int, videoHeight: Int) {
        val container = containerRef ?: return
        val vv = videoViewRef ?: return
        if (container.width <= 0 || container.height <= 0) return
        val (targetW, targetH) = computeVideoLayoutDimensions(container.width, container.height, videoWidth, videoHeight, mode)
        val lp = vv.layoutParams as? FrameLayout.LayoutParams
            ?: FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
        if (lp.width != targetW || lp.height != targetH || lp.gravity != Gravity.CENTER) {
            lp.width = targetW
            lp.height = targetH
            lp.gravity = Gravity.CENTER
            vv.layoutParams = lp
        }
    }

    fun releaseEnhancer() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    fun applyAudioBoost(boostPercent: Int) {
        val mp = mediaPlayerRef ?: return
        if (!useDirectVideoView) return
        runCatching {
            if (boostPercent <= 100) {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.setTargetGain(0)
                return@runCatching
            }
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(mp.audioSessionId).also {
                loudnessEnhancer = it
            }
            enhancer.setTargetGain(((boostPercent - 100) * 15).coerceIn(0, 1500))
            enhancer.enabled = true
        }
    }

    fun runGeckoVideoScript(scriptBody: String) {
        if (activeTabId.isBlank()) return
        runCatching {
            GeckoSessionRegistry.getSession(activeTabId)?.loadUri("javascript:$scriptBody")
        }
    }

    fun pauseUnderlyingWebVideo() {
        if (activeTabId.isBlank()) return
        if (EngineCookieSyncBridge.isPortConnected) {
            bridgeScope.launch {
                EngineCookieSyncBridge.controlDomVideo(
                    tabId = activeTabId,
                    targetUrl = activePageUrl,
                    isIncognito = activeTabIncognito,
                    command = "pause"
                )
            }
        } else {
            runGeckoVideoScript("(function(){var v=document.querySelector('video');if(v&&!v.paused){v.pause();}})();")
        }
    }

    fun sendDomCommand(
        command: String,
        deltaMs: Long = 0L,
        positionMs: Long = 0L,
        muted: Boolean = false,
        speed: Float = 1.0f,
        volume: Float? = null,
        loop: Boolean? = null,
        fallbackJs: String,
        onState: (EngineCookieSyncBridge.DomVideoState) -> Unit
    ) {
        bridgeScope.launch {
            val res = EngineCookieSyncBridge.controlDomVideo(
                tabId = activeTabId,
                targetUrl = activePageUrl,
                isIncognito = activeTabIncognito,
                command = command,
                deltaMs = deltaMs,
                positionMs = positionMs,
                muted = muted,
                speed = speed,
                volume = volume,
                loop = loop
            )
            if (res != null && res.found) onState(res) else runGeckoVideoScript(fallbackJs)
        }
    }

    fun applySystemVolume(normalized: Float, isMuted: Boolean) {
        val clamped = normalized.coerceIn(0f, 1f)
        audioManager?.let { am ->
            runCatching {
                val targetIndex = (clamped * maxStreamVol).roundToInt().coerceIn(0, maxStreamVol)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
            }
        }
        if (useDirectVideoView && isMediaPrepared && !hasPlaybackError) {
            val mpVol = if (isMuted) 0f else 1f
            runCatching { mediaPlayerRef?.setVolume(mpVol, mpVol) }
        }
    }

    fun applyWindowBrightness(normalized: Float) {
        val clamped = normalized.coerceIn(0.02f, 1f)
        runCatching {
            val win = activity?.window ?: return@runCatching
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
    }

    fun applyDirectPlaybackSpeed(speed: Float, fallbackIsPlaying: Boolean): Boolean {
        var stillPlaying = fallbackIsPlaying
        runCatching {
            val mp = mediaPlayerRef
            val vv = videoViewRef
            if (mp != null && isMediaPrepared && !hasPlaybackError && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val wasPlaying = runCatching { vv?.isPlaying == true }.getOrDefault(fallbackIsPlaying)
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
                if (!wasPlaying) {
                    runCatching { mp.pause() }
                    stillPlaying = false
                }
            }
        }
        return stillPlaying
    }

    fun disposePlayback() {
        isMediaPrepared = false
        releaseEnhancer()
        val vv = videoViewRef
        videoViewRef = null
        mediaPlayerRef = null
        containerRef = null
        runCatching { vv?.stopPlayback() }
    }
}
