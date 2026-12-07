package com.bansify.browser.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.CredentialEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID

private val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "browser_sync_store"
)

/**
 * Two-way sync for the things the product allows to leave the device:
 * bookmarks, open tabs, and already-encrypted credentials — gated by the
 * user's per-category toggles ([SyncOptions]).
 *
 * History is never read here. Conflict handling is last-write-wins on the server clock:
 * we push the full local state (plus local deletion tombstones), then apply anything
 * the server has that we do not.
 */
class SyncEngine(
    private val context: Context,
    private val repository: BrowserRepository
) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val CURSOR = longPreferencesKey("cursor")
        val DELETED_BOOKMARK_URLS = stringPreferencesKey("deleted_bookmark_urls")
        val DELETED_CREDENTIAL_KEYS = stringPreferencesKey("deleted_credential_keys")
    }

    /** Which categories this run is allowed to push/pull. History is never a category. */
    data class SyncOptions(
        val bookmarks: Boolean = true,
        val openTabs: Boolean = true,
        val passwords: Boolean = true
    ) {
        val anyEnabled: Boolean get() = bookmarks || openTabs || passwords
    }

    data class Summary(
        val pushed: Int,
        val newBookmarks: Int,
        val newCredentials: Int
    )

    data class BookmarkMergePlan(
        val toInsert: List<SyncApi.RemoteBookmark>,
        val idsToDeleteLocally: List<Long>
    )

    data class CredentialMergePlan(
        val toInsert: List<SyncApi.RemoteCredential>,
        val idsToDeleteLocally: List<Long>
    )

    companion object {
        /**
         * Pure bookmark merge logic:
         * - Deduplicates remote records by URL using last-write-wins ordering.
         * - Never duplicates a bookmark that already exists locally.
         * - Never resurrects a bookmark that was deleted locally ([locallyDeletedUrls]) or
         *   whose latest remote record has `deleted = true`.
         * - Marks existing local bookmarks for deletion if the latest remote record is a tombstone.
         */
        fun planBookmarkMerge(
            localBookmarks: List<BookmarkEntity>,
            pulledBookmarks: List<SyncApi.RemoteBookmark>,
            locallyDeletedUrls: Set<String> = emptySet()
        ): BookmarkMergePlan {
            val latestByUrl = LinkedHashMap<String, SyncApi.RemoteBookmark>()
            for (remote in pulledBookmarks) {
                val cleanUrl = remote.url.trim()
                if (cleanUrl.isNotEmpty()) {
                    latestByUrl[cleanUrl] = remote.copy(url = cleanUrl)
                }
            }

            val localByUrl = localBookmarks.associateBy { it.url.trim() }
            val toInsert = mutableListOf<SyncApi.RemoteBookmark>()
            val idsToDeleteLocally = mutableListOf<Long>()

            for ((url, remote) in latestByUrl) {
                if (remote.deleted || url in locallyDeletedUrls) {
                    localByUrl[url]?.let { existing ->
                        idsToDeleteLocally.add(existing.id)
                    }
                } else if (url !in localByUrl) {
                    toInsert.add(remote)
                }
            }

            // Local deletions not yet represented by a remote tombstone still win over
            // any stale local row (defensive: row was re-inserted by another path).
            for (url in locallyDeletedUrls) {
                localByUrl[url]?.let { existing ->
                    if (existing.id !in idsToDeleteLocally) idsToDeleteLocally.add(existing.id)
                }
            }

            return BookmarkMergePlan(
                toInsert = toInsert,
                idsToDeleteLocally = idsToDeleteLocally
            )
        }

        /**
         * Pure credential merge logic:
         * - Deduplicates remote credentials by `(origin, username)` using last-write-wins.
         * - Skips credentials already stored locally.
         * - Remote tombstones (`deleted = true`) delete the matching local row.
         * - Local deletion keys ([locallyDeletedKeys]) are never re-inserted.
         */
        fun planCredentialMerge(
            localCredentials: List<CredentialEntity>,
            pulledCredentials: List<SyncApi.RemoteCredential>,
            locallyDeletedKeys: Set<Pair<String, String>> = emptySet()
        ): CredentialMergePlan {
            val latestByKey = LinkedHashMap<Pair<String, String>, SyncApi.RemoteCredential>()
            for (remote in pulledCredentials) {
                val origin = remote.origin.trim()
                val username = remote.username.trim()
                if (origin.isNotEmpty() && (remote.passwordCipher.isNotBlank() || remote.deleted)) {
                    latestByKey[origin to username] = remote.copy(origin = origin, username = username)
                }
            }
            val localByKey = localCredentials.associateBy { it.origin.trim() to it.username.trim() }
            val toInsert = mutableListOf<SyncApi.RemoteCredential>()
            val idsToDeleteLocally = mutableListOf<Long>()

            for ((key, remote) in latestByKey) {
                val local = localByKey[key]
                when {
                    remote.deleted || key in locallyDeletedKeys -> {
                        local?.let { idsToDeleteLocally.add(it.id) }
                    }
                    local == null && remote.passwordCipher.isNotBlank() -> {
                        toInsert.add(remote)
                    }
                }
            }
            return CredentialMergePlan(toInsert = toInsert, idsToDeleteLocally = idsToDeleteLocally)
        }

        internal fun encodeSet(values: Set<String>): String = values.joinToString("\n")

        internal fun decodeSet(raw: String?): Set<String> =
            raw.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        internal fun encodeCredentialKeys(keys: Set<Pair<String, String>>): String =
            keys.joinToString("\n") { (o, u) -> "$o\t$u" }

        internal fun decodeCredentialKeys(raw: String?): Set<Pair<String, String>> =
            raw.orEmpty().split('\n').mapNotNull { line ->
                val idx = line.indexOf('\t')
                if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
            }.toSet()
    }

    /** Record a local bookmark deletion so the next push can send a tombstone. */
    suspend fun recordBookmarkDeleted(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[Keys.DELETED_BOOKMARK_URLS])
            prefs[Keys.DELETED_BOOKMARK_URLS] = encodeSet(current + clean)
        }
    }

    /** Record a local credential deletion so the next push can send a tombstone. */
    suspend fun recordCredentialDeleted(origin: String, username: String) {
        val o = origin.trim()
        val u = username.trim()
        if (o.isEmpty()) return
        context.syncDataStore.edit { prefs ->
            val current = decodeCredentialKeys(prefs[Keys.DELETED_CREDENTIAL_KEYS])
            prefs[Keys.DELETED_CREDENTIAL_KEYS] = encodeCredentialKeys(current + (o to u))
        }
    }

    /**
     * Cancels a pending tombstone when the same bookmark is re-added before the next
     * sync — otherwise the re-added row would be deleted again as a "deleted" URL.
     */
    suspend fun clearPendingBookmarkDeletion(url: String) {
        val target = url.trim()
        if (target.isEmpty()) return
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[Keys.DELETED_BOOKMARK_URLS])
            if (target !in current) return@edit
            val remaining = current - target
            if (remaining.isEmpty()) prefs.remove(Keys.DELETED_BOOKMARK_URLS)
            else prefs[Keys.DELETED_BOOKMARK_URLS] = encodeSet(remaining)
        }
    }

    /** Same as [clearPendingBookmarkDeletion] for a credential (origin, username) key. */
    suspend fun clearPendingCredentialDeletion(origin: String, username: String) {
        val key = origin.trim() to username.trim()
        if (key.first.isEmpty()) return
        context.syncDataStore.edit { prefs ->
            val current = decodeCredentialKeys(prefs[Keys.DELETED_CREDENTIAL_KEYS])
            if (key !in current) return@edit
            val remaining = current - key
            if (remaining.isEmpty()) prefs.remove(Keys.DELETED_CREDENTIAL_KEYS)
            else prefs[Keys.DELETED_CREDENTIAL_KEYS] = encodeCredentialKeys(remaining)
        }
    }

    suspend fun sync(
        token: String,
        deviceName: String,
        options: SyncOptions = SyncOptions()
    ): kotlin.Result<Summary> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(options.anyEnabled) { "No sync category enabled" }
                val deviceId = deviceId()
                val prefsSnapshot = context.syncDataStore.data.first()
                val since = prefsSnapshot[Keys.CURSOR] ?: 0L
                val pendingDeletedBookmarks = decodeSet(prefsSnapshot[Keys.DELETED_BOOKMARK_URLS])
                val pendingDeletedCredentials = decodeCredentialKeys(prefsSnapshot[Keys.DELETED_CREDENTIAL_KEYS])

                val bookmarks = if (options.bookmarks) repository.bookmarks.first() else emptyList()
                val tabs = if (options.openTabs) repository.loadSavedTabs() else emptyList()
                val credentials = if (options.passwords) repository.credentials.first() else emptyList()

                val pushBookmarks: List<SyncApi.PushBookmark> = buildList {
                    if (options.bookmarks) {
                        addAll(SyncApi.pushBookmarksFromLocal(bookmarks))
                        pendingDeletedBookmarks.forEach { url ->
                            add(
                                SyncApi.PushBookmark(
                                    id = SyncApi.bookmarkTombstoneId(url),
                                    url = url,
                                    title = "",
                                    folder = "",
                                    deleted = true
                                )
                            )
                        }
                    }
                }

                val pushCredentials: List<SyncApi.PushCredential> = buildList {
                    if (options.passwords) {
                        addAll(SyncApi.pushCredentialsFromLocal(credentials))
                        pendingDeletedCredentials.forEach { (origin, username) ->
                            add(
                                SyncApi.PushCredential(
                                    id = SyncApi.credentialTombstoneId(origin, username),
                                    origin = origin,
                                    username = username,
                                    passwordCipher = "",
                                    iv = "",
                                    deleted = true
                                )
                            )
                        }
                    }
                }

                val pushed = SyncApi.push(
                    token = token,
                    deviceId = deviceId,
                    deviceName = deviceName,
                    bookmarks = pushBookmarks,
                    tabs = tabs,
                    credentials = pushCredentials
                ).getOrThrow()

                val pulled = SyncApi.pull(token, since).getOrThrow()

                val bookmarkPlan = if (options.bookmarks) {
                    planBookmarkMerge(
                        localBookmarks = bookmarks,
                        pulledBookmarks = pulled.bookmarks,
                        locallyDeletedUrls = pendingDeletedBookmarks
                    )
                } else BookmarkMergePlan(emptyList(), emptyList())

                bookmarkPlan.idsToDeleteLocally.forEach { id ->
                    repository.deleteBookmark(id)
                }
                bookmarkPlan.toInsert.forEach { remote ->
                    repository.addBookmark(
                        title = remote.title.ifBlank { remote.url },
                        url = remote.url,
                        folder = remote.folder.ifBlank { "Mobile bookmarks" }
                    )
                }

                val credentialPlan = if (options.passwords) {
                    planCredentialMerge(
                        localCredentials = credentials,
                        pulledCredentials = pulled.credentials,
                        locallyDeletedKeys = pendingDeletedCredentials
                    )
                } else CredentialMergePlan(emptyList(), emptyList())

                credentialPlan.idsToDeleteLocally.forEach { id ->
                    repository.deleteCredential(id)
                }
                credentialPlan.toInsert.forEach { remote ->
                    repository.insertCredential(
                        CredentialEntity(
                            origin = remote.origin,
                            username = remote.username,
                            passwordCipher = remote.passwordCipher,
                            iv = remote.iv
                        )
                    )
                }

                context.syncDataStore.edit { prefs ->
                    prefs[Keys.CURSOR] = pulled.cursor
                    // Acknowledge only the tombstones this run actually sent; deletions
                    // recorded while the push was in flight must survive for the next sync.
                    if (options.bookmarks) {
                        val remaining = decodeSet(prefs[Keys.DELETED_BOOKMARK_URLS]) - pendingDeletedBookmarks
                        if (remaining.isEmpty()) {
                            prefs.remove(Keys.DELETED_BOOKMARK_URLS)
                        } else {
                            prefs[Keys.DELETED_BOOKMARK_URLS] = encodeSet(remaining)
                        }
                    }
                    if (options.passwords) {
                        val remaining = decodeCredentialKeys(prefs[Keys.DELETED_CREDENTIAL_KEYS]) - pendingDeletedCredentials
                        if (remaining.isEmpty()) {
                            prefs.remove(Keys.DELETED_CREDENTIAL_KEYS)
                        } else {
                            prefs[Keys.DELETED_CREDENTIAL_KEYS] = encodeCredentialKeys(remaining)
                        }
                    }
                }
                Summary(
                    pushed = pushed,
                    newBookmarks = bookmarkPlan.toInsert.size,
                    newCredentials = credentialPlan.toInsert.size
                )
            }
        }

    private suspend fun deviceId(): String {
        val existing = context.syncDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        context.syncDataStore.edit { prefs -> prefs[Keys.DEVICE_ID] = created }
        return created
    }
}
