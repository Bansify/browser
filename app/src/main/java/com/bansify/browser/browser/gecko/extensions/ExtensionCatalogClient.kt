package com.bansify.browser.browser.gecko.extensions

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * Mozilla Add-ons (AMO) v5 API client and connectivity check helper used when resolving
 * direct `.xpi` download URLs for default extensions.
 */
internal class ExtensionCatalogClient(
    private val validator: ExtensionPackageValidator
) {
    fun resolveAmoApiXpiUrl(amoSlug: String): String? {
        if (amoSlug.isBlank()) return null
        return runCatching {
            val url = URL("$AMO_API_BASE_URL$amoSlug/")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                extractAmoXpiUrlFromApiJson(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun extractAmoXpiUrlFromApiJson(jsonText: String): String? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching {
            val root = JSONObject(trimmed)
            val currentVersion = root.optJSONObject("current_version") ?: return@runCatching null
            val directFile = currentVersion.optJSONObject("file")
            val fromFile = directFile?.optString("url")?.takeIf { it.isNotBlank() }
            if (fromFile != null) return@runCatching fromFile
            val files = currentVersion.optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrElse {
            // Pure-JVM fallback when android.jar JSONObject is stubbed in unit tests
            val match = Regex("""https://addons\.mozilla\.org/[^\s"']+?\.xpi(?:\?[^\s"']*)?""")
                .find(trimmed)
            match?.value
        }
        return parsed?.takeIf { validator.isAmoInstallUrl(it) }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    companion object {
        private const val AMO_API_BASE_URL = "https://addons.mozilla.org/api/v5/addons/addon/"
    }
}
