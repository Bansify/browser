package com.bansify.browser.browser

import android.content.Context
import android.webkit.WebResourceResponse
import com.bansify.browser.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Host-based ad and tracker blocker.
 *
 * The list ships with the app (`res/raw/adblock_hosts.txt`) so blocking works offline and
 * nothing about the pages you open leaves the device. It is a curated starter list of
 * well-known ad, analytics and tracker hosts — not a full EasyList replacement — and every
 * entry is matched on the host name only, so a CDN that also serves site assets is never
 * touched.
 *
 * A request is blocked when its host equals an entry or is a subdomain of one. Main-frame
 * requests are never blocked: the page the user asked for always loads.
 */
class AdBlocker(private val context: Context) {

    private var hosts: Set<String> = emptySet()

    companion object {
        private val blocked = AtomicLong(0)
        private val savedBytes = AtomicLong(0)

        private val _blockedCountFlow = MutableStateFlow(0L)
        val blockedCountFlow: StateFlow<Long> = _blockedCountFlow.asStateFlow()

        private val _bytesSavedFlow = MutableStateFlow(0L)
        val bytesSavedFlow: StateFlow<Long> = _bytesSavedFlow.asStateFlow()

        /** Requests blocked since the app started, across every tab. */
        fun blockedCount(): Long = blocked.get()

        /** Estimated network bytes saved by blocking ads & trackers. */
        fun bytesSaved(): Long = savedBytes.get()

        fun resetBlockedCount() {
            blocked.set(0)
            savedBytes.set(0)
            _blockedCountFlow.value = 0L
            _bytesSavedFlow.value = 0L
        }

        fun formatSavedData(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) {
                return "${kb.toLong().coerceAtLeast(1L)} KB"
            }
            val mb = kb / 1024.0
            if (mb < 1024.0) {
                return if (mb >= 100.0) {
                    String.format(Locale.US, "%.0f MB", mb)
                } else {
                    String.format(Locale.US, "%.1f MB", mb)
                }
            }
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }

        private fun estimateBlockedResourceBytes(url: String): Long {
            val lower = url.lowercase(Locale.US)
            return when {
                lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".m3u8") ||
                    lower.contains("vast") || lower.contains("video") -> 220L * 1024L
                lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") ||
                    lower.contains(".webp") || lower.contains(".gif") -> 68L * 1024L
                lower.contains(".js") || lower.contains("gpt") || lower.contains("gtag") ||
                    lower.contains("analytics") || lower.contains("fbevents") ||
                    lower.contains("pagead") -> 52L * 1024L
                lower.contains(".html") || lower.contains("banner") || lower.contains("frame") ||
                    lower.contains("creative") -> 42L * 1024L
                else -> 18L * 1024L
            }
        }

        /**
         * Pure host matcher supporting exact hosts, subdomains, wildcard rules (`*.example.com`),
         * and per-site allowlist overrides.
         */
        fun matchHost(
            host: String?,
            blockedHosts: Set<String>,
            allowlistedHosts: Set<String> = emptySet()
        ): Boolean {
            if (host.isNullOrBlank() || blockedHosts.isEmpty()) return false
            val normalized = host.lowercase(Locale.US).trim().trimEnd('.')
            if (normalized.isEmpty()) return false
            if (allowlistedHosts.any { allowed ->
                    val cleanAllowed = allowed.lowercase(Locale.US).trim().trimEnd('.')
                    cleanAllowed.isNotEmpty() &&
                        (normalized == cleanAllowed || normalized.endsWith(".$cleanAllowed"))
                }
            ) {
                return false
            }
            var candidate = normalized
            while (true) {
                if (blockedHosts.contains(candidate) || blockedHosts.contains("*.$candidate")) {
                    return true
                }
                val dot = candidate.indexOf('.')
                if (dot < 0 || dot == candidate.length - 1) return false
                candidate = candidate.substring(dot + 1)
            }
        }
    }

    private val loadLock = Any()

    private fun ensureLoaded(): Set<String> {
        val cached = hosts
        if (cached.isNotEmpty()) return cached
        synchronized(loadLock) {
            val again = hosts
            if (again.isNotEmpty()) return again
            val loaded = runCatching {
                context.resources.openRawResource(R.raw.adblock_hosts).bufferedReader().useLines { lines ->
                    lines.map { it.trim().lowercase().removePrefix("*.") }
                        .filter { it.isNotEmpty() && !it.startsWith("#") }
                        .toSet()
                }
            }.getOrDefault(emptySet())
            hosts = loaded
            return loaded
        }
    }

    fun isBlockedHost(host: String?): Boolean = matchHost(host, ensureLoaded())

    fun shouldBlock(url: String, isForMainFrame: Boolean): Boolean {
        if (isForMainFrame) return false
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: return false
        val blockedNow = isBlockedHost(host)
        if (blockedNow) {
            val newCount = blocked.incrementAndGet()
            val addedBytes = estimateBlockedResourceBytes(url)
            val newBytes = savedBytes.addAndGet(addedBytes)
            _blockedCountFlow.update { newCount }
            _bytesSavedFlow.update { newBytes }
        }
        return blockedNow
    }

    /** Empty 200 that stops the request without an error dialog on the page. */
    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}
