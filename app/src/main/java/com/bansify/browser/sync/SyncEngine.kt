package com.bansify.browser.sync

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.SavedAddressStore
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.sync.engine.SyncCategoryCodecs
import com.bansify.browser.sync.engine.SyncMergePlanner
import com.bansify.browser.sync.engine.SyncPullApplier
import com.bansify.browser.sync.engine.SyncPushPayloadBuilder
import com.bansify.browser.sync.engine.SyncSettingsBackupCoordinator
import com.bansify.browser.sync.engine.SyncStoreKeys
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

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
 * Two-way sync orchestrator facade for bookmarks, open tabs, end-to-end encrypted credentials,
 * shortcuts, autofill, and settings — isolated per browser profile.
 *
 * Delegates keys, codecs, conflict planning, pull application, push payload building, and
 * settings backup migration to cohesive helpers under `sync.engine`.
 *
 * History is never read or sent here, by design.
 */
class SyncEngine(
    private val context: Context,
    private val repository: BrowserRepository
) {
    private val settingsBackup = SyncSettingsBackupCoordinator(repository)
    private val pullApplier = SyncPullApplier(repository, settingsBackup)
    private val pushBuilder = SyncPushPayloadBuilder(repository)

    /** Reactive list of open tabs synced from other devices for a specific browser [profileId]. */
    fun remoteTabsForProfile(profileId: String): Flow<List<SyncedRemoteTab>> = context.syncDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            val scoped = prefs[SyncStoreKeys.remoteTabsKey(profileId)]
            val raw = when {
                !scoped.isNullOrBlank() -> scoped
                SyncStoreKeys.isDefaultProfile(profileId) -> prefs[SyncStoreKeys.LEGACY_REMOTE_TABS_JSON]
                else -> null
            }
            decodeRemoteTabs(raw)
        }

    val remoteTabs: Flow<List<SyncedRemoteTab>> = remoteTabsForProfile(BrowserProfileStore.DEFAULT_PROFILE_ID)

    /** Which categories this run is allowed to push/pull. History is never a category. */
    data class SyncOptions(
        val shortcuts: Boolean = true,
        val bookmarks: Boolean = true,
        val settings: Boolean = true,
        val autofill: Boolean = false,
        val passwords: Boolean = true,
        val openTabs: Boolean = false
    ) {
        val anyEnabled: Boolean
            get() = shortcuts || bookmarks || settings || autofill || passwords || openTabs
    }

    data class Summary(
        val pushed: Int,
        val newBookmarks: Int,
        val newCredentials: Int,
        val remoteTabsCount: Int = 0,
        val newShortcuts: Int = 0,
        val newAutofillEntries: Int = 0,
        val undecryptableCredentials: Int = 0,
        val undecryptableAutofillEntries: Int = 0,
        val quarantinedCredentials: Int = 0,
        val quarantinedAutofillEntries: Int = 0,
        val localCredentialDecryptFailures: Int = 0,
        val rejectedCredentials: Int = 0,
        val rejectedAutofill: Int = 0,
        val backupDecryptionError: Boolean = false,
        val settingsNeedsPinUnlock: Boolean = false,
        val settingsUnrecoverableLegacyBackup: Boolean = false,
        val settingsKeptLocalOverOlderRemote: Boolean = false,
        val settingsUpdated: Boolean = false,
        val bookmarksSynced: Boolean = false,
        val tabsSynced: Boolean = false,
        val shortcutsSynced: Boolean = false,
        val settingsSynced: Boolean = false,
        val autofillSynced: Boolean = false,
        val autofillSkippedMissingPassphrase: Boolean = false,
        val passwordsSynced: Boolean = false,
        val passwordsSkippedMissingPassphrase: Boolean = false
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

    data class ShortcutEntryMergePlan(
        val toInsert: List<SyncApi.RemoteShortcut>,
        val idsToDeleteLocally: List<Long>,
        val toUpdate: List<Pair<ShortcutEntity, SyncApi.RemoteShortcut>> = emptyList()
    )

    data class AutofillMergePlan(
        val toInsert: List<SyncApi.RemoteAutofill>,
        val idsToDeleteLocally: List<String>,
        val toUpdate: List<Pair<SavedAddress, SyncApi.RemoteAutofill>> = emptyList()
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
        internal fun canonicalBookmarkUrl(raw: String): String = SyncCategoryCodecs.canonicalBookmarkUrl(raw)
        internal fun canonicalShortcutUrl(raw: String): String = SyncCategoryCodecs.canonicalShortcutUrl(raw)
        internal fun decodeShortcutBackup(raw: String): DecodedShortcutBackup = SyncCategoryCodecs.decodeShortcutBackup(raw)
        internal fun encodeShortcutBackupV2(items: List<ShortcutPayloadItem>, tombstones: Map<String, Long>): String =
            SyncCategoryCodecs.encodeShortcutBackupV2(items, tombstones)
        internal fun jsonObjectsEqual(a: JSONObject, b: JSONObject): Boolean = SyncCategoryCodecs.jsonObjectsEqual(a, b)

        internal fun planShortcutMerge(
            localShortcuts: List<ShortcutEntity>,
            remoteBackup: DecodedShortcutBackup?,
            prevSyncedUrls: Set<String>,
            locallyDeletedUrls: Set<String>,
            nowMs: Long = System.currentTimeMillis()
        ): ShortcutMergePlan = SyncMergePlanner.planShortcutMerge(localShortcuts, remoteBackup, prevSyncedUrls, locallyDeletedUrls, nowMs)

        fun planBookmarkMerge(
            localBookmarks: List<BookmarkEntity>,
            pulledBookmarks: List<SyncApi.RemoteBookmark>,
            locallyDeletedUrls: Set<String> = emptySet()
        ): BookmarkMergePlan = SyncMergePlanner.planBookmarkMerge(localBookmarks, pulledBookmarks, locallyDeletedUrls)

        fun planCredentialMerge(
            localCredentials: List<CredentialEntity>,
            pulledCredentials: List<SyncApi.RemoteCredential>,
            locallyDeletedKeys: Set<Pair<String, String>> = emptySet()
        ): CredentialMergePlan = SyncMergePlanner.planCredentialMerge(localCredentials, pulledCredentials, locallyDeletedKeys)

        fun planShortcutEntryMerge(
            localShortcuts: List<ShortcutEntity>,
            pulledShortcuts: List<SyncApi.RemoteShortcut>,
            locallyDeletedUrls: Set<String> = emptySet()
        ): ShortcutEntryMergePlan = SyncMergePlanner.planShortcutEntryMerge(localShortcuts, pulledShortcuts, locallyDeletedUrls)

        fun planAutofillMerge(
            localAddresses: List<SavedAddress>,
            pulledAutofill: List<SyncApi.RemoteAutofill>,
            locallyDeletedIds: Set<String> = emptySet(),
            profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
        ): AutofillMergePlan = SyncMergePlanner.planAutofillMerge(localAddresses, pulledAutofill, locallyDeletedIds, profileId)

        fun filterDeltaBookmarks(items: List<BookmarkEntity>, lastPushAt: Long): List<BookmarkEntity> =
            SyncCategoryCodecs.filterDeltaBookmarks(items, lastPushAt)
        fun filterDeltaShortcuts(items: List<ShortcutEntity>, lastPushAt: Long): List<ShortcutEntity> =
            SyncCategoryCodecs.filterDeltaShortcuts(items, lastPushAt)
        fun filterDeltaCredentials(items: List<CredentialEntity>, lastPushAt: Long): List<CredentialEntity> =
            SyncCategoryCodecs.filterDeltaCredentials(items, lastPushAt)
        fun filterDeltaAutofill(items: List<SavedAddress>, lastPushAt: Long): List<SavedAddress> =
            SyncCategoryCodecs.filterDeltaAutofill(items, lastPushAt)

        internal fun encodeSet(values: Set<String>): String = SyncCategoryCodecs.encodeSet(values)
        internal fun decodeSet(raw: String?): Set<String> = SyncCategoryCodecs.decodeSet(raw)
        internal fun encodeCredentialKeys(keys: Set<Pair<String, String>>): String = SyncCategoryCodecs.encodeCredentialKeys(keys)
        internal fun decodeCredentialKeys(raw: String?): Set<Pair<String, String>> = SyncCategoryCodecs.decodeCredentialKeys(raw)
        internal fun encodeRemoteTabs(tabs: List<SyncedRemoteTab>): String = SyncCategoryCodecs.encodeRemoteTabs(tabs)
        internal fun decodeRemoteTabs(raw: String?): List<SyncedRemoteTab> = SyncCategoryCodecs.decodeRemoteTabs(raw)
    }

    suspend fun clearRemoteTabs(profileId: String = repository.activeProfileId()) {
        val tabsKey = SyncStoreKeys.remoteTabsKey(profileId)
        context.syncDataStore.edit { prefs ->
            prefs.remove(tabsKey)
            if (SyncStoreKeys.isDefaultProfile(profileId)) prefs.remove(SyncStoreKeys.LEGACY_REMOTE_TABS_JSON)
        }
    }

    suspend fun clearProfileSyncData(profileId: String) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val profilePrefix = "${cleanProfile}__"
        val normalizedPrefix = "${cleanProfile.replace(Regex("[^a-zA-Z0-9._-]"), "_")}__"
        context.syncDataStore.edit { prefs ->
            prefs.remove(SyncStoreKeys.remoteTabsKey(cleanProfile))
            prefs.asMap().keys.filter { it.name.contains("_$profilePrefix") || it.name.contains("_$normalizedPrefix") }
                .forEach { prefs.remove(it) }
        }
    }

    suspend fun markSettingsModified(accountId: String, profileId: String = repository.activeProfileId()) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val scope = SyncStoreKeys.scopeId(cleanProfile, accountId)
        val now = System.currentTimeMillis()
        context.syncDataStore.edit { prefs ->
            prefs[SyncStoreKeys.settingsLocalModifiedAtKey(scope)] = now
        }
    }

    suspend fun onVaultUnlocked(accountId: String, profileId: String = repository.activeProfileId()) =
        onPassphraseChanged(accountId, profileId)

    suspend fun onPassphraseChanged(accountId: String, profileId: String = repository.activeProfileId()) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val scope = SyncStoreKeys.scopeId(cleanProfile, accountId)
        val legacyAccScope = accountId.trim().ifBlank { "default" }
        val now = System.currentTimeMillis()
        context.syncDataStore.edit { prefs ->
            prefs[SyncStoreKeys.credentialsCursorKey(scope)] = 0L
            prefs[SyncStoreKeys.credentialsPushedAtKey(scope)] = 0L
            prefs[SyncStoreKeys.autofillCursorKey(scope)] = 0L
            prefs[SyncStoreKeys.autofillPushedAtKey(scope)] = 0L
            prefs[SyncStoreKeys.settingsBackupAtKey(scope)] = 0L
            prefs[SyncStoreKeys.passphraseChangedAtKey(scope)] = now
            prefs.remove(SyncStoreKeys.quarantinedCredentialsKey(scope))
            prefs.remove(SyncStoreKeys.quarantinedAutofillKey(scope))
            if (SyncStoreKeys.isDefaultProfile(cleanProfile)) {
                prefs[SyncStoreKeys.credentialsCursorKey(legacyAccScope)] = 0L
                prefs[SyncStoreKeys.settingsBackupAtKey(legacyAccScope)] = 0L
                prefs[SyncStoreKeys.LEGACY_CURSOR] = 0L
            }
        }
    }

    suspend fun resetVaultCursors(accountId: String, profileId: String = repository.activeProfileId()) {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val scope = SyncStoreKeys.scopeId(cleanProfile, accountId)
        val legacyAccScope = accountId.trim().ifBlank { "default" }
        context.syncDataStore.edit { prefs ->
            prefs[SyncStoreKeys.credentialsCursorKey(scope)] = 0L
            prefs[SyncStoreKeys.credentialsPushedAtKey(scope)] = 0L
            prefs[SyncStoreKeys.autofillCursorKey(scope)] = 0L
            prefs[SyncStoreKeys.autofillPushedAtKey(scope)] = 0L
            prefs[SyncStoreKeys.settingsBackupAtKey(scope)] = 0L
            prefs.remove(SyncStoreKeys.quarantinedCredentialsKey(scope))
            prefs.remove(SyncStoreKeys.quarantinedAutofillKey(scope))
            prefs.remove(SyncStoreKeys.passphraseChangedAtKey(scope))
            if (SyncStoreKeys.isDefaultProfile(cleanProfile)) {
                prefs[SyncStoreKeys.credentialsCursorKey(legacyAccScope)] = 0L
                prefs[SyncStoreKeys.settingsBackupAtKey(legacyAccScope)] = 0L
            }
        }
    }

    suspend fun recordBookmarkDeleted(url: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedBookmarkUrlsKey(SyncStoreKeys.scopeId(profileId, accountId)), canonicalBookmarkUrl(url), add = true)

    suspend fun clearPendingBookmarkDeletion(url: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedBookmarkUrlsKey(SyncStoreKeys.scopeId(profileId, accountId)), canonicalBookmarkUrl(url), add = false)

    suspend fun recordShortcutDeleted(url: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedShortcutUrlsKey(SyncStoreKeys.scopeId(profileId, accountId)), canonicalShortcutUrl(url), add = true)

    suspend fun clearPendingShortcutDeletion(url: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedShortcutUrlsKey(SyncStoreKeys.scopeId(profileId, accountId)), canonicalShortcutUrl(url), add = false)

    suspend fun recordAutofillDeleted(addressId: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedAutofillIdsKey(SyncStoreKeys.scopeId(profileId, accountId)), addressId.trim(), add = true)

    suspend fun clearPendingAutofillDeletion(addressId: String, accountId: String = "", profileId: String = repository.activeProfileId()) =
        mutateStringSet(SyncStoreKeys.deletedAutofillIdsKey(SyncStoreKeys.scopeId(profileId, accountId)), addressId.trim(), add = false)

    suspend fun recordCredentialDeleted(origin: String, username: String, accountId: String = "", profileId: String = repository.activeProfileId()) {
        val o = origin.trim(); val u = username.trim()
        if (o.isEmpty()) return
        val key = SyncStoreKeys.deletedCredentialKeysKey(SyncStoreKeys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs -> prefs[key] = encodeCredentialKeys(decodeCredentialKeys(prefs[key]) + (o to u)) }
    }

    suspend fun clearPendingCredentialDeletion(origin: String, username: String, accountId: String = "", profileId: String = repository.activeProfileId()) {
        val target = origin.trim() to username.trim()
        if (target.first.isEmpty()) return
        val key = SyncStoreKeys.deletedCredentialKeysKey(SyncStoreKeys.scopeId(profileId, accountId))
        context.syncDataStore.edit { prefs ->
            val current = decodeCredentialKeys(prefs[key])
            if (target !in current) return@edit
            val remaining = current - target
            if (remaining.isEmpty()) prefs.remove(key) else prefs[key] = encodeCredentialKeys(remaining)
        }
    }

    private suspend fun mutateStringSet(key: Preferences.Key<String>, value: String, add: Boolean) {
        if (value.isEmpty()) return
        context.syncDataStore.edit { prefs ->
            val current = decodeSet(prefs[key])
            if (add) {
                prefs[key] = encodeSet(current + value)
            } else if (value in current) {
                val remaining = current - value
                if (remaining.isEmpty()) prefs.remove(key) else prefs[key] = encodeSet(remaining)
            }
        }
    }

    suspend fun sync(
        token: String,
        deviceName: String,
        options: SyncOptions = SyncOptions(),
        accountId: String = "",
        syncPassphrase: String? = null,
        accountEmail: String = "",
        profileId: String = repository.activeProfileId(),
        addressStore: SavedAddressStore? = null,
        forceReuploadSettings: Boolean = false
    ): Result<Summary> = withContext(Dispatchers.IO) {
        try {
            Result.success(
                runSync(token, deviceName, options, accountId, syncPassphrase, accountEmail, profileId, addressStore, forceReuploadSettings)
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            Result.failure(t)
        }
    }

    private suspend fun runSync(
        token: String,
        deviceName: String,
        options: SyncOptions,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        addressStore: SavedAddressStore?,
        forceReuploadSettings: Boolean
    ): Summary {
        require(options.anyEnabled) { "No sync category enabled" }
        val cleanProfileId = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val scope = SyncStoreKeys.scopeId(cleanProfileId, accountId)
        val isDefaultProfile = SyncStoreKeys.isDefaultProfile(cleanProfileId)
        val legacyAccScope = accountId.trim().ifBlank { "default" }
        val deviceId = "${deviceId()}_$cleanProfileId"
        val resolvedDeviceName = deviceName.ifBlank { Build.MODEL?.takeIf { it.isNotBlank() } ?: "Bansify Browser" }
        val prefs = context.syncDataStore.data.first()
        val hasPassphrase = !syncPassphrase.isNullOrBlank()
        val autofillSkippedMissingPassphrase = options.autofill && !hasPassphrase
        val autofillActive = options.autofill && hasPassphrase && addressStore != null
        val passwordsSkippedMissingPassphrase = options.passwords && !hasPassphrase
        val passwordsActive = options.passwords && hasPassphrase
        val effectiveOptions = options.copy(passwords = passwordsActive)

        val bmCursorKey = SyncStoreKeys.bookmarksCursorKey(scope)
        val bmPushedAtKey = SyncStoreKeys.bookmarksPushedAtKey(scope)
        val scCursorKey = SyncStoreKeys.shortcutsCursorKey(scope)
        val scPushedAtKey = SyncStoreKeys.shortcutsPushedAtKey(scope)
        val scMigratedKey = SyncStoreKeys.shortcutsMigratedV2Key(scope)
        val tabsCursorKey = SyncStoreKeys.tabsCursorKey(scope)
        val credCursorKey = SyncStoreKeys.credentialsCursorKey(scope)
        val credPushedAtKey = SyncStoreKeys.credentialsPushedAtKey(scope)
        val afCursorKey = SyncStoreKeys.autofillCursorKey(scope)
        val afPushedAtKey = SyncStoreKeys.autofillPushedAtKey(scope)
        val settingsBackupAtKey = SyncStoreKeys.settingsBackupAtKey(scope)
        val settingsLocalModKey = SyncStoreKeys.settingsLocalModifiedAtKey(scope)
        val credQuarantineKey = SyncStoreKeys.quarantinedCredentialsKey(scope)
        val afQuarantineKey = SyncStoreKeys.quarantinedAutofillKey(scope)
        val bmTombKey = SyncStoreKeys.deletedBookmarkUrlsKey(scope)
        val credTombKey = SyncStoreKeys.deletedCredentialKeysKey(scope)
        val scTombKey = SyncStoreKeys.deletedShortcutUrlsKey(scope)
        val afTombKey = SyncStoreKeys.deletedAutofillIdsKey(scope)
        val syncedTabIdsKey = SyncStoreKeys.syncedTabIdsKey(scope)
        val passphraseChangedAtKey = SyncStoreKeys.passphraseChangedAtKey(scope)
        val remoteTabsKey = SyncStoreKeys.remoteTabsKey(cleanProfileId)

        val fallbackCursor = if (isDefaultProfile) (prefs[SyncStoreKeys.LEGACY_CURSOR] ?: 0L) else 0L
        val bmCursor = prefs[bmCursorKey] ?: (if (isDefaultProfile) prefs[SyncStoreKeys.bookmarksCursorKey(legacyAccScope)] else null) ?: fallbackCursor
        val scCursor = prefs[scCursorKey] ?: 0L
        val tabsCursor = prefs[tabsCursorKey] ?: (if (isDefaultProfile) prefs[SyncStoreKeys.tabsCursorKey(legacyAccScope)] else null) ?: fallbackCursor
        // Never fall back to LEGACY_CURSOR for encrypted credentials so a newly unlocked vault pulls full history of creds.
        val credCursor = prefs[credCursorKey] ?: (if (isDefaultProfile) prefs[SyncStoreKeys.credentialsCursorKey(legacyAccScope)] else null) ?: 0L
        val afCursor = prefs[afCursorKey] ?: 0L
        val bmPushedAt = prefs[bmPushedAtKey] ?: 0L
        val scPushedAt = prefs[scPushedAtKey] ?: 0L
        val credPushedAt = prefs[credPushedAtKey] ?: 0L
        val afPushedAt = prefs[afPushedAtKey] ?: 0L
        val scMigrated = prefs[scMigratedKey] ?: false
        val passphraseChangedAt = prefs[passphraseChangedAtKey] ?: 0L
        val settingsLocalModifiedAt = prefs[settingsLocalModKey] ?: 0L
        val existingCredQuarantine = SyncStatusCodec.decodeQuarantine(prefs[credQuarantineKey])
        val existingAfQuarantine = SyncStatusCodec.decodeQuarantine(prefs[afQuarantineKey])

        val pendingDelBm = decodeSet(prefs[bmTombKey]) + if (isDefaultProfile) {
            decodeSet(prefs[SyncStoreKeys.deletedBookmarkUrlsKey(legacyAccScope)]) +
                if (accountId.isBlank()) decodeSet(prefs[SyncStoreKeys.LEGACY_DELETED_BOOKMARK_URLS]) else emptySet()
        } else emptySet()
        val pendingDelCred = decodeCredentialKeys(prefs[credTombKey]) + if (isDefaultProfile) {
            decodeCredentialKeys(prefs[SyncStoreKeys.deletedCredentialKeysKey(legacyAccScope)]) +
                if (accountId.isBlank()) decodeCredentialKeys(prefs[SyncStoreKeys.LEGACY_DELETED_CREDENTIAL_KEYS]) else emptySet()
        } else emptySet()
        val pendingDelSc = decodeSet(prefs[scTombKey]) + if (isDefaultProfile) decodeSet(prefs[SyncStoreKeys.deletedShortcutUrlsKey(legacyAccScope)]) else emptySet()
        val pendingDelAf = decodeSet(prefs[afTombKey])

        var pushed = 0
        var rejectedCredentials = 0
        var rejectedAutofill = 0
        var localCredDecryptFailures = 0
        var pushedBookmarks = false
        var pushedShortcuts = false
        var pushedCredentials = false
        var pushedAutofill = false
        var pushStartedAt = 0L
        val runStartedAt = System.currentTimeMillis()
        var pulledCursor = runStartedAt
        var nextCursors: SyncApi.PerCategoryCursors? = null
        var applyRes: SyncPullApplier.PullApplyResult? = null
        var nextSyncedTabIds: Set<String>? = null

        if (options.bookmarks || options.shortcuts || options.openTabs || passwordsActive || autofillActive) {
            val existingTabsRaw = prefs[remoteTabsKey] ?: if (isDefaultProfile) prefs[SyncStoreKeys.LEGACY_REMOTE_TABS_JSON] else null
            val pullCursors = SyncApi.PerCategoryCursors(
                bookmarks = if (options.bookmarks) bmCursor else pulledCursor,
                tabs = if (options.openTabs) {
                    if (existingTabsRaw.isNullOrBlank()) 0L else tabsCursor
                } else pulledCursor,
                credentials = if (passwordsActive) credCursor else pulledCursor,
                shortcuts = if (options.shortcuts) scCursor else pulledCursor,
                autofill = if (autofillActive) afCursor else pulledCursor
            )
            val pulled = SyncApi.pullPerCategory(token, pullCursors).getOrThrow()
            pulledCursor = pulled.cursor
            nextCursors = pulled.nextCursors
            val applied = pullApplier.apply(
                token, pulled, effectiveOptions, autofillActive, accountId, syncPassphrase, accountEmail,
                cleanProfileId, deviceId, existingTabsRaw, scMigrated, addressStore,
                pendingDelBm, pendingDelSc, pendingDelCred, pendingDelAf,
                existingCredQuarantine, existingAfQuarantine
            )
            applyRes = applied
            pushStartedAt = System.currentTimeMillis()
            val bundle = pushBuilder.build(
                effectiveOptions, autofillActive, cleanProfileId, accountId, syncPassphrase, accountEmail,
                pushStartedAt, passphraseChangedAt, bmPushedAt, scPushedAt, credPushedAt, afPushedAt,
                scMigrated, applied.markShortcutsMigrated, decodeSet(prefs[syncedTabIdsKey]),
                addressStore, applied, pendingDelBm, pendingDelSc, pendingDelCred, pendingDelAf
            )
            localCredDecryptFailures = bundle.localDecryptFailures
            nextSyncedTabIds = bundle.nextSyncedTabIds
            if (bundle.hasAny) {
                val pushMeta = SyncApi.pushEntriesWithMeta(
                    token, deviceId, resolvedDeviceName, bundle.bookmarks, bundle.tabs,
                    bundle.credentials, bundle.shortcuts, bundle.autofill
                ).getOrThrow()
                pushed += pushMeta.pushed
                rejectedCredentials = pushMeta.rejectedCredentials
                rejectedAutofill = pushMeta.rejectedAutofill
                pushedBookmarks = bundle.bookmarks.isNotEmpty()
                pushedShortcuts = bundle.shortcuts.isNotEmpty()
                pushedCredentials = bundle.credentials.isNotEmpty()
                pushedAutofill = bundle.autofill.isNotEmpty()
            }
        }

        val settingsRes = if (options.settings) {
            val lastAt = prefs[settingsBackupAtKey] ?: (if (isDefaultProfile) prefs[SyncStoreKeys.settingsBackupAtKey(legacyAccScope)] else null) ?: 0L
            settingsBackup.syncSettingsBackup(
                token = token,
                accountId = accountId,
                syncPassphrase = syncPassphrase,
                accountEmail = accountEmail,
                profileId = cleanProfileId,
                lastAppliedAt = lastAt,
                localModifiedAt = settingsLocalModifiedAt,
                forceReupload = forceReuploadSettings
            )
        } else null
        if (settingsRes?.pushed == true) pushed += 1

        context.syncDataStore.edit { edit ->
            // Use device-local pushStartedAt (never server cursor) for outbound *PushedAtKey watermarks so clock skew never skips edits.
            if (options.bookmarks) {
                edit[bmCursorKey] = nextCursors?.bookmarks ?: pulledCursor
                if (pushedBookmarks && pushStartedAt > 0L) edit[bmPushedAtKey] = pushStartedAt
                val rem = decodeSet(edit[bmTombKey]) - pendingDelBm
                if (rem.isEmpty()) edit.remove(bmTombKey) else edit[bmTombKey] = encodeSet(rem)
                edit.remove(SyncStoreKeys.LEGACY_DELETED_BOOKMARK_URLS)
            }
            if (options.shortcuts) {
                edit[scCursorKey] = nextCursors?.shortcuts ?: pulledCursor
                if (applyRes?.markShortcutsMigrated == true) edit[scMigratedKey] = true
                if (pushedShortcuts && pushStartedAt > 0L) edit[scPushedAtKey] = pushStartedAt
                if (pendingDelSc.isNotEmpty()) {
                    val rem = decodeSet(edit[scTombKey]) - pendingDelSc
                    if (rem.isEmpty()) edit.remove(scTombKey) else edit[scTombKey] = encodeSet(rem)
                }
            }
            if (options.openTabs) {
                edit[tabsCursorKey] = nextCursors?.tabs ?: pulledCursor
                nextSyncedTabIds?.let { ids -> if (ids.isEmpty()) edit.remove(syncedTabIdsKey) else edit[syncedTabIdsKey] = encodeSet(ids) }
            }
            if (passwordsActive) {
                // Quarantine isolates poison-pill rows so the cursor always progresses for healthy credentials.
                edit[credCursorKey] = nextCursors?.credentials ?: pulledCursor
                if (pushedCredentials && pushStartedAt > 0L) edit[credPushedAtKey] = pushStartedAt
                val rem = decodeCredentialKeys(edit[credTombKey]) - pendingDelCred
                if (rem.isEmpty()) edit.remove(credTombKey) else edit[credTombKey] = encodeCredentialKeys(rem)
                edit.remove(SyncStoreKeys.LEGACY_DELETED_CREDENTIAL_KEYS)
                val nextQ = applyRes?.nextQuarantinedCredentials ?: emptyMap()
                if (nextQ.isEmpty()) edit.remove(credQuarantineKey) else edit[credQuarantineKey] = SyncStatusCodec.encodeQuarantine(nextQ)
            }
            if (autofillActive) {
                edit[afCursorKey] = nextCursors?.autofill ?: pulledCursor
                if (pushedAutofill && pushStartedAt > 0L) edit[afPushedAtKey] = pushStartedAt
                val rem = decodeSet(edit[afTombKey]) - pendingDelAf
                if (rem.isEmpty()) edit.remove(afTombKey) else edit[afTombKey] = encodeSet(rem)
                val nextQ = applyRes?.nextQuarantinedAutofill ?: emptyMap()
                if (nextQ.isEmpty()) edit.remove(afQuarantineKey) else edit[afQuarantineKey] = SyncStatusCodec.encodeQuarantine(nextQ)
            }
            if (passphraseChangedAt > 0L &&
                (!passwordsActive || rejectedCredentials == 0) &&
                (!autofillActive || rejectedAutofill == 0)
            ) edit.remove(passphraseChangedAtKey)
            applyRes?.mergedRemoteTabs?.let { tabs ->
                edit[remoteTabsKey] = encodeRemoteTabs(tabs)
                if (isDefaultProfile) edit.remove(SyncStoreKeys.LEGACY_REMOTE_TABS_JSON)
            }
            if (settingsRes != null && !settingsRes.decryptionFailed) {
                settingsRes.backupAt.takeIf { it > 0L }?.let { edit[settingsBackupAtKey] = it }
                val latestMod = edit[settingsLocalModKey] ?: 0L
                if (latestMod in 1L..runStartedAt) edit.remove(settingsLocalModKey)
            }
        }

        val decryptErr = settingsRes?.decryptionFailed == true
        val credQuarantineCount = applyRes?.nextQuarantinedCredentials?.size ?: existingCredQuarantine.size
        val afQuarantineCount = applyRes?.nextQuarantinedAutofill?.size ?: existingAfQuarantine.size
        val credWarnings = (applyRes?.undecryptableCredentials ?: 0) + localCredDecryptFailures + rejectedCredentials
        val afWarnings = (applyRes?.undecryptableAutofill ?: 0) + rejectedAutofill

        return Summary(
            pushed = pushed,
            newBookmarks = applyRes?.newBookmarksCount ?: 0,
            newCredentials = applyRes?.newCredentialsCount ?: 0,
            remoteTabsCount = applyRes?.mergedRemoteTabs?.size ?: 0,
            newShortcuts = applyRes?.newShortcutsCount ?: 0,
            newAutofillEntries = applyRes?.newAutofillCount ?: 0,
            undecryptableCredentials = applyRes?.undecryptableCredentials ?: 0,
            undecryptableAutofillEntries = applyRes?.undecryptableAutofill ?: 0,
            quarantinedCredentials = credQuarantineCount,
            quarantinedAutofillEntries = afQuarantineCount,
            localCredentialDecryptFailures = localCredDecryptFailures,
            rejectedCredentials = rejectedCredentials,
            rejectedAutofill = rejectedAutofill,
            backupDecryptionError = decryptErr,
            settingsNeedsPinUnlock = settingsRes?.needsPinUnlock == true,
            settingsUnrecoverableLegacyBackup = settingsRes?.unrecoverableLegacyBackup == true,
            settingsKeptLocalOverOlderRemote = settingsRes?.keptLocalOverOlderRemote == true,
            settingsUpdated = settingsRes?.applied == true,
            bookmarksSynced = options.bookmarks,
            tabsSynced = options.openTabs,
            shortcutsSynced = options.shortcuts,
            settingsSynced = options.settings && !decryptErr,
            autofillSynced = autofillActive && afWarnings == 0,
            autofillSkippedMissingPassphrase = autofillSkippedMissingPassphrase,
            passwordsSynced = passwordsActive && credWarnings == 0,
            passwordsSkippedMissingPassphrase = passwordsSkippedMissingPassphrase
        )
    }

    private suspend fun deviceId(): String {
        val existing = context.syncDataStore.data.first()[SyncStoreKeys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        context.syncDataStore.edit { prefs -> prefs[SyncStoreKeys.DEVICE_ID] = created }
        return created
    }
}
