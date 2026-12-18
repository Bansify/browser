package com.bansify.browser

import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure unit tests for two-way sync merge rules in [SyncEngine]:
 * pushing local state and then pulling back from the server must never duplicate existing
 * bookmarks/credentials and must never resurrect deleted bookmarks.
 */
class SyncMergeTest {

    @Test
    fun `push then pull does not duplicate bookmarks that already exist locally`() {
        val local = listOf(
            BookmarkEntity(id = 1L, title = "Bansify", url = "https://bansify.com", folder = "Mobile bookmarks"),
            BookmarkEntity(id = 2L, title = "Kotlin", url = "https://kotlinlang.org", folder = "Dev")
        )
        val pulled = listOf(
            SyncApi.RemoteBookmark(
                id = "bm_1",
                url = "https://bansify.com",
                title = "Bansify",
                folder = "Mobile bookmarks",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_2",
                url = "https://kotlinlang.org",
                title = "Kotlin",
                folder = "Dev",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_3",
                url = "https://android.com",
                title = "Android",
                folder = "Mobile bookmarks",
                deleted = false
            )
        )

        val plan = SyncEngine.planBookmarkMerge(localBookmarks = local, pulledBookmarks = pulled)
        assertEquals(1, plan.toInsert.size)
        assertEquals("https://android.com", plan.toInsert.single().url)
        assertTrue(plan.idsToDeleteLocally.isEmpty())
    }

    @Test
    fun `deleted bookmark is never resurrected on pull and removes local copy when tombstoned`() {
        val local = listOf(
            BookmarkEntity(id = 10L, title = "Old Site", url = "https://old.example.com", folder = "Mobile bookmarks")
        )
        val pulled = listOf(
            SyncApi.RemoteBookmark(
                id = "bm_10_create",
                url = "https://old.example.com",
                title = "Old Site",
                folder = "Mobile bookmarks",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_10_delete",
                url = "https://old.example.com",
                title = "Old Site",
                folder = "Mobile bookmarks",
                deleted = true
            ),
            SyncApi.RemoteBookmark(
                id = "bm_11_deleted_locally",
                url = "https://deleted-locally.example.com",
                title = "Deleted Locally",
                folder = "Mobile bookmarks",
                deleted = false
            )
        )

        val plan = SyncEngine.planBookmarkMerge(
            localBookmarks = local,
            pulledBookmarks = pulled,
            locallyDeletedUrls = setOf("https://deleted-locally.example.com")
        )

        assertTrue(plan.toInsert.isEmpty())
        assertEquals(listOf(10L), plan.idsToDeleteLocally)
    }

    @Test
    fun `credential merge deduplicates by origin and username and ignores tombstones`() {
        val local = listOf(
            CredentialEntity(
                id = 1L,
                origin = "https://accounts.bansify.com",
                username = "alice@bansify.com",
                passwordCipher = "cipher1",
                iv = "iv1"
            )
        )
        val pulled = listOf(
            SyncApi.RemoteCredential(
                id = "cr_1",
                origin = "https://accounts.bansify.com",
                username = "alice@bansify.com",
                passwordCipher = "cipher1",
                iv = "iv1",
                deleted = false
            ),
            SyncApi.RemoteCredential(
                id = "cr_2",
                origin = "https://removed.example.com",
                username = "bob",
                passwordCipher = "cipher2",
                iv = "iv2",
                deleted = true
            ),
            SyncApi.RemoteCredential(
                id = "cr_3",
                origin = "https://github.com",
                username = "alice",
                passwordCipher = "cipher3",
                iv = "iv3",
                deleted = false
            )
        )

        val merged = SyncEngine.planCredentialMerge(local, pulled)
        assertEquals(1, merged.toInsert.size)
        assertEquals("https://github.com", merged.toInsert.single().origin)
        assertEquals("alice", merged.toInsert.single().username)
        // Remote tombstone for a credential that exists locally deletes the local row.
        val localWithRemoved = local + CredentialEntity(
            id = 9L,
            origin = "https://removed.example.com",
            username = "bob",
            passwordCipher = "cipher2",
            iv = "iv2"
        )
        val plan2 = SyncEngine.planCredentialMerge(localWithRemoved, pulled)
        assertTrue(plan2.idsToDeleteLocally.contains(9L))
        assertEquals(1, plan2.toInsert.size)
    }

    @Test
    fun `credential merge never resurrects locally deleted keys`() {
        val local = emptyList<CredentialEntity>()
        val pulled = listOf(
            SyncApi.RemoteCredential(
                id = "cr_1",
                origin = "https://example.com",
                username = "alice",
                passwordCipher = "cipher1",
                iv = "iv1",
                deleted = false
            )
        )
        val plan = SyncEngine.planCredentialMerge(
            localCredentials = local,
            pulledCredentials = pulled,
            locallyDeletedKeys = setOf("https://example.com" to "alice")
        )
        assertTrue(plan.toInsert.isEmpty())
        assertTrue(plan.idsToDeleteLocally.isEmpty())
    }

    @Test
    fun `secondary profiles isolate bookmark, credential, and backup identifiers from personal profile`() {
        val workBmId = SyncApi.bookmarkSyncId("https://example.com", profileId = "profile_work")
        val personalBmId = SyncApi.bookmarkSyncId("https://example.com", profileId = "profile_personal")

        org.junit.Assert.assertNotEquals(personalBmId, workBmId)
        assertTrue(SyncApi.belongsToProfile("user123:$workBmId", "profile_work"))
        org.junit.Assert.assertFalse(SyncApi.belongsToProfile("user123:$workBmId", "profile_personal"))
        assertTrue(SyncApi.belongsToProfile("user123:$personalBmId", "profile_personal"))
        org.junit.Assert.assertFalse(SyncApi.belongsToProfile("user123:$personalBmId", "profile_work"))

        assertEquals("settings", SyncApi.backupKindForProfile("settings", "profile_personal"))
        assertEquals("settings__profile_work", SyncApi.backupKindForProfile("settings", "profile_work"))
        assertEquals("shortcuts__profile_work", SyncApi.backupKindForProfile("shortcuts", "profile_work"))
    }

    @Test
    fun `shortcut merge propagates deletions via tombstones without zombie resurrection`() {
        val now = 1_700_000_000_000L
        val local = listOf(
            ShortcutEntity(id = 1L, title = "Bansify", url = "https://bansify.com"),
            ShortcutEntity(id = 2L, title = "Old Site", url = "https://old.example.com")
        )
        val remoteBackup = SyncEngine.DecodedShortcutBackup(
            items = listOf(
                SyncEngine.ShortcutPayloadItem("Bansify", "https://bansify.com", 0xFF4285F4L),
                SyncEngine.ShortcutPayloadItem("Stale Deleted", "https://deleted-here.example.com", 0xFF4285F4L),
                SyncEngine.ShortcutPayloadItem("Remote New", "https://new.example.com", 0xFF00AAFFL)
            ),
            tombstones = mapOf("https://old.example.com" to now - 5_000L),
            isLegacyFormat = false
        )

        val plan = SyncEngine.planShortcutMerge(
            localShortcuts = local,
            remoteBackup = remoteBackup,
            prevSyncedUrls = setOf("https://bansify.com", "https://old.example.com"),
            locallyDeletedUrls = setOf("https://deleted-here.example.com"),
            nowMs = now
        )

        assertEquals(listOf(2L), plan.idsToDeleteLocally)
        assertEquals(listOf("https://new.example.com"), plan.toInsert.map { it.url })
        assertTrue(plan.nextRemoteItems.any { it.url == "https://bansify.com" })
        assertTrue(plan.nextRemoteItems.any { it.url == "https://new.example.com" })
        assertFalse(plan.nextRemoteItems.any { it.url == "https://old.example.com" })
        assertFalse(plan.nextRemoteItems.any { it.url == "https://deleted-here.example.com" })
        assertTrue("https://deleted-here.example.com" in plan.nextTombstones)
        assertTrue(plan.shouldPush)
    }

    @Test
    fun `shortcut merge allows explicit local re-creation to override older remote tombstone`() {
        val now = 1_700_000_000_000L
        val local = listOf(
            ShortcutEntity(id = 5L, title = "Readded", url = "https://readded.example.com")
        )
        val remoteBackup = SyncEngine.DecodedShortcutBackup(
            items = emptyList(),
            tombstones = mapOf("https://readded.example.com" to now - 60_000L),
            isLegacyFormat = false
        )

        val plan = SyncEngine.planShortcutMerge(
            localShortcuts = local,
            remoteBackup = remoteBackup,
            prevSyncedUrls = setOf("https://bansify.com"),
            locallyDeletedUrls = emptySet(),
            nowMs = now
        )

        assertTrue(plan.idsToDeleteLocally.isEmpty())
        assertTrue(plan.nextRemoteItems.any { it.url == "https://readded.example.com" })
        assertFalse("https://readded.example.com" in plan.nextTombstones)
        assertTrue(plan.shouldPush)
    }
}
