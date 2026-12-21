package com.bansify.browser.sync.engine

import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine.AutofillMergePlan
import com.bansify.browser.sync.SyncEngine.BookmarkMergePlan
import com.bansify.browser.sync.SyncEngine.CredentialMergePlan
import com.bansify.browser.sync.SyncEngine.DecodedShortcutBackup
import com.bansify.browser.sync.SyncEngine.ShortcutEntryMergePlan
import com.bansify.browser.sync.SyncEngine.ShortcutMergePlan
import com.bansify.browser.sync.SyncEngine.ShortcutPayloadItem
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalBookmarkUrl
import com.bansify.browser.sync.engine.SyncCategoryCodecs.canonicalShortcutUrl

/** Pure conflict-resolution and tombstone merge planners for every synced category. */
internal object SyncMergePlanner {

    private const val SHORTCUT_TOMBSTONE_TTL_MS = 30L * 24L * 60L * 60L * 1000L

    fun planShortcutMerge(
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
            if (norm.isNotBlank() && ts >= cutoff) mergedTombstones[norm] = ts
        }

        val remoteItemsByNorm = LinkedHashMap<String, ShortcutPayloadItem>()
        remoteBackup?.items?.forEach { item ->
            val norm = canonicalShortcutUrl(item.url)
            if (norm.isNotBlank() && norm !in remoteItemsByNorm) remoteItemsByNorm[norm] = item
        }

        val localGroups = LinkedHashMap<String, MutableList<ShortcutEntity>>()
        localShortcuts.forEach { s ->
            val norm = canonicalShortcutUrl(s.url)
            if (norm.isNotBlank()) localGroups.getOrPut(norm) { mutableListOf() }.add(s)
        }

        val hasSyncedBefore = prevSyncedUrls.isNotEmpty() || remoteBackup != null
        if (prevSyncedUrls.isNotEmpty()) {
            localGroups.keys.forEach { norm ->
                if (norm !in prevSyncedUrls && norm !in normalizedLocalDeletes) {
                    mergedTombstones.remove(norm)
                }
            }
        }
        normalizedLocalDeletes.forEach { norm -> mergedTombstones[norm] = nowMs }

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
                if (deletedHere || deletedByLegacyRemote) mergedTombstones.putIfAbsent(norm, nowMs)
            } else {
                val primary = rows.first()
                survivingLocals[norm] = ShortcutPayloadItem(primary.title, primary.url, primary.accentColor)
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
        val shouldPush = remoteBackup == null ||
            remoteBackup.isLegacyFormat ||
            nextRemoteItems != remoteBackup.items ||
            mergedTombstones != remoteBackup.tombstones

        return ShortcutMergePlan(
            toInsert = toInsert,
            idsToDeleteLocally = idsToDeleteLocally,
            nextRemoteItems = nextRemoteItems,
            nextTombstones = mergedTombstones,
            nextSyncedUrls = survivingLocals.keys.toSet(),
            shouldPush = shouldPush
        )
    }

    fun planBookmarkMerge(
        localBookmarks: List<BookmarkEntity>,
        pulledBookmarks: List<SyncApi.RemoteBookmark>,
        locallyDeletedUrls: Set<String> = emptySet()
    ): BookmarkMergePlan {
        val normalizedDeleted = locallyDeletedUrls
            .map(::canonicalBookmarkUrl)
            .filter { it.isNotEmpty() }
            .toSet()

        val latestByUrl = LinkedHashMap<String, SyncApi.RemoteBookmark>()
        for (remote in pulledBookmarks) {
            val cleanUrl = canonicalBookmarkUrl(remote.url)
            if (cleanUrl.isNotEmpty()) latestByUrl[cleanUrl] = remote.copy(url = cleanUrl)
        }

        val localByUrl = LinkedHashMap<String, List<BookmarkEntity>>()
        for (bm in localBookmarks) {
            val key = canonicalBookmarkUrl(bm.url)
            if (key.isNotEmpty()) localByUrl[key] = localByUrl[key].orEmpty() + bm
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
                if (changed && remoteNotOlder) toUpdate.add(existing to remote)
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
        return BookmarkMergePlan(toInsert, idsToDeleteLocally, toUpdate)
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
                remote.deleted || key in locallyDeletedKeys -> local?.let { idsToDeleteLocally.add(it.id) }
                local == null && remote.passwordCipher.isNotBlank() -> toInsert.add(remote)
                local != null && remote.passwordCipher.isNotBlank() -> {
                    val remoteNewer = remote.updatedAt > local.createdAt ||
                        (remote.updatedAt == 0L && remote.passwordCipher != local.passwordCipher)
                    if (remoteNewer) toUpdate.add(local to remote)
                }
            }
        }
        return CredentialMergePlan(toInsert, idsToDeleteLocally, toUpdate)
    }

    fun planShortcutEntryMerge(
        localShortcuts: List<ShortcutEntity>,
        pulledShortcuts: List<SyncApi.RemoteShortcut>,
        locallyDeletedUrls: Set<String> = emptySet()
    ): ShortcutEntryMergePlan {
        val normalizedDeleted = locallyDeletedUrls
            .map(::canonicalShortcutUrl)
            .filter { it.isNotEmpty() }
            .toSet()

        val latestByUrl = LinkedHashMap<String, SyncApi.RemoteShortcut>()
        for (remote in pulledShortcuts) {
            val norm = canonicalShortcutUrl(remote.url)
            if (norm.isEmpty()) continue
            val prev = latestByUrl[norm]
            val shouldReplace = prev == null ||
                remote.updatedAt > prev.updatedAt ||
                (remote.updatedAt == prev.updatedAt && remote.deleted && !prev.deleted)
            if (shouldReplace) latestByUrl[norm] = remote
        }

        val localByUrl = LinkedHashMap<String, List<ShortcutEntity>>()
        for (s in localShortcuts) {
            val norm = canonicalShortcutUrl(s.url)
            if (norm.isNotEmpty()) localByUrl[norm] = localByUrl[norm].orEmpty() + s
        }

        val toInsert = mutableListOf<SyncApi.RemoteShortcut>()
        val toUpdate = mutableListOf<Pair<ShortcutEntity, SyncApi.RemoteShortcut>>()
        val idsToDeleteLocally = mutableListOf<Long>()

        for ((norm, remote) in latestByUrl) {
            val matches = localByUrl[norm].orEmpty()
            val existing = matches.firstOrNull()
            if (norm in normalizedDeleted) {
                matches.forEach { if (it.id !in idsToDeleteLocally) idsToDeleteLocally.add(it.id) }
            } else if (remote.deleted) {
                if (existing != null && existing.updatedAt > remote.updatedAt) continue
                matches.forEach { if (it.id !in idsToDeleteLocally) idsToDeleteLocally.add(it.id) }
            } else if (existing == null) {
                toInsert.add(remote)
            } else {
                val nextTitle = remote.title.ifBlank { existing.title }
                val nextColor = if (remote.accentColor != 0L) remote.accentColor else existing.accentColor
                val changed = nextTitle != existing.title ||
                    nextColor != existing.accentColor ||
                    remote.position != existing.sortOrder ||
                    remote.url.trim() != existing.url.trim()
                val remoteNewer = remote.updatedAt > existing.updatedAt || (remote.updatedAt == 0L && changed)
                if (changed && remoteNewer) toUpdate.add(existing to remote)
                matches.drop(1).forEach { dup ->
                    if (dup.id !in idsToDeleteLocally) idsToDeleteLocally.add(dup.id)
                }
            }
        }
        for (norm in normalizedDeleted) {
            localByUrl[norm].orEmpty().forEach { existing ->
                if (existing.id !in idsToDeleteLocally) idsToDeleteLocally.add(existing.id)
            }
        }
        return ShortcutEntryMergePlan(toInsert, idsToDeleteLocally, toUpdate)
    }

    fun planAutofillMerge(
        localAddresses: List<SavedAddress>,
        pulledAutofill: List<SyncApi.RemoteAutofill>,
        locallyDeletedIds: Set<String> = emptySet(),
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): AutofillMergePlan {
        val localDeletedSyncIds = locallyDeletedIds.map { SyncApi.autofillSyncId(it, profileId) }.toSet()

        val latestBySyncId = LinkedHashMap<String, SyncApi.RemoteAutofill>()
        for (remote in pulledAutofill) {
            val cleanSyncId = remote.id.substringAfter(':', remote.id).trim()
            if (cleanSyncId.isEmpty()) continue
            if (!remote.deleted && (remote.valueCipher.isBlank() || remote.iv.isBlank())) continue
            val prev = latestBySyncId[cleanSyncId]
            val shouldReplace = prev == null ||
                remote.updatedAt > prev.updatedAt ||
                (remote.updatedAt == prev.updatedAt && remote.deleted && !prev.deleted)
            if (shouldReplace) latestBySyncId[cleanSyncId] = remote.copy(id = cleanSyncId)
        }

        val localBySyncId = localAddresses.associateBy { SyncApi.autofillSyncId(it.id, profileId) }
        val toInsert = mutableListOf<SyncApi.RemoteAutofill>()
        val toUpdate = mutableListOf<Pair<SavedAddress, SyncApi.RemoteAutofill>>()
        val idsToDeleteLocally = mutableListOf<String>()

        for ((syncId, remote) in latestBySyncId) {
            val local = localBySyncId[syncId]
            when {
                syncId in localDeletedSyncIds -> local?.let { if (it.id !in idsToDeleteLocally) idsToDeleteLocally.add(it.id) }
                remote.deleted -> {
                    if (local != null && local.updatedAt > remote.updatedAt) continue
                    local?.let { if (it.id !in idsToDeleteLocally) idsToDeleteLocally.add(it.id) }
                }
                local == null -> toInsert.add(remote)
                remote.updatedAt > local.updatedAt || (remote.updatedAt == 0L && local.updatedAt == 0L) ->
                    toUpdate.add(local to remote)
            }
        }
        for (deletedId in locallyDeletedIds) {
            if (localAddresses.any { it.id == deletedId } && deletedId !in idsToDeleteLocally) {
                idsToDeleteLocally.add(deletedId)
            }
        }
        return AutofillMergePlan(toInsert, idsToDeleteLocally, toUpdate)
    }
}
