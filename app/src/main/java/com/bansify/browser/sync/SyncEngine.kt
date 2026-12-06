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
 * Two-way sync for the three things the product allows to leave the device:
 * bookmarks, open tabs, and already-encrypted credentials.
 *
 * History is never read here. Conflict handling is last-write-wins on the server clock:
 * we push the full local state, then apply anything the server has that we do not.
 */
class SyncEngine(
    private val context: Context,
    private val repository: BrowserRepository
) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val CURSOR = longPreferencesKey("cursor")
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

    companion object {
        /**
         * Pure bookmark merge logic:
         * - Deduplicates remote records by URL using last-write-wins ordering.
         * - Never duplicates a bookmark that already exists locally.
         * - Never resurrects a bookmark that was deleted locally ([locallyDeletedUrls]) or
         *   whose latest remote tombstone has `deleted = true`.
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

            return BookmarkMergePlan(
                toInsert = toInsert,
                idsToDeleteLocally = idsToDeleteLocally
            )
        }

        /**
         * Pure credential merge logic:
         * - Deduplicates remote credentials by `(origin, username)` using last-write-wins.
         * - Skips tombstones (`deleted = true`) and credentials already stored locally.
         */
        fun planCredentialMerge(
            localCredentials: List<CredentialEntity>,
            pulledCredentials: List<SyncApi.RemoteCredential>,
            locallyDeletedKeys: Set<Pair<String, String>> = emptySet()
        ): List<SyncApi.RemoteCredential> {
            val latestByKey = LinkedHashMap<Pair<String, String>, SyncApi.RemoteCredential>()
            for (remote in pulledCredentials) {
                val origin = remote.origin.trim()
                val username = remote.username.trim()
                if (origin.isNotEmpty() && remote.passwordCipher.isNotBlank()) {
                    latestByKey[origin to username] = remote.copy(origin = origin, username = username)
                }
            }
            val existingKeys = localCredentials.map { it.origin.trim() to it.username.trim() }.toSet()
            return latestByKey.values.filter { remote ->
                val key = remote.origin to remote.username
                !remote.deleted && key !in existingKeys && key !in locallyDeletedKeys
            }
        }
    }

    suspend fun sync(token: String, deviceName: String): kotlin.Result<Summary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val deviceId = deviceId()
                val since = context.syncDataStore.data.first()[Keys.CURSOR] ?: 0L

                val bookmarks = repository.bookmarks.first()
                val tabs = repository.loadSavedTabs()
                val credentials = repository.credentials.first()

                val pushed = SyncApi.push(
                    token = token,
                    deviceId = deviceId,
                    deviceName = deviceName,
                    bookmarks = bookmarks,
                    tabs = tabs,
                    credentials = credentials
                ).getOrThrow()

                val pulled = SyncApi.pull(token, since).getOrThrow()

                val bookmarkPlan = planBookmarkMerge(
                    localBookmarks = bookmarks,
                    pulledBookmarks = pulled.bookmarks
                )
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

                val credentialsToInsert = planCredentialMerge(
                    localCredentials = credentials,
                    pulledCredentials = pulled.credentials
                )
                credentialsToInsert.forEach { remote ->
                    repository.insertCredential(
                        CredentialEntity(
                            origin = remote.origin,
                            username = remote.username,
                            passwordCipher = remote.passwordCipher,
                            iv = remote.iv
                        )
                    )
                }

                context.syncDataStore.edit { prefs -> prefs[Keys.CURSOR] = pulled.cursor }
                Summary(
                    pushed = pushed,
                    newBookmarks = bookmarkPlan.toInsert.size,
                    newCredentials = credentialsToInsert.size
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
