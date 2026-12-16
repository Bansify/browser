package com.bansify.browser.browser.gecko

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession as AndroidMediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.bansify.browser.MainActivity
import com.bansify.browser.R
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession as GeckoMediaSession

/**
 * Bridges Mozilla GeckoView's [GeckoMediaSession.Delegate] to Android's native
 * [AndroidMediaSession] and media notification shade/lock-screen controls (Play, Pause,
 * Previous, Next, Stop) with zero extra Gradle dependencies.
 */
object GeckoMediaSessionController {

    private const val TAG = "GeckoMediaSessionCtrl"
    private const val CHANNEL_ID = "bansify_gecko_media_playback"
    private const val NOTIFICATION_ID = 4107

    private const val ACTION_PLAY = "com.bansify.browser.gecko.media.PLAY"
    private const val ACTION_PAUSE = "com.bansify.browser.gecko.media.PAUSE"
    private const val ACTION_PREV = "com.bansify.browser.gecko.media.PREV"
    private const val ACTION_NEXT = "com.bansify.browser.gecko.media.NEXT"
    private const val ACTION_STOP = "com.bansify.browser.gecko.media.STOP"

    private data class ActiveMediaState(
        val tabId: String,
        val geckoMediaSession: GeckoMediaSession,
        val title: String = "Playing media",
        val artist: String = "Bansify Browser",
        val artwork: Bitmap? = null,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val playbackRate: Float = 1f,
        val features: Long = 0L
    )

    @Volatile
    private var activeState: ActiveMediaState? = null

    @Volatile
    private var androidMediaSession: AndroidMediaSession? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var receiverRegistered: Boolean = false

    private val lock = Any()

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val st = synchronized(lock) { activeState } ?: return
            val media = st.geckoMediaSession
            when (intent?.action) {
                ACTION_PLAY -> runCatching { media.play() }
                ACTION_PAUSE -> runCatching { media.pause() }
                ACTION_PREV -> runCatching { media.previousTrack() }
                ACTION_NEXT -> runCatching { media.nextTrack() }
                ACTION_STOP -> {
                    runCatching { media.stop() }
                    clearIfMatches(st.tabId)
                }
            }
        }
    }

    private fun capNotificationBitmap(bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        if (maxEdge <= 256) return bitmap
        val scale = 256f / maxEdge.toFloat()
        return runCatching {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }.getOrNull()
    }

    fun createDelegate(context: Context, tabId: String): GeckoMediaSession.Delegate {
        appContext = context.applicationContext
        return object : GeckoMediaSession.Delegate {

            override fun onActivated(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    activeState = ActiveMediaState(
                        tabId = tabId,
                        geckoMediaSession = mediaSession,
                        isPlaying = true
                    )
                    ensureSessionAndReceiver(context.applicationContext)
                    syncAndroidSessionAndNotification()
                }
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    if (activeState?.geckoMediaSession === mediaSession || activeState?.tabId == tabId) {
                        clearLocked()
                    }
                }
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                meta: GeckoMediaSession.Metadata
            ) {
                synchronized(lock) {
                    val current = activeState?.takeIf { it.tabId == tabId }
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    val nextTitle = meta.title?.takeIf { it.isNotBlank() } ?: current.title
                    val nextArtist = meta.artist?.takeIf { it.isNotBlank() }
                        ?: meta.album?.takeIf { it.isNotBlank() }
                        ?: current.artist
                    activeState = current.copy(
                        geckoMediaSession = mediaSession,
                        title = nextTitle,
                        artist = nextArtist
                    )
                    ensureSessionAndReceiver(context.applicationContext)
                    syncAndroidSessionAndNotification()
                }

                // Load artwork bitmap asynchronously if provided by the page's MediaSession API.
                runCatching {
                    meta.artwork?.getBitmap(192)?.accept(
                        { bmp ->
                            val safeBmp = bmp?.let { capNotificationBitmap(it) } ?: return@accept
                            synchronized(lock) {
                                val st = activeState
                                if (st != null && st.tabId == tabId) {
                                    activeState = st.copy(artwork = safeBmp)
                                    syncAndroidSessionAndNotification()
                                }
                            }
                        },
                        { _ -> }
                    )
                }
            }

            override fun onFeatures(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                features: Long
            ) {
                synchronized(lock) {
                    val current = activeState?.takeIf { it.tabId == tabId } ?: return
                    activeState = current.copy(geckoMediaSession = mediaSession, features = features)
                    syncAndroidSessionAndNotification()
                }
            }

            override fun onPlay(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    val current = activeState?.takeIf { it.tabId == tabId }
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    activeState = current.copy(geckoMediaSession = mediaSession, isPlaying = true)
                    ensureSessionAndReceiver(context.applicationContext)
                    syncAndroidSessionAndNotification()
                }
            }

            override fun onPause(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    val current = activeState?.takeIf { it.tabId == tabId } ?: return
                    activeState = current.copy(geckoMediaSession = mediaSession, isPlaying = false)
                    syncAndroidSessionAndNotification()
                }
            }

            override fun onStop(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    if (activeState?.tabId == tabId) {
                        clearLocked()
                    }
                }
            }

            override fun onPositionState(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                state: GeckoMediaSession.PositionState
            ) {
                synchronized(lock) {
                    val current = activeState?.takeIf { it.tabId == tabId } ?: return
                    val durationMs = if (state.duration.isFinite() && state.duration > 0.0) {
                        (state.duration * 1000.0).toLong()
                    } else {
                        current.durationMs
                    }
                    val positionMs = if (state.position.isFinite() && state.position >= 0.0) {
                        (state.position * 1000.0).toLong()
                    } else {
                        current.positionMs
                    }
                    val rate = if (state.playbackRate.isFinite() && state.playbackRate > 0.0) {
                        state.playbackRate.toFloat()
                    } else {
                        1f
                    }
                    activeState = current.copy(
                        durationMs = durationMs,
                        positionMs = positionMs,
                        playbackRate = rate
                    )
                    syncAndroidSessionAndNotification()
                }
            }
        }
    }

    fun clearIfMatches(tabId: String?) {
        if (tabId == null) return
        synchronized(lock) {
            if (activeState?.tabId == tabId) {
                clearLocked()
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            clearLocked()
        }
    }

    private fun clearLocked() {
        activeState = null
        runCatching {
            androidMediaSession?.isActive = false
            androidMediaSession?.release()
            androidMediaSession = null
        }
        appContext?.let { ctx ->
            runCatching {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_ID)
            }
            if (receiverRegistered) {
                runCatching { ctx.unregisterReceiver(controlReceiver) }
                receiverRegistered = false
            }
        }
    }

    private fun ensureSessionAndReceiver(ctx: Context) {
        if (!receiverRegistered) {
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(ACTION_PLAY)
                    addAction(ACTION_PAUSE)
                    addAction(ACTION_PREV)
                    addAction(ACTION_NEXT)
                    addAction(ACTION_STOP)
                }
                ContextCompat.registerReceiver(
                    ctx,
                    controlReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
            }.onFailure { t ->
                Log.w(TAG, "Failed to register Gecko media control receiver", t)
            }
        }

        if (androidMediaSession == null) {
            runCatching {
                val session = AndroidMediaSession(ctx, "BansifyGeckoMedia").apply {
                    setCallback(object : AndroidMediaSession.Callback() {
                        override fun onPlay() {
                            val media = synchronized(lock) { activeState?.geckoMediaSession } ?: return
                            runCatching { media.play() }
                        }

                        override fun onPause() {
                            val media = synchronized(lock) { activeState?.geckoMediaSession } ?: return
                            runCatching { media.pause() }
                        }

                        override fun onStop() {
                            val st = synchronized(lock) { activeState }
                            runCatching { st?.geckoMediaSession?.stop() }
                            if (st != null) {
                                clearIfMatches(st.tabId)
                            } else {
                                clearAll()
                            }
                        }

                        override fun onSkipToNext() {
                            val media = synchronized(lock) { activeState?.geckoMediaSession } ?: return
                            runCatching { media.nextTrack() }
                        }

                        override fun onSkipToPrevious() {
                            val media = synchronized(lock) { activeState?.geckoMediaSession } ?: return
                            runCatching { media.previousTrack() }
                        }

                        override fun onSeekTo(pos: Long) {
                            val media = synchronized(lock) { activeState?.geckoMediaSession } ?: return
                            runCatching { media.seekTo(pos / 1000.0, false) }
                        }
                    })
                    isActive = true
                }
                androidMediaSession = session
            }.onFailure { t ->
                Log.w(TAG, "Failed to create Android MediaSession", t)
            }
        }
    }

    private fun syncAndroidSessionAndNotification() {
        val ctx = appContext ?: return
        val st = activeState ?: return
        val session = androidMediaSession ?: return

        runCatching {
            val metaBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, st.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, st.artist)
            if (st.durationMs > 0L) {
                metaBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, st.durationMs)
            }
            if (st.artwork != null && !st.artwork.isRecycled) {
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, st.artwork)
            }
            session.setMetadata(metaBuilder.build())

            var actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP
            if ((st.features and GeckoMediaSession.Feature.PREVIOUS_TRACK) != 0L) {
                actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            }
            if ((st.features and GeckoMediaSession.Feature.NEXT_TRACK) != 0L) {
                actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
            }
            if ((st.features and GeckoMediaSession.Feature.SEEK_TO) != 0L) {
                actions = actions or PlaybackState.ACTION_SEEK_TO
            }

            val playbackState = PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (st.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    st.positionMs,
                    if (st.isPlaying) st.playbackRate else 0f
                )
                .build()
            session.setPlaybackState(playbackState)
            session.isActive = true

            postMediaNotification(ctx, session, st)
        }.onFailure { t ->
            Log.w(TAG, "Failed updating media session/notification", t)
        }
    }

    private fun postMediaNotification(
        ctx: Context,
        session: AndroidMediaSession,
        st: ActiveMediaState
    ) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Media playback controls",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Play and pause controls for audio and video playing in GeckoView tabs"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        val contentIntent = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }

        builder
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(st.title)
            .setContentText(st.artist)
            .setContentIntent(contentIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(st.isPlaying)

        if (st.artwork != null && !st.artwork.isRecycled) {
            builder.setLargeIcon(st.artwork)
        }

        val compactIndices = mutableListOf<Int>()
        var actionIndex = 0

        if ((st.features and GeckoMediaSession.Feature.PREVIOUS_TRACK) != 0L) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    actionPendingIntent(ctx, ACTION_PREV, 1)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        val playPauseAction = if (st.isPlaying) {
            Notification.Action.Builder(
                android.R.drawable.ic_media_pause,
                "Pause",
                actionPendingIntent(ctx, ACTION_PAUSE, 2)
            ).build()
        } else {
            Notification.Action.Builder(
                android.R.drawable.ic_media_play,
                "Play",
                actionPendingIntent(ctx, ACTION_PLAY, 2)
            ).build()
        }
        builder.addAction(playPauseAction)
        compactIndices.add(actionIndex++)

        if ((st.features and GeckoMediaSession.Feature.NEXT_TRACK) != 0L) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    actionPendingIntent(ctx, ACTION_NEXT, 3)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                actionPendingIntent(ctx, ACTION_STOP, 4)
            ).build()
        )
        if (compactIndices.size < 3) {
            compactIndices.add(actionIndex)
        }

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(*compactIndices.take(3).toIntArray())
        builder.setStyle(mediaStyle)

        runCatching { nm.notify(NOTIFICATION_ID, builder.build()) }
    }

    private fun actionPendingIntent(ctx: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).apply {
            setPackage(ctx.packageName)
        }
        return PendingIntent.getBroadcast(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
