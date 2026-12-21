package com.bansify.browser.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.bansify.browser.MainActivity
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.updater.RemoteRelease

internal object WebNotificationBuilder {

    private const val TAG = "WebNotificationManager"
    private const val UPDATE_NOTIF_ID = 19_500
    private const val TEST_NOTIF_ID = 19_501

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (nm.getNotificationChannel(WebNotificationManager.CHANNEL_WEB_HIGH) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    WebNotificationManager.CHANNEL_WEB_HIGH,
                    "Website notifications",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts and messages from websites you allow"
                    enableVibration(true)
                    setShowBadge(true)
                }
            )
        }

        if (nm.getNotificationChannel(WebNotificationManager.CHANNEL_WEB_SILENT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    WebNotificationManager.CHANNEL_WEB_SILENT,
                    "Silent website notifications",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Quiet updates from websites without sound or pop-ups"
                    enableVibration(false)
                    setSound(null, null)
                    setShowBadge(true)
                }
            )
        }

        if (nm.getNotificationChannel(WebNotificationManager.CHANNEL_APP_UPDATES) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    WebNotificationManager.CHANNEL_APP_UPDATES,
                    "Browser updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when a new Bansify Browser release or beta update is available"
                    setShowBadge(true)
                }
            )
        }
    }

    fun postUpdateNotification(
        app: Context,
        cleanVer: String,
        release: RemoteRelease
    ) {
        ensureChannels(app)
        val tapIntent = Intent(app, MainActivity::class.java).apply {
            action = WebNotificationManager.ACTION_OPEN_UPDATE_SHEET
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            app,
            UPDATE_NOTIF_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (release.isPrerelease) {
            "Beta update available: v$cleanVer"
        } else {
            "Bansify Browser update: v$cleanVer"
        }
        val body = release.whatsChangedSummary

        val builder = buildBaseBuilder(app, WebNotificationManager.CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

        notifySafely(app, UPDATE_NOTIF_ID, builder.build())
    }

    fun postTestNotification(app: Context, settings: BrowserSettings) {
        ensureChannels(app)
        val channelId = if (settings.webNotificationSoundEnabled) {
            WebNotificationManager.CHANNEL_WEB_HIGH
        } else {
            WebNotificationManager.CHANNEL_WEB_SILENT
        }
        val settingsIntent = Intent(app, MainActivity::class.java).apply {
            action = WebNotificationManager.ACTION_OPEN_NOTIFICATION_SETTINGS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            app,
            TEST_NOTIF_ID,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Website notifications are active"
        val body = "Sites you allow can show rich alerts with badges, icons, and quick mute controls while tabs are open."
        val builder = buildBaseBuilder(app, channelId)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText("bansify.com")
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (!settings.webNotificationSoundEnabled) {
            builder.setOnlyAlertOnce(true)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && !settings.webNotificationSoundEnabled) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_LOW)
            @Suppress("DEPRECATION")
            builder.setSound(null)
            @Suppress("DEPRECATION")
            builder.setVibrate(longArrayOf())
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_HIGH)
        }

        notifySafely(app, TEST_NOTIF_ID, builder.build())
    }

    fun postAndroidNotification(
        ctx: Context,
        tracked: WebNotificationManager.TrackedNotification,
        settings: BrowserSettings,
        bitmap: Bitmap?,
        isBannerPicture: Boolean,
        onlyAlertOnce: Boolean
    ) {
        val useSilentChannel = tracked.silent || !settings.webNotificationSoundEnabled
        val channelId = if (useSilentChannel) {
            WebNotificationManager.CHANNEL_WEB_SILENT
        } else {
            WebNotificationManager.CHANNEL_WEB_HIGH
        }

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            action = WebNotificationManager.ACTION_OPEN_WEB_NOTIFICATION
            putExtra(WebNotificationManager.EXTRA_NOTIF_KEY, tracked.key)
            putExtra(WebNotificationManager.EXTRA_SOURCE_URL, tracked.sourceUrl)
            putExtra(WebNotificationManager.EXTRA_HOST, tracked.host)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            ctx,
            tracked.androidId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(ctx, WebNotificationActionReceiver::class.java).apply {
            action = WebNotificationManager.ACTION_DISMISS_WEB_NOTIFICATION
            putExtra(WebNotificationManager.EXTRA_NOTIF_KEY, tracked.key)
        }
        val deletePending = PendingIntent.getBroadcast(
            ctx,
            tracked.androidId + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val settingsIntent = Intent(ctx, MainActivity::class.java).apply {
            action = WebNotificationManager.ACTION_OPEN_NOTIFICATION_SETTINGS
            putExtra(WebNotificationManager.EXTRA_HOST, tracked.host)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val settingsPending = PendingIntent.getActivity(
            ctx,
            tracked.androidId + 2,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = buildBaseBuilder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(tracked.title)
            .setContentIntent(contentPending)
            .setDeleteIntent(deletePending)
            .setAutoCancel(!tracked.requireInteraction)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (tracked.text.isNotBlank()) {
            builder.setContentText(tracked.text)
        }

        val subLabel = when {
            tracked.privateBrowsing -> "Private tab"
            tracked.host.isNotBlank() -> tracked.host
            else -> "Website"
        }
        builder.setSubText(subLabel)

        if (useSilentChannel) {
            builder.setOnlyAlertOnce(true)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(if (useSilentChannel) Notification.PRIORITY_LOW else Notification.PRIORITY_HIGH)
            if (useSilentChannel) {
                @Suppress("DEPRECATION")
                builder.setSound(null)
                @Suppress("DEPRECATION")
                builder.setVibrate(longArrayOf())
            } else if (settings.webNotificationVibrateEnabled && tracked.vibrate.isNotEmpty()) {
                @Suppress("DEPRECATION")
                builder.setVibrate(buildSafeVibratePattern(tracked.vibrate))
            }
        }

        if (bitmap != null && !bitmap.isRecycled) {
            builder.setLargeIcon(bitmap)
            if (isBannerPicture) {
                val picStyle = Notification.BigPictureStyle()
                    .bigPicture(bitmap)
                    .setBigContentTitle(tracked.title)
                if (tracked.text.isNotBlank()) {
                    picStyle.setSummaryText(tracked.text)
                }
                builder.setStyle(picStyle)
            } else if (tracked.text.isNotBlank()) {
                builder.setStyle(Notification.BigTextStyle().bigText(tracked.text))
            }
        } else if (tracked.text.isNotBlank()) {
            builder.setStyle(Notification.BigTextStyle().bigText(tracked.text))
        }

        builder.addAction(
            Notification.Action.Builder(
                null,
                ctx.getString(R.string.notification_action_site_settings),
                settingsPending
            ).build()
        )
        if (!tracked.privateBrowsing && tracked.host.isNotBlank()) {
            val muteIntent = Intent(ctx, WebNotificationActionReceiver::class.java).apply {
                action = WebNotificationManager.ACTION_MUTE_SITE_NOTIFICATIONS
                putExtra(WebNotificationManager.EXTRA_NOTIF_KEY, tracked.key)
                putExtra(WebNotificationManager.EXTRA_HOST, tracked.host)
                putExtra(WebNotificationManager.EXTRA_ANDROID_NOTIF_ID, tracked.androidId)
            }
            val mutePending = PendingIntent.getBroadcast(
                ctx,
                tracked.androidId + 3,
                muteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    ctx.getString(R.string.notification_action_mute_site),
                    mutePending
                ).build()
            )
        }

        if (tracked.privateBrowsing && settings.incognitoHideNotificationContent) {
            val publicVersion = buildBaseBuilder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_notification_logo)
                .setContentTitle(ctx.getString(R.string.notification_incognito_public_title))
                .setContentText(ctx.getString(R.string.notification_incognito_public_body))
                .build()
            builder.setVisibility(Notification.VISIBILITY_PRIVATE)
            builder.setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        }

        notifySafely(ctx, tracked.androidId, builder.build())
    }

    fun cancelAndroidNotification(context: Context, id: Int) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(id)
        }
    }

    fun triggerCustomWebVibration(context: Context, rawPattern: IntArray) {
        val pattern = buildSafeVibratePattern(rawPattern)
        if (pattern.size < 2) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }

    fun buildSafeVibratePattern(raw: IntArray): LongArray {
        if (raw.isEmpty()) return longArrayOf()
        val capped = raw.take(8).map { it.coerceIn(0, 600).toLong() }
        // Android waveform expects [initialDelay, vibrate, pause, vibrate, ...]
        return (listOf(0L) + capped).toLongArray()
    }

    fun formatDirectionalText(raw: String, textDirection: String?): String {
        if (raw.isBlank()) return ""
        return when (textDirection?.lowercase()) {
            "rtl" -> "\u200F$raw"
            "ltr" -> "\u200E$raw"
            else -> raw
        }
    }

    private fun buildBaseBuilder(context: Context, channelId: String): Notification.Builder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
    }

    private fun notifySafely(context: Context, id: Int, notification: Notification) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(id, notification)
        }.onFailure { t ->
            Log.w(TAG, "Notification notify failed for id=$id", t)
        }
    }
}
