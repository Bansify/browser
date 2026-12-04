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
        runCatching {
            fileFor(tabId).outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        }
    }

    fun load(tabId: String): Bitmap? = runCatching {
        val file = fileFor(tabId)
        if (!file.exists() || file.length() == 0L) null else BitmapFactory.decodeFile(file.absolutePath)
    }.getOrNull()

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
