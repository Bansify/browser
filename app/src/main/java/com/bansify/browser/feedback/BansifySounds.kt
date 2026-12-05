package com.bansify.browser.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Explicit-amplitude haptic waveform patterns from docs/03-sound-catalog.md.
 * Predefined OS haptic constants are avoided because OEM skins and disabled system
 * touch-feedback settings often silence them.
 */
enum class HapticPattern(
    val timings: LongArray,
    val amplitudes: IntArray,
    val label: String
) {
    LIGHT(longArrayOf(8L), intArrayOf(60), "Light tap (8 ms)"),
    SELECTION(longArrayOf(12L), intArrayOf(90), "Selection pulse (12 ms)"),
    SUCCESS(longArrayOf(10L, 40L, 14L), intArrayOf(70, 0, 100), "Success double-pulse"),
    WARNING(longArrayOf(14L, 30L, 14L), intArrayOf(90, 0, 90), "Warning alert pulse"),
    ERROR(longArrayOf(18L, 50L, 22L), intArrayOf(120, 0, 120), "Error double-buzz")
}

/**
 * Complete catalogue of every sound Bansify Browser plays (docs/03-sound-catalog.md).
 * Each entry binds directly to its `R.raw.*` resource so R8 resource shrinking never strips it.
 */
enum class SoundEvent(
    val fileName: String,
    val rawResId: Int,
    val minIntervalMs: Long,
    val defaultHaptic: HapticPattern?,
    val displayName: String,
    val description: String
) {
    CLICK(
        fileName = "ui_click",
        rawResId = R.raw.ui_click,
        minIntervalMs = 95L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Touch click",
        description = "Dry 28 ms tap on buttons, rows, switches and menus"
    ),
    SCROLL_PAGE(
        fileName = "ui_scroll",
        rawResId = R.raw.ui_scroll,
        minIntervalMs = 45L,
        defaultHaptic = null,
        displayName = "Page scroll tick",
        description = "Soft 22 ms tick every 120 dp of vertical scroll"
    ),
    SCROLL_HORIZONTAL(
        fileName = "ui_scroll_h",
        rawResId = R.raw.ui_scroll_h,
        minIntervalMs = 45L,
        defaultHaptic = null,
        displayName = "Carousel & strip tick",
        description = "Bright 22 ms tick when swiping horizontal strips"
    ),
    DIAL_TICK(
        fileName = "ui_dial",
        rawResId = R.raw.ui_dial,
        minIntervalMs = 45L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Slider & dial tick",
        description = "Mechanical 18 ms tick when dragging volume, zoom or DPI sliders"
    ),
    TAB_OPEN(
        fileName = "tab_open",
        rawResId = R.raw.tab_open,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Tab opened",
        description = "Soft 60 ms rising note when opening a new tab"
    ),
    TAB_CLOSE(
        fileName = "tab_close",
        rawResId = R.raw.tab_close,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Tab closed",
        description = "Soft 60 ms falling note when closing a tab"
    ),
    BOOKMARK_ADD(
        fileName = "bookmark_add",
        rawResId = R.raw.bookmark_add,
        minIntervalMs = 140L,
        defaultHaptic = HapticPattern.SELECTION,
        displayName = "Bookmark added",
        description = "Warm 95 ms two-note rise when saving a bookmark or reading item"
    ),
    BOOKMARK_REMOVE(
        fileName = "bookmark_remove",
        rawResId = R.raw.bookmark_remove,
        minIntervalMs = 140L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Bookmark removed",
        description = "Single 80 ms low note when removing a bookmark"
    ),
    DOWNLOAD_START(
        fileName = "download_start",
        rawResId = R.raw.download_start,
        minIntervalMs = 150L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Download started",
        description = "Gentle 110 ms confirmation when a file download begins"
    ),
    DOWNLOAD_END(
        fileName = "download_end",
        rawResId = R.raw.download_end,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Download finished",
        description = "Resolved 140 ms two-note chime when a download completes"
    ),
    DOWNLOAD_FAIL(
        fileName = "download_fail",
        rawResId = R.raw.download_fail,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.ERROR,
        displayName = "Download failed",
        description = "Short 160 ms descending cue when a download fails"
    ),
    PULL_ARMED(
        fileName = "pull_armed",
        rawResId = R.raw.pull_armed,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Pull-to-refresh armed",
        description = "30 ms body tick when pull gesture crosses the refresh threshold"
    ),
    PULL_REFRESH(
        fileName = "pull_refresh",
        rawResId = R.raw.pull_refresh,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.SELECTION,
        displayName = "Page refresh triggered",
        description = "Soft 90 ms rising cue when page reload triggers"
    ),
    PAGE_LOADED(
        fileName = "page_loaded",
        rawResId = R.raw.page_loaded,
        minIntervalMs = 250L,
        defaultHaptic = null,
        displayName = "Page load finished",
        description = "Subtle 50 ms glass note when a web page finishes loading"
    ),
    SIGN_IN_OK(
        fileName = "sign_in_ok",
        rawResId = R.raw.sign_in_ok,
        minIntervalMs = 200L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Sign-in & sync succeeded",
        description = "180 ms three-note major triad on Bansify account sign-in or sync"
    ),
    SIGN_IN_FAIL(
        fileName = "sign_in_fail",
        rawResId = R.raw.sign_in_fail,
        minIntervalMs = 200L,
        defaultHaptic = HapticPattern.ERROR,
        displayName = "Sign-in failed",
        description = "160 ms two-note minor fall when authentication fails"
    ),
    UPDATE_AVAILABLE(
        fileName = "update_available",
        rawResId = R.raw.update_available,
        minIntervalMs = 250L,
        defaultHaptic = HapticPattern.WARNING,
        displayName = "Update available",
        description = "Bright 150 ms informative cue when a new Bansify release is found"
    ),
    UPDATE_READY(
        fileName = "update_ready",
        rawResId = R.raw.update_ready,
        minIntervalMs = 250L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Update ready to install",
        description = "Resolved 150 ms octave chime when the update APK is verified"
    ),
    PROMPT(
        fileName = "prompt",
        rawResId = R.raw.prompt,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Permission & security prompt",
        description = "Neutral 70 ms attention note when a site asks for permissions"
    );

    fun isCategoryEnabled(settings: BrowserSettings): Boolean = when (this) {
        CLICK -> settings.soundClick
        SCROLL_PAGE, SCROLL_HORIZONTAL -> settings.soundScroll
        DIAL_TICK -> settings.soundDialTick
        TAB_OPEN, TAB_CLOSE -> settings.soundTabEvents
        BOOKMARK_ADD, BOOKMARK_REMOVE -> settings.soundBookmarkEvents
        DOWNLOAD_START, DOWNLOAD_END, DOWNLOAD_FAIL -> settings.soundDownloadEvents
        PULL_ARMED, PULL_REFRESH -> settings.soundPullRefresh
        PAGE_LOADED -> settings.soundPageLoaded
        SIGN_IN_OK, SIGN_IN_FAIL, UPDATE_AVAILABLE, UPDATE_READY, PROMPT -> settings.soundAccountUpdates
    }
}

/**
 * Zero-latency SoundPool engine modelled after Orion Store (`reference/orion/Sounds.kt`)
 * and `starter/BansifySounds.kt`.
 */
object BansifySounds {

    internal val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    private val loader = Executors.newSingleThreadExecutor { r ->
        Thread(r, "bansify-sfx-load").apply { isDaemon = true }
    }
    private val player = Executors.newSingleThreadExecutor { r ->
        Thread(r, "bansify-sfx-play").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }

    private val lastPlayedAt = AtomicLongArray(SoundEvent.entries.size)
    private val sampleIds = IntArray(SoundEvent.entries.size) { -1 }
    private val ready = ConcurrentHashMap.newKeySet<Int>()

    @Volatile private var pool: SoundPool? = null
    @Volatile private var initialised = false
    @Volatile private var clickSuppressUntil = 0L
    @Volatile private var activeClickStream = 0
    @Volatile private var appContext: Context? = null
    @Volatile var isAppInForeground: Boolean = true

    /** Pure throttle check so unit tests can verify window logic deterministically. */
    fun shouldAllowPlay(lastAtMs: Long, nowMs: Long, minIntervalMs: Long): Boolean {
        if (lastAtMs <= 0L) return true
        return nowMs - lastAtMs >= minIntervalMs
    }

    /** Pure distance-stepping helper so unit tests can verify scroll tick counts. */
    fun countDistanceSteps(deltasPx: List<Float>, stepPx: Float): Int {
        val safeStep = stepPx.coerceAtLeast(1f)
        var acc = 0f
        var ticks = 0
        for (delta in deltasPx) {
            acc += abs(delta)
            while (acc >= safeStep) {
                acc -= safeStep
                ticks++
            }
        }
        return ticks
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (isRobolectric || initialised) return
        synchronized(this) {
            if (initialised) return
            initialised = true
        }
        loader.execute {
            runCatching {
                val attributes = AudioAttributes.Builder()
                    // Media usage ensures screen recordings capture UI sounds and volume follows media stream.
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val soundPool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attributes)
                    .build()
                soundPool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) ready += sampleId
                }
                pool = soundPool
                SoundEvent.entries.forEach { event ->
                    val resId = event.rawResId
                    if (resId != 0) {
                        sampleIds[event.ordinal] = soundPool.load(app, resId, 1)
                    }
                }
            }
        }
    }

    private fun isScreenInteractive(): Boolean {
        if (!isAppInForeground) return false
        val ctx = appContext ?: return true
        return runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isInteractive ?: true
        }.getOrDefault(true)
    }

    private fun isSystemTouchSoundsEnabled(): Boolean {
        val ctx = appContext ?: return true
        return runCatching {
            Settings.System.getInt(ctx.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0
        }.getOrDefault(true)
    }

    /**
     * Plays [event] when enabled, preloaded, and outside its throttle window.
     * When [preview] is true, plays regardless of per-event or master switches so the user
     * can audition any cue in Settings -> Sound & vibration.
     */
    fun play(
        event: SoundEvent,
        settings: BrowserSettings,
        isIncognito: Boolean = false,
        preview: Boolean = false
    ) {
        if (isRobolectric) return
        if (!isScreenInteractive()) return
        if (!preview) {
            if (!settings.soundEnabled) return
            if (isIncognito && !settings.soundInIncognito) return
            if (settings.followSystemTouchSounds && !isSystemTouchSoundsEnabled()) return
            if (!event.isCategoryEnabled(settings)) return
        }

        val rawVol = if (preview) settings.soundVolume.coerceAtLeast(0.45f) else settings.soundVolume
        val vol = rawVol.coerceIn(0f, 1f)
        if (vol <= 0.01f) return

        val soundPool = pool ?: return
        val sampleId = sampleIds[event.ordinal]
        if (sampleId < 0 || sampleId !in ready) return

        val now = SystemClock.elapsedRealtime()
        if (!preview && event == SoundEvent.CLICK && now < clickSuppressUntil) return

        val index = event.ordinal
        val prev = lastPlayedAt.get(index)
        if (!preview && !shouldAllowPlay(prev, now, event.minIntervalMs)) return
        if (!lastPlayedAt.compareAndSet(index, prev, now)) return

        // Suppress trailing click for 150 ms after a distinct event cue so two sounds never collide.
        if (!preview && event !in setOf(
                SoundEvent.CLICK,
                SoundEvent.SCROLL_PAGE,
                SoundEvent.SCROLL_HORIZONTAL,
                SoundEvent.DIAL_TICK
            )
        ) {
            clickSuppressUntil = now + 150L
        }

        val eventGainScale = when (event) {
            SoundEvent.SCROLL_PAGE, SoundEvent.SCROLL_HORIZONTAL -> 0.62f
            SoundEvent.PAGE_LOADED -> 0.52f
            SoundEvent.DIAL_TICK -> 0.78f
            else -> 1.0f
        }
        val gain = (vol.toDouble().pow(1.4).toFloat() * eventGainScale).coerceIn(0.02f, 1f)

        player.execute {
            runCatching {
                if (event == SoundEvent.CLICK || event == SoundEvent.DIAL_TICK) {
                    if (activeClickStream != 0) soundPool.stop(activeClickStream)
                    activeClickStream = soundPool.play(sampleId, gain, gain, 1, 0, 1f)
                } else {
                    if (activeClickStream != 0) {
                        soundPool.stop(activeClickStream)
                        activeClickStream = 0
                    }
                    soundPool.play(sampleId, gain, gain, 2, 0, 1f)
                }
            }
        }
    }

    /** Legacy two-parameter overload matching `starter/BansifySounds.kt`. */
    fun play(event: SoundEvent, enabled: Boolean) {
        if (!enabled) return
        play(
            event = event,
            settings = BansifyFeedback.currentSettings,
            isIncognito = BansifyFeedback.isIncognitoActive,
            preview = false
        )
    }

    fun release() {
        runCatching { pool?.release() }
        pool = null
        ready.clear()
        initialised = false
    }
}

/**
 * Explicit-amplitude waveform haptic engine modelled after Orion Store (`MainViewModel-haptics.kt`).
 */
object BansifyHaptics {

    private val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    private val vibExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "bansify-haptic").apply { isDaemon = true }
    }

    @Volatile private var vibrator: Vibrator? = null
    @Volatile private var lastVibAt = 0L

    fun init(context: Context) {
        val app = context.applicationContext
        if (vibrator != null) return
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Vibrator::class.java)
            }
        }
    }

    fun buzz(
        pattern: HapticPattern,
        settings: BrowserSettings,
        isIncognito: Boolean = false,
        preview: Boolean = false
    ) {
        if (!BansifySounds.isAppInForeground) return
        if (!preview) {
            if (!settings.hapticEnabled) return
            if (isIncognito && !settings.soundInIncognito) return
        }
        val now = SystemClock.elapsedRealtime()
        if (!preview && (pattern == HapticPattern.LIGHT || pattern == HapticPattern.SELECTION)) {
            if (now - lastVibAt < 40L) return
        }
        lastVibAt = now

        val vib = vibrator ?: return
        val intensity = (if (preview) settings.hapticIntensity.coerceAtLeast(0.5f) else settings.hapticIntensity)
            .coerceIn(0.15f, 1f)
        val timings = pattern.timings
        val scaledAmps = IntArray(pattern.amplitudes.size) { i ->
            val raw = pattern.amplitudes[i]
            if (raw <= 0) 0 else (raw * intensity).roundToInt().coerceIn(1, 255)
        }

        val action = {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createWaveform(timings, scaledAmps, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(timings.sum())
                }
            }
            Unit
        }
        if (isRobolectric) action() else vibExec.execute(action)
    }
}

/**
 * Unified facade used across Bansify Browser's UI and ViewModel layers so any tap, switch,
 * slider, scroll, or browser event triggers synchronized audio and haptic feedback.
 */
object BansifyFeedback {

    @Volatile var currentSettings: BrowserSettings = BrowserSettings()
    @Volatile var isIncognitoActive: Boolean = false

    fun init(context: Context) {
        BansifySounds.init(context)
        BansifyHaptics.init(context)
    }

    fun updateState(settings: BrowserSettings, isIncognito: Boolean) {
        currentSettings = settings
        isIncognitoActive = isIncognito
    }

    /** Standard discrete touch: plays `CLICK` + `LIGHT` vibration. */
    fun click() {
        BansifySounds.play(SoundEvent.CLICK, currentSettings, isIncognitoActive)
        BansifyHaptics.buzz(HapticPattern.LIGHT, currentSettings, isIncognitoActive)
    }

    /** Toggle / radio / switch selection: plays `CLICK` + `SELECTION` vibration. */
    fun selection() {
        BansifySounds.play(SoundEvent.CLICK, currentSettings, isIncognitoActive)
        BansifyHaptics.buzz(HapticPattern.SELECTION, currentSettings, isIncognitoActive)
    }

    /** Slider or numeric dial adjustment: plays `DIAL_TICK` + `LIGHT` vibration. */
    fun dialTick(settingsOverride: BrowserSettings = currentSettings) {
        BansifySounds.play(SoundEvent.DIAL_TICK, settingsOverride, isIncognitoActive)
        BansifyHaptics.buzz(HapticPattern.LIGHT, settingsOverride, isIncognitoActive)
    }

    /** Plays any semantic [SoundEvent] along with its paired [HapticPattern] (if any). */
    fun event(event: SoundEvent, isIncognito: Boolean = isIncognitoActive) {
        BansifySounds.play(event, currentSettings, isIncognito)
        event.defaultHaptic?.let { pattern ->
            BansifyHaptics.buzz(pattern, currentSettings, isIncognito)
        }
    }

    /** Auditions [event] + its haptic pattern from the Sound & vibration settings screen. */
    fun preview(event: SoundEvent, settingsOverride: BrowserSettings = currentSettings) {
        BansifySounds.play(event, settingsOverride, isIncognito = false, preview = true)
        (event.defaultHaptic ?: HapticPattern.LIGHT).let { pattern ->
            BansifyHaptics.buzz(pattern, settingsOverride, isIncognito = false, preview = true)
        }
    }

    /** Auditions a standalone [HapticPattern] when adjusting vibration intensity in Settings. */
    fun previewHaptic(pattern: HapticPattern, settingsOverride: BrowserSettings = currentSettings) {
        BansifyHaptics.buzz(pattern, settingsOverride, isIncognito = false, preview = true)
    }
}
