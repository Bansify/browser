package com.bansify.browser.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads the latest published build from the GitHub releases feed.
 *
 * Nothing is downloaded here — the caller gets a [RemoteRelease] and decides what to do with
 * it. No account, no key, no tracking.
 */
object UpdateChecker {

    private const val LATEST_URL =
        "https://api.github.com/repos/Bansify/browser/releases/latest"

    /** Returns null when the installed build is already current. */
    suspend fun latest(currentVersionName: String): Result<RemoteRelease?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "BansifyBrowser")
                }
                val body = try {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    connection.disconnect()
                }

                val json = JSONObject(body)
                val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
                if (tag.isBlank()) return@runCatching null

                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var apkUrl: String? = null
                var checksumUrl: String? = null
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    when {
                        name.endsWith("-Release.apk") -> {
                            apkUrl = asset.optString("browser_download_url")
                            apkSize = asset.optLong("size")
                        }
                        name.endsWith(".apk.sha256") -> {
                            checksumUrl = asset.optString("browser_download_url")
                        }
                    }
                }
                val downloadUrl = apkUrl ?: return@runCatching null

                if (compareVersions(tag, currentVersionName) <= 0) {
                    null
                } else {
                    RemoteRelease(
                        versionName = tag,
                        apkUrl = downloadUrl,
                        sha256Url = checksumUrl,
                        sizeBytes = apkSize,
                        releasePageUrl = json.optString("html_url")
                    )
                }
            }
        }

    /**
     * Compares dotted versions numerically: "1.0.152" vs "1.0.99" -> 1 (a is newer).
     * Anything that is not a number is treated as 0, so "1.0.152-beta" still compares sanely.
     */
    fun compareVersions(a: String, b: String): Int {
        val left = a.split('.', '-', '+')
        val right = b.split('.', '-', '+')
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrNull(i)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
            val r = right.getOrNull(i)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
            if (l != r) return if (l > r) 1 else -1
        }
        return 0
    }
}
