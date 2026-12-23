package com.bansify.browser.browser.gecko

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.util.Collections
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Helpers for HTML `<input type="file">` uploads:
 * - Normalizes `accept` MIME types & extensions without degrading specific requests to wildcard all-types
 * - Tracks single-shot launch & completion guards per prompt ID
 * - Maintains a persisted, bounded recent-uploads strip (skipped in Incognito)
 * - Uses `FileProvider` URIs for external camera intents (never exposes `file://` to other apps)
 * - Stages picked files into `cacheDir/upload_staging/<token>/<cleanName>` and returns `Uri.fromFile(...)`
 *   specifically for GeckoView's `PromptDelegate.FilePrompt.confirm(...)`, because GeckoView 133 only
 *   resolves `file://` URIs (or `content://` cursors exposing `_data`, which `FileProvider` omits).
 *
 * Never creates a `Handler(Looper.getMainLooper())` at initialization time so JVM unit tests work.
 */
object FilePickerHelper {

    enum class VisualMediaMode {
        NONE,
        IMAGE_ONLY,
        VIDEO_ONLY,
        IMAGE_AND_VIDEO
    }

    data class AcceptSpec(
        val rawEntries: List<String>,
        val mimeTypes: List<String>,
        val extensions: List<String>,
        val acceptsAny: Boolean,
        val allowsImages: Boolean,
        val allowsVideos: Boolean,
        val allowsOther: Boolean,
        val showCameraPhoto: Boolean,
        val showCameraVideo: Boolean,
        val showPhotosVideos: Boolean,
        val showFiles: Boolean,
        val visualMediaMode: VisualMediaMode
    ) {
        val documentMimeTypes: Array<String>
            get() = if (acceptsAny || mimeTypes.isEmpty()) arrayOf("*/*") else mimeTypes.toTypedArray()

        val summaryLabel: String
            get() = when {
                acceptsAny -> "Any file"
                allowsImages && allowsVideos && !allowsOther -> "Photos & videos"
                allowsImages && !allowsVideos && !allowsOther -> "Images"
                allowsVideos && !allowsImages && !allowsOther -> "Videos"
                extensions.isNotEmpty() -> extensions.take(3).joinToString(", ") { it.uppercase(Locale.US) }
                else -> mimeTypes.take(2).joinToString(", ")
            }
    }

    data class RecentUploadItem(
        val uriString: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val timestamp: Long,
        val localPath: String = ""
    )

    data class StagedUploadFile(
        val uri: Uri,
        val localPath: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long
    )

    /**
     * Guards against relaunching a system picker for the same prompt ID or completing/dismissing
     * one prompt more than once.
     */
    class SingleShotPromptGuard {
        private val lock = Any()
        private val launchedIds = Collections.newSetFromMap(LinkedHashMap<Long, Boolean>())
        private val completedIds = Collections.newSetFromMap(LinkedHashMap<Long, Boolean>())

        fun tryMarkLaunched(promptId: Long): Boolean = synchronized(lock) {
            if (promptId in launchedIds || promptId in completedIds) return false
            trimIfNeeded(launchedIds)
            launchedIds.add(promptId)
            true
        }

        fun isLaunched(promptId: Long): Boolean = synchronized(lock) { promptId in launchedIds }

        fun tryMarkCompleted(promptId: Long): Boolean = synchronized(lock) {
            if (promptId in completedIds) return false
            trimIfNeeded(completedIds)
            completedIds.add(promptId)
            launchedIds.remove(promptId)
            true
        }

        fun isCompleted(promptId: Long): Boolean = synchronized(lock) { promptId in completedIds }

        fun reset(promptId: Long) = synchronized(lock) {
            launchedIds.remove(promptId)
            completedIds.remove(promptId)
        }

        private fun trimIfNeeded(set: MutableSet<Long>) {
            if (set.size >= 128) {
                val first = set.firstOrNull()
                if (first != null) set.remove(first)
            }
        }
    }

    val promptGuard = SingleShotPromptGuard()

    private const val PREFS_RECENT = "bansify_recent_uploads"
    private const val KEY_RECENT_JSON = "items_json"
    private const val MAX_RECENT_ITEMS = 12

    private val recentLock = Any()
    private val recentItems = ArrayDeque<RecentUploadItem>()
    @Volatile
    private var recentLoadedFromDisk = false

    /**
     * Normalizes HTML `accept` entries (MIME types, wildcards, extensions, or comma-separated lists)
     * without silently collapsing specific requests to wildcard all-types.
     */
    fun normalizeAcceptTypes(rawTypes: Array<String>?): AcceptSpec {
        val tokens = rawTypes.orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }

        if (tokens.isEmpty() || tokens.any { it == "*/*" || it == "*" }) {
            return AcceptSpec(
                rawEntries = tokens,
                mimeTypes = listOf("*/*"),
                extensions = emptyList(),
                acceptsAny = true,
                allowsImages = true,
                allowsVideos = true,
                allowsOther = true,
                showCameraPhoto = true,
                showCameraVideo = true,
                showPhotosVideos = true,
                showFiles = true,
                visualMediaMode = VisualMediaMode.IMAGE_AND_VIDEO
            )
        }

        val mimes = LinkedHashSet<String>()
        val extensions = LinkedHashSet<String>()
        var allowsImages = false
        var allowsVideos = false
        var allowsOther = false

        for (token in tokens) {
            when {
                token.startsWith(".") -> {
                    extensions.add(token)
                    val mapped = EXTENSION_MIME_MAP[token]
                    if (mapped != null) {
                        mimes.add(mapped)
                        when {
                            mapped.startsWith("image/") -> allowsImages = true
                            mapped.startsWith("video/") -> allowsVideos = true
                            else -> allowsOther = true
                        }
                    } else {
                        allowsOther = true
                    }
                }
                token.contains("/") -> {
                    val clean = token.substringBefore(';').trim()
                    if (clean.isEmpty()) continue
                    val parts = clean.split('/')
                    if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) continue
                    if (clean == "*/*") {
                        return normalizeAcceptTypes(arrayOf("*/*"))
                    }
                    mimes.add(clean)
                    when {
                        clean.startsWith("image/") -> allowsImages = true
                        clean.startsWith("video/") -> allowsVideos = true
                        else -> allowsOther = true
                    }
                }
                else -> {
                    val asExt = ".$token"
                    val mapped = EXTENSION_MIME_MAP[asExt]
                    if (mapped != null) {
                        extensions.add(asExt)
                        mimes.add(mapped)
                        when {
                            mapped.startsWith("image/") -> allowsImages = true
                            mapped.startsWith("video/") -> allowsVideos = true
                            else -> allowsOther = true
                        }
                    }
                }
            }
        }

        if (mimes.isEmpty() && extensions.isEmpty()) {
            return AcceptSpec(
                rawEntries = tokens,
                mimeTypes = listOf("*/*"),
                extensions = emptyList(),
                acceptsAny = true,
                allowsImages = true,
                allowsVideos = true,
                allowsOther = true,
                showCameraPhoto = true,
                showCameraVideo = true,
                showPhotosVideos = true,
                showFiles = true,
                visualMediaMode = VisualMediaMode.IMAGE_AND_VIDEO
            )
        }

        val visualMediaMode = when {
            allowsImages && allowsVideos -> VisualMediaMode.IMAGE_AND_VIDEO
            allowsImages -> VisualMediaMode.IMAGE_ONLY
            allowsVideos -> VisualMediaMode.VIDEO_ONLY
            else -> VisualMediaMode.NONE
        }
        val showPhotosVideos = allowsImages || allowsVideos
        // Do not offer a dead-end "Files" tile when the site strictly requests images or videos only.
        val showFiles = allowsOther || !showPhotosVideos

        return AcceptSpec(
            rawEntries = tokens,
            mimeTypes = mimes.toList(),
            extensions = extensions.toList(),
            acceptsAny = false,
            allowsImages = allowsImages,
            allowsVideos = allowsVideos,
            allowsOther = allowsOther,
            showCameraPhoto = allowsImages,
            showCameraVideo = allowsVideos,
            showPhotosVideos = showPhotosVideos,
            showFiles = showFiles,
            visualMediaMode = visualMediaMode
        )
    }

    /** Caps a selected URI list cleanly to respect single vs multiple selection prompts. */
    fun resolveSelection(uris: List<Uri>, allowMultiple: Boolean): List<Uri> =
        if (allowMultiple) uris.distinct() else uris.take(1)

    /**
     * Validates URIs immediately before handing them to GeckoView's `FilePrompt.confirm`.
     * For `file://` URIs, confirms the underlying file exists and is readable so Gecko never
     * receives dead paths.
     */
    fun filterReadableUploadUris(uris: List<Uri>): List<Uri> = uris.filter { uri ->
        when (uri.scheme?.lowercase(Locale.US)) {
            "file" -> {
                val path = uri.path ?: return@filter false
                val file = File(path)
                file.exists() && file.isFile && file.canRead() && file.length() > 0L
            }
            "content" -> true
            else -> false
        }
    }

    fun isLikelyImage(mimeType: String, displayName: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        if (m.startsWith("image/")) return true
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    }

    fun isLikelyVideo(mimeType: String, displayName: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        if (m.startsWith("video/")) return true
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("mp4", "mov", "webm", "mkv", "avi", "3gp")
    }

    fun fileBadgeLabel(mimeType: String, displayName: String): String {
        val ext = displayName.substringAfterLast('.', "")
            .trim()
            .uppercase(Locale.US)
            .take(4)
        if (ext.isNotEmpty() && ext != displayName.uppercase(Locale.US)) return ext
        val m = mimeType.lowercase(Locale.US)
        return when {
            m == "application/pdf" -> "PDF"
            m.startsWith("video/") -> "VID"
            m.startsWith("audio/") -> "AUD"
            m.startsWith("image/") -> "IMG"
            m.contains("zip") || m.contains("rar") || m.contains("tar") -> "ZIP"
            m.contains("text") -> "TXT"
            else -> "FILE"
        }
    }

    /** Safely decodes a compact thumbnail bitmap for image previews without blowing up memory. */
    fun loadThumbnailBitmap(localPath: String, maxPx: Int = 180): Bitmap? =
        loadUploadThumbnailBitmap(localPath, maxPx)

    fun recordRecentUpload(context: Context?, item: RecentUploadItem, persist: Boolean = true) {
        synchronized(recentLock) {
            if (context != null && !recentLoadedFromDisk) {
                loadRecentFromPrefsLocked(context)
            }
            val key = item.localPath.ifBlank { item.uriString }
            recentItems.removeAll { it.localPath.ifBlank { it.uriString } == key }
            recentItems.addFirst(item)
            while (recentItems.size > MAX_RECENT_ITEMS) {
                recentItems.removeLast()
            }
            if (persist && context != null) {
                saveRecentToPrefsLocked(context)
            }
        }
    }

    fun recordRecentUpload(item: RecentUploadItem) {
        recordRecentUpload(context = null, item = item, persist = false)
    }

    fun getRecentUploads(acceptSpec: AcceptSpec, context: Context? = null): List<RecentUploadItem> {
        val snapshot = synchronized(recentLock) {
            if (context != null && !recentLoadedFromDisk) {
                loadRecentFromPrefsLocked(context)
            }
            // Drop any remembered entry whose staged file was pruned or deleted.
            val iter = recentItems.iterator()
            var changed = false
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.localPath.isNotBlank()) {
                    val f = File(entry.localPath)
                    if (!f.exists() || !f.canRead() || f.length() <= 0L) {
                        iter.remove()
                        changed = true
                    }
                }
            }
            if (changed && context != null) {
                saveRecentToPrefsLocked(context)
            }
            recentItems.toList()
        }
        if (acceptSpec.acceptsAny) return snapshot
        return snapshot.filter { matchesAcceptSpec(it.mimeType, it.displayName, acceptSpec) }
    }

    fun clearRecentUploads(context: Context) {
        synchronized(recentLock) {
            recentItems.clear()
            recentLoadedFromDisk = true
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_RECENT_JSON)
                    .apply()
            }
        }
    }

    private fun loadRecentFromPrefsLocked(context: Context) {
        recentLoadedFromDisk = true
        runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                .getString(KEY_RECENT_JSON, null)
                .orEmpty()
            if (raw.isBlank()) return
            val arr = JSONArray(raw)
            recentItems.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val localPath = obj.optString("localPath")
                val uriString = obj.optString("uriString")
                if (localPath.isNotBlank()) {
                    val f = File(localPath)
                    if (!f.exists() || !f.canRead() || f.length() <= 0L) continue
                } else if (uriString.isBlank()) {
                    continue
                }
                recentItems.addLast(
                    RecentUploadItem(
                        uriString = uriString.ifBlank { Uri.fromFile(File(localPath)).toString() },
                        displayName = obj.optString("displayName").ifBlank { "file" },
                        mimeType = obj.optString("mimeType"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        timestamp = obj.optLong("timestamp", 0L),
                        localPath = localPath
                    )
                )
                if (recentItems.size >= MAX_RECENT_ITEMS) break
            }
        }
    }

    private fun saveRecentToPrefsLocked(context: Context) {
        runCatching {
            val arr = JSONArray()
            for (item in recentItems) {
                if (item.localPath.isBlank()) continue
                arr.put(
                    JSONObject().apply {
                        put("uriString", item.uriString)
                        put("displayName", item.displayName)
                        put("mimeType", item.mimeType)
                        put("sizeBytes", item.sizeBytes)
                        put("timestamp", item.timestamp)
                        put("localPath", item.localPath)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RECENT_JSON, arr.toString())
                .apply()
        }
    }

    fun matchesAcceptSpec(mimeType: String, displayName: String, spec: AcceptSpec): Boolean {
        if (spec.acceptsAny) return true
        val lowerMime = mimeType.lowercase(Locale.US)
        val lowerName = displayName.lowercase(Locale.US)
        if (spec.mimeTypes.any { req ->
                req == "*/*" ||
                    req == lowerMime ||
                    (req.endsWith("/*") && lowerMime.startsWith(req.removeSuffix("*")))
            }
        ) {
            return true
        }
        return spec.extensions.any { ext -> lowerName.endsWith(ext) }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    /** Creates a `FileProvider`-backed capture URI in `cacheDir/camera_captures/` for external camera apps. */
    fun createCameraCaptureUri(context: Context, isVideo: Boolean): Uri =
        createUploadCameraCaptureUri(context, isVideo)

    /**
     * Stages any chosen URI (Photo Picker, SAF OpenDocument, Camera FileProvider, clipboard image,
     * or recent upload) into `cacheDir/upload_staging/<token>/<cleanName>` and returns a `file://`
     * URI because GeckoView 133's `FilePrompt.getFile()` rejects `FileProvider` `content://` URIs.
     */
    fun stageUriForGeckoUpload(context: Context, sourceUri: Uri): StagedUploadFile? =
        stageUploadUriForGecko(context, sourceUri)

    fun queryDisplayMeta(context: Context, uri: Uri): Triple<String, String, Long> =
        queryUploadDisplayMeta(context, uri)

    /** Returns an image URI from the system clipboard when present and allowed by [acceptSpec]. */
    fun findClipboardImageUri(context: Context, acceptSpec: AcceptSpec): Uri? =
        findUploadClipboardImageUri(context, acceptSpec)

    internal fun guessMimeType(displayName: String, reportedMime: String): String =
        guessUploadMimeType(displayName, reportedMime)

    internal fun sanitizeFileName(raw: String, mimeType: String): String =
        sanitizeUploadFileName(raw, mimeType)
}
