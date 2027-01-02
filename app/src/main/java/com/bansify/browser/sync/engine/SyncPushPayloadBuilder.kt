package com.bansify.browser.sync.engine

import android.util.Log
import com.bansify.browser.data.BrowserRepository
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.SavedAddressStore
import com.bansify.browser.data.SyncCrypto
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine.SyncOptions
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalBookmarkUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.filterDeltaAutofill
import com.bansify.browser.sync.engine.SyncCategoryCodecs.filterDeltaBookmarks
import com.bansify.browser.sync.engine.SyncCategoryCodecs.filterDeltaCredentials
import com.bansify.browser.sync.engine.SyncCategoryCodecs.filterDeltaShortcuts

/** Builds delta push payloads (plus tombstones) for bookmarks, shortcuts, open tabs, credentials, and autofill. */
internal class SyncPushPayloadBuilder(
    private val repository: BrowserRepository
) {
    data class PushBundle(
        val bookmarks: List<SyncApi.PushBookmark>,
        val shortcuts: List<SyncApi.PushShortcut>,
        val tabs: List<SyncApi.PushTab>,
        val credentials: List<SyncApi.PushCredential>,
        val autofill: List<SyncApi.PushAutofill>,
        val nextSyncedTabIds: Set<String>?,
        val localDecryptFailures: Int = 0
    ) {
        val hasAny: Boolean
            get() = bookmarks.isNotEmpty() || shortcuts.isNotEmpty() || tabs.isNotEmpty() ||
                credentials.isNotEmpty() || autofill.isNotEmpty()
    }

    suspend fun build(
        options: SyncOptions,
        autofillActive: Boolean,
        cleanProfileId: String,
        accountId: String,
        syncPassphrase: String?,
        accountEmail: String,
        pushStartedAt: Long,
        passphraseChangedAt: Long,
        bookmarksPushedAt: Long,
        shortcutsPushedAt: Long,
        credentialsPushedAt: Long,
        autofillPushedAt: Long,
        shortcutsAlreadyMigrated: Boolean,
        markShortcutsMigrated: Boolean,
        prevSyncedTabIds: Set<String>,
        addressStore: SavedAddressStore?,
        applyRes: SyncPullApplier.PullApplyResult,
        pendingDeletedBookmarks: Set<String>,
        pendingDeletedShortcuts: Set<String>,
        pendingDeletedCredentials: Set<Pair<String, String>>,
        pendingDeletedAutofill: Set<String>
    ): PushBundle {
        val bookmarksAfter = if (options.bookmarks) repository.getBookmarksForProfile(cleanProfileId) else emptyList()
        val shortcutsAfter = if (options.shortcuts) repository.getShortcutsForProfile(cleanProfileId) else emptyList()
        val tabsAfter = if (options.openTabs) repository.loadSavedTabs(cleanProfileId) else emptyList()
        val credsAfter = if (options.passwords) repository.getCredentialsForProfile(cleanProfileId) else emptyList()
        val addressesAfter = if (autofillActive) addressStore!!.getAddressesSnapshot(cleanProfileId) else emptyList()

        val effBmAt = if (bookmarksPushedAt > 0L) bookmarksPushedAt else 0L
        val effScAt = if (!shortcutsAlreadyMigrated && markShortcutsMigrated) 0L else shortcutsPushedAt
        val effCredAt = if (passphraseChangedAt > credentialsPushedAt) 0L else credentialsPushedAt
        val effAfAt = if (passphraseChangedAt > autofillPushedAt) 0L else autofillPushedAt

        val pushBookmarks = buildList {
            if (options.bookmarks) {
                filterDeltaBookmarks(bookmarksAfter, effBmAt)
                    .filterNot { canonicalBookmarkUrl(it.url) in applyRes.justPulledBookmarkUrls }
                    .let { addAll(SyncApi.pushBookmarksFromLocal(it, cleanProfileId)) }
                pendingDeletedBookmarks.forEach { url ->
                    add(SyncApi.PushBookmark(SyncApi.bookmarkTombstoneId(url, cleanProfileId), url, "", "", true, pushStartedAt))
                }
            }
        }

        val pushShortcuts = buildList {
            if (options.shortcuts) {
                filterDeltaShortcuts(shortcutsAfter, effScAt)
                    .filterNot { canonicalShortcutUrl(it.url) in applyRes.justPulledShortcutUrls }
                    .forEach { s ->
                        add(
                            SyncApi.PushShortcut(
                                id = SyncApi.shortcutSyncId(s.url, cleanProfileId),
                                url = s.url,
                                title = s.title,
                                accentColor = s.accentColor,
                                position = s.sortOrder,
                                deleted = false,
                                updatedAt = s.updatedAt.takeIf { it > 0L } ?: pushStartedAt
                            )
                        )
                    }
                pendingDeletedShortcuts.forEach { url ->
                    add(SyncApi.PushShortcut(SyncApi.shortcutTombstoneId(url, cleanProfileId), url, "", 0L, 0, true, pushStartedAt))
                }
            }
        }

        var nextTabIds: Set<String>? = null
        val pushTabs = if (options.openTabs) {
            val currentIds = tabsAfter.map { it.tabId }.filter { it.isNotBlank() }.toSet()
            nextTabIds = currentIds
            buildList {
                tabsAfter.forEach { t ->
                    add(SyncApi.PushTab(t.tabId, t.url, t.title, t.sortOrder, false, t.lastAccessedAt))
                }
                (prevSyncedTabIds - currentIds).forEach { closedId ->
                    add(SyncApi.PushTab(closedId, "", "", 0, true, pushStartedAt))
                }
            }
        } else emptyList()

        var localDecryptFailures = 0
        val pushCredentials = buildList {
            if (options.passwords) {
                filterDeltaCredentials(credsAfter, effCredAt)
                    .filterNot { (it.origin.trim() to it.username.trim()) in applyRes.justPulledCredentialKeys }
                    .forEach { cred ->
                        val key = cred.origin.trim() to cred.username.trim()
                        if (key in applyRes.failedCredentialKeys) return@forEach
                        val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                        if (!plain.isNullOrEmpty()) {
                            val env = SyncCrypto.encryptForSync(plain, accountId, syncPassphrase, accountEmail)
                            add(
                                SyncApi.PushCredential(
                                    id = SyncApi.credentialSyncId(cred.origin, cred.username, cleanProfileId),
                                    origin = cred.origin,
                                    username = cred.username,
                                    passwordCipher = env.cipherField,
                                    iv = env.ivField,
                                    deleted = false,
                                    updatedAt = maxOf(cred.createdAt, passphraseChangedAt)
                                )
                            )
                        } else {
                            localDecryptFailures++
                        }
                    }
                if (localDecryptFailures > 0) {
                    Log.w("SyncEngine", "Skipped $localDecryptFailures local credential(s) due to keystore decrypt failure")
                }
                pendingDeletedCredentials.forEach { (origin, username) ->
                    if ((origin to username) in applyRes.failedCredentialKeys) return@forEach
                    add(
                        SyncApi.PushCredential(
                            id = SyncApi.credentialTombstoneId(origin, username, cleanProfileId),
                            origin = origin,
                            username = username,
                            passwordCipher = "",
                            iv = "",
                            deleted = true,
                            updatedAt = pushStartedAt
                        )
                    )
                }
            }
        }

        val pushAutofill = buildList {
            if (autofillActive) {
                filterDeltaAutofill(addressesAfter, effAfAt)
                    .filterNot { it.id in applyRes.justPulledAutofillIds }
                    .forEach { addr ->
                        val syncId = SyncApi.autofillSyncId(addr.id, cleanProfileId)
                        if (syncId in applyRes.failedAutofillSyncIds) return@forEach
                        val env = SyncCrypto.encryptForSync(
                            SavedAddressStore.encodeForSync(addr),
                            accountId,
                            syncPassphrase,
                            accountEmail
                        )
                        add(
                            SyncApi.PushAutofill(
                                id = syncId,
                                label = "Address",
                                valueCipher = env.cipherField,
                                iv = env.ivField,
                                kind = "address",
                                deleted = false,
                                updatedAt = maxOf(addr.updatedAt.takeIf { it > 0L } ?: pushStartedAt, passphraseChangedAt)
                            )
                        )
                    }
                pendingDeletedAutofill.forEach { deletedId ->
                    val syncId = SyncApi.autofillTombstoneId(deletedId, cleanProfileId)
                    if (syncId in applyRes.failedAutofillSyncIds) return@forEach
                    add(SyncApi.PushAutofill(syncId, "", "", "", "address", true, pushStartedAt))
                }
            }
        }

        return PushBundle(pushBookmarks, pushShortcuts, pushTabs, pushCredentials, pushAutofill, nextTabIds, localDecryptFailures)
    }
}
