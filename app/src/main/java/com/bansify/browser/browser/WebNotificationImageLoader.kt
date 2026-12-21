package com.bansify.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal object WebNotificationImageLoader {

    private const val MAX_IMAGE_BYTES = 1024 * 1024
    private const val MAX_IMAGE_DIM_PX = 768

    suspend fun loadRichBitmap(
        ctx: Context,
        imageUrl: String,
        sourceUrl: String,
        isIncognito: Boolean
    ): Bitmap? {
        if (imageUrl.startsWith("data:image/", ignoreCase = true)) {
            val comma = imageUrl.indexOf(',')
            if (comma > 0 && imageUrl.substring(0, comma).contains("base64", ignoreCase = true)) {
                val decoded = runCatching {
                    val b64 = imageUrl.substring(comma + 1)
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (bytes.size <= MAX_IMAGE_BYTES) decodeBounded(bytes) else null
                }.getOrNull()
                if (decoded != null) return decoded
            }
        }
        if (imageUrl.startsWith("https://", ignoreCase = true) ||
            imageUrl.startsWith("http://", ignoreCase = true)
        ) {
            val downloaded = downloadBoundedImage(imageUrl)
            if (downloaded != null) return downloaded
        }
        if (!isIncognito && sourceUrl.isNotBlank()) {
            val fav = runCatching { FaviconCache.loadOrFetch(sourceUrl, null, ctx) }.getOrNull()
            if (fav != null && !fav.isRecycled) return fav
        }
        return null
    }

    private fun downloadBoundedImage(rawUrl: String): Bitmap? = runCatching {
        var currentUrl = rawUrl
        var redirects = 0
        while (redirects <= 3) {
            val url = URL(currentUrl)
            val proto = url.protocol.lowercase()
            if (proto != "http" && proto != "https") return null
            val host = url.host?.lowercase().orEmpty()
            if (host.isBlank() || isPrivateHost(host)) return null
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/*,*/*;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (loc.isBlank()) return null
                    currentUrl = URL(url, loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) return null
                if (conn.contentLengthLong > MAX_IMAGE_BYTES) return null
                val bytes = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_IMAGE_BYTES) return null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
                return decodeBounded(bytes)
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()

    private fun decodeBounded(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth / sample) > MAX_IMAGE_DIM_PX * 2 ||
            (bounds.outHeight / sample) > MAX_IMAGE_DIM_PX * 2
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    }

    private fun isPrivateHost(host: String): Boolean {
        val h = host.trim().trimEnd('.').lowercase()
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") ||
            h.endsWith(".internal") || h.endsWith(".lan") || h.startsWith("[") || h.contains(':')
        ) {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 || a == 127 || a == 0 ||
                (a == 169 && b == 254) || (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) || (a == 100 && b in 64..127)
        }
        return false
    }
}
