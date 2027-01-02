package com.bansify.browser

import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.ExternalAppLinksMode
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.ToolbarShortcut
import com.bansify.browser.sync.CategorySyncState
import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncCategory
import com.bansify.browser.sync.SyncCategoryStatus
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncQuarantineEntry
import com.bansify.browser.sync.SyncStatusCodec
import com.bansify.browser.sync.engine.SyncPullApplier
import com.bansify.browser.sync.engine.SyncSettingsBackupCoordinator
import com.bansify.browser.sync.engine.SyncSettingsCodec
import com.bansify.browser.sync.parseSyncPulledJson
import java.lang.reflect.Modifier
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncReliabilityRegressionTest {

    @Test
    fun `every BrowserSettings field is explicitly classified as synced or device-local`() {
        val actualFields = BrowserSettings::class.java.declaredFields
            .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) || it.name == "\$stable" }
            .map { it.name }
            .toSet()
        val synced = SyncSettingsCodec.SYNCED_SETTING_FIELDS
        val local = SyncSettingsCodec.DEVICE_LOCAL_SETTING_FIELDS

        val overlap = synced.intersect(local)
        assertTrue("Settings fields listed in both synced and local: $overlap", overlap.isEmpty())

        val missing = actualFields - (synced + local)
        assertTrue("Unclassified BrowserSettings fields: $missing", missing.isEmpty())

        val stale = (synced + local) - actualFields
        assertTrue("Stale fields not present on BrowserSettings: $stale", stale.isEmpty())
    }

    @Test
    fun `SyncSettingsCodec round-trips synced fields and leaves device-local fields untouched`() {
        val source = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STRICT,
            geckoTotalCookieProtection = false,
            geckoHttpsOnlyMode = true,
            geckoResistFingerprinting = true,
            safeBrowsingLevel = SafeBrowsingLevel.ENHANCED,
            httpsFirstEnabled = false,
            doNotTrackEnabled = true,
            stripTrackingParamsEnabled = false,
            cookieBannerAutoReject = true,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL,
            lockIncognitoOnLeave = true,
            saveBrowsingHistory = false,
            saveSearchHistory = false,
            clearDataOnExitEnabled = true,
            clearOnExitHistory = true,
            clearOnExitCookies = true,
            clearOnExitCache = false,
            clearOnExitTabs = true,
            saveFormDataEnabled = false,
            autoSavePasswords = false,
            neverSavePasswordOrigins = setOf("bank.example", "sso.example"),
            builtInPasskeysEnabled = false,
            autofillAddressesEnabled = false,
            sitePermissionPromptsEnabled = false,
            searchEngine = SearchEngine.DUCKDUCKGO,
            searchSuggestionsEnabled = false,
            customSearchName = "MySearch",
            customSearchTemplate = "https://search.example.com/?q=%s",
            addressBarPosition = AddressBarPosition.BOTTOM,
            homeToolbarPosition = AddressBarPosition.TOP,
            searchBarPosition = SearchBarPosition.TOP,
            homepageEnabled = true,
            useCustomHomepage = true,
            customHomepageUrl = "https://home.example.com",
            toolbarShortcut = ToolbarShortcut.SHARE,
            openExternalLinksInNewTab = false,
            externalAppLinksMode = ExternalAppLinksMode.ALWAYS_OPEN,
            autoCloseTabsDays = 30,
            edgeSwipeTabsEnabled = false,
            themeMode = ThemeMode.DARK,
            forceDarkWebsites = true,
            themeStyle = BrowserThemeStyle.SIMPLE,
            appFontStyle = AppFontStyle.BANSIFY_SIMPLE,
            accentPalette = AccentPalette.OCEAN,
            expressivePastelCards = false,
            compactDensity = true,
            useDynamicColor = false,
            notificationsEnabled = false,
            downloadNotificationsEnabled = false,
            webNotificationSoundEnabled = false,
            webNotificationVibrateEnabled = false,
            quietNotificationPrompts = false,
            updateNotificationsEnabled = false,
            backgroundReportChecksEnabled = false,
            incognitoHideNotificationContent = false,
            javascriptEnabled = false,
            cookiesEnabled = false,
            popupsAllowed = true,
            defaultDesktopSite = true,
            mediaAutoplayEnabled = false,
            backgroundMediaPlaybackEnabled = false,
            pipVideoEnabled = false,
            textZoomPercent = 130,
            forceEnableZoom = true,
            simplifiedViewEnabled = false,
            askWhereToSaveDownloads = true,
            showNtpShortcuts = false,
            showNtpBookmarks = true,
            showNtpBansifyServices = false,
            showNtpDiscover = false,
            // Device-local values must NOT overwrite target
            soundVolume = 0.2f,
            developerOptionsEnabled = true,
            onboardingCompleted = false
        )

        val encoded = SyncSettingsCodec.encode(source)
        assertEquals(SyncSettingsCodec.SCHEMA_VERSION, encoded.getInt("v"))
        assertFalse(encoded.has("soundVolume"))
        assertFalse(encoded.has("developerOptionsEnabled"))
        assertFalse(encoded.has("onboardingCompleted"))

        val target = BrowserSettings(
            soundVolume = 0.9f,
            developerOptionsEnabled = false,
            onboardingCompleted = true
        )
        val merged = SyncSettingsCodec.applyRemote(target, encoded)
        assertEquals(GeckoEtpLevel.STRICT, merged.geckoEtpLevel)
        assertEquals(setOf("bank.example", "sso.example"), merged.neverSavePasswordOrigins)
        assertEquals("https://search.example.com/?q=%s", merged.customSearchTemplate)
        assertEquals("https://home.example.com", merged.customHomepageUrl)
        assertEquals(30, merged.autoCloseTabsDays)
        assertEquals(130, merged.textZoomPercent)
        assertEquals(ThemeMode.DARK, merged.themeMode)
        assertTrue(merged.compactDensity)
        assertTrue(merged.askWhereToSaveDownloads)
        // Device-local fields preserved
        assertEquals(0.9f, merged.soundVolume)
        assertFalse(merged.developerOptionsEnabled)
        assertTrue(merged.onboardingCompleted)
    }

    @Test
    fun `SyncSettingsCodec sanitizes unsafe URLs and clamps numeric bounds`() {
        val evil = JSONObject()
            .put("customHomepageUrl", "javascript:alert(1)")
            .put("customSearchTemplate", "https://bad.example.com/no-placeholder")
            .put("autoCloseTabsDays", 9999)
            .put("textZoomPercent", 900)
        val base = BrowserSettings(
            customHomepageUrl = "https://safe.example.com",
            customSearchTemplate = "https://safe.example.com/?q=%s"
        )
        val applied = SyncSettingsCodec.applyRemote(base, evil)
        assertEquals("https://safe.example.com", applied.customHomepageUrl)
        assertEquals("https://safe.example.com/?q=%s", applied.customSearchTemplate)
        assertEquals(365, applied.autoCloseTabsDays)
        assertEquals(200, applied.textZoomPercent)
    }

    @Test
    fun `SyncStatusCodec round-trips category states and quarantine entries safely`() {
        val states = mapOf(
            SyncCategory.SETTINGS to CategorySyncState(
                status = SyncCategoryStatus.DECRYPT_ERROR,
                reason = "unrecoverable_legacy_backup",
                lastSyncedAt = 1234L,
                warningCount = 1,
                canReuploadSettings = true
            ),
            SyncCategory.PASSWORDS to CategorySyncState(
                status = SyncCategoryStatus.NEEDS_PIN_UNLOCK,
                reason = "needs_pin_unlock",
                lastSyncedAt = 5678L
            )
        )
        val decodedStates = SyncStatusCodec.decodeCategoryStates(SyncStatusCodec.encodeCategoryStates(states))
        assertEquals(states, decodedStates)

        val hash1 = SyncStatusCodec.cipherShortHash("cipher-A")
        val hash2 = SyncStatusCodec.cipherShortHash("cipher-B")
        assertEquals(16, hash1.length)
        assertNotEquals(hash1, hash2)

        val quarantine = mapOf(
            "cr_1" to SyncQuarantineEntry("cr_1", updatedAt = 100L, cipherHash = hash1, reason = "non_portable_cipher")
        )
        val decodedQ = SyncStatusCodec.decodeQuarantine(SyncStatusCodec.encodeQuarantine(quarantine))
        assertEquals(quarantine, decodedQ)
    }

    @Test
    fun `quarantine skips unchanged poison-pill row and retries when updatedAt or cipherHash changes`() {
        val entry = SyncQuarantineEntry("cr_1", updatedAt = 1000L, cipherHash = "abcd1234abcd1234", reason = "decrypt_failed")
        assertTrue(SyncPullApplier.isSameQuarantinedVersion(entry, 1000L, "abcd1234abcd1234"))
        assertFalse(SyncPullApplier.isSameQuarantinedVersion(entry, 2000L, "abcd1234abcd1234"))
        assertFalse(SyncPullApplier.isSameQuarantinedVersion(entry, 1000L, "ffff9999ffff9999"))
        assertFalse(SyncPullApplier.isSameQuarantinedVersion(null, 1000L, "abcd1234abcd1234"))
    }

    @Test
    fun `bookmark delta push uses updatedAt and canonicalizes sync IDs`() {
        val edited = BookmarkEntity(
            id = 1L,
            title = "Edited Title",
            url = "https://EXAMPLE.com/docs/",
            folder = "Work",
            createdAt = 100L,
            updatedAt = 500L
        )
        val untouched = BookmarkEntity(
            id = 2L,
            title = "Old",
            url = "https://old.example.com",
            createdAt = 100L,
            updatedAt = 100L
        )
        val delta = SyncEngine.filterDeltaBookmarks(listOf(edited, untouched), lastPushAt = 300L)
        assertEquals(listOf(edited), delta)

        assertEquals(
            SyncApi.bookmarkSyncId("https://example.com/docs"),
            SyncApi.bookmarkSyncId("https://EXAMPLE.com/docs/")
        )
    }

    @Test
    fun `clock skew behind server still pushes new local edits against device-local watermark`() {
        val serverNow = 1_700_000_600_000L
        val localNow = serverNow - 10 * 60_000L // device clock 10 min behind server
        val prevLocalPushWatermark = localNow - 5_000L

        val cred = CredentialEntity(
            id = 7L,
            origin = "https://example.com",
            username = "alice",
            passwordCipher = "enc",
            iv = "iv",
            createdAt = localNow
        )
        // Against server cursor, it would be silently skipped (bug we fixed).
        assertTrue(SyncEngine.filterDeltaCredentials(listOf(cred), serverNow).isEmpty())
        // Against device-local push watermark, it is pushed reliably.
        assertEquals(listOf(cred), SyncEngine.filterDeltaCredentials(listOf(cred), prevLocalPushWatermark))
    }

    @Test
    fun `shortcut entry merge preserves order, respects tombstones, and deduplicates canonical URLs`() {
        val local = listOf(
            ShortcutEntity(id = 1L, title = "A", url = "https://a.example.com/", sortOrder = 0, updatedAt = 100L),
            ShortcutEntity(id = 2L, title = "Deleted", url = "https://del.example.com", sortOrder = 1, updatedAt = 100L)
        )
        val pulled = listOf(
            SyncApi.RemoteShortcut("sc_a", "https://A.example.com", "A Updated", 0xFF00FF00L, position = 2, updatedAt = 200L, deleted = false),
            SyncApi.RemoteShortcut("sc_d", "https://del.example.com/", "Deleted", 0L, position = 1, updatedAt = 200L, deleted = true),
            SyncApi.RemoteShortcut("sc_b", "https://b.example.com", "B", 0xFF112233L, position = 0, updatedAt = 200L, deleted = false)
        )
        val plan = SyncEngine.planShortcutEntryMerge(local, pulled)
        assertEquals(listOf(2L), plan.idsToDeleteLocally)
        assertEquals(1, plan.toInsert.size)
        assertEquals("https://b.example.com", plan.toInsert.first().url)
        assertEquals(0, plan.toInsert.first().position)
        assertEquals(1, plan.toUpdate.size)
        assertEquals(2, plan.toUpdate.first().second.position)
    }

    @Test
    fun `parseSyncPulledJson parses pagination fields and defaults safely for legacy responses`() {
        val paged = JSONObject()
            .put("cursor", 5000L)
            .put("hasMore", true)
            .put(
                "nextCursors",
                JSONObject()
                    .put("bookmarks", 3000L)
                    .put("tabs", 5000L)
                    .put("credentials", 2500L)
                    .put("shortcuts", 5000L)
                    .put("autofill", 4000L)
            )
        val parsed = parseSyncPulledJson(paged)
        assertTrue(parsed.hasMore)
        assertEquals(3000L, parsed.nextCursors?.bookmarks)
        assertEquals(2500L, parsed.nextCursors?.credentials)
        assertEquals(4000L, parsed.nextCursors?.autofill)

        val legacy = JSONObject().put("cursor", 1234L)
        val legacyParsed = parseSyncPulledJson(legacy)
        assertFalse(legacyParsed.hasMore)
        assertNull(legacyParsed.nextCursors)
        assertEquals(1234L, legacyParsed.cursor)
    }

    @Test
    fun `legacy shortcut migration result distinguishes NoBackup, Migrated, and Failed`() {
        val noBackup: SyncSettingsBackupCoordinator.LegacyMigrationResult =
            SyncSettingsBackupCoordinator.LegacyMigrationResult.NoBackup
        val migrated: SyncSettingsBackupCoordinator.LegacyMigrationResult =
            SyncSettingsBackupCoordinator.LegacyMigrationResult.Migrated(3)
        val failed: SyncSettingsBackupCoordinator.LegacyMigrationResult =
            SyncSettingsBackupCoordinator.LegacyMigrationResult.Failed("decrypt_failed")

        assertNotEquals(noBackup, failed)
        assertNotEquals(migrated, failed)
        assertTrue(migrated is SyncSettingsBackupCoordinator.LegacyMigrationResult.Migrated)
        assertEquals(3, (migrated as SyncSettingsBackupCoordinator.LegacyMigrationResult.Migrated).inserted)
    }
}
