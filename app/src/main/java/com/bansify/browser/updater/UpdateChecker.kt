package com.bansify.browser.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the official GitHub releases feed for a newer build of Bansify Browser.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/Bansify/browser/releases/latest"

    suspend fun latest(currentVersion: String): Result<RemoteRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@runCatching null
                }
                if (code !in 200..299) {
                    error("Release server returned HTTP $code")
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                parseLatestRelease(body, currentVersion)
            } finally {
                connection.disconnect()
            }
        }
    }

    internal fun parseLatestRelease(jsonText: String, currentVersion: String): RemoteRelease? {
        val root = JSONObject(jsonText)
        if (root.optBoolean("draft", false)) return null
        val tagName = root.optString("tag_name").removePrefix("v").removePrefix("V").trim()
        if (tagName.isBlank() || !isNewerVersion(currentVersion.removePrefix("v").trim(), tagName)) {
            return null
        }

        val releasePageUrl = root.optString("html_url", "https://github.com/Bansify/browser/releases")
        val assets = root.optJSONArray("assets") ?: JSONArray()

        var apkUrl = ""
        var apkSize = 0L
        var sha256Url: String? = null

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val downloadUrl = asset.optString("browser_download_url")
            when {
                name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank() -> {
                    apkUrl = downloadUrl
                    apkSize = asset.optLong("size", 0L)
                }
                name.endsWith(".sha256", ignoreCase = true) ||
                    name.contains("sha256", ignoreCase = true) -> {
                    sha256Url = downloadUrl
                }
            }
        }

        if (apkUrl.isBlank()) return null

        return RemoteRelease(
            versionName = tagName,
            apkUrl = apkUrl,
            sha256Url = sha256Url,
            sizeBytes = apkSize,
            releasePageUrl = releasePageUrl
        )
    }

    /**
     * Compares two dotted version names: 1 when [left] is newer, -1 when it is older, 0 when
     * they match. Missing segments count as 0, so "1.0" equals "1.0.0".
     * Non-numeric suffixes (rc, beta, -1) are compared lexicographically after the
     * numeric prefix so "1.0.0-rc1" is not treated as equal to "1.0.0".
     */
    internal fun compareVersions(left: String, right: String): Int {
        fun split(v: String): Pair<List<Int>, String> {
            val cleaned = v.trim().lowercase()
            val numeric = mutableListOf<Int>()
            val suffix = StringBuilder()
            var seenNonNumeric = false
            for (part in cleaned.split('.', '-')) {
                val n = part.toIntOrNull()
                if (!seenNonNumeric && n != null) {
                    numeric.add(n)
                } else {
                    seenNonNumeric = true
                    if (suffix.isNotEmpty()) suffix.append('.')
                    suffix.append(part)
                }
            }
            return numeric to suffix.toString()
        }
        val (leftParts, leftSuffix) = split(left)
        val (rightParts, rightSuffix) = split(right)
        val maxLen = maxOf(leftParts.size, rightParts.size)
        for (i in 0 until maxLen) {
            val l = leftParts.getOrElse(i) { 0 }
            val r = rightParts.getOrElse(i) { 0 }
            if (l > r) return 1
            if (l < r) return -1
        }
        // Same numeric core: empty suffix (final release) beats any pre-release suffix.
        return when {
            leftSuffix == rightSuffix -> 0
            leftSuffix.isEmpty() -> 1
            rightSuffix.isEmpty() -> -1
            else -> leftSuffix.compareTo(rightSuffix)
        }
    }

    internal fun isNewerVersion(current: String, candidate: String): Boolean =
        compareVersions(candidate, current) > 0
}
