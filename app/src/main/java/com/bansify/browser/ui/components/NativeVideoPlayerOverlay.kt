package com.bansify.browser.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive

data class DetectedWebVideo(
    val tabId: String,
    val videoUrl: String,
    val title: String
) {
    val isDirectStream: Boolean
        get() = videoUrl.startsWith("http://", ignoreCase = true) ||
            videoUrl.startsWith("https://", ignoreCase = true)
}

/**
 * MX Player–grade Bansify Native Video Player overlay supporting Phone (touch gestures),
 * Desktop (mouse wheel + keyboard shortcuts), and Android TV (D-pad remote).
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
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxStreamVol = remember(audioManager) { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }

    val isRemoteStream = !directVideoUrl.isNullOrBlank() &&
        (directVideoUrl.startsWith("http://", ignoreCase = true) || directVideoUrl.startsWith("https://", ignoreCase = true))
    val isLocalVideoUri = DownloadFileHelper.isLocalMediaUri(directVideoUrl)
    val useDirectVideoView = isRemoteStream || isLocalVideoUri

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(useDirectVideoView) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var preHoldSpeed by remember { mutableFloatStateOf(1.0f) }
    var isHoldingBoostSpeed by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var bufferedFraction by remember { mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var hasPlaybackError by remember { mutableStateOf(false) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }

    var isScreenLocked by remember { mutableStateOf(false) }
    var showUnlockPill by remember { mutableStateOf(false) }
    var unlockPillTick by remember { mutableIntStateOf(0) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var seekStepMs by remember { mutableIntStateOf(10_000) }
    var isLoopEnabled by remember { mutableStateOf(false) }
    var abLoop by remember { mutableStateOf(AbLoopState()) }
    var audioBoostPercent by remember { mutableIntStateOf(100) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepSecondsLeft by remember { mutableIntStateOf(0) }
    var activeSheet by remember { mutableStateOf(VideoSheetType.NONE) }

    var volumeNorm by remember {
        mutableFloatStateOf(((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxStreamVol).toFloat() / maxStreamVol).coerceIn(0f, 1f))
    }
    var brightnessNorm by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current in 0f..1f) current else 0.55f)
    }
    var activeGesture by remember { mutableStateOf(VideoGestureKind.NONE) }
    var hudHideTick by remember { mutableIntStateOf(0) }
    var seekPreviewTargetMs by remember { mutableIntStateOf(0) }
    var seekPreviewDeltaMs by remember { mutableIntStateOf(0) }
    var doubleTapSeekDeltaMs by remember { mutableIntStateOf(0) }
    var doubleTapIsLeft by remember { mutableStateOf(false) }
    var doubleTapTick by remember { mutableIntStateOf(0) }
    var showCenterPlayFlash by remember { mutableStateOf(false) }
    var centerFlashTick by remember { mutableIntStateOf(0) }

    val bridgeScope = rememberCoroutineScope()
    val managedSession = remember(activeTabId) { GeckoSessionRegistry.getManaged(activeTabId) }
    val activeTabIncognito = managedSession?.isIncognito ?: false
    val activePageUrlFlow = remember(managedSession) { managedSession?._url ?: MutableStateFlow("") }
    val activePageUrl by activePageUrlFlow.collectAsStateWithLifecycle()

    val controller = remember(activity, audioManager, useDirectVideoView, activeTabId, activePageUrl, activeTabIncognito) {
        NativeVideoPlaybackController(
            activity = activity,
            audioManager = audioManager,
            maxStreamVol = maxStreamVol,
            useDirectVideoView = useDirectVideoView,
            activeTabId = activeTabId,
            activePageUrl = activePageUrl,
            activeTabIncognito = activeTabIncognito,
            bridgeScope = bridgeScope
        )
    }

    fun touchControls() {
        if (!isScreenLocked) {
            controlsVisible = true
            lastInteractionTick++
        } else {
            showUnlockPill = true
            unlockPillTick++
        }
    }

    fun applyDomState(state: EngineCookieSyncBridge.DomVideoState) {
        if (!state.found) return
        isPlaying = !state.paused
        isMuted = state.muted
        isLoopEnabled = state.loop
        if (state.durationMs > 0L) durationMs = state.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (!isScrubbing) currentPosMs = state.currentTimeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (!isHoldingBoostSpeed) playbackSpeed = state.playbackRate.coerceIn(0.25f, 3.0f)
    }

    fun setPlaybackSpeedValue(targetSpeed: Float, isTemporaryHold: Boolean = false) {
        val clamped = targetSpeed.coerceIn(0.25f, 3.0f)
        playbackSpeed = clamped
        if (!isTemporaryHold) touchControls()
        if (useDirectVideoView) {
            isPlaying = controller.applyDirectPlaybackSpeed(clamped, isPlaying)
        } else {
            controller.sendDomCommand(
                command = "setSpeed",
                speed = clamped,
                muted = isMuted,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.playbackRate=$clamped;}})();",
                onState = ::applyDomState
            )
        }
    }

    fun applyVolumeNormalized(nextNorm: Float, showHud: Boolean = false) {
        val clamped = nextNorm.coerceIn(0f, 1f)
        volumeNorm = clamped
        if (clamped > 0f && isMuted) isMuted = false
        controller.applySystemVolume(clamped, isMuted)
        if (!useDirectVideoView) {
            controller.sendDomCommand(
                command = "setVolume",
                volume = clamped,
                muted = isMuted,
                speed = playbackSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.volume=$clamped;if($clamped>0)v.muted=false;}})();",
                onState = ::applyDomState
            )
        }
        if (showHud) {
            activeGesture = VideoGestureKind.VOLUME
            hudHideTick++
        }
    }

    fun togglePlayPause(flashCenter: Boolean = false) {
        BansifyFeedback.click()
        if (!flashCenter) touchControls()
        if (useDirectVideoView) {
            val vv = controller.videoViewRef ?: return
            runCatching {
                if (vv.isPlaying) { vv.pause(); isPlaying = false } else { vv.start(); isPlaying = true }
            }
        } else {
            val nextPlay = !isPlaying
            isPlaying = nextPlay
            controller.sendDomCommand(
                command = if (nextPlay) "play" else "pause",
                muted = isMuted,
                speed = playbackSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){if($nextPlay)v.play();else v.pause();}})();",
                onState = ::applyDomState
            )
        }
        if (flashCenter) {
            showCenterPlayFlash = true
            centerFlashTick++
        }
    }

    fun seekToMs(targetMs: Int) {
        val upper = if (durationMs > 0) durationMs else targetMs.coerceAtLeast(0)
        val clamped = targetMs.coerceIn(0, upper)
        currentPosMs = clamped
        if (useDirectVideoView) {
            runCatching { controller.videoViewRef?.seekTo(clamped) }
        } else {
            val sec = clamped / 1000.0
            controller.sendDomCommand(
                command = "seekTo",
                positionMs = clamped.toLong(),
                muted = isMuted,
                speed = playbackSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=$sec;}})();",
                onState = ::applyDomState
            )
        }
    }

    fun seekByMs(deltaMs: Int, fromDoubleTap: Boolean = false) {
        BansifyFeedback.click()
        if (fromDoubleTap) {
            doubleTapIsLeft = deltaMs < 0
            doubleTapSeekDeltaMs = if ((deltaMs < 0 && doubleTapSeekDeltaMs < 0) || (deltaMs > 0 && doubleTapSeekDeltaMs > 0)) {
                doubleTapSeekDeltaMs + deltaMs
            } else {
                deltaMs
            }
            doubleTapTick++
        } else {
            touchControls()
        }
        val upper = if (durationMs > 0) durationMs else (currentPosMs + deltaMs).coerceAtLeast(0)
        seekToMs((currentPosMs + deltaMs).coerceIn(0, upper))
    }

    fun toggleMute() {
        BansifyFeedback.click()
        touchControls()
        val nextMuted = !isMuted
        isMuted = nextMuted
        if (useDirectVideoView) {
            val vol = if (nextMuted) 0f else 1f
            if (controller.isMediaPrepared && !controller.hasPlaybackError) {
                runCatching { controller.mediaPlayerRef?.setVolume(vol, vol) }
            }
        } else {
            controller.sendDomCommand(
                command = "setMuted",
                muted = nextMuted,
                speed = playbackSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.muted=$nextMuted;}})();",
                onState = ::applyDomState
            )
        }
    }

    fun toggleLoop() {
        BansifyFeedback.selection()
        touchControls()
        val nextLoop = !isLoopEnabled
        isLoopEnabled = nextLoop
        if (useDirectVideoView) {
            runCatching { controller.mediaPlayerRef?.isLooping = nextLoop }
        } else {
            controller.sendDomCommand(
                command = "setLoop",
                loop = nextLoop,
                muted = isMuted,
                speed = playbackSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.loop=$nextLoop;}})();",
                onState = ::applyDomState
            )
        }
    }

    fun toggleOrientation() {
        BansifyFeedback.click()
        touchControls()
        isLandscapeLocked = !isLandscapeLocked
        runCatching {
            activity?.requestedOrientation = if (isLandscapeLocked) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    fun setScreenLocked(locked: Boolean) {
        BansifyFeedback.click()
        isScreenLocked = locked
        if (locked) {
            controlsVisible = false
            activeSheet = VideoSheetType.NONE
            showUnlockPill = true
            unlockPillTick++
        } else {
            showUnlockPill = false
            controlsVisible = true
            lastInteractionTick++
        }
    }

    fun cycleAspectMode() {
        BansifyFeedback.selection()
        touchControls()
        aspectMode = aspectMode.next()
        controller.applyVideoSurfaceLayout(aspectMode, videoWidth, videoHeight)
    }

    fun handleKeyAction(action: VideoKeyAction) = when (action) {
        VideoKeyAction.TogglePlayPause -> togglePlayPause(flashCenter = true)
        is VideoKeyAction.SeekBy -> seekByMs(action.deltaMs, fromDoubleTap = true)
        is VideoKeyAction.AdjustVolume -> applyVolumeNormalized(volumeNorm + (action.deltaPercent / 100f), showHud = true)
        VideoKeyAction.ToggleMute -> toggleMute()
        VideoKeyAction.StepSpeedDown -> setPlaybackSpeedValue(stepPlaybackSpeed(playbackSpeed, -1))
        VideoKeyAction.StepSpeedUp -> setPlaybackSpeedValue(stepPlaybackSpeed(playbackSpeed, 1))
        VideoKeyAction.CycleAspect -> cycleAspectMode()
        VideoKeyAction.ToggleOrientation -> toggleOrientation()
        VideoKeyAction.ToggleLock -> setScreenLocked(!isScreenLocked)
        VideoKeyAction.ToggleLoop -> toggleLoop()
        VideoKeyAction.ToggleControls -> touchControls()
        is VideoKeyAction.JumpToFraction -> if (durationMs > 0) seekToMs((durationMs * action.fraction).toInt()) else Unit
        VideoKeyAction.BackOrUnlock -> if (isScreenLocked) setScreenLocked(false) else if (activeSheet != VideoSheetType.NONE) activeSheet = VideoSheetType.NONE else onClose()
    }

    LaunchedEffect(aspectMode, videoWidth, videoHeight, controller) {
        controller.applyVideoSurfaceLayout(aspectMode, videoWidth, videoHeight)
    }
    LaunchedEffect(controlsVisible, lastInteractionTick, isPlaying, isScrubbing, activeSheet, isScreenLocked) {
        if (controlsVisible && isPlaying && !isScrubbing && activeSheet == VideoSheetType.NONE && !isScreenLocked) {
            delay(4_000L)
            controlsVisible = false
        }
    }
    LaunchedEffect(unlockPillTick, isScreenLocked) {
        if (isScreenLocked && showUnlockPill) { delay(2_800L); showUnlockPill = false }
    }
    LaunchedEffect(doubleTapTick) {
        if (doubleTapSeekDeltaMs != 0) { delay(850L); doubleTapSeekDeltaMs = 0 }
    }
    LaunchedEffect(centerFlashTick) {
        if (showCenterPlayFlash) { delay(600L); showCenterPlayFlash = false }
    }
    LaunchedEffect(hudHideTick) {
        if (activeGesture == VideoGestureKind.VOLUME || activeGesture == VideoGestureKind.BRIGHTNESS) {
            delay(950L)
            if (activeGesture == VideoGestureKind.VOLUME) activeGesture = VideoGestureKind.NONE
        }
    }
    LaunchedEffect(sleepTimerMinutes) {
        sleepSecondsLeft = sleepTimerMinutes * 60
        if (sleepTimerMinutes <= 0) return@LaunchedEffect
        while (isActive && sleepSecondsLeft > 0) { delay(1_000L); sleepSecondsLeft-- }
        if (sleepSecondsLeft == 0 && sleepTimerMinutes > 0) {
            sleepTimerMinutes = 0
            if (isPlaying) togglePlayPause(flashCenter = true)
            controlsVisible = true
        }
    }

    DisposableEffect(controller, isRemoteStream, activity) {
        val window = activity?.window
        val hadKeepScreenOn = window != null && (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        val originalBrightness = window?.attributes?.screenBrightness ?: -1f
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (isRemoteStream) controller.pauseUnderlyingWebVideo()
        onDispose {
            controller.disposePlayback()
            if (window != null) {
                if (!hadKeepScreenOn) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                runCatching {
                    val lp = window.attributes
                    lp.screenBrightness = originalBrightness
                    window.attributes = lp
                }
            }
            if (isLandscapeLocked) runCatching { activity?.requestedOrientation = originalOrientation }
        }
    }

    val currentKeyHandler by rememberUpdatedState<(VideoKeyAction) -> Unit> { handleKeyAction(it) }
    val currentLocked by rememberUpdatedState(isScreenLocked)
    val currentSeekStep by rememberUpdatedState(seekStepMs)
    DisposableEffect(Unit) {
        val handler: (KeyEvent) -> Boolean = { event ->
            val action = resolveVideoKeyAction(event.keyCode, event.isShiftPressed, currentLocked, currentSeekStep)
            if (action == null) false else {
                if (event.action == KeyEvent.ACTION_DOWN) currentKeyHandler(action)
                true
            }
        }
        activeNativeVideoKeyHandler = handler
        onDispose { if (activeNativeVideoKeyHandler === handler) activeNativeVideoKeyHandler = null }
    }

    LaunchedEffect(useDirectVideoView, controller, activeTabId, activePageUrl, activeTabIncognito) {
        while (isActive) {
            if (useDirectVideoView) {
                controller.videoViewRef?.let { vv ->
                    runCatching {
                        isPlaying = vv.isPlaying
                        val dur = vv.duration
                        val pos = vv.currentPosition
                        if (dur > 0) durationMs = dur
                        if (!isScrubbing && pos >= 0) currentPosMs = pos
                        val pct = vv.bufferPercentage
                        if (pct in 0..100) bufferedFraction = pct / 100f
                    }
                }
                if (abLoop.shouldLoopBack(currentPosMs)) abLoop.pointAMs?.let { seekToMs(it) }
                delay(250L)
            } else {
                val domState = EngineCookieSyncBridge.queryDomVideoState(activeTabId, activePageUrl, activeTabIncognito)
                if (domState != null && domState.found) {
                    applyDomState(domState)
                    if (abLoop.shouldLoopBack(currentPosMs)) abLoop.pointAMs?.let { seekToMs(it) }
                }
                delay(320L)
            }
        }
    }

    BackHandler {
        when {
            isScreenLocked -> setScreenLocked(false)
            activeSheet != VideoSheetType.NONE -> activeSheet = VideoSheetType.NONE
            else -> onClose()
        }
    }

    val inPipMode = activity?.isInPictureInPictureMode == true
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("native_video_player_overlay")) {
        if (useDirectVideoView) {
            key(directVideoUrl, reloadNonce) {
                Box(modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoomScale; scaleY = zoomScale }) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                setBackgroundColor(android.graphics.Color.BLACK)
                                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                    controller.applyVideoSurfaceLayout(aspectMode, videoWidth, videoHeight)
                                }
                                val vv = VideoView(ctx).apply {
                                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER)
                                    if (isLocalVideoUri) {
                                        runCatching { setVideoURI(Uri.parse(directVideoUrl)) }
                                    } else {
                                        val headers = if (userAgent.isNotBlank()) mapOf("User-Agent" to userAgent) else emptyMap()
                                        runCatching { setVideoURI(Uri.parse(directVideoUrl), headers) }
                                            .onFailure { runCatching { setVideoURI(Uri.parse(directVideoUrl)) } }
                                    }
                                    setOnPreparedListener { mp ->
                                        controller.releaseEnhancer()
                                        controller.mediaPlayerRef = mp
                                        controller.isMediaPrepared = true
                                        controller.hasPlaybackError = false
                                        hasPlaybackError = false
                                        isBuffering = false
                                        durationMs = mp.duration.coerceAtLeast(0)
                                        videoWidth = mp.videoWidth
                                        videoHeight = mp.videoHeight
                                        mp.isLooping = isLoopEnabled
                                        mp.setOnVideoSizeChangedListener { _, w, h -> videoWidth = w; videoHeight = h }
                                        mp.setOnBufferingUpdateListener { _, pct -> if (pct in 0..100) bufferedFraction = pct / 100f }
                                        val vol = if (isMuted) 0f else 1f
                                        runCatching { mp.setVolume(vol, vol) }
                                        controller.applyAudioBoost(audioBoostPercent)
                                        if (playbackSpeed != 1.0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed) }
                                        }
                                        controller.applyVideoSurfaceLayout(aspectMode, videoWidth, videoHeight)
                                        start()
                                        isPlaying = true
                                    }
                                    setOnInfoListener { _, what, _ ->
                                        when (what) {
                                            MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                                            MediaPlayer.MEDIA_INFO_BUFFERING_END, MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                                        }
                                        false
                                    }
                                    setOnCompletionListener { if (!isLoopEnabled) { isPlaying = false; controlsVisible = true } }
                                    setOnErrorListener { _, _, _ ->
                                        isBuffering = false; isPlaying = false; controller.isMediaPrepared = false
                                        controller.hasPlaybackError = true; hasPlaybackError = true; true
                                    }
                                }
                                controller.containerRef = this
                                controller.videoViewRef = vv
                                addView(vv)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (!inPipMode && !hasPlaybackError) {
            NativeVideoGestureLayer(
                isScreenLocked = isScreenLocked,
                enablePinchZoom = useDirectVideoView,
                currentPosMs = currentPosMs,
                durationMs = durationMs,
                currentVolumeNorm = volumeNorm,
                currentBrightnessNorm = brightnessNorm,
                onSingleTap = {
                    if (isScreenLocked) { showUnlockPill = !showUnlockPill; if (showUnlockPill) unlockPillTick++ }
                    else { controlsVisible = !controlsVisible; if (controlsVisible) lastInteractionTick++ }
                },
                onDoubleTapLeft = { seekByMs(-seekStepMs, fromDoubleTap = true) },
                onDoubleTapRight = { seekByMs(seekStepMs, fromDoubleTap = true) },
                onDoubleTapCenter = { togglePlayPause(flashCenter = true) },
                onHoldSpeedStart = {
                    if (!isHoldingBoostSpeed) { preHoldSpeed = playbackSpeed; isHoldingBoostSpeed = true; setPlaybackSpeedValue(2.0f, true) }
                },
                onHoldSpeedEnd = {
                    if (isHoldingBoostSpeed) { isHoldingBoostSpeed = false; setPlaybackSpeedValue(preHoldSpeed, true) }
                },
                onSeekPreview = { target, delta -> activeGesture = VideoGestureKind.SEEK; seekPreviewTargetMs = target; seekPreviewDeltaMs = delta },
                onSeekCommit = { target -> seekToMs(target); activeGesture = VideoGestureKind.NONE },
                onVolumeAdjust = { norm -> activeGesture = VideoGestureKind.VOLUME; applyVolumeNormalized(norm) },
                onBrightnessAdjust = { norm -> activeGesture = VideoGestureKind.BRIGHTNESS; brightnessNorm = norm.coerceIn(0.02f, 1f); controller.applyWindowBrightness(brightnessNorm) },
                onGestureEnd = { activeGesture = VideoGestureKind.NONE },
                onPinchZoomDelta = { zoom -> zoomScale = (zoomScale * zoom).coerceIn(1.0f, 3.0f) },
                onWheelVolumeDelta = { deltaPct -> applyVolumeNormalized(volumeNorm + (deltaPct / 100f), showHud = true) },
                onWheelSeekDelta = { deltaMs -> seekByMs(deltaMs, fromDoubleTap = true) }
            )
        }

        if (isBuffering && !hasPlaybackError) {
            CircularProgressIndicator(color = BansifyTokens.DarkPrimary, strokeWidth = 3.dp, modifier = Modifier.size(48.dp).align(Alignment.Center))
        }

        if (hasPlaybackError) {
            NativeVideoErrorCard(
                canOpenExternally = useDirectVideoView && !directVideoUrl.isNullOrBlank(),
                onRetry = { hasPlaybackError = false; isBuffering = useDirectVideoView; controller.releaseEnhancer(); reloadNonce++ },
                onOpenExternal = {
                    val uri = runCatching { Uri.parse(directVideoUrl) }.getOrNull() ?: return@NativeVideoErrorCard
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, "video/*"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }) }
                },
                onClose = onClose,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (!inPipMode && !hasPlaybackError) {
            NativeVideoControlsOverlay(
                visible = controlsVisible && !isScreenLocked,
                title = title,
                sourceBadge = if (isLocalVideoUri) "LOCAL" else if (isRemoteStream) "DIRECT" else "WEB",
                activity = activity,
                playbackSpeed = playbackSpeed,
                aspectMode = aspectMode,
                seekStepMs = seekStepMs,
                audioBoostPercent = audioBoostPercent,
                sleepSecondsLeft = sleepSecondsLeft,
                isLoopEnabled = isLoopEnabled,
                abLoop = abLoop,
                isPlaying = isPlaying,
                isMuted = isMuted,
                isScrubbing = isScrubbing,
                scrubFraction = scrubFraction,
                bufferedFraction = bufferedFraction,
                currentPosMs = currentPosMs,
                durationMs = durationMs,
                showRemainingTime = showRemainingTime,
                onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                onOpenSpeedSheet = { activeSheet = VideoSheetType.SPEED },
                onOpenAudioSheet = { activeSheet = VideoSheetType.AUDIO_AND_TIMER },
                onOpenDisplaySheet = { activeSheet = VideoSheetType.DISPLAY_AND_CONTROLS },
                onCycleAspect = { cycleAspectMode() },
                onCycleSeekStep = {
                    val idx = VIDEO_SEEK_STEP_OPTIONS_MS.indexOf(seekStepMs)
                    seekStepMs = VIDEO_SEEK_STEP_OPTIONS_MS[(idx + 1) % VIDEO_SEEK_STEP_OPTIONS_MS.size]
                    touchControls()
                },
                onCycleAbLoop = { abLoop = abLoop.cycleNext(currentPosMs, durationMs); touchControls() },
                onToggleLoop = { toggleLoop() },
                onToggleMute = { toggleMute() },
                onToggleOrientation = { toggleOrientation() },
                onLockScreen = { setScreenLocked(true) },
                onClose = onClose,
                onSeekByMs = { seekByMs(it) },
                onTogglePlayPause = { togglePlayPause() },
                onScrubChange = { frac -> isScrubbing = true; scrubFraction = frac; touchControls() },
                onScrubFinished = { if (durationMs > 0) seekToMs((scrubFraction.coerceIn(0f, 1f) * durationMs).toInt()); isScrubbing = false }
            )

            NativeVideoHudOverlays(
                activeGesture = activeGesture,
                brightnessPercent = (brightnessNorm * 100f).roundToInt(),
                volumePercent = (volumeNorm * 100f).roundToInt(),
                audioBoostPercent = audioBoostPercent,
                isMuted = isMuted,
                seekPreviewTargetMs = seekPreviewTargetMs,
                seekPreviewDeltaMs = seekPreviewDeltaMs,
                doubleTapSeekDeltaMs = doubleTapSeekDeltaMs,
                doubleTapIsLeft = doubleTapIsLeft,
                showCenterPlayFlash = showCenterPlayFlash,
                isPlaying = isPlaying,
                isHoldingBoostSpeed = isHoldingBoostSpeed,
                zoomScale = zoomScale,
                isScreenLocked = isScreenLocked,
                showUnlockPill = showUnlockPill,
                onUnlock = { setScreenLocked(false) }
            )

            NativeVideoSettingsSheet(
                sheetType = activeSheet,
                playbackSpeed = playbackSpeed,
                volumePercent = (volumeNorm * 100f).roundToInt(),
                audioBoostPercent = audioBoostPercent,
                supportsAudioBoost = useDirectVideoView,
                isMuted = isMuted,
                sleepTimerMinutes = sleepTimerMinutes,
                sleepSecondsLeft = sleepSecondsLeft,
                aspectMode = aspectMode,
                seekStepMs = seekStepMs,
                isLoopEnabled = isLoopEnabled,
                abLoop = abLoop,
                currentPosMs = currentPosMs,
                onSelectSpeed = { setPlaybackSpeedValue(it) },
                onVolumePercentChange = { applyVolumeNormalized(it / 100f) },
                onSelectAudioBoost = { boost -> audioBoostPercent = boost; controller.applyAudioBoost(boost) },
                onToggleMute = { toggleMute() },
                onSelectSleepTimer = { sleepTimerMinutes = it },
                onSelectAspectMode = { mode -> aspectMode = mode; controller.applyVideoSurfaceLayout(mode, videoWidth, videoHeight) },
                onSelectSeekStepMs = { seekStepMs = it },
                onToggleLoop = { toggleLoop() },
                onSetAbPointA = { abLoop = AbLoopState(pointAMs = currentPosMs, pointBMs = null) },
                onSetAbPointB = {
                    val a = abLoop.pointAMs
                    abLoop = if (a != null && currentPosMs > a + 500) AbLoopState(a, currentPosMs) else abLoop.cycleNext(currentPosMs, durationMs)
                },
                onClearAbLoop = { abLoop = AbLoopState() },
                onResetZoom = { zoomScale = 1.0f },
                onDismiss = { activeSheet = VideoSheetType.NONE; touchControls() }
            )
        }
    }
}
