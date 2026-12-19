package com.bansify.browser.sync

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "browser_sync_store"
)

data class SyncedRemoteTab(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val url: String,
    val title: String,
    val updatedAt: Long
)

/**
 * Two-way sync for bookmarks, open tabs, end-to-end encrypted credentials, shortcuts, and
 * settings — gated by the user's per-category toggles ([SyncOptions]) and isolated per browser profile.
 *
 * History is never read or sent here, by design.
 */
class SyncEngine(
    private val context: Context,
    private val repository: BrowserRepository
) {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val LEGACY_CURSOR = longPreferencesKey("cursor")
        val LEGACY_DELETED_BOOKMARK_URLS = stringPreferencesKey("deleted_bookmark_urls")
        val LEGACY_DELETED_CREDENTIAL_KEYS = stringPreferencesKey("deleted_credential_keys")
        val LEGACY_REMOTE_TABS_JSON = stringPreferencesKey("remote_tabs_json")

        private fun normalizeScope(raw: String): String {
            val clean = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
            return clean.ifBlank { "default" }
        }

        fun scopeId(profileId: String, accountId: String): String {
            val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
            val cleanAccount = accountId.trim().ifBlank { "default" }
            return "${cleanProfile}__${cleanAccount}"
        }

        fun isDefaultProfile(profileId: String): Boolean {
            val clean = profileId.trim()
            return clean.isBlank() || clean == BrowserProfileStore.DEFAULT_PROFILE_ID
        }

        fun remoteTabsKey(profileId: String): Preferences.Key<String> {
            val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
            return stringPreferencesKey("remote_tabs_json_${normalizeScope(cleanProfile)}")
        }

        fun bookmarksCursorKey(scope: String) =
            longPreferencesKey("cursor_bookmarks_${normalizeScope(scope)}")

        fun tabsCursorKey(scope: String) =
            longPreferencesKey("cursor_tabs_${normalizeScope(scope)}")

        fun credentialsCursorKey(scope: String) =
            longPreferencesKey("cursor_credentials_${normalizeScope(scope)}")

        fun settingsBackupAtKey(scope: String) =
            longPreferencesKey("backup_settings_at_${normalizeScope(scope)}")

        fun deletedBookmarkUrlsKey(scope: String) =
            stringPreferencesKey("deleted_bookmark_urls_${normalizeScope(scope)}")

        fun deletedCredentialKeysKey(scope: String) =
            stringPreferencesKey("deleted_credential_keys_${normalizeScope(scope)}")

        fun deletedShortcutUrlsKey(scope: String) =
            stringPreferencesKey("deleted_shortcut_urls_${normalizeScope(scope)}")

        fun syncedTabIdsKey(scope: String) =
            stringPreferencesKey("synced_tab_ids_${normalizeScope(scope)}")

        fun syncedShortcutUrlsKey(scope: String) =
            stringPreferencesKey("synced_shortcut_urls_${normalizeScope(scope)}")

        fun passphraseChangedAtKey(scope: String) =
            longPreferencesKey("passphrase_changed_at_${normalizeScope(scope)}")
    }

    /** Reactive list of open tabs synced from other devices for a specific browser [profileId]. */
    fun remoteTabsForProfile(profileId: String): Flow<List<SyncedRemoteTab>> = context.syncDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            val scoped = prefs[Keys.remoteTabsKey(profileId)]
            val raw = if (!scoped.isNullOrBlank()) {
                scoped
            } else if (Keys.isDefaultProfile(profileId)) {
                prefs[Keys.LEGACY_REMOTE_TABS_JSON]
            } else {
                null
            }
            decodeRemoteTabs(raw)
        }

    /** Reactive list of open tabs synced for the active browser profile. */
    val remoteTabs: Flow<List<SyncedRemoteTab>> = remoteTabsForProfile(BrowserProfileStore.DEFAULT_PROFILE_ID)

    /** Which categories this run is allowed to push/pull. History is never a category. */
    data class SyncOptions(
        val bookmarks: Boolean = true,
        val openTabs: Boolean = true,
        val passwords: Boolean = true,
        val shortcuts: Boolean = true,
        val settings: Boolean = true
    ) {
        val anyEnabled: Boolean get() = bookmarks || openTabs || passwords || shortcuts || settings
    }

    data class Summary(
        val pushed: Int,
        val newBookmarks: Int,
        val newCredentials: Int,
        val remoteTabsCount: Int = 0,
        val newShortcuts: Int = 0,
        val undecryptableCredentials: Int = 0,
        val backupDecryptionError: Boolean = false,
        val settingsUpdated: Boolean = false,
        val bookmarksSynced: Boolean = false,
        val tabsSynced: Boolean = false,
        val shortcutsSynced: Boolean = false,
        val settingsSynced: Boolean = false,
        val passwordsSynced: Boolean = false
    )

    data class BookmarkMergePlan(
        val toInsert: List<SyncApi.RemoteBookmark>,
        val idsToDeleteLocally: List<Long>,
        val toUpdate: List<Pair<BookmarkEntity, SyncApi.RemoteBookmark>> = emptyList()
    )

    data class CredentialMergePlan(
        val toInsert: List<SyncApi.RemoteCredential>,
        val idsToDeleteLocally: List<Long>,
        val toUpdate: List<Pair<CredentialEntity, SyncApi.RemoteCredential>> = emptyList()
    )

    data class ShortcutPayloadItem(
        val title: String,
        val url: String,
        val colorHex: Long
    )

    data class DecodedShortcutBackup(
        val items: List<ShortcutPayloadItem>,
        val tombstones: Map<String, Long>,
        val isLegacyFormat: Boolean
    )

    data class ShortcutMergePlan(
        val toInsert: List<ShortcutPayloadItem>,
        val idsToDeleteLocally: List<Long>,
        val nextRemoteItems: List<ShortcutPayloadItem>,
        val nextTombstones: Map<String, Long>,
        val nextSyncedUrls: Set<String>,
        val shouldPush: Boolean
    )

    companion object {
        private const val SHORTCUT_TOMBSTONE_TTL_MS = 30L * 24L * 60L * 60L * 1000L

        internal fun canonicalBookmarkUrl(raw: String): String =
            UrlUtils.normalizeBookmarkUrl(raw).ifBlank { raw.trim() }

        internal fun canonicalShortcutUrl(raw: String): String =
            raw.trim().lowercase().trimEnd('/')

        internal fun decodeShortcutBackup(raw: String): DecodedShortcutBackup {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return DecodedShortcutBackup(emptyList(), emptyMap(), isLegacyFormat = true)
            }
            return runCatching {
                if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    val items = parseShortcutJsonArray(arr)
                    DecodedShortcutBackup(items = items, tombstones = emptyMap(), isLegacyFormat = true)
                } else {
                    val root = JSONObject(trimmed)
                    val items = root.optJSONArray("items")?.let(::parseShortcutJsonArray).orEmpty()
                    val tombstones = LinkedHashMap<String, Long>()
                    val tombArr = root.optJSONArray("tombstones")
                    if (tombArr != null) {
                        for (i in 0 until tombArr.length()) {
                            val obj = tombArr.optJSONObject(i) ?: continue
                            val norm = canonicalShortcutUrl(obj.optString("url"))
                            val deletedAt = obj.optLong("deletedAt", 0L)
                            if (norm.isNotBlank() && deletedAt > 0L) {
                                val prev = tombstones[norm] ?: 0L
                                if (deletedAt > prev) tombstones[norm] = deletedAt
                            }
                        }
                    }
                    DecodedShortcutBackup(items = items, tombstones = tombstones, isLegacyFormat = false)
                }
            }.getOrDefault(DecodedShortcutBackup(emptyList(), emptyMap(), isLegacyFormat = true))
        }

        private fun parseShortcutJsonArray(arr: JSONArray): List<ShortcutPayloadItem> = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isBlank()) continue
                val title = obj.optString("title").trim().ifBlank { url }
                val color = obj.optLong("colorHex", 0xFF4285F4L)
                add(ShortcutPayloadItem(title = title, url = url, colorHex = color))
            }
        }

        internal fun encodeShortcutBackupV2(
            items: List<ShortcutPayloadItem>,
            tombstones: Map<String, Long>
        ): String {
            val root = JSONObject()
            root.put("v", 2)
            val itemsArr = JSONArray()
            items.forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("url", item.url)
                        put("colorHex", item.colorHex)
                    }
                )
            }
            root.put("items", itemsArr)
            val tombArr = JSONArray()
            tombstones.entries.sortedBy { it.key }.forEach { (url, deletedAt) ->
                tombArr.put(
                    JSONObject().apply {
                        put("url", url)
                        put("deletedAt", deletedAt)
                    }
                )
            }
            root.put("tombstones", tombArr)
            return root.toString()
        }

        internal fun planShortcutMerge(
            localShortcuts: List<ShortcutEntity>,
            remoteBackup: DecodedShortcutBackup?,
            prevSyncedUrls: Set<String>,
            locallyDeletedUrls: Set<String>,
            nowMs: Long = System.currentTimeMillis()
        ): ShortcutMergePlan {
            val normalizedLocalDeletes = locallyDeletedUrls
                .map(::canonicalShortcutUrl)
                .filter { it.isNotBlank() }
                .toSet()

            val cutoff = nowMs - SHORTCUT_TOMBSTONE_TTL_MS
            val mergedTombstones = LinkedHashMap<String, Long>()
            remoteBackup?.tombstones?.forEach { (url, ts) ->
                val norm = canonicalShortcutUrl(url)
                if (norm.isNotBlank() && ts >= cutoff) {
                    mergedTombstones[norm] = ts
                }
            }

            val remoteItemsByNorm = LinkedHashMap<String, ShortcutPayloadItem>()
            remoteBackup?.items?.forEach { item ->
                val norm = canonicalShortcutUrl(item.url)
                if (norm.isNotBlank() && norm !in remoteItemsByNorm) {
                    remoteItemsByNorm[norm] = item
                }
            }

            val localGroups = LinkedHashMap<String, MutableList<ShortcutEntity>>()
            localShortcuts.forEach { s ->
                val norm = canonicalShortcutUrl(s.url)
                if (norm.isNotBlank()) {
                    localGroups.getOrPut(norm) { mutableListOf() }.add(s)
                }
            }

            // If user newly added/re-created a shortcut since the last completed sync on this device,
            // it overrides an older tombstone instead of being silently wiped on next sync.
            val hasSyncedBefore = prevSyncedUrls.isNotEmpty() || remoteBackup != null
            if (prevSyncedUrls.isNotEmpty()) {
                localGroups.keys.forEach { norm ->
                    if (norm !in prevSyncedUrls && norm !in normalizedLocalDeletes) {
                        mergedTombstones.remove(norm)
                    }
                }
            }

            normalizedLocalDeletes.forEach { norm ->
                mergedTombstones[norm] = nowMs
            }

            val idsToDeleteLocally = mutableListOf<Long>()
            val survivingLocals = LinkedHashMap<String, ShortcutPayloadItem>()

            localGroups.forEach { (norm, rows) ->
                val deletedHere = norm in normalizedLocalDeletes
                val tombstonedRemotely = norm in mergedTombstones
                val deletedByLegacyRemote = hasSyncedBefore &&
                    norm in prevSyncedUrls &&
                    remoteBackup != null &&
                    norm !in remoteItemsByNorm
                if (deletedHere || tombstonedRemotely || deletedByLegacyRemote) {
                    rows.forEach { idsToDeleteLocally.add(it.id) }
                    if (deletedHere || deletedByLegacyRemote) {
                        mergedTombstones.putIfAbsent(norm, nowMs)
                    }
                } else {
                    val primary = rows.first()
                    survivingLocals[norm] = ShortcutPayloadItem(
                        title = primary.title,
                        url = primary.url,
                        colorHex = primary.accentColor
                    )
                    rows.drop(1).forEach { dup -> idsToDeleteLocally.add(dup.id) }
                }
            }

            val toInsert = mutableListOf<ShortcutPayloadItem>()
            remoteItemsByNorm.forEach { (norm, remoteItem) ->
                if (norm !in survivingLocals && norm !in mergedTombstones) {
                    toInsert.add(remoteItem)
                    survivingLocals[norm] = remoteItem
                }
            }

            val nextRemoteItems = survivingLocals.values.toList()
            val nextSyncedUrls = survivingLocals.keys.toSet()
            val shouldPush = remoteBackup == null ||
                remoteBackup.isLegacyFormat ||
                nextRemoteItems != remoteBackup.items ||
                mergedTombstones != remoteBackup.tombstones

            return ShortcutMergePlan(
                toInsert = toInsert,
                idsToDeleteLocally = idsToDeleteLocally,
                nextRemoteItems = nextRemoteItems,
                nextTombstones = mergedTombstones,
                nextSyncedUrls = nextSyncedUrls,
                shouldPush = shouldPush
            )
        }

        internal fun jsonObjectsEqual(a: JSONObject, b: JSONObject): Boolean {
            if (a.length() != b.length()) return false
            val keys = a.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!b.has(key)) return false
                if (a.opt(key)?.toString() != b.opt(key)?.toString()) return false
            }
            return true
        }

        fun planBookmarkMerge(
            localBookmarks: List<BookmarkEntity>,
            pulledBookmarks: List<SyncApi.RemoteBookmark>,
            locallyDeletedUrls: Set<String> = emptySet()
        ): BookmarkMergePlan {
            val normalizedDeleted = locallyDeletedUrls
                .map { canonicalBookmarkUrl(it) }
                .filter { it.isNotEmpty() }
                .toSet()

            val latestByUrl = LinkedHashMap<String, SyncApi.RemoteBookmark>()
            for (remote in pulledBookmarks) {
                val cleanUrl = canonicalBookmarkUrl(remote.url)
                if (cleanUrl.isNotEmpty()) {
                    latestByUrl[cleanUrl] = remote.copy(url = cleanUrl)
                }
            }

            val localByUrl = LinkedHashMap<String, List<BookmarkEntity>>()
            for (bm in localBookmarks) {
                val key = canonicalBookmarkUrl(bm.url)
                if (key.isNotEmpty()) {
                    localByUrl[key] = localByUrl[key].orEmpty() + bm
                }
            }

            val toInsert = mutableListOf<SyncApi.RemoteBookmark>()
            val toUpdate = mutableListOf<Pair<BookmarkEntity, SyncApi.RemoteBookmark>>()
            val idsToDeleteLocally = mutableListOf<Long>()

            for ((url, remote) in latestByUrl) {
                val matches = localByUrl[url].orEmpty()
                val existing = matches.firstOrNull()
                if (remote.deleted || url in normalizedDeleted) {
                    matches.forEach { if (it.id !in idsToDeleteLocally) idsToDeleteLocally.add(it.id) }
                } else if (existing == null) {
                    toInsert.add(remote)
                } else {
                    val nextTitle = remote.title.ifBlank { existing.title }
                    val nextFolder = remote.folder.ifBlank { existing.folder }
                    val changed = nextTitle != existing.title || nextFolder != existing.folder || existing.url != url
                    val remoteNotOlder = remote.updatedAt == 0L || remote.updatedAt >= existing.createdAt
                    if (changed && remoteNotOlder) {
                        toUpdate.add(existing to remote)
                    }
                    matches.drop(1).forEach { dup ->
                        if (dup.id !in idsToDeleteLocally) idsToDeleteLocally.add(dup.id)
                    }
                }
            }

            for (url in normalizedDeleted) {
                localByUrl[url].orEmpty().forEach { existing ->
                    if (existing.id !in idsToDeleteLocally) idsToDeleteLocally.add(existing.id)
                }
            }

            return BookmarkMergePlan(
                toInsert = toInsert,
                idsToDeleteLocally = idsToDeleteLocally,
                toUpdate = toUpdate
            )
        }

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
            val toUpdate = mutableListOf<Pair<CredentialEntity, SyncApi.RemoteCredential>>()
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
                    local != null && remote.passwordCipher.isNotBlank() -> {
                        val remoteNewer = remote.updatedAt > local.createdAt ||
                            (remote.updatedAt == 0L && remote.passwordCipher != local.passwordCipher)
                        if (remoteNewer) {
                            toUpdate.add(local to remote)
                        }
                    }
                }
            }
            return CredentialMergePlan(
                toInsert = toInsert,
                idsToDeleteLocally = idsToDeleteLocally,
                toUpdate = toUpdate
            )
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

        internal fun encodeRemoteTabs(tabs: List<SyncedRemoteTab>): String {
            val arr = JSONArray()
            tabs.forEach { tab ->
                arr.put(
                    JSONObject().apply {
                        put("id", tab.id)
                        put("deviceId", tab.deviceId)
                        put("deviceName", tab.deviceName)
                        put("url", tab.url)
                        put("title", tab.title)
                        put("updatedAt", tab.updatedAt)
                    }
                )
            }
            return arr.toString()
        }

        internal fun decodeRemoteTabs(raw: String?): List<SyncedRemoteTab> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val url = o.optString("url").trim()
                        if (url.isBlank()) continue
                        add(
                            SyncedRemoteTab(
                                id = o.optString("id"),
                                deviceId = o.optString("deviceId"),
                                deviceName = o.optString("deviceName").ifBlank { "Other device" },
                                url = url,
                                title = o.optString("title").ifBlank { url },
                                updatedAt = o.optLong("updatedAt", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun clearRemoteTabs(profileId: String = repository.activeProfileId()) {
        val tabsKey = Keys.remoteTabsKey(profileId)
        context.syncDataStore.edit { prefs ->
            prefs.remove(tabsKey)
            if (Keys.isDefaultProfile(profileId)) {
                prefs.remove(Keys.LEGACY_REMOTE_TABS_JSON)
            }
        }
    }

    suspend fun clearProfileSyncData(profileId: String) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val profilePrefix = "${cleanProfile}__"
        context.syncDataStore.edit { prefs ->
            prefs.remove(Keys.remoteTabsKey(cleanProfile))
            val keysToRemove = prefs.asMap().keys.filter { key ->
                val name = key.name
                name.contains("_$profilePrefix") || name.contains("_${cleanProfile.replace(Regex("[^a-zA-Z0-9._-]"), "_")}__")
            }
            keysToRemove.forEach { prefs.remove(it) }
        }
    }

    /**
     * Resets credential/settings sync cursors and records a timestamp >= server clock skew
     * marker when the Sync Passphrase changes so re-encrypted entries win conflict resolution.
     */
    suspend fun onPassphraseChanged(
        accountId: String,
        profileId: String = repository.activeProfileId()
    ) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val scope = Keys.scopeId(cleanProfile, accountId)
        val legacyAccScope = accountId.trim().ifBlank { "default" }
        val now = System.currentTimeMillis()
        context.syncDataStore.edit { prefs ->
            prefs[Keys.credentialsCursorKey(scope)] = 0L
            prefs[Keys.settingsBackupAtKey(scope)] = 0L
            prefs[Keys.passphraseChangedAtKey(scope)] = now
            if (Keys.isDefaultProfile(cleanProfile)) {
                prefs[Keys.credentialsCursorKey(legacyAccScope)] = 0L
                prefs[Keys.settingsBackupAtKey(legacyAccScope)] = 0L
                prefs[Keys.LEGACY_CURSOR] = 0L
            }
        }
    }

    suspend fun recordBookmarkDeleted(
        url: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val clean = canonicalBookmarkUrl(url)
        if (clean.isEmpty()) return
        val key = Keys.deletedBookmarkUrlsKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[key])
            prefs[key] = encodeSet(current + clean)
        }
    }

    suspend fun recordCredentialDeleted(
        origin: String,
        username: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val o = origin.trim()
        val u = username.trim()
        if (o.isEmpty()) return
        val key = Keys.deletedCredentialKeysKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeCredentialKeys(prefs[key])
            prefs[key] = encodeCredentialKeys(current + (o to u))
        }
    }

    suspend fun clearPendingBookmarkDeletion(
        url: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val target = canonicalBookmarkUrl(url)
        if (target.isEmpty()) return
        val key = Keys.deletedBookmarkUrlsKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[key])
            if (target !in current) return@edit
            val remaining = current - target
            if (remaining.isEmpty()) prefs.remove(key)
            else prefs[key] = encodeSet(remaining)
        }
    }

    suspend fun clearPendingCredentialDeletion(
        origin: String,
        username: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val credKey = origin.trim() to username.trim()
        if (credKey.first.isEmpty()) return
        val key = Keys.deletedCredentialKeysKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeCredentialKeys(prefs[key])
            if (credKey !in current) return@edit
            val remaining = current - credKey
            if (remaining.isEmpty()) prefs.remove(key)
            else prefs[key] = encodeCredentialKeys(remaining)
        }
    }

    suspend fun recordShortcutDeleted(
        url: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val clean = url.trim().lowercase().trimEnd('/')
        if (clean.isEmpty()) return
        val key = Keys.deletedShortcutUrlsKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[key])
            prefs[key] = encodeSet(current + clean)
        }
    }

    suspend fun clearPendingShortcutDeletion(
        url: String,
        accountId: String = "",
        profileId: String = repository.activeProfileId()
    ) {
        val target = url.trim().lowercase().trimEnd('/')
        if (target.isEmpty()) return
        val key = Keys.deletedShortcutUrlsKey(Keys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[key])
            if (target !in current) return@edit
            val remaining = current - target
            if (remaining.isEmpty()) prefs.remove(key)
            else prefs[key] = encodeSet(remaining)
        }
    }

    suspend fun sync(
        token: String,
        deviceName: String,
        options: SyncOptions = SyncOptions(),
        accountId: String = "",
        syncPassphrase: String? = null,
        accountEmail: String = "",
        profileId: String = repository.activeProfileId()
    ): kotlin.Result<Summary> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(options.anyEnabled) { "No sync category enabled" }
                val cleanProfileId = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
                val scope = Keys.scopeId(cleanProfileId, accountId)
                val isDefaultProfile = Keys.isDefaultProfile(cleanProfileId)
                val legacyAccScope = accountId.trim().ifBlank { "default" }
                val deviceId = "${deviceId()}_$cleanProfileId"
                val resolvedDeviceName = deviceName.ifBlank {
                    Build.MODEL?.takeIf { it.isNotBlank() } ?: "Bansify Browser"
                }
                val prefsSnapshot = context.syncDataStore.data.first()

                val bmCursorKey = Keys.bookmarksCursorKey(scope)
                val tabsCursorKey = Keys.tabsCursorKey(scope)
                val credCursorKey = Keys.credentialsCursorKey(scope)
                val settingsBackupAtKey = Keys.settingsBackupAtKey(scope)
                val bmTombstoneKey = Keys.deletedBookmarkUrlsKey(scope)
                val credTombstoneKey = Keys.deletedCredentialKeysKey(scope)
                val shortcutTombstoneKey = Keys.deletedShortcutUrlsKey(scope)
                val syncedTabIdsKey = Keys.syncedTabIdsKey(scope)
                val syncedShortcutUrlsKey = Keys.syncedShortcutUrlsKey(scope)
                val passphraseChangedAtKey = Keys.passphraseChangedAtKey(scope)
                val remoteTabsKey = Keys.remoteTabsKey(cleanProfileId)

                val fallbackCursor = if (isDefaultProfile) (prefsSnapshot[Keys.LEGACY_CURSOR] ?: 0L) else 0L
                val bookmarksCursor = prefsSnapshot[bmCursorKey]
                    ?: (if (isDefaultProfile) prefsSnapshot[Keys.bookmarksCursorKey(legacyAccScope)] else null)
                    ?: fallbackCursor
                val tabsCursor = prefsSnapshot[tabsCursorKey]
                    ?: (if (isDefaultProfile) prefsSnapshot[Keys.tabsCursorKey(legacyAccScope)] else null)
                    ?: fallbackCursor
                val credentialsCursor = prefsSnapshot[credCursorKey]
                    ?: (if (isDefaultProfile) prefsSnapshot[Keys.credentialsCursorKey(legacyAccScope)] else null)
                    ?: fallbackCursor
                val passphraseChangedAt = prefsSnapshot[passphraseChangedAtKey] ?: 0L

                val enabledCursors = buildList {
                    if (options.bookmarks) add(bookmarksCursor)
                    if (options.openTabs) add(tabsCursor)
                    if (options.passwords) add(credentialsCursor)
                }
                val since = enabledCursors.minOrNull() ?: 0L

                val pendingDeletedBookmarks = decodeSet(prefsSnapshot[bmTombstoneKey]) +
                    if (isDefaultProfile) {
                        decodeSet(prefsSnapshot[Keys.deletedBookmarkUrlsKey(legacyAccScope)]) +
                            if (accountId.isBlank()) decodeSet(prefsSnapshot[Keys.LEGACY_DELETED_BOOKMARK_URLS]) else emptySet()
                    } else {
                        emptySet()
                    }
                val pendingDeletedCredentials = decodeCredentialKeys(prefsSnapshot[credTombstoneKey]) +
                    if (isDefaultProfile) {
                        decodeCredentialKeys(prefsSnapshot[Keys.deletedCredentialKeysKey(legacyAccScope)]) +
                            if (accountId.isBlank()) decodeCredentialKeys(prefsSnapshot[Keys.LEGACY_DELETED_CREDENTIAL_KEYS]) else emptySet()
                    } else {
                        emptySet()
                    }
                val pendingDeletedShortcuts = decodeSet(prefsSnapshot[shortcutTombstoneKey]) +
                    if (isDefaultProfile) decodeSet(prefsSnapshot[Keys.deletedShortcutUrlsKey(legacyAccScope)]) else emptySet()

                var pushed = 0
                var pulledCursor = System.currentTimeMillis()
                var newBookmarksCount = 0
                var newCredentialsCount = 0
                var undecryptableCredentials = 0
                var mergedRemoteTabs: List<SyncedRemoteTab>? = null
                var nextSyncedTabIds: Set<String>? = null
                var nextSyncedShortcutUrls: Set<String>? = null

                if (options.bookmarks || options.openTabs || options.passwords) {
                    // Pull BEFORE pushing so newer remote edits/tombstones are merged locally first
                    // and stale offline local records cannot overwrite newer server state.
                    val existingRemoteTabsRaw = prefsSnapshot[remoteTabsKey]
                        ?: if (isDefaultProfile) prefsSnapshot[Keys.LEGACY_REMOTE_TABS_JSON] else null
                    val pullSince = if (options.openTabs && existingRemoteTabsRaw.isNullOrBlank()) {
                        0L
                    } else {
                        since
                    }
                    val pulled = SyncApi.pull(token, pullSince).getOrThrow()
                    pulledCursor = pulled.cursor

                    val localBookmarksBeforeMerge = if (options.bookmarks) {
                        repository.getBookmarksForProfile(cleanProfileId)
                    } else emptyList()
                    val localCredentialsBeforeMerge = if (options.passwords) {
                        repository.getCredentialsForProfile(cleanProfileId)
                    } else emptyList()
                    val profilePulledBookmarks = pulled.bookmarks.filter {
                        SyncApi.belongsToProfile(it.id, cleanProfileId)
                    }
                    val profilePulledCredentials = pulled.credentials.filter {
                        SyncApi.belongsToProfile(it.id, cleanProfileId)
                    }

                    val bookmarkPlan = if (options.bookmarks) {
                        planBookmarkMerge(
                            localBookmarks = localBookmarksBeforeMerge,
                            pulledBookmarks = profilePulledBookmarks,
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
                            folder = remote.folder.ifBlank { "Mobile bookmarks" },
                            profileId = cleanProfileId
                        )
                    }
                    bookmarkPlan.toUpdate.forEach { (local, remote) ->
                        repository.updateBookmark(
                            local.copy(
                                title = remote.title.ifBlank { local.title },
                                folder = remote.folder.ifBlank { local.folder },
                                createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                profileId = cleanProfileId
                            )
                        )
                    }
                    newBookmarksCount = bookmarkPlan.toInsert.size

                    val credentialPlan = if (options.passwords) {
                        planCredentialMerge(
                            localCredentials = localCredentialsBeforeMerge,
                            pulledCredentials = profilePulledCredentials,
                            locallyDeletedKeys = pendingDeletedCredentials
                        )
                    } else CredentialMergePlan(emptyList(), emptyList())

                    credentialPlan.idsToDeleteLocally.forEach { id ->
                        repository.deleteCredential(id)
                    }
                    val failedCredentialKeys = mutableSetOf<Pair<String, String>>()
                    credentialPlan.toInsert.forEach { remote ->
                        val decryptedPlain = when {
                            SyncCrypto.isPortableEnvelope(remote.passwordCipher) ->
                                SyncCrypto.decryptFromSync(remote.passwordCipher, accountId, syncPassphrase, accountEmail)
                            else ->
                                // Legacy same-device ciphertext fallback: only accept if locally decryptable
                                PasswordCrypto.decrypt(remote.passwordCipher, remote.iv)
                        }
                        if (!decryptedPlain.isNullOrEmpty()) {
                            val localEncrypted = runCatching { PasswordCrypto.encrypt(decryptedPlain) }.getOrNull()
                            if (localEncrypted != null) {
                                repository.insertCredential(
                                    CredentialEntity(
                                        origin = remote.origin,
                                        username = remote.username,
                                        passwordCipher = localEncrypted.cipherBase64,
                                        iv = localEncrypted.ivBase64,
                                        createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                        profileId = cleanProfileId
                                    ),
                                    profileId = cleanProfileId
                                )
                                newCredentialsCount++
                            }
                        } else {
                            undecryptableCredentials++
                            failedCredentialKeys.add(remote.origin.trim() to remote.username.trim())
                        }
                    }
                    credentialPlan.toUpdate.forEach { (local, remote) ->
                        val decryptedPlain = when {
                            SyncCrypto.isPortableEnvelope(remote.passwordCipher) ->
                                SyncCrypto.decryptFromSync(remote.passwordCipher, accountId, syncPassphrase, accountEmail)
                            else -> PasswordCrypto.decrypt(remote.passwordCipher, remote.iv)
                        }
                        if (!decryptedPlain.isNullOrEmpty()) {
                            val currentLocalPlain = PasswordCrypto.decrypt(local.passwordCipher, local.iv)
                            if (currentLocalPlain != decryptedPlain) {
                                val localEncrypted = runCatching { PasswordCrypto.encrypt(decryptedPlain) }.getOrNull()
                                if (localEncrypted != null) {
                                    repository.updateCredential(
                                        local.copy(
                                            passwordCipher = localEncrypted.cipherBase64,
                                            iv = localEncrypted.ivBase64,
                                            createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        } else {
                            undecryptableCredentials++
                            failedCredentialKeys.add(remote.origin.trim() to remote.username.trim())
                        }
                    }

                    if (options.openTabs) {
                        val deviceNameMap = pulled.devices.associate { d ->
                            val rawDeviceId = d.id.substringAfter(':', d.id)
                            rawDeviceId to d.name.ifBlank { "Other device" }
                        }
                        val existingRemoteRaw = prefsSnapshot[remoteTabsKey]
                            ?: if (isDefaultProfile) prefsSnapshot[Keys.LEGACY_REMOTE_TABS_JSON] else null
                        val existingRemote = decodeRemoteTabs(existingRemoteRaw)
                            .filter { tab -> belongsToRemoteTabProfile(tab.deviceId, cleanProfileId) }
                            .associateBy { it.id }
                            .toMutableMap()
                        pulled.tabs.forEach { remoteTab ->
                            if (remoteTab.deviceId == deviceId) return@forEach
                            if (!belongsToRemoteTabProfile(remoteTab.deviceId, cleanProfileId)) return@forEach
                            if (remoteTab.deleted || remoteTab.url.isBlank()) {
                                existingRemote.remove(remoteTab.id)
                            } else {
                                existingRemote[remoteTab.id] = SyncedRemoteTab(
                                    id = remoteTab.id,
                                    deviceId = remoteTab.deviceId,
                                    deviceName = deviceNameMap[remoteTab.deviceId] ?: "Other device",
                                    url = remoteTab.url,
                                    title = remoteTab.title.ifBlank { remoteTab.url },
                                    updatedAt = remoteTab.updatedAt
                                )
                            }
                        }
                        mergedRemoteTabs = existingRemote.values
                            .sortedByDescending { it.updatedAt }
                            .take(60)
                    }

                    // Build push payloads from post-merge state with real timestamps + explicit tombstones.
                    val bookmarksAfterMerge = if (options.bookmarks) {
                        repository.getBookmarksForProfile(cleanProfileId)
                    } else emptyList()
                    val tabsAfterMerge = if (options.openTabs) repository.loadSavedTabs(cleanProfileId) else emptyList()
                    val credentialsAfterMerge = if (options.passwords) {
                        repository.getCredentialsForProfile(cleanProfileId)
                    } else emptyList()
                    val tombstoneNow = System.currentTimeMillis()

                    val pushBookmarks: List<SyncApi.PushBookmark> = buildList {
                        if (options.bookmarks) {
                            addAll(SyncApi.pushBookmarksFromLocal(bookmarksAfterMerge, cleanProfileId))
                            pendingDeletedBookmarks.forEach { url ->
                                add(
                                    SyncApi.PushBookmark(
                                        id = SyncApi.bookmarkTombstoneId(url, cleanProfileId),
                                        url = url,
                                        title = "",
                                        folder = "",
                                        deleted = true,
                                        updatedAt = tombstoneNow
                                    )
                                )
                            }
                        }
                    }

                    val pushTabs: List<SyncApi.PushTab> = if (options.openTabs) {
                        val prevSyncedIds = decodeSet(prefsSnapshot[syncedTabIdsKey])
                        val currentIds = tabsAfterMerge.map { it.tabId }.filter { it.isNotBlank() }.toSet()
                        nextSyncedTabIds = currentIds
                        val closedIds = prevSyncedIds - currentIds
                        buildList {
                            tabsAfterMerge.forEach { tab ->
                                add(
                                    SyncApi.PushTab(
                                        id = tab.tabId,
                                        url = tab.url,
                                        title = tab.title,
                                        position = tab.sortOrder,
                                        deleted = false,
                                        updatedAt = tab.lastAccessedAt
                                    )
                                )
                            }
                            closedIds.forEach { closedId ->
                                add(
                                    SyncApi.PushTab(
                                        id = closedId,
                                        url = "",
                                        title = "",
                                        position = 0,
                                        deleted = true,
                                        updatedAt = tombstoneNow
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }

                    // Re-encrypt local Android Keystore passwords into portable cross-device E2E
                    // envelopes so another device signed into this Bansify account can decrypt them.
                    // Never overwrite remote credentials whose newer ciphertext failed decryption.
                    val pushCredentials: List<SyncApi.PushCredential> = buildList {
                        if (options.passwords) {
                            credentialsAfterMerge.forEach { cred ->
                                val key = cred.origin.trim() to cred.username.trim()
                                if (key in failedCredentialKeys) return@forEach
                                val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                                if (!plain.isNullOrEmpty()) {
                                    val env = SyncCrypto.encryptForSync(plain, accountId, syncPassphrase, accountEmail)
                                    val effectiveUpdatedAt = maxOf(cred.createdAt, passphraseChangedAt)
                                    add(
                                        SyncApi.PushCredential(
                                            id = SyncApi.credentialSyncId(cred.origin, cred.username, cleanProfileId),
                                            origin = cred.origin,
                                            username = cred.username,
                                            passwordCipher = env.cipherField,
                                            iv = env.ivField,
                                            deleted = false,
                                            updatedAt = effectiveUpdatedAt
                                        )
                                    )
                                }
                            }
                            pendingDeletedCredentials.forEach { (origin, username) ->
                                if ((origin to username) in failedCredentialKeys) return@forEach
                                add(
                                    SyncApi.PushCredential(
                                        id = SyncApi.credentialTombstoneId(origin, username, cleanProfileId),
                                        origin = origin,
                                        username = username,
                                        passwordCipher = "",
                                        iv = "",
                                        deleted = true,
                                        updatedAt = tombstoneNow
                                    )
                                )
                            }
                        }
                    }

                    pushed += SyncApi.pushEntries(
                        token = token,
                        deviceId = deviceId,
                        deviceName = resolvedDeviceName,
                        bookmarks = pushBookmarks,
                        tabs = pushTabs,
                        credentials = pushCredentials
                    ).getOrThrow()
                }

                // --- Shortcuts Sync via encrypted profile-scoped backup ---
                var newShortcutsCount = 0
                var shortcutDecryptionFailed = false
                var settingsDecryptionFailed = false
                if (options.shortcuts) {
                    val prevSyncedShortcuts = decodeSet(prefsSnapshot[syncedShortcutUrlsKey])
                    val shortcutRes = syncShortcutsBackup(
                        token = token,
                        accountId = accountId,
                        syncPassphrase = syncPassphrase,
                        accountEmail = accountEmail,
                        profileId = cleanProfileId,
                        prevSyncedUrls = prevSyncedShortcuts,
                        locallyDeletedUrls = pendingDeletedShortcuts
                    )
                    newShortcutsCount = shortcutRes.added
                    if (shortcutRes.decryptionFailed) shortcutDecryptionFailed = true
                    if (!shortcutRes.decryptionFailed) {
                        nextSyncedShortcutUrls = shortcutRes.nextSyncedUrls
                    }
                    if (shortcutRes.pushed) pushed += 1
                }

                // --- Settings Sync via encrypted profile-scoped backup ---
                var newSettingsBackupAt: Long? = null
                var settingsUpdated = false
                if (options.settings) {
                    val lastAppliedAt = prefsSnapshot[settingsBackupAtKey]
                        ?: (if (isDefaultProfile) prefsSnapshot[Keys.settingsBackupAtKey(legacyAccScope)] else null)
                        ?: 0L
                    val settingsRes = syncSettingsBackup(
                        token = token,
                        accountId = accountId,
                        syncPassphrase = syncPassphrase,
                        accountEmail = accountEmail,
                        profileId = cleanProfileId,
                        lastAppliedAt = lastAppliedAt,
                        passphraseChangedAt = passphraseChangedAt
                    )
                    newSettingsBackupAt = settingsRes.backupAt
                    settingsUpdated = settingsRes.applied
                    if (settingsRes.decryptionFailed) settingsDecryptionFailed = true
                    if (settingsRes.pushed) pushed += 1
                }
                val backupDecryptionError = shortcutDecryptionFailed || settingsDecryptionFailed

                context.syncDataStore.edit { prefs ->
                    if (options.bookmarks) prefs[bmCursorKey] = pulledCursor
                    if (options.openTabs) {
                        prefs[tabsCursorKey] = pulledCursor
                        if (nextSyncedTabIds != null) {
                            if (nextSyncedTabIds.isEmpty()) prefs.remove(syncedTabIdsKey)
                            else prefs[syncedTabIdsKey] = encodeSet(nextSyncedTabIds)
                        }
                    }
                    if (options.passwords && undecryptableCredentials == 0) {
                        prefs[credCursorKey] = pulledCursor
                        if (passphraseChangedAt > 0L) {
                            prefs.remove(passphraseChangedAtKey)
                        }
                    }
                    if (mergedRemoteTabs != null) {
                        prefs[remoteTabsKey] = encodeRemoteTabs(mergedRemoteTabs)
                        if (isDefaultProfile) prefs.remove(Keys.LEGACY_REMOTE_TABS_JSON)
                    }
                    if (newSettingsBackupAt != null && newSettingsBackupAt > 0L) {
                        prefs[settingsBackupAtKey] = newSettingsBackupAt
                    }
                    if (options.bookmarks) {
                        val remaining = decodeSet(prefs[bmTombstoneKey]) - pendingDeletedBookmarks
                        if (remaining.isEmpty()) prefs.remove(bmTombstoneKey)
                        else prefs[bmTombstoneKey] = encodeSet(remaining)
                        prefs.remove(Keys.LEGACY_DELETED_BOOKMARK_URLS)
                    }
                    if (options.passwords) {
                        val remaining = decodeCredentialKeys(prefs[credTombstoneKey]) - pendingDeletedCredentials
                        if (remaining.isEmpty()) prefs.remove(credTombstoneKey)
                        else prefs[credTombstoneKey] = encodeCredentialKeys(remaining)
                        prefs.remove(Keys.LEGACY_DELETED_CREDENTIAL_KEYS)
                    }
                    if (options.shortcuts && !shortcutDecryptionFailed) {
                        val nextUrls = nextSyncedShortcutUrls
                        if (nextUrls != null) {
                            if (nextUrls.isEmpty()) prefs.remove(syncedShortcutUrlsKey)
                            else prefs[syncedShortcutUrlsKey] = encodeSet(nextUrls)
                        }
                        if (pendingDeletedShortcuts.isNotEmpty()) {
                            val remaining = decodeSet(prefs[shortcutTombstoneKey]) - pendingDeletedShortcuts
                            if (remaining.isEmpty()) prefs.remove(shortcutTombstoneKey)
                            else prefs[shortcutTombstoneKey] = encodeSet(remaining)
                        }
                    }
                }

                Summary(
                    pushed = pushed,
                    newBookmarks = newBookmarksCount,
                    newCredentials = newCredentialsCount,
                    remoteTabsCount = mergedRemoteTabs?.size ?: 0,
                    newShortcuts = newShortcutsCount,
                    undecryptableCredentials = undecryptableCredentials,
                    backupDecryptionError = backupDecryptionError,
                    settingsUpdated = settingsUpdated,
                    bookmarksSynced = options.bookmarks,
                    tabsSynced = options.openTabs,
                    shortcutsSynced = options.shortcuts && !shortcutDecryptionFailed,
                    settingsSynced = options.settings && !settingsDecryptionFailed,
                    passwordsSynced = options.passwords && undecryptableCredentials == 0
                )
            }
        }

    private fun belongsToRemoteTabProfile(remoteDeviceId: String, profileId: String): Boolean {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        return if (Keys.isDefaultProfile(cleanProfile)) {
            remoteDeviceId.endsWith("_$cleanProfile") || !remoteDeviceId.contains("_profile_")
        } else {
            remoteDeviceId.endsWith("_$cleanProfile")
        }
    }

    private data class ShortcutSyncResult(
        val added: Int,
        val decryptionFailed: Boolean,
        val pushed: Boolean,
        val nextSyncedUrls: Set<String> = emptySet()
    )

    private data class SettingsSyncResult(
        val backupAt: Long,
        val applied: Boolean,
        val decryptionFailed: Boolean,
        val pushed: Boolean
    )

    private suspend fun syncShortcutsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        prevSyncedUrls: Set<String>,
        locallyDeletedUrls: Set<String>
    ): ShortcutSyncResult {
        val local = repository.getShortcutsForProfile(profileId)
        val backupKind = SyncApi.backupKindForProfile("shortcuts", profileId)
        val remoteBackup = SyncApi.getBackup(token, backupKind).getOrThrow()
        var decodedRemote: DecodedShortcutBackup? = null
        if (remoteBackup != null && remoteBackup.data.isNotBlank()) {
            val decrypted = SyncCrypto.decryptFromSync(remoteBackup.data, accountId, syncPassphrase, accountEmail)
                ?: return ShortcutSyncResult(added = 0, decryptionFailed = true, pushed = false)
            if (decrypted.isNotBlank()) {
                decodedRemote = decodeShortcutBackup(decrypted)
            }
        }

        val plan = planShortcutMerge(
            localShortcuts = local,
            remoteBackup = decodedRemote,
            prevSyncedUrls = prevSyncedUrls,
            locallyDeletedUrls = locallyDeletedUrls
        )

        plan.idsToDeleteLocally.forEach { id ->
            repository.deleteShortcut(id)
        }
        plan.toInsert.forEach { item ->
            repository.addShortcut(
                title = item.title,
                url = item.url,
                accentColor = item.colorHex,
                profileId = profileId
            )
        }

        if (!plan.shouldPush) {
            return ShortcutSyncResult(
                added = plan.toInsert.size,
                decryptionFailed = false,
                pushed = false,
                nextSyncedUrls = plan.nextSyncedUrls
            )
        }

        val encoded = encodeShortcutBackupV2(plan.nextRemoteItems, plan.nextTombstones)
        val env = SyncCrypto.encryptForSync(encoded, accountId, syncPassphrase, accountEmail)
        SyncApi.putBackup(token, backupKind, env.cipherField, version = 2).getOrThrow()
        return ShortcutSyncResult(
            added = plan.toInsert.size,
            decryptionFailed = false,
            pushed = true,
            nextSyncedUrls = plan.nextSyncedUrls
        )
    }

    private fun sanitizeSyncedHomepageUrl(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        if (trimmed.length in 1..2048 &&
            (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true))
        ) {
            return trimmed
        }
        return fallback
    }

    private suspend fun syncSettingsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        lastAppliedAt: Long,
        passphraseChangedAt: Long = 0L
    ): SettingsSyncResult {
        val backupKind = SyncApi.backupKindForProfile("settings", profileId)
        val remoteBackup = SyncApi.getBackup(token, backupKind).getOrThrow()
        var remoteDecryptedJson: String? = null
        var applied = false
        if (remoteBackup != null && remoteBackup.data.isNotBlank()) {
            remoteDecryptedJson = SyncCrypto.decryptFromSync(
                remoteBackup.data,
                accountId,
                syncPassphrase,
                accountEmail
            )
            if (remoteDecryptedJson == null) {
                return SettingsSyncResult(
                    backupAt = lastAppliedAt,
                    applied = false,
                    decryptionFailed = true,
                    pushed = false
                )
            }
            if (remoteBackup.updatedAt > lastAppliedAt && remoteDecryptedJson.isNotBlank()) {
                runCatching {
                    val obj = JSONObject(remoteDecryptedJson)
                    repository.updateSettings { cur ->
                        cur.copy(
                            searchEngine = runCatching {
                                SearchEngine.valueOf(obj.optString("searchEngine", cur.searchEngine.name))
                            }.getOrDefault(cur.searchEngine),
                            themeMode = runCatching {
                                ThemeMode.valueOf(obj.optString("themeMode", cur.themeMode.name))
                            }.getOrDefault(cur.themeMode),
                            forceDarkWebsites = obj.optBoolean("forceDarkWebsites", cur.forceDarkWebsites),
                            addressBarPosition = runCatching {
                                AddressBarPosition.valueOf(
                                    obj.optString("addressBarPosition", cur.addressBarPosition.name)
                                )
                            }.getOrDefault(cur.addressBarPosition),
                            homeToolbarPosition = runCatching {
                                AddressBarPosition.valueOf(
                                    obj.optString("homeToolbarPosition", cur.homeToolbarPosition.name)
                                )
                            }.getOrDefault(cur.homeToolbarPosition),
                            searchBarPosition = runCatching {
                                com.bansify.browser.data.SearchBarPosition.valueOf(
                                    obj.optString("searchBarPosition", cur.searchBarPosition.name)
                                )
                            }.getOrDefault(cur.searchBarPosition),
                            useCustomHomepage = obj.optBoolean("useCustomHomepage", cur.useCustomHomepage),
                            customHomepageUrl = sanitizeSyncedHomepageUrl(
                                obj.optString("customHomepageUrl", cur.customHomepageUrl),
                                cur.customHomepageUrl
                            ),
                            doNotTrackEnabled = obj.optBoolean("doNotTrackEnabled", cur.doNotTrackEnabled),
                            httpsFirstEnabled = obj.optBoolean("httpsFirstEnabled", cur.httpsFirstEnabled),
                            geckoHttpsOnlyMode = obj.optBoolean("geckoHttpsOnlyMode", cur.geckoHttpsOnlyMode),
                            geckoEtpLevel = runCatching {
                                GeckoEtpLevel.valueOf(obj.optString("geckoEtpLevel", cur.geckoEtpLevel.name))
                            }.getOrDefault(cur.geckoEtpLevel),
                            geckoTotalCookieProtection = obj.optBoolean("geckoTotalCookieProtection", cur.geckoTotalCookieProtection),
                            geckoResistFingerprinting = obj.optBoolean("geckoResistFingerprinting", cur.geckoResistFingerprinting),
                            javascriptEnabled = obj.optBoolean("javascriptEnabled", cur.javascriptEnabled),
                            cookiesEnabled = obj.optBoolean("cookiesEnabled", cur.cookiesEnabled),
                            thirdPartyCookiePolicy = runCatching {
                                ThirdPartyCookiePolicy.valueOf(
                                    obj.optString("thirdPartyCookiePolicy", cur.thirdPartyCookiePolicy.name)
                                )
                            }.getOrDefault(cur.thirdPartyCookiePolicy),
                            popupsAllowed = obj.optBoolean("popupsAllowed", cur.popupsAllowed),
                            mediaAutoplayEnabled = obj.optBoolean("mediaAutoplayEnabled", cur.mediaAutoplayEnabled),
                            backgroundMediaPlaybackEnabled = obj.optBoolean(
                                "backgroundMediaPlaybackEnabled",
                                cur.backgroundMediaPlaybackEnabled
                            ),
                            pipVideoEnabled = obj.optBoolean("pipVideoEnabled", cur.pipVideoEnabled),
                            textZoomPercent = obj.optInt("textZoomPercent", cur.textZoomPercent).coerceIn(50, 200),
                            showNtpShortcuts = obj.optBoolean("showNtpShortcuts", cur.showNtpShortcuts),
                            showNtpBookmarks = obj.optBoolean("showNtpBookmarks", cur.showNtpBookmarks),
                            showNtpBansifyServices = obj.optBoolean("showNtpBansifyServices", cur.showNtpBansifyServices),
                            showNtpDiscover = obj.optBoolean("showNtpDiscover", cur.showNtpDiscover)
                        )
                    }
                    applied = true
                }
            }
        }

        val current = repository.settings.first()
        val payload = JSONObject().apply {
            put("searchEngine", current.searchEngine.name)
            put("themeMode", current.themeMode.name)
            put("forceDarkWebsites", current.forceDarkWebsites)
            put("addressBarPosition", current.addressBarPosition.name)
            put("homeToolbarPosition", current.homeToolbarPosition.name)
            put("searchBarPosition", current.searchBarPosition.name)
            put("useCustomHomepage", current.useCustomHomepage)
            put("customHomepageUrl", current.customHomepageUrl)
            put("doNotTrackEnabled", current.doNotTrackEnabled)
            put("httpsFirstEnabled", current.httpsFirstEnabled)
            put("geckoHttpsOnlyMode", current.geckoHttpsOnlyMode)
            put("geckoEtpLevel", current.geckoEtpLevel.name)
            put("geckoTotalCookieProtection", current.geckoTotalCookieProtection)
            put("geckoResistFingerprinting", current.geckoResistFingerprinting)
            put("javascriptEnabled", current.javascriptEnabled)
            put("cookiesEnabled", current.cookiesEnabled)
            put("thirdPartyCookiePolicy", current.thirdPartyCookiePolicy.name)
            put("popupsAllowed", current.popupsAllowed)
            put("mediaAutoplayEnabled", current.mediaAutoplayEnabled)
            put("backgroundMediaPlaybackEnabled", current.backgroundMediaPlaybackEnabled)
            put("pipVideoEnabled", current.pipVideoEnabled)
            put("textZoomPercent", current.textZoomPercent)
            put("showNtpShortcuts", current.showNtpShortcuts)
            put("showNtpBookmarks", current.showNtpBookmarks)
            put("showNtpBansifyServices", current.showNtpBansifyServices)
            put("showNtpDiscover", current.showNtpDiscover)
        }
        val payloadStr = payload.toString()
        val needsReEncrypt = passphraseChangedAt > (remoteBackup?.updatedAt ?: 0L)
        val sameAsRemote = !remoteDecryptedJson.isNullOrBlank() &&
            (remoteDecryptedJson == payloadStr ||
                runCatching { jsonObjectsEqual(JSONObject(remoteDecryptedJson), payload) }.getOrDefault(false))
        if (remoteBackup != null && sameAsRemote && !needsReEncrypt) {
            return SettingsSyncResult(
                backupAt = remoteBackup.updatedAt,
                applied = applied,
                decryptionFailed = false,
                pushed = false
            )
        }
        val env = SyncCrypto.encryptForSync(payloadStr, accountId, syncPassphrase, accountEmail)
        val pushedAt = SyncApi.putBackup(token, backupKind, env.cipherField, version = 1).getOrThrow()
        return SettingsSyncResult(
            backupAt = pushedAt,
            applied = applied,
            decryptionFailed = false,
            pushed = true
        )
    }

    private suspend fun deviceId(): String {
        val existing = context.syncDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        context.syncDataStore.edit { prefs -> prefs[Keys.DEVICE_ID] = created }
        return created
    }
}
