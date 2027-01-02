package com.bansify.browser.sync.engine

import android.util.Log
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.decodeShortcutBackup
import com.bansify.browser.sync.engine.SyncCategoryCodecs.jsonObjectsEqual
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/**
 * Handles cross-device settings backup sync and one-time legacy shortcuts backup migration.
 *
 * Non-secret `settings` backups are consistently encrypted with the account-scoped portable key
 * (`passphrase = null`) so settings stay in sync even before a secondary device unlocks its
 * Sync PIN vault. Pre-existing PIN-encrypted backups are decrypted via fallback and transparently
 * re-encrypted with the account-scoped key.
 */
internal class SyncSettingsBackupCoordinator(
    private val repository: BrowserRepository
) {
    sealed interface LegacyMigrationResult {
        data object NoBackup : LegacyMigrationResult
        data class Migrated(val inserted: Int) : LegacyMigrationResult
        data class Failed(val reason: String) : LegacyMigrationResult
    }

    data class SettingsSyncResult(
        val backupAt: Long,
        val applied: Boolean,
        val decryptionFailed: Boolean,
        val needsPinUnlock: Boolean = false,
        val unrecoverableLegacyBackup: Boolean = false,
        val pushed: Boolean = false,
        val keptLocalOverOlderRemote: Boolean = false
    )

    suspend fun migrateLegacyShortcutsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        localShortcuts: List<ShortcutEntity>,
        locallyDeletedUrls: Set<String>
    ): LegacyMigrationResult {
        val backupKind = SyncApi.backupKindForProfile("shortcuts", profileId)
        val remoteBackupResult = try {
            SyncApi.getBackup(token, backupKind)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            Log.w("SyncEngine", "Legacy shortcuts backup migration read failed", t)
            return LegacyMigrationResult.Failed("network_error")
        }
        if (remoteBackupResult.isFailure) {
            val err = remoteBackupResult.exceptionOrNull()
            if (err is CancellationException) throw err
            Log.w("SyncEngine", "Legacy shortcuts backup fetch failed", err)
            return LegacyMigrationResult.Failed("fetch_failed")
        }
        val remoteBackup = remoteBackupResult.getOrNull() ?: return LegacyMigrationResult.NoBackup
        if (remoteBackup.data.isBlank()) return LegacyMigrationResult.NoBackup

        val decrypted = SyncCrypto.decryptFromSync(remoteBackup.data, accountId, null, accountEmail)
            ?: (if (!syncPassphrase.isNullOrBlank()) {
                SyncCrypto.decryptFromSync(remoteBackup.data, accountId, syncPassphrase, accountEmail)
            } else {
                null
            })
            ?: return LegacyMigrationResult.Failed("decrypt_failed")

        if (decrypted.isBlank()) return LegacyMigrationResult.NoBackup
        val decoded = decodeShortcutBackup(decrypted)
        val normalizedDeleted = locallyDeletedUrls.map(::canonicalShortcutUrl).toSet()
        val existingUrls = localShortcuts.map { canonicalShortcutUrl(it.url) }.toSet()
        val baseTs = remoteBackup.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        var inserted = 0
        decoded.items.forEachIndexed { idx, item ->
            val norm = canonicalShortcutUrl(item.url)
            if (norm.isBlank() || norm in existingUrls || norm in normalizedDeleted) return@forEachIndexed
            if (norm in decoded.tombstones) return@forEachIndexed
            repository.addShortcut(
                title = item.title,
                url = item.url,
                accentColor = item.colorHex,
                profileId = profileId,
                sortOrder = localShortcuts.size + idx,
                updatedAt = baseTs
            )
            inserted++
        }
        return LegacyMigrationResult.Migrated(inserted)
    }

    suspend fun syncSettingsBackup(
        token: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        profileId: String,
        lastAppliedAt: Long,
        localModifiedAt: Long = 0L,
        forceReupload: Boolean = false
    ): SettingsSyncResult {
        val backupKind = SyncApi.backupKindForProfile("settings", profileId)
        val remoteBackup = SyncApi.getBackup(token, backupKind).getOrThrow()
        var remoteDecryptedJson: String? = null
        var decryptedWithPassphrase = false
        var applied = false
        var keptLocalOverOlderRemote = false
        val hasPassphrase = !syncPassphrase.isNullOrBlank()

        if (!forceReupload && remoteBackup != null && remoteBackup.data.isNotBlank()) {
            val withAccountKey = SyncCrypto.decryptFromSync(remoteBackup.data, accountId, null, accountEmail)
            if (withAccountKey != null) {
                remoteDecryptedJson = withAccountKey
            } else if (hasPassphrase) {
                val withPinKey = SyncCrypto.decryptFromSync(remoteBackup.data, accountId, syncPassphrase, accountEmail)
                if (withPinKey != null) {
                    remoteDecryptedJson = withPinKey
                    decryptedWithPassphrase = true
                }
            }

            if (remoteDecryptedJson == null) {
                return SettingsSyncResult(
                    backupAt = lastAppliedAt,
                    applied = false,
                    decryptionFailed = true,
                    needsPinUnlock = !hasPassphrase,
                    unrecoverableLegacyBackup = hasPassphrase,
                    pushed = false
                )
            }

            val remoteIsNewerThanLastApplied = remoteBackup.updatedAt > lastAppliedAt
            val localChangedFreshlyOnFirstSync = lastAppliedAt == 0L && localModifiedAt > 0L
            val localNewerThanRemote = localModifiedAt > 0L && localModifiedAt >= remoteBackup.updatedAt
            if (remoteIsNewerThanLastApplied && remoteDecryptedJson.isNotBlank()) {
                if (localChangedFreshlyOnFirstSync || localNewerThanRemote) {
                    keptLocalOverOlderRemote = true
                } else {
                    val obj = runCatching { JSONObject(remoteDecryptedJson) }.getOrNull()
                    if (obj != null) {
                        repository.updateSettings { cur -> SyncSettingsCodec.applyRemote(cur, obj) }
                        applied = true
                    }
                }
            }
        }

        val current = repository.settings.first()
        val payload = SyncSettingsCodec.encode(current)
        val payloadStr = payload.toString()
        val remoteVersion = if (!remoteDecryptedJson.isNullOrBlank()) {
            runCatching { JSONObject(remoteDecryptedJson).optInt("v", 1) }.getOrDefault(1)
        } else 0
        val sameAsRemote = !forceReupload &&
            !remoteDecryptedJson.isNullOrBlank() &&
            remoteVersion == SyncSettingsCodec.SCHEMA_VERSION &&
            (remoteDecryptedJson == payloadStr ||
                runCatching { jsonObjectsEqual(JSONObject(remoteDecryptedJson), payload) }.getOrDefault(false))
        if (remoteBackup != null && sameAsRemote && !decryptedWithPassphrase) {
            return SettingsSyncResult(
                backupAt = remoteBackup.updatedAt,
                applied = applied,
                decryptionFailed = false,
                pushed = false,
                keptLocalOverOlderRemote = keptLocalOverOlderRemote
            )
        }

        // Always encrypt non-secret settings with the account-scoped portable key so every device syncs cleanly.
        val env = SyncCrypto.encryptForSync(payloadStr, accountId, passphrase = null, accountEmail = accountEmail)
        val expectedTs = if (forceReupload) null else (remoteBackup?.updatedAt ?: 0L)
        val putRes = SyncApi.putBackupWithMeta(
            token = token,
            kind = backupKind,
            encryptedPayload = env.cipherField,
            version = SyncSettingsCodec.SCHEMA_VERSION,
            expectedUpdatedAt = expectedTs
        ).getOrThrow()

        if (putRes.conflict) {
            // Another device updated settings concurrently; retry once against the fresh snapshot.
            val latestRemote = SyncApi.getBackup(token, backupKind).getOrThrow()
            val retryExpected = latestRemote?.updatedAt
            if (latestRemote != null && latestRemote.data.isNotBlank()) {
                val freshJson = SyncCrypto.decryptFromSync(latestRemote.data, accountId, null, accountEmail)
                    ?: if (hasPassphrase) SyncCrypto.decryptFromSync(latestRemote.data, accountId, syncPassphrase, accountEmail) else null
                if (freshJson != null && !keptLocalOverOlderRemote && localModifiedAt < latestRemote.updatedAt) {
                    runCatching { JSONObject(freshJson) }.getOrNull()?.let { obj ->
                        repository.updateSettings { cur -> SyncSettingsCodec.applyRemote(cur, obj) }
                        return SettingsSyncResult(
                            backupAt = latestRemote.updatedAt,
                            applied = true,
                            decryptionFailed = false,
                            pushed = false
                        )
                    }
                }
            }
            val retryRes = SyncApi.putBackupWithMeta(
                token = token,
                kind = backupKind,
                encryptedPayload = env.cipherField,
                version = SyncSettingsCodec.SCHEMA_VERSION,
                expectedUpdatedAt = retryExpected
            ).getOrThrow()
            return SettingsSyncResult(
                backupAt = retryRes.updatedAt.takeIf { it > 0L } ?: lastAppliedAt,
                applied = applied,
                decryptionFailed = false,
                pushed = !retryRes.conflict,
                keptLocalOverOlderRemote = keptLocalOverOlderRemote
            )
        }

        return SettingsSyncResult(
            backupAt = putRes.updatedAt,
            applied = applied,
            decryptionFailed = false,
            pushed = true,
            keptLocalOverOlderRemote = keptLocalOverOlderRemote
        )
    }
}
