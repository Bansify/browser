package com.bansify.browser.sync.engine

import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.SavedAddressStore
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine.SyncOptions
import com.bansify.browser.sync.SyncQuarantineEntry
import com.bansify.browser.sync.SyncStatusCodec
import com.bansify.browser.sync.SyncedRemoteTab
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalBookmarkUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.decodeRemoteTabs

/** Applies pulled server records into local repositories, quarantines undecryptable rows, and merges open tabs. */
internal class SyncPullApplier(
    private val repository: BrowserRepository,
    private val settingsBackup: SyncSettingsBackupCoordinator
) {
    data class PullApplyResult(
        val newBookmarksCount: Int,
        val newShortcutsCount: Int,
        val newCredentialsCount: Int,
        val newAutofillCount: Int,
        val undecryptableCredentials: Int,
        val undecryptableAutofill: Int,
        val newlyQuarantinedCredentials: Int,
        val newlyQuarantinedAutofill: Int,
        val nextQuarantinedCredentials: Map<String, SyncQuarantineEntry>,
        val nextQuarantinedAutofill: Map<String, SyncQuarantineEntry>,
        val markShortcutsMigrated: Boolean,
        val justPulledBookmarkUrls: Set<String>,
        val justPulledShortcutUrls: Set<String>,
        val justPulledCredentialKeys: Set<Pair<String, String>>,
        val failedCredentialKeys: Set<Pair<String, String>>,
        val justPulledAutofillIds: Set<String>,
        val failedAutofillSyncIds: Set<String>,
        val mergedRemoteTabs: List<SyncedRemoteTab>?
    )

    suspend fun apply(
        token: String,
        pulled: SyncApi.Pulled,
        options: SyncOptions,
        autofillActive: Boolean,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        cleanProfileId: String,
        deviceId: String,
        existingRemoteTabsRaw: String?,
        shortcutsAlreadyMigrated: Boolean,
        addressStore: SavedAddressStore?,
        pendingDeletedBookmarks: Set<String>,
        pendingDeletedShortcuts: Set<String>,
        pendingDeletedCredentials: Set<Pair<String, String>>,
        pendingDeletedAutofill: Set<String>,
        quarantinedCredentials: Map<String, SyncQuarantineEntry> = emptyMap(),
        quarantinedAutofill: Map<String, SyncQuarantineEntry> = emptyMap()
    ): PullApplyResult {
        val localBookmarks = if (options.bookmarks) repository.getBookmarksForProfile(cleanProfileId) else emptyList()
        val localShortcuts = if (options.shortcuts) repository.getShortcutsForProfile(cleanProfileId) else emptyList()
        val localCredentials = if (options.passwords) repository.getCredentialsForProfile(cleanProfileId) else emptyList()
        val localAddresses = if (autofillActive) addressStore!!.getAddressesSnapshot(cleanProfileId) else emptyList()

        val pulledBookmarks = pulled.bookmarks.filter { SyncApi.belongsToProfile(it.id, cleanProfileId) }
        val pulledShortcuts = pulled.shortcuts.filter { SyncApi.belongsToProfile(it.id, cleanProfileId) }
        val pulledCredentials = pulled.credentials.filter { SyncApi.belongsToProfile(it.id, cleanProfileId) }
        val pulledAutofill = pulled.autofill.filter { SyncApi.belongsToProfile(it.id, cleanProfileId) }

        val (newBm, justBm) = applyBookmarks(options, cleanProfileId, localBookmarks, pulledBookmarks, pendingDeletedBookmarks)
        val (newSc, justSc, migrated) = applyShortcuts(
            token, accountId, syncPassphrase, accountEmail, options, cleanProfileId,
            shortcutsAlreadyMigrated, localShortcuts, pulledShortcuts, pendingDeletedShortcuts
        )
        val credRes = applyCredentials(
            accountId, syncPassphrase, accountEmail, options, cleanProfileId,
            localCredentials, pulledCredentials, pendingDeletedCredentials, quarantinedCredentials
        )
        val afRes = applyAutofill(
            accountId, syncPassphrase, accountEmail, autofillActive, cleanProfileId,
            addressStore, localAddresses, pulledAutofill, pendingDeletedAutofill, quarantinedAutofill
        )
        val mergedTabs = if (options.openTabs) {
            mergeRemoteTabs(pulled, cleanProfileId, deviceId, existingRemoteTabsRaw)
        } else null

        return PullApplyResult(
            newBookmarksCount = newBm,
            newShortcutsCount = newSc,
            newCredentialsCount = credRes.inserted,
            newAutofillCount = afRes.inserted,
            undecryptableCredentials = credRes.undecryptable,
            undecryptableAutofill = afRes.undecryptable,
            newlyQuarantinedCredentials = credRes.newlyQuarantined,
            newlyQuarantinedAutofill = afRes.newlyQuarantined,
            nextQuarantinedCredentials = credRes.nextQuarantine,
            nextQuarantinedAutofill = afRes.nextQuarantine,
            markShortcutsMigrated = migrated,
            justPulledBookmarkUrls = justBm,
            justPulledShortcutUrls = justSc,
            justPulledCredentialKeys = credRes.justPulledKeys,
            failedCredentialKeys = credRes.failedKeys,
            justPulledAutofillIds = afRes.justPulledIds,
            failedAutofillSyncIds = afRes.failedIds,
            mergedRemoteTabs = mergedTabs
        )
    }

    private suspend fun applyBookmarks(
        options: SyncOptions,
        profileId: String,
        local: List<BookmarkEntity>,
        pulled: List<SyncApi.RemoteBookmark>,
        deleted: Set<String>
    ): Pair<Int, Set<String>> {
        if (!options.bookmarks) return 0 to emptySet()
        val plan = SyncMergePlanner.planBookmarkMerge(local, pulled, deleted)
        val justPulled = mutableSetOf<String>()
        plan.idsToDeleteLocally.forEach { repository.deleteBookmark(it) }
        plan.toInsert.forEach { remote ->
            val remoteTs = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            repository.addBookmark(
                title = remote.title.ifBlank { remote.url },
                url = remote.url,
                folder = remote.folder.ifBlank { "Mobile bookmarks" },
                profileId = profileId,
                createdAt = remoteTs,
                updatedAt = remoteTs
            )
            justPulled.add(canonicalBookmarkUrl(remote.url))
        }
        plan.toUpdate.forEach { (item, remote) ->
            val remoteTs = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            repository.updateBookmark(
                item.copy(
                    title = remote.title.ifBlank { item.title },
                    folder = remote.folder.ifBlank { item.folder },
                    createdAt = item.createdAt.takeIf { it > 0L } ?: remoteTs,
                    updatedAt = remoteTs,
                    profileId = profileId
                ),
                preserveUpdatedAt = true
            )
            justPulled.add(canonicalBookmarkUrl(remote.url))
        }
        return plan.toInsert.size to justPulled
    }

    private suspend fun applyShortcuts(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        options: SyncOptions,
        profileId: String,
        alreadyMigrated: Boolean,
        local: List<ShortcutEntity>,
        pulled: List<SyncApi.RemoteShortcut>,
        deleted: Set<String>
    ): Triple<Int, Set<String>, Boolean> {
        if (!options.shortcuts) return Triple(0, emptySet(), alreadyMigrated)
        var migrated = alreadyMigrated
        var inserted = 0
        if (pulled.isNotEmpty()) {
            migrated = true
        } else if (!alreadyMigrated) {
            when (
                val res = settingsBackup.migrateLegacyShortcutsBackup(
                    token, accountId, syncPassphrase, accountEmail, profileId, local, deleted
                )
            ) {
                is SyncSettingsBackupCoordinator.LegacyMigrationResult.NoBackup -> {
                    migrated = true
                }
                is SyncSettingsBackupCoordinator.LegacyMigrationResult.Migrated -> {
                    inserted += res.inserted
                    migrated = true
                }
                is SyncSettingsBackupCoordinator.LegacyMigrationResult.Failed -> {
                    // Never mark migrated on decrypt/network failure; retry on the next sync.
                    migrated = false
                }
            }
        }
        val refreshedLocal = if (migrated && !alreadyMigrated) repository.getShortcutsForProfile(profileId) else local
        val plan = SyncMergePlanner.planShortcutEntryMerge(refreshedLocal, pulled, deleted)
        val justPulled = mutableSetOf<String>()
        plan.idsToDeleteLocally.forEach { repository.deleteShortcut(it) }
        plan.toInsert.forEach { remote ->
            repository.addShortcut(
                title = remote.title.ifBlank { remote.url },
                url = remote.url,
                accentColor = if (remote.accentColor != 0L) remote.accentColor else 0xFF4285F4L,
                profileId = profileId,
                sortOrder = remote.position,
                updatedAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
            justPulled.add(canonicalShortcutUrl(remote.url))
        }
        plan.toUpdate.forEach { (item, remote) ->
            repository.updateShortcut(
                item.copy(
                    title = remote.title.ifBlank { item.title },
                    url = remote.url.ifBlank { item.url },
                    accentColor = if (remote.accentColor != 0L) remote.accentColor else item.accentColor,
                    sortOrder = remote.position,
                    updatedAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    profileId = profileId
                ),
                preserveUpdatedAt = true
            )
            justPulled.add(canonicalShortcutUrl(remote.url))
        }
        return Triple(inserted + plan.toInsert.size, justPulled, migrated)
    }

    private data class CredentialApplyRes(
        val inserted: Int = 0,
        val undecryptable: Int = 0,
        val newlyQuarantined: Int = 0,
        val nextQuarantine: Map<String, SyncQuarantineEntry> = emptyMap(),
        val justPulledKeys: Set<Pair<String, String>> = emptySet(),
        val failedKeys: Set<Pair<String, String>> = emptySet()
    )

    private suspend fun applyCredentials(
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        options: SyncOptions,
        profileId: String,
        local: List<CredentialEntity>,
        pulled: List<SyncApi.RemoteCredential>,
        deleted: Set<Pair<String, String>>,
        existingQuarantine: Map<String, SyncQuarantineEntry>
    ): CredentialApplyRes {
        if (!options.passwords) return CredentialApplyRes(nextQuarantine = existingQuarantine)
        val nextQuarantine = existingQuarantine.toMutableMap()
        // Drop quarantine entries for tombstoned rows.
        pulled.filter { it.deleted }.forEach { nextQuarantine.remove(it.id) }

        val plan = SyncMergePlanner.planCredentialMerge(local, pulled, deleted)
        plan.idsToDeleteLocally.forEach { repository.deleteCredential(it) }
        val justPulled = mutableSetOf<Pair<String, String>>()
        val failed = mutableSetOf<Pair<String, String>>()
        var inserted = 0
        var undecryptable = 0
        var newlyQuarantined = 0

        fun decryptPortableOrQuarantine(remote: SyncApi.RemoteCredential): String? {
            val cipherHash = SyncStatusCodec.cipherShortHash(remote.passwordCipher)
            val prev = existingQuarantine[remote.id]
            if (isSameQuarantinedVersion(prev, remote.updatedAt, cipherHash)) {
                return null
            }
            // Never fall back to device-local Android Keystore decrypt for remote rows.
            if (!SyncCrypto.isPortableEnvelope(remote.passwordCipher)) {
                nextQuarantine[remote.id] = SyncQuarantineEntry(
                    id = remote.id,
                    updatedAt = remote.updatedAt,
                    cipherHash = cipherHash,
                    reason = "non_portable_cipher"
                )
                newlyQuarantined++
                return null
            }
            val plain = SyncCrypto.decryptFromSync(remote.passwordCipher, accountId, syncPassphrase, accountEmail)
            if (plain.isNullOrEmpty()) {
                nextQuarantine[remote.id] = SyncQuarantineEntry(
                    id = remote.id,
                    updatedAt = remote.updatedAt,
                    cipherHash = cipherHash,
                    reason = "decrypt_failed"
                )
                newlyQuarantined++
                return null
            }
            nextQuarantine.remove(remote.id)
            return plain
        }

        plan.toInsert.forEach { remote ->
            val plain = decryptPortableOrQuarantine(remote)
            if (!plain.isNullOrEmpty()) {
                val enc = runCatching { PasswordCrypto.encrypt(plain) }.getOrNull()
                if (enc != null) {
                    repository.insertCredential(
                        CredentialEntity(
                            origin = remote.origin,
                            username = remote.username,
                            passwordCipher = enc.cipherBase64,
                            iv = enc.ivBase64,
                            createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            profileId = profileId
                        ),
                        profileId = profileId
                    )
                    justPulled.add(remote.origin.trim() to remote.username.trim())
                    inserted++
                }
            } else {
                undecryptable++
                failed.add(remote.origin.trim() to remote.username.trim())
            }
        }
        plan.toUpdate.forEach { (item, remote) ->
            val plain = decryptPortableOrQuarantine(remote)
            if (!plain.isNullOrEmpty()) {
                if (PasswordCrypto.decrypt(item.passwordCipher, item.iv) != plain) {
                    runCatching { PasswordCrypto.encrypt(plain) }.getOrNull()?.let { enc ->
                        repository.updateCredential(
                            item.copy(
                                passwordCipher = enc.cipherBase64,
                                iv = enc.ivBase64,
                                createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
                justPulled.add(remote.origin.trim() to remote.username.trim())
            } else {
                undecryptable++
                failed.add(remote.origin.trim() to remote.username.trim())
            }
        }
        return CredentialApplyRes(inserted, undecryptable, newlyQuarantined, nextQuarantine, justPulled, failed)
    }

    private data class AutofillApplyRes(
        val inserted: Int = 0,
        val undecryptable: Int = 0,
        val newlyQuarantined: Int = 0,
        val nextQuarantine: Map<String, SyncQuarantineEntry> = emptyMap(),
        val justPulledIds: Set<String> = emptySet(),
        val failedIds: Set<String> = emptySet()
    )

    private fun applyAutofill(
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        autofillActive: Boolean,
        profileId: String,
        addressStore: SavedAddressStore?,
        local: List<SavedAddress>,
        pulled: List<SyncApi.RemoteAutofill>,
        deleted: Set<String>,
        existingQuarantine: Map<String, SyncQuarantineEntry>
    ): AutofillApplyRes {
        if (!autofillActive || addressStore == null) return AutofillApplyRes(nextQuarantine = existingQuarantine)
        val nextQuarantine = existingQuarantine.toMutableMap()
        pulled.filter { it.deleted }.forEach { nextQuarantine.remove(it.id) }

        val plan = SyncMergePlanner.planAutofillMerge(local, pulled, deleted, profileId)
        plan.idsToDeleteLocally.forEach { addressStore.deleteAddress(it) }
        val justPulled = mutableSetOf<String>()
        val failed = mutableSetOf<String>()
        var inserted = 0
        var undecryptable = 0
        var newlyQuarantined = 0

        fun decryptAndDecode(remote: SyncApi.RemoteAutofill, targetLocalId: String): SavedAddress? {
            val cipherHash = SyncStatusCodec.cipherShortHash(remote.valueCipher)
            val prev = existingQuarantine[remote.id]
            if (isSameQuarantinedVersion(prev, remote.updatedAt, cipherHash)) {
                return null
            }
            if (!SyncCrypto.isPortableEnvelope(remote.valueCipher)) {
                nextQuarantine[remote.id] = SyncQuarantineEntry(
                    id = remote.id,
                    updatedAt = remote.updatedAt,
                    cipherHash = cipherHash,
                    reason = "non_portable_cipher"
                )
                newlyQuarantined++
                return null
            }
            val decoded = SyncCrypto.decryptFromSync(remote.valueCipher, accountId, syncPassphrase, accountEmail)
                ?.let { SavedAddressStore.decodeFromSync(it, targetLocalId, remote.updatedAt) }
            if (decoded == null) {
                nextQuarantine[remote.id] = SyncQuarantineEntry(
                    id = remote.id,
                    updatedAt = remote.updatedAt,
                    cipherHash = cipherHash,
                    reason = "decrypt_failed"
                )
                newlyQuarantined++
                return null
            }
            nextQuarantine.remove(remote.id)
            return decoded
        }

        plan.toInsert.forEach { remote ->
            val decoded = decryptAndDecode(remote, remote.id)
            if (decoded != null) {
                addressStore.upsertFromSync(decoded)
                justPulled.add(decoded.id)
                inserted++
            } else {
                undecryptable++
                failed.add(remote.id)
            }
        }
        plan.toUpdate.forEach { (item, remote) ->
            val decoded = decryptAndDecode(remote, item.id)
            if (decoded != null) {
                addressStore.upsertFromSync(decoded.copy(id = item.id))
                justPulled.add(item.id)
            } else {
                undecryptable++
                failed.add(remote.id)
            }
        }
        return AutofillApplyRes(inserted, undecryptable, newlyQuarantined, nextQuarantine, justPulled, failed)
    }

    private fun mergeRemoteTabs(
        pulled: SyncApi.Pulled,
        profileId: String,
        deviceId: String,
        existingRaw: String?
    ): List<SyncedRemoteTab> {
        val deviceNames = pulled.devices.associate { d ->
            d.id.substringAfter(':', d.id) to d.name.ifBlank { "Other device" }
        }
        val existing = decodeRemoteTabs(existingRaw)
            .filter { belongsToRemoteTabProfile(it.deviceId, profileId) }
            .associateBy { it.id }
            .toMutableMap()
        pulled.tabs.forEach { tab ->
            if (tab.deviceId == deviceId || !belongsToRemoteTabProfile(tab.deviceId, profileId)) return@forEach
            if (tab.deleted || tab.url.isBlank()) {
                existing.remove(tab.id)
            } else {
                existing[tab.id] = SyncedRemoteTab(
                    id = tab.id,
                    deviceId = tab.deviceId,
                    deviceName = deviceNames[tab.deviceId] ?: "Other device",
                    url = tab.url,
                    title = tab.title.ifBlank { tab.url },
                    updatedAt = tab.updatedAt
                )
            }
        }
        return existing.values.sortedByDescending { it.updatedAt }.take(60)
    }

    private fun belongsToRemoteTabProfile(remoteDeviceId: String, profileId: String): Boolean {
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        return if (SyncStoreKeys.isDefaultProfile(cleanProfile)) {
            remoteDeviceId.endsWith("_$cleanProfile") || !remoteDeviceId.contains("_profile_")
        } else {
            remoteDeviceId.endsWith("_$cleanProfile")
        }
    }

    companion object {
        internal fun isSameQuarantinedVersion(
            entry: SyncQuarantineEntry?,
            remoteUpdatedAt: Long,
            cipherHash: String
        ): Boolean = entry != null && entry.updatedAt == remoteUpdatedAt && entry.cipherHash == cipherHash
    }
}
