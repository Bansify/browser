package com.bansify.browser.browser

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SitePermission
import com.bansify.browser.data.SitePermissionStore
import com.bansify.browser.updater.RemoteRelease
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate

/**
 * Chrome-parity Website & Browser Notification engine for GeckoView.
 * Delegates channel/notification construction to [WebNotificationBuilder] and image loading
 * to [WebNotificationImageLoader].
 */
object WebNotificationManager {

    private const val TAG = "WebNotificationManager"

    const val CHANNEL_WEB_HIGH = "bansify_web_notifications"
    const val CHANNEL_WEB_SILENT = "bansify_web_notifications_silent"
    const val CHANNEL_APP_UPDATES = "bansify_app_updates"

    const val ACTION_OPEN_WEB_NOTIFICATION = "com.bansify.browser.action.OPEN_WEB_NOTIFICATION"
    const val ACTION_OPEN_NOTIFICATION_SETTINGS = "com.bansify.browser.action.OPEN_NOTIFICATION_SETTINGS"
    const val ACTION_OPEN_UPDATE_SHEET = "com.bansify.browser.action.OPEN_UPDATE_SHEET"
    const val ACTION_DISMISS_WEB_NOTIFICATION = "com.bansify.browser.action.DISMISS_WEB_NOTIFICATION"
    const val ACTION_MUTE_SITE_NOTIFICATIONS = "com.bansify.browser.action.MUTE_SITE_NOTIFICATIONS"

    const val EXTRA_NOTIF_KEY = "web_notif_key"
    const val EXTRA_ANDROID_NOTIF_ID = "android_notif_id"
    const val EXTRA_SOURCE_URL = "source_url"
    const val EXTRA_HOST = "notif_host"

    private const val BASE_WEB_NOTIF_ID = 20_000
    private const val WEB_NOTIF_ID_SPAN = 100_000
    private const val MAX_RECENT_HISTORY = 40

    data class RecentWebNotification(
        val id: String,
        val title: String,
        val text: String,
        val host: String,
        val sourceUrl: String,
        val timestampMs: Long,
        val wasSilent: Boolean = false
    )

    internal data class TrackedNotification(
        val key: String,
        val androidId: Int,
        val host: String,
        val sourceUrl: String,
        val tag: String,
        val title: String,
        val text: String,
        val imageUrl: String,
        val silent: Boolean,
        val requireInteraction: Boolean,
        val privateBrowsing: Boolean,
        val vibrate: IntArray,
        val textDirection: String,
        val webNotification: WebNotification?
    )

    private val lock = Any()
    private val activeByKey = ConcurrentHashMap<String, TrackedNotification>()
    private val activeKeyByWebNotif = IdentityHashMap<WebNotification, String>()
    private val nextIdSeq = AtomicInteger(BASE_WEB_NOTIF_ID + 100)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var latestSettings: BrowserSettings = BrowserSettings()

    @Volatile
    private var blockedNotificationHosts: Set<String> = emptySet()

    @Volatile
    private var lastNotifiedUpdateVersion: String = ""

    private val _recentNotifications = MutableStateFlow<List<RecentWebNotification>>(emptyList())
    val recentNotifications: StateFlow<List<RecentWebNotification>> = _recentNotifications.asStateFlow()

    val delegate: WebNotificationDelegate = object : WebNotificationDelegate {
        override fun onShowNotification(notification: WebNotification) {
            handleShowNotification(notification)
        }

        override fun onCloseNotification(notification: WebNotification) {
            handleCloseNotification(notification)
        }
    }

    fun init(context: Context, settings: BrowserSettings? = null) {
        val app = context.applicationContext
        appContext = app
        if (settings != null) {
            latestSettings = settings
        }
        ensureChannels(app)
    }

    fun updateSettings(settings: BrowserSettings) {
        latestSettings = settings
        val ctx = appContext
        if (!settings.notificationsEnabled && ctx != null) {
            cancelAllActiveWebNotifications(ctx)
        }
    }

    fun updateBlockedHosts(hosts: Set<String>) {
        val normalized = hosts.map { normalizeHost(it) }.filter { it.isNotBlank() }.toSet()
        blockedNotificationHosts = normalized
        val ctx = appContext ?: return
        if (normalized.isNotEmpty()) {
            cancelNotificationsForHosts(ctx, normalized)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(app).areNotificationsEnabled()
    }

    fun ensureChannels(context: Context) {
        WebNotificationBuilder.ensureChannels(context)
    }

    private fun handleShowNotification(notification: WebNotification) {
        val ctx = appContext ?: return
        val settings = latestSettings
        val sourceUrl = notification.source.orEmpty().trim()
        val host = extractHost(sourceUrl)
        val normHost = normalizeHost(host)

        if (!settings.notificationsEnabled ||
            !canPostNotifications(ctx) ||
            (normHost.isNotBlank() && normHost in blockedNotificationHosts)
        ) {
            dismissSafely(notification)
            return
        }

        ensureChannels(ctx)

        val cleanTag = notification.tag.orEmpty().trim()
        val key = if (cleanTag.isNotEmpty()) {
            "tag:${normHost.ifBlank { "site" }}:$cleanTag"
        } else {
            "seq:${nextIdSeq.incrementAndGet()}"
        }

        val existing = activeByKey[key]
        val isTagReplacement = existing != null && cleanTag.isNotEmpty()
        val androidId = existing?.androidId ?: if (cleanTag.isNotEmpty()) {
            BASE_WEB_NOTIF_ID + (abs(key.hashCode()) % WEB_NOTIF_ID_SPAN)
        } else {
            nextIdSeq.incrementAndGet()
        }

        val cleanTitle = formatDirectionalText(
            notification.title.orEmpty().trim().ifBlank { host.ifBlank { "Website notification" } },
            notification.textDirection
        )
        val cleanText = formatDirectionalText(notification.text.orEmpty().trim(), notification.textDirection)
        val imageUrl = notification.imageUrl.orEmpty().trim()
        val tracked = TrackedNotification(
            key = key,
            androidId = androidId,
            host = host,
            sourceUrl = sourceUrl,
            tag = cleanTag,
            title = cleanTitle,
            text = cleanText,
            imageUrl = imageUrl,
            silent = notification.silent,
            requireInteraction = notification.requireInteraction,
            privateBrowsing = notification.privateBrowsing,
            vibrate = notification.vibrate ?: IntArray(0),
            textDirection = notification.textDirection.orEmpty(),
            webNotification = notification
        )

        synchronized(lock) {
            existing?.webNotification?.let { prev ->
                if (prev !== notification) {
                    activeKeyByWebNotif.remove(prev)
                }
            }
            activeByKey[key] = tracked
            activeKeyByWebNotif[notification] = key
        }

        if (!notification.privateBrowsing) {
            recordRecentNotification(
                RecentWebNotification(
                    id = key,
                    title = cleanTitle,
                    text = cleanText,
                    host = host.ifBlank { "Website" },
                    sourceUrl = sourceUrl,
                    timestampMs = System.currentTimeMillis(),
                    wasSilent = notification.silent || !settings.webNotificationSoundEnabled
                )
            )
        }

        val cachedFavicon = if (!notification.privateBrowsing && sourceUrl.isNotBlank()) {
            FaviconCache.get(sourceUrl)
        } else {
            null
        }

        WebNotificationBuilder.postAndroidNotification(
            ctx = ctx,
            tracked = tracked,
            settings = settings,
            bitmap = cachedFavicon,
            isBannerPicture = false,
            onlyAlertOnce = isTagReplacement
        )

        if (!isTagReplacement &&
            !notification.silent &&
            settings.webNotificationSoundEnabled &&
            settings.webNotificationVibrateEnabled &&
            tracked.vibrate.isNotEmpty()
        ) {
            WebNotificationBuilder.triggerCustomWebVibration(ctx, tracked.vibrate)
        }

        scope.launch {
            val loaded = WebNotificationImageLoader.loadRichBitmap(
                ctx = ctx,
                imageUrl = imageUrl,
                sourceUrl = sourceUrl,
                isIncognito = notification.privateBrowsing
            ) ?: return@launch
            if (activeByKey[key] !== tracked) return@launch
            val isWideBanner = imageUrl.isNotBlank() &&
                loaded.width >= 240 &&
                loaded.width >= loaded.height * 1.2f
            WebNotificationBuilder.postAndroidNotification(
                ctx = ctx,
                tracked = tracked,
                settings = latestSettings,
                bitmap = loaded,
                isBannerPicture = isWideBanner,
                onlyAlertOnce = true
            )
        }
    }

    private fun handleCloseNotification(notification: WebNotification) {
        val ctx = appContext ?: return
        val key = synchronized(lock) { activeKeyByWebNotif.remove(notification) } ?: return
        val tracked = activeByKey[key]
        if (tracked != null && tracked.webNotification === notification) {
            activeByKey.remove(key)
            WebNotificationBuilder.cancelAndroidNotification(ctx, tracked.androidId)
        }
    }

    fun handleNotificationClicked(key: String?) {
        if (key.isNullOrBlank()) return
        val tracked = activeByKey.remove(key) ?: return
        synchronized(lock) {
            tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
        }
        appContext?.let { WebNotificationBuilder.cancelAndroidNotification(it, tracked.androidId) }
        tracked.webNotification?.let { webNotif ->
            mainHandler.post {
                runCatching { webNotif.click() }
                    .onFailure { t -> Log.w(TAG, "WebNotification.click() failed", t) }
            }
        }
    }

    fun handleNotificationDismissed(key: String?) {
        if (key.isNullOrBlank()) return
        val tracked = activeByKey.remove(key) ?: return
        synchronized(lock) {
            tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
        }
        tracked.webNotification?.let { webNotif ->
            mainHandler.post {
                runCatching { webNotif.dismiss() }
                    .onFailure { t -> Log.w(TAG, "WebNotification.dismiss() failed", t) }
            }
        }
    }

    fun handleMuteSiteAction(context: Context, key: String?, host: String?, androidId: Int) {
        val app = context.applicationContext
        if (androidId > 0) {
            WebNotificationBuilder.cancelAndroidNotification(app, androidId)
        }
        if (!key.isNullOrBlank()) {
            val tracked = activeByKey.remove(key)
            synchronized(lock) {
                tracked?.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked?.webNotification?.let { dismissSafely(it) }
        }
        val cleanHost = normalizeHost(host.orEmpty())
        if (cleanHost.isNotBlank()) {
            blockedNotificationHosts = blockedNotificationHosts + cleanHost
            cancelNotificationsForHosts(app, setOf(cleanHost))
            scope.launch {
                runCatching {
                    SitePermissionStore(app).remember(cleanHost, SitePermission.NOTIFICATIONS, false)
                }.onFailure { t ->
                    Log.w(TAG, "Failed to persist muted site notification permission for $cleanHost", t)
                }
            }
        }
    }

    fun clearPrivateNotifications() {
        val ctx = appContext ?: return
        val privateEntries = activeByKey.values.filter { it.privateBrowsing }
        privateEntries.forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            WebNotificationBuilder.cancelAndroidNotification(ctx, tracked.androidId)
        }
    }

    fun clearRecentNotifications() {
        _recentNotifications.value = emptyList()
    }

    fun removeRecentNotification(id: String) {
        _recentNotifications.update { list -> list.filterNot { it.id == id } }
    }

    fun postUpdateAvailableNotification(
        context: Context,
        release: RemoteRelease,
        settings: BrowserSettings
    ) {
        if (!settings.updateNotificationsEnabled || !canPostNotifications(context)) return
        val cleanVer = release.versionName.removePrefix("v").trim()
        if (cleanVer.isBlank() || cleanVer.equals(lastNotifiedUpdateVersion, ignoreCase = true)) return
        lastNotifiedUpdateVersion = cleanVer
        WebNotificationBuilder.postUpdateNotification(context.applicationContext, cleanVer, release)
    }

    fun postTestNotification(context: Context, settings: BrowserSettings): Boolean {
        val app = context.applicationContext
        if (!canPostNotifications(app)) return false
        WebNotificationBuilder.postTestNotification(app, settings)
        return true
    }

    private fun cancelAllActiveWebNotifications(context: Context) {
        activeByKey.values.toList().forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            WebNotificationBuilder.cancelAndroidNotification(context, tracked.androidId)
        }
    }

    private fun cancelNotificationsForHosts(context: Context, targetHosts: Set<String>) {
        activeByKey.values.filter { normalizeHost(it.host) in targetHosts }.forEach { tracked ->
            activeByKey.remove(tracked.key)
            synchronized(lock) {
                tracked.webNotification?.let { activeKeyByWebNotif.remove(it) }
            }
            tracked.webNotification?.let { dismissSafely(it) }
            WebNotificationBuilder.cancelAndroidNotification(context, tracked.androidId)
        }
    }

    private fun dismissSafely(notification: WebNotification) {
        mainHandler.post {
            runCatching { notification.dismiss() }
        }
    }

    private fun recordRecentNotification(entry: RecentWebNotification) {
        _recentNotifications.update { current ->
            val filtered = current.filterNot { it.id == entry.id }
            (listOf(entry) + filtered).take(MAX_RECENT_HISTORY)
        }
    }

    internal fun buildSafeVibratePattern(raw: IntArray): LongArray =
        WebNotificationBuilder.buildSafeVibratePattern(raw)

    internal fun formatDirectionalText(raw: String, textDirection: String?): String =
        WebNotificationBuilder.formatDirectionalText(raw, textDirection)

    internal fun extractHost(sourceUrl: String): String {
        if (sourceUrl.isBlank()) return ""
        return runCatching { Uri.parse(sourceUrl).host?.lowercase().orEmpty() }
            .getOrDefault("")
    }

    internal fun normalizeHost(host: String): String =
        host.trim().lowercase().removePrefix("www.")
}
