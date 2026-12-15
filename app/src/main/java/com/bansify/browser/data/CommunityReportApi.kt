package com.bansify.browser.data

import android.os.Build
import androidx.annotation.StringRes
import com.bansify.browser.BuildConfig
import com.bansify.browser.R
import com.bansify.browser.sync.SyncApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

enum class CommunityReportKind(val slug: String) {
    BUG("bug"),
    FEATURE("feature")
}

enum class CommunityReportCategory(
    val slug: String,
    @StringRes val labelRes: Int
) {
    GECKOVIEW("geckoview", R.string.report_cat_geckoview),
    WEBVIEW("webview", R.string.report_cat_webview),
    EXTENSIONS("extensions", R.string.report_cat_extensions),
    UI_HOME("ui_home", R.string.report_cat_ui_home),
    DOWNLOADS("downloads", R.string.report_cat_downloads),
    PRIVACY_ADBLOCK("privacy_adblock", R.string.report_cat_privacy),
    SYNC_ACCOUNT("sync_account", R.string.report_cat_sync),
    PERFORMANCE("performance", R.string.report_cat_performance),
    OTHER("other", R.string.report_cat_other)
}

/**
 * Anonymous community bug report & feature request client.
 *
 * Posts directly to `POST https://api.browser.bansify.com/v1/reports` (Cloudflare Worker `browser`
 * backed by D1) with zero user credentials, account IDs, or personal identifiers.
 */
object CommunityReportApi {

    const val PUBLIC_REPORTS_URL = "https://browser.bansify.com/reports"
    private const val ENDPOINT = "${SyncApi.BASE_URL}/v1/reports"

    suspend fun submitAnonymousReport(
        kind: CommunityReportKind,
        category: CommunityReportCategory,
        title: String,
        description: String,
        activeEngine: BrowserEngine
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim()
            val cleanDescription = description.trim()
            require(cleanTitle.length >= 4) { "Please enter a short title (at least 4 characters)." }
            require(cleanDescription.length >= 10) { "Please add a few details (at least 10 characters)." }

            val releaseLabel = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" }
            val payload = JSONObject().apply {
                put("kind", kind.slug)
                put("category", category.slug)
                put("title", cleanTitle.take(120))
                put("description", cleanDescription.take(2000))
                put("source", "android")
                put("appVersion", BuildConfig.VERSION_NAME)
                put("engineVariant", BuildConfig.ENGINE_VARIANT)
                put("activeEngine", activeEngine.name)
                put("androidVersion", "Android $releaseLabel (API ${Build.VERSION.SDK_INT})")
            }

            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }

            try {
                connection.outputStream.use { out ->
                    out.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val rawBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()

                if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                    val serverMsg = json?.optString("message").orEmpty().ifBlank {
                        when (code) {
                            429 -> "Too many reports submitted recently. Please wait a few minutes."
                            409 -> "This report was already submitted recently."
                            else -> "Could not submit report (HTTP $code). Please try again."
                        }
                    }
                    return@withContext Result.failure(IllegalStateException(serverMsg))
                }

                Result.success(json.optString("id", "").ifBlank { "submitted" })
            } finally {
                connection.disconnect()
            }
        } catch (_: UnknownHostException) {
            Result.failure(IOException("No internet connection. Please check your network and try again."))
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("Connection timed out. Please try again."))
        } catch (e: IOException) {
            Result.failure(IOException("Unable to reach Bansify servers. Please check your connection and try again.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
