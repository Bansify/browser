package com.bansify.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Keeps the last preview of each tab on disk so the tab switcher still shows a real page
 * after the app is killed, instead of falling back to a letter avatar.
 *
 * One small JPEG per tab id, named after the tab, so the file can be matched again when the
 * session is restored from SavedTabEntity.
 */
class ThumbnailStore(private val context: Context) {

    private val directory: File
        get() = File(context.filesDir, "tab_thumbs").apply { if (!exists()) mkdirs() }

    private fun fileFor(tabId: String): File = File(directory, "$tabId.jpg")

    fun save(tabId: String, bitmap: Bitmap) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return
        runCatching {
            fileFor(tabId).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        }
    }

    fun load(tabId: String): Bitmap? = runCatching {
        val file = fileFor(tabId)
        if (!file.exists() || file.length() == 0L) return@runCatching null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > MAX_THUMB_EDGE_PX ||
            boundsOpts.outHeight / sampleSize > MAX_THUMB_EDGE_PX
        ) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }.getOrNull()

    companion object {
        private const val MAX_THUMB_EDGE_PX = 720

        /** Synchronously deletes every cached tab preview thumbnail from disk. */
        fun clearAllSync(context: Context) {
            runCatching {
                val dir = File(context.applicationContext.filesDir, "tab_thumbs")
                if (dir.exists()) {
                    dir.listFiles()?.forEach { it.delete() }
                }
            }
        }
    }

    fun delete(tabId: String) {
        runCatching { fileFor(tabId).delete() }
    }

    /** Drops thumbnails for tabs that no longer exist, so the folder cannot grow forever. */
    fun prune(keep: Set<String>) {
        runCatching {
            directory.listFiles()?.forEach { file ->
                if (file.nameWithoutExtension !in keep) file.delete()
            }
        }
    }
}
