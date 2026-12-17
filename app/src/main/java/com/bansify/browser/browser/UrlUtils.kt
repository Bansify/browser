package com.bansify.browser.browser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.SearchEngine
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object UrlUtils {

    fun isExtensionUrl(url: String): Boolean {
        return url.trim().startsWith("moz-extension://", ignoreCase = true)
    }

    fun isInternalBrowserUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.equals("about:blank", ignoreCase = true)) return false
        return trimmed.startsWith("moz-extension://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("view-source:", ignoreCase = true) ||
            trimmed.startsWith("chrome://", ignoreCase = true) ||
            trimmed.startsWith("resource://", ignoreCase = true)
    }

    fun resolveInputToUrl(
        rawInput: String,
        searchEngine: SearchEngine,
        httpsFirst: Boolean,
        customTemplate: String? = null
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return BrowserTab.NEW_TAB_URL

        // Disallow javascript: injection from Omnibox for safety
        if (trimmed.startsWith("javascript:", ignoreCase = true)) {
            return buildSearchUrl(trimmed, searchEngine, customTemplate)
        }

        if (trimmed.equals("about:blank", ignoreCase = true) ||
            trimmed.equals(BrowserTab.NEW_TAB_URL, ignoreCase = true)
        ) {
            return BrowserTab.NEW_TAB_URL
        }

        // Preserve internal GeckoView & WebExtension schemes (moz-extension://, about:, view-source:, etc.)
        if (isInternalBrowserUrl(trimmed)) {
            return trimmed
        }

        // Explicit scheme
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            return if (httpsFirst) {
                // removePrefix is case-sensitive; strip any casing of the scheme.
                "https://" + trimmed.substring(7)
            } else {
                trimmed
            }
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }

        // No whitespace and looks like a domain/host or localhost/IP
        val hasSpaces = trimmed.any { it.isWhitespace() }
        if (!hasSpaces) {
            val isLocalhost = trimmed.startsWith("localhost", ignoreCase = true) ||
                trimmed.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$"))
            if (isLocalhost) {
                return "http://$trimmed"
            }

            if (Patterns.WEB_URL.matcher(trimmed).matches() && trimmed.contains('.')) {
                return "https://$trimmed"
            }
        }

        return buildSearchUrl(trimmed, searchEngine, customTemplate)
    }

    fun buildSearchUrl(
        query: String,
        searchEngine: SearchEngine,
        customTemplate: String? = null
    ): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val template = customTemplate?.takeIf { it.contains("%s") } ?: searchEngine.queryUrlTemplate
        return template.replace("%s", encoded)
    }

    /**
     * Strips embedded ASCII tabs/CR/LF and converts backslashes in the authority/path section of
     * special web schemes (`http`, `https`, `ws`, `wss`) to forward slashes before [Uri.parse],
     * matching WHATWG URL parsing so `https://evil.com\@trusted.com` displays `evil.com`.
     */
    fun normalizeAuthoritySeparators(rawUrl: String): String {
        val stripped = rawUrl.trim().filterNot { it == '\t' || it == '\r' || it == '\n' }
        val schemeSep = stripped.indexOf("://")
        if (schemeSep <= 0) return stripped
        val scheme = stripped.substring(0, schemeSep).lowercase(Locale.US)
        if (scheme !in setOf("http", "https", "ws", "wss")) return stripped
        val afterScheme = stripped.substring(schemeSep + 3)
        val suffixIdx = afterScheme.indexOfAny(charArrayOf('?', '#'))
        val authorityAndPath = if (suffixIdx >= 0) afterScheme.substring(0, suffixIdx) else afterScheme
        val suffix = if (suffixIdx >= 0) afterScheme.substring(suffixIdx) else ""
        return "$scheme://${authorityAndPath.replace('\\', '/')}$suffix"
    }

    fun extractDisplayHost(url: String): String {
        val trimmed = normalizeAuthoritySeparators(url)
        if (trimmed.isBlank() || trimmed == BrowserTab.NEW_TAB_URL) return ""
        if (isExtensionUrl(trimmed)) return "Extension"
        if (trimmed.startsWith("about:", ignoreCase = true)) return trimmed
        return try {
            val uri = Uri.parse(trimmed)
            val host = uri.host ?: return trimmed
            host.removePrefix("www.").removePrefix("m.")
        } catch (_: Exception) {
            trimmed
        }
    }

    fun extractShortDomain(url: String): String {
        val host = extractDisplayHost(url)
        return host.ifBlank { url }
    }

    fun extractFirstLetter(title: String, url: String): String {
        val host = extractDisplayHost(url)
        val candidate = host.firstOrNull { it.isLetterOrDigit() }
            ?: title.firstOrNull { it.isLetterOrDigit() }
            ?: 'B'
        return candidate.uppercaseChar().toString()
    }

    private val TRACKING_QUERY_PARAMS = setOf(
        "utm_source",
        "utm_medium",
        "utm_campaign",
        "utm_term",
        "utm_content",
        "utm_id",
        "fbclid",
        "gclid",
        "dclid",
        "msclkid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "ref_src"
    )

    /**
     * Canonicalizes a bookmark URL so cosmetic variations (`https://www.example.com/page/?utm_source=x`
     * vs `https://example.com/page`) resolve to the same bookmark:
     * - Lowercases scheme and hostname.
     * - Strips leading `www.` from the hostname and removes default ports (`:80` for http, `:443` for https).
     * - Strips common analytics/tracking query parameters (`utm_*`, `fbclid`, `gclid`, etc.).
     * - Strips trailing slashes from the path and drops empty query/fragment suffixes.
     */
    fun normalizeBookmarkUrl(rawUrl: String): String {
        val trimmed = normalizeAuthoritySeparators(rawUrl)
        if (trimmed.isEmpty()) return ""
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) return trimmed.trimEnd('/')
        val scheme = trimmed.substring(0, schemeSep).lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return trimmed

        val afterScheme = trimmed.substring(schemeSep + 3)
        val fragmentIdx = afterScheme.indexOf('#')
        val fragment = if (fragmentIdx >= 0) afterScheme.substring(fragmentIdx + 1) else ""
        val withoutFragment = if (fragmentIdx >= 0) afterScheme.substring(0, fragmentIdx) else afterScheme

        val queryIdx = withoutFragment.indexOf('?')
        val rawQuery = if (queryIdx >= 0) withoutFragment.substring(queryIdx + 1) else ""
        val authorityAndPath = if (queryIdx >= 0) withoutFragment.substring(0, queryIdx) else withoutFragment

        val slashIdx = authorityAndPath.indexOf('/')
        val rawAuthority = if (slashIdx >= 0) authorityAndPath.substring(0, slashIdx) else authorityAndPath
        val rawPath = if (slashIdx >= 0) authorityAndPath.substring(slashIdx) else ""

        if (rawAuthority.isBlank()) return trimmed

        val userInfoIdx = rawAuthority.lastIndexOf('@')
        val userInfo = if (userInfoIdx >= 0) rawAuthority.substring(0, userInfoIdx + 1) else ""
        val hostPort = if (userInfoIdx >= 0) rawAuthority.substring(userInfoIdx + 1) else rawAuthority

        val colonIdx = hostPort.lastIndexOf(':')
        val rawHost = if (colonIdx > 0 && !hostPort.endsWith("]")) hostPort.substring(0, colonIdx) else hostPort
        val rawPort = if (colonIdx > 0 && !hostPort.endsWith("]")) hostPort.substring(colonIdx + 1) else ""

        val cleanHost = rawHost.lowercase(Locale.US).removePrefix("www.")
        val includePort = rawPort.isNotEmpty() &&
            !((scheme == "http" && rawPort == "80") || (scheme == "https" && rawPort == "443"))
        val normalizedAuthority = buildString {
            append(userInfo)
            append(cleanHost)
            if (includePort) {
                append(':')
                append(rawPort)
            }
        }

        val normalizedPath = rawPath.trimEnd('/').takeIf { it.isNotEmpty() && it != "/" } ?: ""

        val filteredQuery = if (rawQuery.isBlank()) {
            ""
        } else {
            rawQuery.split('&')
                .map { it.trim() }
                .filter { part ->
                    if (part.isEmpty()) return@filter false
                    val key = part.substringBefore('=').lowercase(Locale.US)
                    ! key.startsWith("utm_") && key !in TRACKING_QUERY_PARAMS
                }
                .joinToString("&")
        }

        return buildString {
            append(scheme)
            append("://")
            append(normalizedAuthority)
            append(normalizedPath)
            if (filteredQuery.isNotEmpty()) {
                append('?')
                append(filteredQuery)
            }
            if (fragment.isNotEmpty()) {
                append('#')
                append(fragment)
            }
        }
    }

    fun inferDownloadCategory(fileName: String, mimeType: String): String {
        val lowerName = fileName.lowercase(Locale.US)
        val lowerMime = mimeType.lowercase(Locale.US)
        return when {
            lowerMime.startsWith("image/") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") ||
                lowerName.endsWith(".gif") -> "Images"

            lowerMime.contains("html") || lowerMime.contains("mht") ||
                lowerName.endsWith(".mht") || lowerName.endsWith(".html") -> "Pages"

            lowerMime.contains("pdf") || lowerMime.contains("document") ||
                lowerMime.contains("text/") || lowerName.endsWith(".pdf") ||
                lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ||
                lowerName.endsWith(".txt") || lowerName.endsWith(".csv") -> "Documents"

            else -> "Other"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatHistorySectionHeader(timestamp: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)

        return when {
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
    }

    fun formatShortTime(timestamp: Long): String {
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatShortDate(timestamp: Long): String {
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
    }

    fun colorForDomain(url: String): Long {
        val palette = listOf(
            0xFF1A73E8L,
            0xFF188038L,
            0xFFD93025L,
            0xFFE37400L,
            0xFF8430CEL,
            0xFF007B83L,
            0xFFC5221FL,
            0xFF3F51B5L
        )
        val host = extractDisplayHost(url)
        val index = kotlin.math.abs(host.hashCode()) % palette.size
        return palette[index]
    }

    fun sanitizeDownloadFileName(raw: String): String {
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}.bin" }
    }
}

internal fun rewriteMobileHostToDesktop(rawUrl: String): String {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
    val host = uri.host ?: return rawUrl
    val lower = host.lowercase(Locale.US)
    val rewrittenHost = when {
        lower == "m.youtube.com" -> "www.youtube.com"
        lower == "m.facebook.com" -> "www.facebook.com"
        lower.contains(".m.") -> lower.replaceFirst(".m.", ".")
        lower.startsWith("m.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("m.")
        lower.startsWith("mobile.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("mobile.")
        else -> return rawUrl
    }
    return uri.buildUpon().encodedAuthority(
        if (uri.port != -1) "$rewrittenHost:${uri.port}" else rewrittenHost
    ).build().toString()
}

internal fun handleExternalBrowserScheme(
    context: Context,
    uri: Uri,
    onFallbackUrl: (String) -> Unit,
    onError: (String) -> Unit
): Boolean {
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme.isBlank() || scheme == "http" || scheme == "https") return false

    if (scheme == "intent") {
        val intent = runCatching {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }.getOrNull()

        if (intent != null) {
            val launched = runCatching {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (launched) return true

            val fallback = intent.getStringExtra("browser_fallback_url")?.trim().orEmpty()
            if (fallback.startsWith("http://", ignoreCase = true) || fallback.startsWith("https://", ignoreCase = true)) {
                onFallbackUrl(fallback)
                return true
            }
            val pkg = intent.`package`?.trim().orEmpty()
            if (pkg.isNotBlank()) {
                val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(marketIntent); true }.getOrDefault(false)) {
                    return true
                }
            }
        }
        onError("No installed app can open this link")
        return true
    }

    return try {
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(viewIntent)
        true
    } catch (_: ActivityNotFoundException) {
        onError("No app installed to handle $scheme links")
        true
    } catch (_: Exception) {
        onError("Unable to open $scheme link")
        true
    }
}


