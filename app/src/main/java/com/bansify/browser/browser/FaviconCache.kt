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

    private fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trimEnd('.')
        if (h.isBlank() || !h.contains('.')) return true
        if (h == "localhost" ||
            h.endsWith(".localhost") ||
            h.endsWith(".local") ||
            h.endsWith(".lan") ||
            h.endsWith(".internal") ||
            h.endsWith(".home") ||
            h.endsWith(".arpa")
        ) {
            return true
        }
        if (h.startsWith("[") || h.contains(':')) return true // IPv6 literal
        val ipv4Parts = h.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return a == 10 ||
                a == 127 ||
                a == 0 ||
                (a == 169 && b == 254) ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 100 && b in 64..127)
        }
        return false
    }

    private const val MAX_FAVICON_BYTES = 512 * 1024
    private const val MAX_FAVICON_REDIRECTS = 3
    private const val MAX_FAVICON_DIM_PX = 192

    suspend fun loadOrFetch(url: String?, explicitIconUrl: String? = null): Bitmap? {
        val key = hostKey(url)
        if (key.isEmpty()) return null
        get(url)?.let { return it }
        if (!inFlight.add(key)) return null

        return try {
            withContext(Dispatchers.IO) {
                val parsedScheme = runCatching {
                    val trimmed = url?.trim().orEmpty()
                    val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
                    Uri.parse(withScheme).scheme?.lowercase()
                }.getOrNull()?.takeIf { it == "http" || it == "https" } ?: "https"

                val originIsPrivate = isPrivateOrLocalHost(key)
                val candidates = buildList {
                    if (!explicitIconUrl.isNullOrBlank() &&
                        (explicitIconUrl.startsWith("https://", ignoreCase = true) ||
                            explicitIconUrl.startsWith("http://", ignoreCase = true))
                    ) {
                        val explicitHost = runCatching { Uri.parse(explicitIconUrl).host }.getOrNull().orEmpty()
                        if (originIsPrivate || !isPrivateOrLocalHost(explicitHost)) {
                            add(explicitIconUrl)
                        }
                    }
                    // Fetch directly from the site itself — never leak visited domains to third-party proxies.
                    add("$parsedScheme://$key/favicon.ico")
                    if (!originIsPrivate) {
                        add("https://www.$key/favicon.ico")
                        add("https://$key/apple-touch-icon.png")
                    }
                }

                for (candidate in candidates) {
                    val bmp = downloadBitmap(candidate, allowPrivateTargets = originIsPrivate)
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

    private fun downloadBitmap(iconUrl: String, allowPrivateTargets: Boolean): Bitmap? = runCatching {
        var currentUrl = iconUrl
        var redirects = 0
        while (redirects <= MAX_FAVICON_REDIRECTS) {
            val parsed = URL(currentUrl)
            val protocol = parsed.protocol.lowercase()
            if (protocol != "http" && protocol != "https") return null
            if (!allowPrivateTargets && isPrivateOrLocalHost(parsed.host.orEmpty())) return null

            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "image/png,image/webp,image/*,*/*;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isBlank() || redirects >= MAX_FAVICON_REDIRECTS) return null
                    currentUrl = URL(parsed, location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) return null
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_FAVICON_BYTES) return null

                val bytes = readBoundedBytes(conn.inputStream, MAX_FAVICON_BYTES) ?: return null
                return decodeBoundedBitmap(bytes, MAX_FAVICON_DIM_PX)
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }

    private fun decodeBoundedBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth / sample) > maxDimPx * 2 || (bounds.outHeight / sample) > maxDimPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
