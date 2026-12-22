package com.bansify.browser.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bansify.browser.browser.DownloadFileHelper
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * State describing a video stream detected in a tab or opened in the Bansify Native Video Player.
 */
data class DetectedWebVideo(
    val tabId: String,
    val videoUrl: String,
    val title: String
) {
    val isDirectStream: Boolean
        get() = videoUrl.startsWith("http://", ignoreCase = true) ||
            videoUrl.startsWith("https://", ignoreCase = true)
}

private val PLAYBACK_SPEEDS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Full-featured Bansify Native Video Player overlay.
 *
 * Supports two playback modes seamlessly:
 * 1. Direct Media Stream (`http(s)://...mp4/m3u8/webm`): uses Android's hardware-accelerated
 *    `VideoView` / `MediaPlayer` with the active GeckoView User-Agent header.
 * 2. In-Page HTML5 / MSE DOM Video (`bansify://dom-video`): synchronizes Play/Pause, +/-10s seek,
 *    scrub bar, playback speed (0.5x–2.0x), mute toggle, and screen rotation with the underlying
 *    `<video>` element in the active GeckoView session.
 */
@Composable
fun NativeVideoPlayerOverlay(
    title: String,
    directVideoUrl: String?,
    activeTabId: String = "",
    userAgent: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isRemoteStream = !directVideoUrl.isNullOrBlank() &&
        (directVideoUrl.startsWith("http://", ignoreCase = true) ||
            directVideoUrl.startsWith("https://", ignoreCase = true))
    val isLocalVideoUri = DownloadFileHelper.isLocalMediaUri(directVideoUrl)
    val useDirectVideoView = isRemoteStream || isLocalVideoUri

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(useDirectVideoView) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableIntStateOf(1) } // 1.0x default
    var currentPosMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var isLandscapeLocked by remember { mutableStateOf(false) }

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isMediaPrepared by remember { mutableStateOf(false) }
    var hasPlaybackError by remember { mutableStateOf(false) }

    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex]
    val bridgeScope = rememberCoroutineScope()
    val managedSession = remember(activeTabId) { GeckoSessionRegistry.getManaged(activeTabId) }
    val activeTabIncognito = managedSession?.isIncognito ?: false
    val activePageUrlFlow = remember(managedSession) { managedSession?._url ?: MutableStateFlow("") }
    val activePageUrl by activePageUrlFlow.collectAsStateWithLifecycle()

    fun touchControls() {
        controlsVisible = true
        lastInteractionTick++
    }

    // Auto-hide controls after 4 seconds of inactivity while playing
    LaunchedEffect(controlsVisible, lastInteractionTick, isPlaying, isScrubbing) {
        if (controlsVisible && isPlaying && !isScrubbing) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    // Fallback DOM helper when direct EngineCookieSyncBridge port is unavailable
    fun runGeckoVideoScript(scriptBody: String) {
        if (activeTabId.isBlank()) return
        runCatching {
            GeckoSessionRegistry
                .getSession(activeTabId)
                ?.loadUri("javascript:$scriptBody")
        }
    }

    fun applyDomVideoState(state: EngineCookieSyncBridge.DomVideoState) {
        if (!state.found) return
        isPlaying = !state.paused
        isMuted = state.muted
        if (state.durationMs > 0L) {
            durationMs = state.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        if (!isScrubbing) {
            currentPosMs = state.currentTimeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        val matchedSpeedIdx = PLAYBACK_SPEEDS.indexOfFirst { abs(it - state.playbackRate) < 0.05f }
        if (matchedSpeedIdx >= 0) {
            speedIndex = matchedSpeedIdx
        }
    }

    DisposableEffect(useDirectVideoView, isRemoteStream, activeTabId) {
        if (isRemoteStream && activeTabId.isNotBlank()) {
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
        onDispose {
            isMediaPrepared = false
            val vv = videoViewRef
            videoViewRef = null
            mediaPlayerRef = null
            runCatching {
                vv?.stopPlayback()
            }
            if (isLandscapeLocked) {
                runCatching {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Poll real VideoView or live DOM <video> state via EngineCookieSyncBridge
    LaunchedEffect(useDirectVideoView, videoViewRef, activeTabId, activePageUrl, activeTabIncognito) {
        while (isActive) {
            if (useDirectVideoView) {
                val vv = videoViewRef
                if (vv != null) {
                    runCatching {
                        isPlaying = vv.isPlaying
                        val dur = vv.duration
                        val pos = vv.currentPosition
                        if (dur > 0) durationMs = dur
                        if (!isScrubbing && pos >= 0) currentPosMs = pos
                    }
                }
                delay(280L)
            } else {
                val domState = EngineCookieSyncBridge.queryDomVideoState(
                    tabId = activeTabId,
                    targetUrl = activePageUrl,
                    isIncognito = activeTabIncognito
                )
                if (domState != null && domState.found) {
                    applyDomVideoState(domState)
                }
                delay(350L)
            }
        }
    }

    fun sendDomCommand(
        command: String,
        deltaMs: Long = 0L,
        positionMs: Long = 0L,
        muted: Boolean = isMuted,
        speed: Float = playbackSpeed,
        fallbackJs: String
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
                speed = speed
            )
            if (res != null && res.found) {
                applyDomVideoState(res)
            } else {
                runGeckoVideoScript(fallbackJs)
            }
        }
    }

    fun togglePlayPause() {
        BansifyFeedback.click()
        touchControls()
        if (useDirectVideoView) {
            val vv = videoViewRef ?: return
            runCatching {
                if (vv.isPlaying) {
                    vv.pause()
                    isPlaying = false
                } else {
                    vv.start()
                    isPlaying = true
                }
            }
        } else {
            val nextPlay = !isPlaying
            isPlaying = nextPlay
            sendDomCommand(
                command = if (nextPlay) "play" else "pause",
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){if($nextPlay)v.play();else v.pause();}})();"
            )
        }
    }

    fun seekByMs(deltaMs: Int) {
        BansifyFeedback.click()
        touchControls()
        if (useDirectVideoView) {
            val vv = videoViewRef ?: return
            runCatching {
                val target = (vv.currentPosition + deltaMs).coerceIn(0, durationMs.coerceAtLeast(1))
                vv.seekTo(target)
                currentPosMs = target
            }
        } else {
            val deltaSec = deltaMs / 1000.0
            currentPosMs = (currentPosMs + deltaMs).coerceIn(0, durationMs.coerceAtLeast(currentPosMs + deltaMs))
            sendDomCommand(
                command = "seekBy",
                deltaMs = deltaMs.toLong(),
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=Math.max(0,(v.currentTime||0)+($deltaSec));}})();"
            )
        }
    }

    fun seekToFraction(fraction: Float) {
        if (durationMs <= 0) return
        val targetMs = (fraction.coerceIn(0f, 1f) * durationMs).toInt()
        currentPosMs = targetMs
        if (useDirectVideoView) {
            runCatching { videoViewRef?.seekTo(targetMs) }
        } else {
            val targetSec = targetMs / 1000.0
            sendDomCommand(
                command = "seekTo",
                positionMs = targetMs.toLong(),
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=$targetSec;}})();"
            )
        }
    }

    fun toggleMute() {
        BansifyFeedback.click()
        touchControls()
        val nextMuted = !isMuted
        isMuted = nextMuted
        if (useDirectVideoView) {
            runCatching {
                val vol = if (nextMuted) 0f else 1f
                if (isMediaPrepared && !hasPlaybackError) {
                    mediaPlayerRef?.setVolume(vol, vol)
                }
            }
        } else {
            sendDomCommand(
                command = "setMuted",
                muted = nextMuted,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.muted=$nextMuted;}})();"
            )
        }
    }

    fun cyclePlaybackSpeed() {
        BansifyFeedback.selection()
        touchControls()
        speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size
        val nextSpeed = PLAYBACK_SPEEDS[speedIndex]
        if (useDirectVideoView) {
            runCatching {
                val mp = mediaPlayerRef
                val vv = videoViewRef
                if (mp != null && isMediaPrepared && !hasPlaybackError && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    val wasPlaying = runCatching { vv?.isPlaying == true }.getOrDefault(isPlaying)
                    mp.playbackParams = mp.playbackParams.setSpeed(nextSpeed)
                    if (!wasPlaying) {
                        runCatching { mp.pause() }
                        isPlaying = false
                    }
                }
            }
        } else {
            sendDomCommand(
                command = "setSpeed",
                speed = nextSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.playbackRate=$nextSpeed;}})();"
            )
        }
    }

    fun toggleOrientation() {
        BansifyFeedback.click()
        touchControls()
        val nextLandscape = !isLandscapeLocked
        isLandscapeLocked = nextLandscape
        runCatching {
            activity?.requestedOrientation = if (nextLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
                if (controlsVisible) lastInteractionTick++
            }
            .testTag("native_video_player_overlay")
    ) {
        if (useDirectVideoView) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        val vv = VideoView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                            if (isLocalVideoUri) {
                                runCatching { setVideoURI(Uri.parse(directVideoUrl)) }
                            } else {
                                val headers = mutableMapOf<String, String>()
                                if (userAgent.isNotBlank()) headers["User-Agent"] = userAgent
                                runCatching {
                                    setVideoURI(Uri.parse(directVideoUrl), headers)
                                }.onFailure {
                                    runCatching { setVideoURI(Uri.parse(directVideoUrl)) }
                                }
                            }
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                isMediaPrepared = true
                                hasPlaybackError = false
                                isBuffering = false
                                durationMs = mp.duration.coerceAtLeast(0)
                                mp.isLooping = false
                                val vol = if (isMuted) 0f else 1f
                                runCatching { mp.setVolume(vol, vol) }
                                if (playbackSpeed != 1.0f) {
                                    runCatching { mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed) }
                                }
                                start()
                                isPlaying = true
                            }
                            setOnInfoListener { _, what, _ ->
                                when (what) {
                                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                                }
                                false
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                controlsVisible = true
                            }
                            setOnErrorListener { _, _, _ ->
                                isBuffering = false
                                isPlaying = false
                                isMediaPrepared = false
                                hasPlaybackError = true
                                true
                            }
                        }
                        videoViewRef = vv
                        addView(vv)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering) {
            CircularProgressIndicator(
                color = BansifyTokens.DarkPrimary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center)
            )
        }

        val inPipMode = activity?.isInPictureInPictureMode == true

        NativeVideoControlsOverlay(
            visible = controlsVisible && !inPipMode,
            title = title,
            activity = activity,
            playbackSpeed = playbackSpeed,
            isPlaying = isPlaying,
            isMuted = isMuted,
            isScrubbing = isScrubbing,
            scrubFraction = scrubFraction,
            currentPosMs = currentPosMs,
            durationMs = durationMs,
            onCycleSpeed = { cyclePlaybackSpeed() },
            onToggleMute = { toggleMute() },
            onToggleOrientation = { toggleOrientation() },
            onClose = onClose,
            onSeekByMs = { seekByMs(it) },
            onTogglePlayPause = { togglePlayPause() },
            onScrubChange = { frac ->
                isScrubbing = true
                scrubFraction = frac
                touchControls()
            },
            onScrubFinished = {
                seekToFraction(scrubFraction)
                isScrubbing = false
            }
        )
    }
}
