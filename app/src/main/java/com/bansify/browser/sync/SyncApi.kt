package com.bansify.browser.sync

import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedTabEntity
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.sync.engine.SyncCategoryCodecs
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class SyncApiException(
    val statusCode: Int,
    val errorCode: String?,
    override val message: String
) : RuntimeException(message)

enum class SyncErrorKind {
    NO_CATEGORIES,
    AUTH_EXPIRED,
    AUTH_UNAVAILABLE,
    FORBIDDEN,
    RATE_LIMITED,
    PAYLOAD_TOO_LARGE,
    SERVER_ERROR,
    NETWORK_ERROR,
    UNKNOWN
}

data class SyncErrorInfo(
    val kind: SyncErrorKind,
    val statusCode: Int? = null,
    val errorCode: String? = null,
    val detail: String = ""
)

/**
 * Bansify Browser sync API — Cloudflare Worker `browser` (source: `server/`) on top of D1 `browser`.
 *
 * Syncs bookmarks, open tabs, end-to-end encrypted credentials, and encrypted backups of
 * shortcuts & settings. History is never sent, by design.
 */
object SyncApi {

    const val BASE_URL = "https://api.browser.bansify.com"
    const val USER_AGENT = "BansifyBrowser/Android"
    const val MAX_BOOKMARKS_PER_PUSH = 500
    const val MAX_TABS_PER_PUSH = 200
    const val MAX_CREDENTIALS_PER_PUSH = 500
    const val MAX_SHORTCUTS_PER_PUSH = 500
    const val MAX_AUTOFILL_PER_PUSH = 500

    data class RemoteBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class RemoteTab(
        val id: String,
        val deviceId: String,
        val url: String,
        val title: String,
        val position: Int,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class RemoteDevice(
        val id: String,
        val name: String,
        val platform: String,
        val lastSeen: Long
    )

    data class RemoteCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class RemoteShortcut(
        val id: String,
        val url: String,
        val title: String,
        val accentColor: Long,
        val position: Int,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class RemoteAutofill(
        val id: String,
        val label: String,
        val valueCipher: String,
        val iv: String,
        val kind: String,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class PerCategoryCursors(
        val bookmarks: Long = 0L,
        val tabs: Long = 0L,
        val credentials: Long = 0L,
        val shortcuts: Long = 0L,
        val autofill: Long = 0L
    )

    data class Pulled(
        val bookmarks: List<RemoteBookmark>,
        val tabs: List<RemoteTab> = emptyList(),
        val credentials: List<RemoteCredential>,
        val shortcuts: List<RemoteShortcut> = emptyList(),
        val autofill: List<RemoteAutofill> = emptyList(),
        val devices: List<RemoteDevice> = emptyList(),
        val cursor: Long,
        val hasMore: Boolean = false,
        val nextCursors: PerCategoryCursors? = null
    )

    data class PushResult(
        val pushed: Int,
        val rejectedTotal: Int = 0,
        val rejectedCredentials: Int = 0,
        val rejectedAutofill: Int = 0
    )

    data class PutBackupResult(
        val updatedAt: Long,
        val conflict: Boolean = false,
        val currentUpdatedAt: Long = 0L
    )

    data class RemoteBackup(
        val kind: String,
        val version: Int,
        val updatedAt: Long,
        val data: String
    )

    /**
     * One bookmark row on the wire. Uses a deterministic content-based SHA-256 ID derived
     * from the URL so different devices never collide on local Room auto-increment IDs and
     * tombstones cleanly overwrite the same server row.
     */
    data class PushBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushTab(
        val id: String,
        val url: String,
        val title: String,
        val position: Int,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushShortcut(
        val id: String,
        val url: String,
        val title: String,
        val accentColor: Long,
        val position: Int,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushAutofill(
        val id: String,
        val label: String,
        val valueCipher: String,
        val iv: String,
        val kind: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    private const val PROFILE_ID_PREFIX = "p_"

    internal fun isDefaultProfile(profileId: String): Boolean {
        val clean = profileId.trim()
        return clean.isBlank() || clean == BrowserProfileStore.DEFAULT_PROFILE_ID
    }

    internal fun profileTag(profileId: String): String {
        val clean = profileId.trim()
        if (isDefaultProfile(clean)) return ""
        val digest = SyncCrypto.stableHashId("pf", clean).removePrefix("pf_")
        return "$PROFILE_ID_PREFIX${digest}_"
    }

    fun belongsToProfile(
        remoteId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): Boolean {
        val cleanId = remoteId.substringAfter(':', remoteId)
        val tag = profileTag(profileId)
        return if (tag.isEmpty()) {
            !cleanId.startsWith(PROFILE_ID_PREFIX)
        } else {
            cleanId.startsWith(tag)
        }
    }

    fun backupKindForProfile(
        baseKind: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String {
        val cleanBase = baseKind.trim().lowercase()
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        if (isDefaultProfile(cleanProfile)) return cleanBase
        val suffix = cleanProfile
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(48)
            .ifBlank { "secondary" }
        return "${cleanBase}__$suffix"
    }

    fun bookmarkSyncId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String {
        val canonical = SyncCategoryCodecs.canonicalBookmarkUrl(url)
        return profileTag(profileId) + SyncCrypto.stableHashId("bm", canonical)
    }

    fun credentialSyncId(
        origin: String,
        username: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("cr", origin.trim().lowercase(), username.trim())

    fun shortcutSyncId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("sc", url.trim().lowercase().trimEnd('/'))

    fun autofillSyncId(
        addressId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("af", addressId.trim())

    fun pushBookmarksFromLocal(
        bookmarks: List<BookmarkEntity>,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<PushBookmark> =
        bookmarks.map {
            val canonical = SyncCategoryCodecs.canonicalBookmarkUrl(it.url)
            PushBookmark(
                id = bookmarkSyncId(canonical, profileId),
                url = canonical,
                title = it.title,
                folder = it.folder,
                deleted = false,
                updatedAt = maxOf(it.updatedAt, it.createdAt)
            )
        }

    fun pushCredentialsFromLocal(
        credentials: List<CredentialEntity>,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<PushCredential> =
        credentials.map {
            PushCredential(
                id = credentialSyncId(it.origin, it.username, profileId),
                origin = it.origin,
                username = it.username,
                passwordCipher = it.passwordCipher,
                iv = it.iv,
                deleted = false,
                updatedAt = it.createdAt
            )
        }

    /** Stable tombstone id matching [bookmarkSyncId] so deletion updates the exact server row. */
    fun bookmarkTombstoneId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = bookmarkSyncId(url, profileId)

    fun credentialTombstoneId(
        origin: String,
        username: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = credentialSyncId(origin, username, profileId)

    fun shortcutTombstoneId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = shortcutSyncId(url, profileId)

    fun autofillTombstoneId(
        addressId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = autofillSyncId(addressId, profileId)

    /** Uploads the current local state (plus optional tombstones). Returns rows accepted. */
    fun push(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<SavedTabEntity>,
        credentials: List<PushCredential>
    ): Result<Int> = pushEntries(
        token = token,
        deviceId = deviceId,
        deviceName = deviceName,
        bookmarks = bookmarks,
        tabs = tabs.map {
            PushTab(
                id = it.tabId,
                url = it.url,
                title = it.title,
                position = it.sortOrder,
                deleted = false,
                updatedAt = it.lastAccessedAt
            )
        },
        credentials = credentials
    )

    data class PushChunk(
        val bookmarks: List<PushBookmark>,
        val tabs: List<PushTab>,
        val credentials: List<PushCredential>,
        val shortcuts: List<PushShortcut> = emptyList(),
        val autofill: List<PushAutofill> = emptyList()
    )

    internal fun chunkPushPayloads(
        bookmarks: List<PushBookmark>,
        tabs: List<PushTab>,
        credentials: List<PushCredential>,
        shortcuts: List<PushShortcut> = emptyList(),
        autofill: List<PushAutofill> = emptyList()
    ): List<PushChunk> {
        val bmChunks = bookmarks.chunked(MAX_BOOKMARKS_PER_PUSH)
        val tabChunks = tabs.chunked(MAX_TABS_PER_PUSH)
        val credChunks = credentials.chunked(MAX_CREDENTIALS_PER_PUSH)
        val shortcutChunks = shortcuts.chunked(MAX_SHORTCUTS_PER_PUSH)
        val autofillChunks = autofill.chunked(MAX_AUTOFILL_PER_PUSH)
        val total = maxOf(1, bmChunks.size, tabChunks.size, credChunks.size, shortcutChunks.size, autofillChunks.size)
        return List(total) { idx ->
            PushChunk(
                bookmarks = bmChunks.getOrNull(idx).orEmpty(),
                tabs = tabChunks.getOrNull(idx).orEmpty(),
                credentials = credChunks.getOrNull(idx).orEmpty(),
                shortcuts = shortcutChunks.getOrNull(idx).orEmpty(),
                autofill = autofillChunks.getOrNull(idx).orEmpty()
            )
        }
    }

    internal fun parseErrorPayload(code: Int, text: String, prefix: String): SyncApiException {
        val trimmed = text.trim()
        var errorCode: String? = null
        var serverMsg: String? = null
        if (trimmed.startsWith("{")) {
            runCatching {
                val json = JSONObject(trimmed)
                errorCode = json.optString("error").takeIf { it.isNotBlank() }
                serverMsg = json.optString("message")
                    .ifBlank { json.optString("error_description") }
                    .takeIf { it.isNotBlank() }
            }
        }
        val detail = listOfNotNull(errorCode, serverMsg).joinToString(": ").ifBlank { "HTTP $code" }
        return SyncApiException(
            statusCode = code,
            errorCode = errorCode,
            message = "$prefix returned $code ($detail)"
        )
    }

    fun classifySyncError(error: Throwable): SyncErrorInfo {
        if (error is SyncApiException) {
            val kind = when {
                error.statusCode == 401 -> SyncErrorKind.AUTH_EXPIRED
                error.statusCode == 403 -> SyncErrorKind.FORBIDDEN
                error.statusCode == 413 -> SyncErrorKind.PAYLOAD_TOO_LARGE
                error.statusCode == 429 -> SyncErrorKind.RATE_LIMITED
                error.statusCode == 503 && error.errorCode == "auth_service_unavailable" ->
                    SyncErrorKind.AUTH_UNAVAILABLE
                error.statusCode in 500..599 -> SyncErrorKind.SERVER_ERROR
                else -> SyncErrorKind.UNKNOWN
            }
            return SyncErrorInfo(
                kind = kind,
                statusCode = error.statusCode,
                errorCode = error.errorCode,
                detail = error.message
            )
        }
        if (error is IOException) {
            return SyncErrorInfo(
                kind = SyncErrorKind.NETWORK_ERROR,
                detail = error.message.orEmpty()
            )
        }
        if (error is IllegalArgumentException && error.message?.contains("No sync category", ignoreCase = true) == true) {
            return SyncErrorInfo(kind = SyncErrorKind.NO_CATEGORIES, detail = error.message.orEmpty())
        }
        return SyncErrorInfo(
            kind = SyncErrorKind.UNKNOWN,
            detail = error::class.java.simpleName
        )
    }

    /** Uploads delta bookmarks, tabs, credentials, shortcuts, and E2E-encrypted autofill rows. */
    fun pushEntries(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<PushTab>,
        credentials: List<PushCredential>,
        shortcuts: List<PushShortcut> = emptyList(),
        autofill: List<PushAutofill> = emptyList()
    ): Result<Int> = pushEntriesWithMeta(
        token, deviceId, deviceName, bookmarks, tabs, credentials, shortcuts, autofill
    ).map { it.pushed }

    fun pushEntriesWithMeta(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<PushTab>,
        credentials: List<PushCredential>,
        shortcuts: List<PushShortcut> = emptyList(),
        autofill: List<PushAutofill> = emptyList()
    ): Result<PushResult> = runCatching {
        val chunks = chunkPushPayloads(bookmarks, tabs, credentials, shortcuts, autofill)
        var totalPushed = 0
        var totalRejected = 0
        var rejectedCreds = 0
        var rejectedAf = 0
        for (chunk in chunks) {
            val body = buildSyncPushBodyJson(deviceId, deviceName, chunk)
            val json = request("$BASE_URL/v1/sync/push", "POST", token, body.toString())
            totalPushed += json.optInt("pushed", 0)
            val rejectedObj = json.optJSONObject("rejected")
            if (rejectedObj != null) {
                totalRejected += rejectedObj.optInt("total", 0)
                rejectedCreds += rejectedObj.optInt("credentials", 0)
                rejectedAf += rejectedObj.optInt("autofill", 0)
            }
        }
        PushResult(
            pushed = totalPushed,
            rejectedTotal = totalRejected,
            rejectedCredentials = rejectedCreds,
            rejectedAutofill = rejectedAf
        )
    }

    fun pull(token: String, since: Long): Result<Pulled> = pullPerCategory(
        token = token,
        since = PerCategoryCursors(since, since, since, since, since)
    )

    /** Pulls changes across all pages with optional per-category `since_*` cursors. */
    fun pullPerCategory(
        token: String,
        since: PerCategoryCursors,
        limit: Int = 500,
        maxPages: Int = 10
    ): Result<Pulled> = runCatching {
        var cur = since
        val bookmarks = LinkedHashMap<String, RemoteBookmark>()
        val tabs = LinkedHashMap<String, RemoteTab>()
        val credentials = LinkedHashMap<String, RemoteCredential>()
        val shortcuts = LinkedHashMap<String, RemoteShortcut>()
        val autofill = LinkedHashMap<String, RemoteAutofill>()
        val devices = LinkedHashMap<String, RemoteDevice>()
        var finalCursor = 0L
        var finalNextCursors: PerCategoryCursors? = null

        var page = 0
        while (page < maxPages) {
            val minSince = minOf(cur.bookmarks, cur.tabs, cur.credentials, cur.shortcuts, cur.autofill)
            val query = buildString {
                append("since=").append(minSince)
                append("&since_bookmarks=").append(cur.bookmarks)
                append("&since_tabs=").append(cur.tabs)
                append("&since_credentials=").append(cur.credentials)
                append("&since_shortcuts=").append(cur.shortcuts)
                append("&since_autofill=").append(cur.autofill)
                append("&limit=").append(limit.coerceIn(1, 1000))
            }
            val json = request("$BASE_URL/v1/sync/pull?$query", "GET", token, null)
            val pulled = parseSyncPulledJson(json)
            pulled.bookmarks.forEach { bookmarks[it.id] = it }
            pulled.tabs.forEach { tabs[it.id] = it }
            pulled.credentials.forEach { credentials[it.id] = it }
            pulled.shortcuts.forEach { shortcuts[it.id] = it }
            pulled.autofill.forEach { autofill[it.id] = it }
            pulled.devices.forEach { devices[it.id] = it }
            finalCursor = pulled.cursor
            val next = pulled.nextCursors
            if (next != null) {
                // Guard against non-advancing pagination loops if every row shares one millisecond.
                val advanced = next.bookmarks > cur.bookmarks ||
                    next.tabs > cur.tabs ||
                    next.credentials > cur.credentials ||
                    next.shortcuts > cur.shortcuts ||
                    next.autofill > cur.autofill
                finalNextCursors = next
                if (!pulled.hasMore || !advanced) break
                cur = next
            } else {
                break
            }
            page++
        }
        Pulled(
            bookmarks = bookmarks.values.toList(),
            tabs = tabs.values.toList(),
            credentials = credentials.values.toList(),
            shortcuts = shortcuts.values.toList(),
            autofill = autofill.values.toList(),
            devices = devices.values.toList(),
            cursor = finalCursor,
            hasMore = false,
            nextCursors = finalNextCursors
        )
    }

    /** Uploads an encrypted snapshot for `kind` (`shortcuts` or `settings`) to `/v1/backup/<kind>`. */
    fun putBackup(
        token: String,
        kind: String,
        encryptedPayload: String,
        version: Int = 1
    ): Result<Long> = putBackupWithMeta(token, kind, encryptedPayload, version, null).map { it.updatedAt }

    fun putBackupWithMeta(
        token: String,
        kind: String,
        encryptedPayload: String,
        version: Int = 1,
        expectedUpdatedAt: Long? = null
    ): Result<PutBackupResult> = runCatching {
        val body = JSONObject().apply {
            put("data", encryptedPayload)
            put("version", version)
            if (expectedUpdatedAt != null) put("expectedUpdatedAt", expectedUpdatedAt)
        }
        val (code, text) = rawRequest("$BASE_URL/v1/backup/$kind", "PUT", token, body.toString())
        if (code == 409) {
            val currentAt = runCatching { JSONObject(text).optLong("currentUpdatedAt", 0L) }.getOrDefault(0L)
            return@runCatching PutBackupResult(updatedAt = currentAt, conflict = true, currentUpdatedAt = currentAt)
        }
        if (code !in 200..299) throw parseErrorPayload(code, text, "Backup API")
        val json = JSONObject(text)
        PutBackupResult(updatedAt = json.optLong("at", System.currentTimeMillis()), conflict = false)
    }

    /** Downloads an encrypted snapshot for `kind`. Returns `null` when none exists yet (404). */
    fun getBackup(token: String, kind: String): Result<RemoteBackup?> = runCatching {
        val (code, text) = rawRequest("$BASE_URL/v1/backup/$kind", "GET", token, null)
        if (code == 404) return@runCatching null
        if (code !in 200..299) throw parseErrorPayload(code, text, "Backup API")
        val json = JSONObject(text)
        RemoteBackup(
            kind = json.optString("kind", kind),
            version = json.optInt("version", 1),
            updatedAt = json.optLong("updated_at", 0L),
            data = json.optString("data")
        )
    }

    private fun request(url: String, method: String, token: String, body: String?): JSONObject {
        val (code, text) = rawRequest(url, method, token, body)
        if (code !in 200..299) throw parseErrorPayload(code, text, "Sync API")
        return JSONObject(text)
    }

    private fun rawRequest(
        url: String,
        method: String,
        token: String,
        body: String?
    ): Pair<Int, String> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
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
            return code to text
        } finally {
            connection.disconnect()
        }
    }
}
