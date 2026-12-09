package com.bansify.browser.sync

import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedTabEntity
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Bansify Browser sync API — Cloudflare Worker `browser` (source: `web/worker/`) on top of D1 `browser`.
 *
 * Only three things ever leave the device: bookmarks, open tabs, and credentials that are
 * already encrypted with the device key. History is never sent, by design.
 */
object SyncApi {

    const val BASE_URL = "https://api.browser.bansify.com"

    data class RemoteBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean
    )

    data class RemoteCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean
    )

    data class Pulled(
        val bookmarks: List<RemoteBookmark>,
        val credentials: List<RemoteCredential>,
        val cursor: Long
    )

    /**
     * One bookmark row on the wire. Local rows use their Room id; tombstones carry a
     * stable id derived from the URL so the server can upsert the deletion.
     */
    data class PushBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean
    )

    data class PushCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean
    )

    fun pushBookmarksFromLocal(bookmarks: List<BookmarkEntity>): List<PushBookmark> =
        bookmarks.map {
            PushBookmark(
                id = "bm_${it.id}",
                url = it.url,
                title = it.title,
                folder = it.folder,
                deleted = false
            )
        }

    fun pushCredentialsFromLocal(credentials: List<CredentialEntity>): List<PushCredential> =
        credentials.map {
            PushCredential(
                id = "cr_${it.id}",
                origin = it.origin,
                username = it.username,
                passwordCipher = it.passwordCipher,
                iv = it.iv,
                deleted = false
            )
        }

    /** Stable tombstone id so re-pushing a deletion upserts rather than duplicates. */
    fun bookmarkTombstoneId(url: String): String =
        "bm_del_" + Integer.toHexString(url.trim().hashCode())

    fun credentialTombstoneId(origin: String, username: String): String =
        "cr_del_" + Integer.toHexString("${origin.trim()}\u0000${username.trim()}".hashCode())

    /** Uploads the current local state (plus optional tombstones). Returns rows accepted. */
    fun push(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<SavedTabEntity>,
        credentials: List<PushCredential>
    ): Result<Int> = runCatching {
        val body = JSONObject().apply {
            put(
                "device",
                JSONObject().apply {
                    put("id", deviceId)
                    put("name", deviceName)
                    put("platform", "android")
                }
            )
            put("bookmarks", JSONArray().apply {
                bookmarks.forEach { bookmark ->
                    put(
                        JSONObject().apply {
                            put("id", bookmark.id)
                            put("url", bookmark.url)
                            put("title", bookmark.title)
                            put("folder", bookmark.folder)
                            put("sortOrder", 0)
                            put("deleted", bookmark.deleted)
                        }
                    )
                }
            })
            put("tabs", JSONArray().apply {
                tabs.forEach { tab ->
                    put(
                        JSONObject().apply {
                            put("id", tab.tabId)
                            put("url", tab.url)
                            put("title", tab.title)
                            put("position", tab.sortOrder)
                            put("deleted", false)
                        }
                    )
                }
            })
            put("credentials", JSONArray().apply {
                credentials.forEach { credential ->
                    put(
                        JSONObject().apply {
                            put("id", credential.id)
                            put("origin", credential.origin)
                            put("username", credential.username)
                            // Already ciphertext: the server never sees a password.
                            put("passwordCipher", credential.passwordCipher)
                            put("iv", credential.iv)
                            put("deleted", credential.deleted)
                        }
                    )
                }
            })
        }
        val json = request("$BASE_URL/v1/sync/push", "POST", token, body.toString())
        json.optInt("pushed", 0)
    }

    fun pull(token: String, since: Long): Result<Pulled> = runCatching {
        val json = request("$BASE_URL/v1/sync/pull?since=$since", "GET", token, null)
        val bookmarks = mutableListOf<RemoteBookmark>()
        json.optJSONArray("bookmarks")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                bookmarks.add(
                    RemoteBookmark(
                        id = row.optString("id"),
                        url = row.optString("url"),
                        title = row.optString("title"),
                        folder = row.optString("folder"),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                    )
                )
            }
        }
        val credentials = mutableListOf<RemoteCredential>()
        json.optJSONArray("credentials")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                credentials.add(
                    RemoteCredential(
                        id = row.optString("id"),
                        origin = row.optString("origin"),
                        username = row.optString("username"),
                        passwordCipher = row.optString("password_cipher").ifBlank {
                            row.optString("passwordCipher")
                        },
                        iv = row.optString("iv"),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                    )
                )
            }
        }
        // Prefer the server-provided cursor; fall back to "now" only when absent so a
        // clock-skewed device cannot silently skip rows forever.
        val cursor = when {
            json.has("cursor") -> json.optLong("cursor", 0L)
            else -> System.currentTimeMillis()
        }
        Pulled(bookmarks, credentials, cursor)
    }

    private fun request(url: String, method: String, token: String, body: String?): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Sync API returned $code")
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
