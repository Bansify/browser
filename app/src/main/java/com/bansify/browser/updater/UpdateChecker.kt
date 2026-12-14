package com.bansify.browser.updater

import com.bansify.browser.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Checks GitHub Releases (`Bansify/browser`) for a build newer than the installed one,
 * matching the exact build variant (`BuildConfig.DEBUG` -> `*-Debug.apk`,
 * `!BuildConfig.DEBUG` -> `*-Release.apk`) and never offering `.aab` bundles on device.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Bansify/browser/releases/latest"
    private const val MAX_RELEASE_JSON_BYTES = 2 * 1024 * 1024

    internal fun isTrustedReleaseAssetUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host.endsWith(".githubusercontent.com")
    }

    @Volatile
    private var cachedEtag: String? = null

    @Volatile
    private var cachedReleaseJson: String? = null

    suspend fun latest(
        currentVersion: String,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        isWebViewOnly: Boolean = !BuildConfig.HAS_GECKOVIEW
    ): Result<RemoteRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val existingEtag = cachedEtag
            val existingJson = cachedReleaseJson
            val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "BansifyBrowser/$currentVersion")
                if (!existingEtag.isNullOrBlank() && !existingJson.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", existingEtag)
                }
            }
            try {
                val code = conn.responseCode
                val raw = when {
                    code == HttpURLConnection.HTTP_NOT_MODIFIED && !existingJson.isNullOrBlank() -> existingJson
                    code == HttpURLConnection.HTTP_OK -> {
                        val body = readBoundedUtf8(conn.inputStream, MAX_RELEASE_JSON_BYTES)
                        conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }?.let { etag ->
                            cachedEtag = etag
                            cachedReleaseJson = body
                        }
                        body
                    }
                    else -> error("GitHub answered HTTP $code")
                }
                parseLatestRelease(
                    rawJson = raw,
                    currentVersion = currentVersion,
                    currentVersionCode = currentVersionCode,
                    isDebugBuild = isDebugBuild,
                    isWebViewOnly = isWebViewOnly
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Parses a GitHub Release JSON payload and selects the APK asset matching [isDebugBuild]
     * and [isWebViewOnly]:
     * - WebView-Only builds select `*-WebView-Release.apk` or `*-WebView-Debug.apk`.
     * - Dual-Engine builds select `*-DualEngine-Release.apk` or `*-DualEngine-Debug.apk`
     *   (falling back to legacy untagged `*-Release.apk` / `*-Debug.apk` assets).
     * - Never selects `.aab` files.
     */
    internal fun parseLatestRelease(
        rawJson: String,
        currentVersion: String,
        currentVersionCode: Int = 0,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        isWebViewOnly: Boolean = !BuildConfig.HAS_GECKOVIEW
    ): RemoteRelease? {
        val json = JSONObject(rawJson)
        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
            return null
        }
        val tag = json.optString("tag_name").removePrefix("v").trim()
        if (tag.isEmpty()) return null

        val remoteVersionCode = inferVersionCode(tag, json.optString("body", ""))
        val versionComparison = compareVersions(tag, currentVersion.removePrefix("v").trim())
        val isNewerByName = versionComparison > 0
        val isNewerByCode = currentVersionCode > 0 &&
            remoteVersionCode > currentVersionCode &&
            versionComparison >= 0
        if (!isNewerByName && !isNewerByCode) return null

        val pageUrl = json.optString("html_url")
        val releaseNotes = json.optString("body", "").trim()
        val publishedAt = json.optString("published_at", "").trim()
        val assets = json.optJSONArray("assets") ?: JSONArray()

        data class AssetCandidate(
            val name: String,
            val url: String,
            val size: Long,
            val isDebug: Boolean,
            val isExplicitRelease: Boolean,
            val isWebViewAsset: Boolean,
            val isDualEngineAsset: Boolean
        )

        val apkCandidates = mutableListOf<AssetCandidate>()
        val sha256Map = mutableMapOf<String, String>()

        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name", "").trim()
            val url = a.optString("browser_download_url", "").trim()
            if (name.isEmpty() || url.isEmpty() || !isTrustedReleaseAssetUrl(url)) continue
            val lower = name.lowercase(Locale.US)

            // Never consider Play Store AAB bundles for on-device updates.
            if (lower.endsWith(".aab") || lower.endsWith(".aab.sha256")) continue

            if (lower.endsWith(".apk.sha256")) {
                val targetApkName = name.removeSuffix(".sha256")
                sha256Map[targetApkName.lowercase(Locale.US)] = url
                continue
            }

            if (lower.endsWith(".apk")) {
                val isDebug = lower.contains("-debug") || lower.contains("_debug") || lower.contains(".debug.")
                val isExplicitRelease = lower.contains("-release") || lower.contains("_release") || lower.contains(".release.")
                val isWebViewAsset = lower.contains("-webview") || lower.contains("_webview") || lower.contains(".webview.")
                val isDualEngineAsset = lower.contains("-dualengine") ||
                    lower.contains("_dualengine") ||
                    lower.contains("-dual-") ||
                    lower.contains("_dual_")
                apkCandidates.add(
                    AssetCandidate(
                        name = name,
                        url = url,
                        size = a.optLong("size", 0L),
                        isDebug = isDebug,
                        isExplicitRelease = isExplicitRelease,
                        isWebViewAsset = isWebViewAsset,
                        isDualEngineAsset = isDualEngineAsset
                    )
                )
            }
        }

        val buildTypeMatches = if (isDebugBuild) {
            apkCandidates.filter { it.isDebug }
        } else {
            apkCandidates.filter { it.isExplicitRelease && !it.isDebug }
                .ifEmpty { apkCandidates.filter { !it.isDebug } }
        }

        val chosenAsset: AssetCandidate? = if (isWebViewOnly) {
            buildTypeMatches.firstOrNull { it.isWebViewAsset }
                ?: buildTypeMatches.firstOrNull { !it.isDualEngineAsset }
        } else {
            buildTypeMatches.firstOrNull { it.isDualEngineAsset }
                ?: buildTypeMatches.firstOrNull { !it.isWebViewAsset }
        }

        val chosenSha256 = chosenAsset?.let { sha256Map[it.name.lowercase(Locale.US)] }

        return RemoteRelease(
            versionName = tag,
            versionCode = remoteVersionCode,
            apkUrl = chosenAsset?.url.orEmpty(),
            assetName = chosenAsset?.name.orEmpty(),
            isDebugAsset = chosenAsset?.isDebug ?: isDebugBuild,
            sha256Url = chosenSha256,
            sizeBytes = chosenAsset?.size ?: 0L,
            releaseNotes = releaseNotes,
            publishedAt = publishedAt,
            releasePageUrl = pageUrl
        )
    }

    /**
     * Infers the integer Android `versionCode` from a release tag (`1.0.221` -> `221`) or an
     * explicit `versionCode: 221` line in the release notes.
     */
    internal fun inferVersionCode(versionName: String, releaseNotes: String = ""): Int {
        val explicitMatch = Regex("""(?i)version[_\s-]*code\s*[:=]\s*(\d+)""")
            .find(releaseNotes)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        if (explicitMatch != null && explicitMatch > 0) return explicitMatch

        val core = versionName.trim().removePrefix("v").substringBefore('-')
        val parts = core.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size >= 3 && parts[0] == 1 && parts[1] == 0 && parts[2] >= 100) {
            return parts[2]
        }
        if (parts.isNotEmpty()) {
            val last = parts.last()
            if (last >= 100) return last
        }
        return 0
    }

    /**
     * Compares dotted version strings segment by segment as integers ("1.0.100" > "1.0.99").
     * A pre-release suffix (`-alpha`, `-beta`, `-rc1`) ranks below the final release with the
     * same numeric segments, so a beta user is still offered the final build.
     */
    internal fun compareVersions(a: String, b: String): Int {
        val aCore = a.substringBefore('-')
        val bCore = b.substringBefore('-')
        val aSuffix = a.substringAfter('-', missingDelimiterValue = "")
        val bSuffix = b.substringAfter('-', missingDelimiterValue = "")

        val aParts = aCore.split('.').map { it.toIntOrNull() ?: 0 }
        val bParts = bCore.split('.').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(aParts.size, bParts.size)
        for (i in 0 until len) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return when {
            aSuffix.isEmpty() && bSuffix.isEmpty() -> 0
            aSuffix.isEmpty() -> 1
            bSuffix.isEmpty() -> -1
            else -> aSuffix.compareTo(bSuffix)
        }
    }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int): String {
        input.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    error("GitHub release metadata exceeded size limit")
                }
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
