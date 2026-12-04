package com.bansify.browser.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

                var newBookmarks = 0
                val knownUrls = bookmarks.map { it.url }.toSet()
                pulled.bookmarks
                    .filter { !it.deleted && it.url.isNotBlank() && it.url !in knownUrls }
                    .forEach { remote ->
                        repository.addBookmark(
                            title = remote.title.ifBlank { remote.url },
                            url = remote.url,
                            folder = remote.folder.ifBlank { "Mobile bookmarks" }
                        )
                        newBookmarks++
                    }

                var newCredentials = 0
                pulled.credentials
                    .filter { !it.deleted && it.origin.isNotBlank() && it.passwordCipher.isNotBlank() }
                    .forEach { remote ->
                        val existing = repository.getCredentialsForOrigin(remote.origin)
                        if (existing.none { it.username == remote.username }) {
                            repository.insertCredential(
                                CredentialEntity(
                                    origin = remote.origin,
                                    username = remote.username,
                                    passwordCipher = remote.passwordCipher,
                                    iv = remote.iv
                                )
                            )
                            newCredentials++
                        }
                    }

                context.syncDataStore.edit { prefs -> prefs[Keys.CURSOR] = pulled.cursor }
                Summary(pushed = pushed, newBookmarks = newBookmarks, newCredentials = newCredentials)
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
