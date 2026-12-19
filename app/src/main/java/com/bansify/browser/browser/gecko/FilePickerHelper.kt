package com.bansify.browser.browser.gecko

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.UUID

/**
 * Pure-JVM-safe helpers for HTML `<input type="file">` uploads:
 * - Normalizes `accept` MIME types & extensions without degrading specific requests to wildcard all-types
 * - Tracks single-shot launch & completion guards per prompt ID
 * - Maintains a bounded recent-uploads list
 * - Creates safe `FileProvider` URIs for camera capture and stages transient URIs so GeckoView
 *   never loses read permission across picker/activity boundaries.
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
                allowsImages && allowsVideos && !allowsOther -> "Photos or videos"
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
        val timestamp: Long
    )

    data class StagedUploadFile(
        val uri: Uri,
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

    private const val MAX_RECENT_ITEMS = 10
    private const val MAX_STAGED_FILE_BYTES = 100L * 1024L * 1024L
    private const val STAGING_TTL_MS = 24L * 60L * 60L * 1000L
    private const val CAMERA_DIR = "camera_captures"
    private const val STAGING_DIR = "upload_staging"

    private val recentLock = Any()
    private val recentItems = ArrayDeque<RecentUploadItem>()

    private val EXTENSION_MIME_MAP = mapOf(
        ".jpg" to "image/jpeg",
        ".jpeg" to "image/jpeg",
        ".png" to "image/png",
        ".webp" to "image/webp",
        ".gif" to "image/gif",
        ".bmp" to "image/bmp",
        ".svg" to "image/svg+xml",
        ".heic" to "image/heic",
        ".heif" to "image/heif",
        ".avif" to "image/avif",
        ".mp4" to "video/mp4",
        ".mov" to "video/quicktime",
        ".webm" to "video/webm",
        ".mkv" to "video/x-matroska",
        ".avi" to "video/x-msvideo",
        ".3gp" to "video/3gpp",
        ".mp3" to "audio/mpeg",
        ".wav" to "audio/wav",
        ".m4a" to "audio/mp4",
        ".ogg" to "audio/ogg",
        ".flac" to "audio/flac",
        ".pdf" to "application/pdf",
        ".doc" to "application/msword",
        ".docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        ".xls" to "application/vnd.ms-excel",
        ".xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ".ppt" to "application/vnd.ms-powerpoint",
        ".pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        ".txt" to "text/plain",
        ".csv" to "text/csv",
        ".json" to "application/json",
        ".xml" to "application/xml",
        ".html" to "text/html",
        ".htm" to "text/html",
        ".zip" to "application/zip",
        ".gz" to "application/gzip",
        ".tar" to "application/x-tar",
        ".rar" to "application/vnd.rar",
        ".7z" to "application/x-7z-compressed",
        ".apk" to "application/vnd.android.package-archive"
    )

    private val MIME_EXTENSION_FALLBACK = mapOf(
        "image/jpeg" to ".jpg",
        "image/png" to ".png",
        "image/webp" to ".webp",
        "image/gif" to ".gif",
        "video/mp4" to ".mp4",
        "video/webm" to ".webm",
        "application/pdf" to ".pdf",
        "text/plain" to ".txt"
    )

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
                        // Keep extension constraint intact without collapsing to */*.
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
        // Do not offer a dead-end "Files" row when the site strictly requests images or videos only.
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

    fun recordRecentUpload(item: RecentUploadItem) {
        synchronized(recentLock) {
            recentItems.removeAll { it.uriString == item.uriString }
            recentItems.addFirst(item)
            while (recentItems.size > MAX_RECENT_ITEMS) {
                recentItems.removeLast()
            }
        }
    }

    fun getRecentUploads(acceptSpec: AcceptSpec): List<RecentUploadItem> {
        val snapshot = synchronized(recentLock) { recentItems.toList() }
        if (acceptSpec.acceptsAny) return snapshot
        return snapshot.filter { matchesAcceptSpec(it.mimeType, it.displayName, acceptSpec) }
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

    /** Creates a `FileProvider`-backed capture URI in `cacheDir/camera_captures/` (never `file://`). */
    fun createCameraCaptureUri(context: Context, isVideo: Boolean): Uri {
        val dir = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }
        pruneOldFiles(dir)
        val ext = if (isVideo) ".mp4" else ".jpg"
        val prefix = if (isVideo) "vid_" else "img_"
        val file = File(dir, "$prefix${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}$ext")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Grants/persists read permission where supported and stages transient provider URIs into
     * `cacheDir/upload_staging/` via `FileProvider` so GeckoView never loses read access.
     */
    fun stageUriForGeckoUpload(context: Context, sourceUri: Uri): StagedUploadFile? {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                sourceUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val (displayName, mimeType, sizeBytes) = queryDisplayMeta(context, sourceUri)
        val authority = "${context.packageName}.fileprovider"
        if (sourceUri.scheme == "content" && sourceUri.authority == authority) {
            return StagedUploadFile(
                uri = sourceUri,
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = sizeBytes
            )
        }
        if (sizeBytes > MAX_STAGED_FILE_BYTES) {
            return StagedUploadFile(sourceUri, displayName, mimeType, sizeBytes)
        }

        return runCatching {
            val dir = File(context.cacheDir, STAGING_DIR).apply { mkdirs() }
            pruneOldFiles(dir)
            val safeName = sanitizeFileName(displayName, mimeType)
            val target = File(dir, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}_$safeName")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_STAGED_FILE_BYTES) {
                            target.delete()
                            return@runCatching StagedUploadFile(sourceUri, displayName, mimeType, sizeBytes)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@runCatching StagedUploadFile(sourceUri, displayName, mimeType, sizeBytes)

            val stagedUri = FileProvider.getUriForFile(context, authority, target)
            runCatching {
                context.grantUriPermission(
                    context.packageName,
                    stagedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            StagedUploadFile(
                uri = stagedUri,
                displayName = displayName.ifBlank { safeName },
                mimeType = mimeType,
                sizeBytes = target.length()
            )
        }.getOrNull()
    }

    fun queryDisplayMeta(context: Context, uri: Uri): Triple<String, String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "file" } ?: "file"
        var size = 0L
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx).ifBlank { name }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return Triple(name, mime, size)
    }

    /** Returns an image URI from the system clipboard when present and allowed by [acceptSpec]. */
    fun findClipboardImageUri(context: Context, acceptSpec: AcceptSpec): Uri? {
        if (!acceptSpec.allowsImages && !acceptSpec.acceptsAny) return null
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            val clip = cm.primaryClip ?: return null
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
                if (mime.startsWith("image/")) return uri
            }
            null
        }.getOrNull()
    }

    private fun sanitizeFileName(raw: String, mimeType: String): String {
        val cleaned = raw
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "upload" }
        return if (cleaned.contains('.')) {
            cleaned
        } else {
            cleaned + (MIME_EXTENSION_FALLBACK[mimeType.lowercase(Locale.US)] ?: "")
        }
    }

    private fun pruneOldFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - STAGING_TTL_MS
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }
}
