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
import com.bansify.browser.sync.SyncedRemoteTab
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalBookmarkUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.decodeRemoteTabs

/** Applies pulled server records into local repositories and merges remote open tabs. */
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
        pendingDeletedAutofill: Set<String>
    ): PullApplyResult {
        val localBookmarks = if (options.bookmarks) repository.getBookmarksForProfile(cleanProfileId) else emptyList()
        val localShortcuts = if (options.shortcuts) repository.getShortcutsForProfile(cleanProfileId) else emptyList()
        val localCredentials = if (options.passwords) repository.getCredentialsForProfile(cleanProfileId) else emptyList()
        val localAddresses = if (autofillActive) addressStore!!.getAddressesSnapshot() else emptyList()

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
            localCredentials, pulledCredentials, pendingDeletedCredentials
        )
        val afRes = applyAutofill(
            accountId, syncPassphrase, accountEmail, autofillActive, cleanProfileId,
            addressStore, localAddresses, pulledAutofill, pendingDeletedAutofill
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
            repository.addBookmark(
                title = remote.title.ifBlank { remote.url },
                url = remote.url,
                folder = remote.folder.ifBlank { "Mobile bookmarks" },
                profileId = profileId,
                createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
            justPulled.add(canonicalBookmarkUrl(remote.url))
        }
        plan.toUpdate.forEach { (item, remote) ->
            repository.updateBookmark(
                item.copy(
                    title = remote.title.ifBlank { item.title },
                    folder = remote.folder.ifBlank { item.folder },
                    createdAt = remote.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    profileId = profileId
                )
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
            inserted += settingsBackup.migrateLegacyShortcutsBackup(
                token, accountId, syncPassphrase, accountEmail, profileId, local, deleted
            )
            migrated = true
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
        deleted: Set<Pair<String, String>>
    ): CredentialApplyRes {
        if (!options.passwords) return CredentialApplyRes()
        val plan = SyncMergePlanner.planCredentialMerge(local, pulled, deleted)
        plan.idsToDeleteLocally.forEach { repository.deleteCredential(it) }
        val justPulled = mutableSetOf<Pair<String, String>>()
        val failed = mutableSetOf<Pair<String, String>>()
        var inserted = 0
        var undecryptable = 0

        fun decrypt(remote: SyncApi.RemoteCredential): String? =
            if (SyncCrypto.isPortableEnvelope(remote.passwordCipher)) {
                SyncCrypto.decryptFromSync(remote.passwordCipher, accountId, syncPassphrase, accountEmail)
            } else {
                PasswordCrypto.decrypt(remote.passwordCipher, remote.iv)
            }

        plan.toInsert.forEach { remote ->
            val plain = decrypt(remote)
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
            val plain = decrypt(remote)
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
        return CredentialApplyRes(inserted, undecryptable, justPulled, failed)
    }

    private data class AutofillApplyRes(
        val inserted: Int = 0,
        val undecryptable: Int = 0,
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
        deleted: Set<String>
    ): AutofillApplyRes {
        if (!autofillActive || addressStore == null) return AutofillApplyRes()
        val plan = SyncMergePlanner.planAutofillMerge(local, pulled, deleted, profileId)
        plan.idsToDeleteLocally.forEach { addressStore.deleteAddress(it) }
        val justPulled = mutableSetOf<String>()
        val failed = mutableSetOf<String>()
        var inserted = 0
        var undecryptable = 0

        plan.toInsert.forEach { remote ->
            val decoded = SyncCrypto.decryptFromSync(remote.valueCipher, accountId, syncPassphrase, accountEmail)
                ?.let { SavedAddressStore.decodeFromSync(it, remote.id, remote.updatedAt) }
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
            val decoded = SyncCrypto.decryptFromSync(remote.valueCipher, accountId, syncPassphrase, accountEmail)
                ?.let { SavedAddressStore.decodeFromSync(it, item.id, remote.updatedAt) }
            if (decoded != null) {
                addressStore.upsertFromSync(decoded.copy(id = item.id))
                justPulled.add(item.id)
            } else {
                undecryptable++
                failed.add(remote.id)
            }
        }
        return AutofillApplyRes(inserted, undecryptable, justPulled, failed)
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
}
