package com.bansify.browser.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/**
 * In-memory LRU favicon cache keyed by normalized hostname so tabs, restored sessions,
 * desktop tab strip items, bookmarks, and Home screen Most Visited shortcuts always render
 * real website favicons.
 */
object FaviconCache {

    private val cache = object : LruCache<String, Bitmap>(96) {}
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun hostKey(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val clean = url.trim()
        if (clean.startsWith("bansify://") || clean.startsWith("about:")) return ""
        return runCatching {
            val withScheme = if (clean.contains("://")) clean else "https://$clean"
            Uri.parse(withScheme).host?.lowercase()?.removePrefix("www.").orEmpty()
        }.getOrDefault("")
    }

    fun get(url: String?): Bitmap? {
        val key = hostKey(url)
        if (key.isEmpty()) return null
        return synchronized(cache) { cache.get(key) }
    }

    fun put(url: String?, bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        val key = hostKey(url)
        if (key.isEmpty()) return
        synchronized(cache) {
            cache.put(key, bitmap)
        }
        _revision.value = _revision.value + 1
    }

    suspend fun loadOrFetch(url: String?, explicitIconUrl: String? = null): Bitmap? {
        val key = hostKey(url)
        if (key.isEmpty()) return null
        get(url)?.let { return it }
        if (!inFlight.add(key)) return null

        return try {
            withContext(Dispatchers.IO) {
                val candidates = buildList {
                    if (!explicitIconUrl.isNullOrBlank() &&
                        (explicitIconUrl.startsWith("https://") || explicitIconUrl.startsWith("http://"))
                    ) {
                        add(explicitIconUrl)
                    }
                    // Google's PNG favicon endpoint decodes reliably via Android BitmapFactory
                    add("https://www.google.com/s2/favicons?domain=$key&sz=128")
                    add("https://icons.duckduckgo.com/ip3/$key.ico")
                    add("https://$key/favicon.ico")
                    add("https://www.$key/favicon.ico")
                }

                for (candidate in candidates) {
                    val bmp = downloadBitmap(candidate)
                    if (bmp != null) {
                        put(url, bmp)
                        return@withContext bmp
                    }
                }
                null
            }
        } finally {
            inFlight.remove(key)
        }
    }

    private fun downloadBitmap(iconUrl: String): Bitmap? = runCatching {
        val conn = (URL(iconUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "image/png,image/webp,image/*,*/*;q=0.8")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 512 * 1024) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
