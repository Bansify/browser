package com.bansify.browser.browser.gecko

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG_STAGING = "FilePickerHelper"
private const val MAX_STAGED_FILE_BYTES = 250L * 1024L * 1024L
private const val MIN_FREE_BUFFER_BYTES = 24L * 1024L * 1024L
private const val STAGING_TTL_MS = 7L * 24L * 60L * 60L * 1000L
private const val CAMERA_DIR = "camera_captures"
private const val STAGING_DIR = "upload_staging"

internal val EXTENSION_MIME_MAP = mapOf(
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

internal val MIME_EXTENSION_FALLBACK = mapOf(
    "image/jpeg" to ".jpg",
    "image/png" to ".png",
    "image/webp" to ".webp",
    "image/gif" to ".gif",
    "image/heic" to ".heic",
    "image/heif" to ".heif",
    "image/avif" to ".avif",
    "video/mp4" to ".mp4",
    "video/quicktime" to ".mov",
    "video/webm" to ".webm",
    "audio/mpeg" to ".mp3",
    "audio/wav" to ".wav",
    "application/pdf" to ".pdf",
    "application/zip" to ".zip",
    "text/plain" to ".txt",
    "text/csv" to ".csv",
    "application/json" to ".json"
)

/** Safely decodes a compact thumbnail bitmap for image previews without blowing up memory. */
internal fun loadUploadThumbnailBitmap(localPath: String, maxPx: Int = 180): Bitmap? {
    if (localPath.isBlank()) return null
    val file = File(localPath)
    if (!file.exists() || !file.canRead() || file.length() <= 0L) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localPath, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null
        var sample = 1
        while ((width / sample) > maxPx * 2 || (height / sample) > maxPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(localPath, opts)
    }.getOrNull()
}

/** Creates a `FileProvider`-backed capture URI in `cacheDir/camera_captures/` for external camera apps. */
internal fun createUploadCameraCaptureUri(context: Context, isVideo: Boolean): Uri {
    val dir = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }
    pruneOldUploadEntries(dir)
    val ext = if (isVideo) ".mp4" else ".jpg"
    val prefix = if (isVideo) "vid_" else "img_"
    val file = File(dir, "$prefix${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}$ext")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/**
 * Stages any chosen URI into `cacheDir/upload_staging/<token>/<cleanName>` and returns a `file://`
 * URI because GeckoView 133's `FilePrompt.getFile()` rejects `FileProvider` `content://` URIs.
 */
internal fun stageUploadUriForGecko(
    context: Context,
    sourceUri: Uri
): FilePickerHelper.StagedUploadFile? {
    if (sourceUri.scheme?.lowercase(Locale.US) == "file") {
        val existing = sourceUri.path?.let { File(it) }
        if (existing != null && existing.exists() && existing.isFile && existing.canRead() && existing.length() > 0L) {
            val stagingRoot = File(context.cacheDir, STAGING_DIR).canonicalPath
            if (runCatching { existing.canonicalPath.startsWith(stagingRoot) }.getOrDefault(false)) {
                val mime = guessUploadMimeType(existing.name, "")
                return FilePickerHelper.StagedUploadFile(
                    uri = Uri.fromFile(existing),
                    localPath = existing.absolutePath,
                    displayName = existing.name,
                    mimeType = mime,
                    sizeBytes = existing.length()
                )
            }
        }
    }

    val (rawName, rawMime, _) = queryUploadDisplayMeta(context, sourceUri)
    val resolvedMime = guessUploadMimeType(rawName, rawMime)
    val safeName = sanitizeUploadFileName(rawName, resolvedMime)

    return runCatching {
        val stagingRoot = File(context.cacheDir, STAGING_DIR).apply { mkdirs() }
        pruneOldUploadEntries(stagingRoot)
        if (stagingRoot.usableSpace in 1L..MIN_FREE_BUFFER_BYTES) {
            Log.w(TAG_STAGING, "Low cache storage while staging upload")
            return null
        }
        val tokenDir = File(stagingRoot, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
        tokenDir.mkdirs()
        val target = File(tokenDir, safeName)

        val input = context.contentResolver.openInputStream(sourceUri)
        if (input == null) {
            tokenDir.deleteRecursively()
            return null
        }

        var totalBytes = 0L
        input.use { stream ->
            target.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    totalBytes += read
                    if (totalBytes > MAX_STAGED_FILE_BYTES) {
                        tokenDir.deleteRecursively()
                        Log.w(TAG_STAGING, "Selected upload exceeds max staging cap")
                        return null
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }

        if (totalBytes <= 0L || !target.exists() || target.length() <= 0L) {
            tokenDir.deleteRecursively()
            return null
        }

        FilePickerHelper.StagedUploadFile(
            uri = Uri.fromFile(target),
            localPath = target.absolutePath,
            displayName = safeName,
            mimeType = resolvedMime,
            sizeBytes = target.length()
        )
    }.onFailure { err ->
        Log.e(TAG_STAGING, "Failed to stage upload URI", err)
    }.getOrNull()
}

internal fun queryUploadDisplayMeta(context: Context, uri: Uri): Triple<String, String, Long> {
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

internal fun findUploadClipboardImageUri(
    context: Context,
    acceptSpec: FilePickerHelper.AcceptSpec
): Uri? {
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

internal fun guessUploadMimeType(displayName: String, reportedMime: String): String {
    val cleanMime = reportedMime.trim().lowercase(Locale.US)
    if (cleanMime.isNotEmpty() && cleanMime != "application/octet-stream" && cleanMime != "*/*") {
        return cleanMime
    }
    val dotIdx = displayName.lastIndexOf('.')
    if (dotIdx >= 0 && dotIdx < displayName.lastIndex) {
        val ext = displayName.substring(dotIdx).lowercase(Locale.US)
        EXTENSION_MIME_MAP[ext]?.let { return it }
        runCatching {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.removePrefix("."))
        }.getOrNull()?.let { if (it.isNotBlank()) return it.lowercase(Locale.US) }
    }
    return cleanMime.ifBlank { "application/octet-stream" }
}

internal fun sanitizeUploadFileName(raw: String, mimeType: String): String {
    val cleaned = raw
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .trim('_', '.')
        .take(80)
        .ifBlank { "upload" }
    val hasExtension = cleaned.contains('.') && cleaned.substringAfterLast('.').length in 1..10
    if (hasExtension) return cleaned
    val lowerMime = mimeType.lowercase(Locale.US)
    val extFromMap = MIME_EXTENSION_FALLBACK[lowerMime]
        ?: runCatching {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(lowerMime)?.let { ".$it" }
        }.getOrNull()
        .orEmpty()
    return cleaned + extFromMap
}

private fun pruneOldUploadEntries(dir: File) {
    val cutoff = System.currentTimeMillis() - STAGING_TTL_MS
    dir.listFiles()?.forEach { entry ->
        if (entry.lastModified() < cutoff) {
            runCatching { entry.deleteRecursively() }
        }
    }
}
