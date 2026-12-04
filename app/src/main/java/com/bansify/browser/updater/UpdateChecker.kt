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

    internal fun isNewerVersion(current: String, candidate: String): Boolean {
        if (current == candidate) return false
        val currentParts = current.split('.', '-').mapNotNull { it.toIntOrNull() }
        val candidateParts = candidate.split('.', '-').mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(currentParts.size, candidateParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = candidateParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
