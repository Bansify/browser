package com.bansify.browser

import android.content.Context
import android.graphics.Bitmap
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.browser.FaviconCache
import com.bansify.browser.browser.MediaPlaybackForegroundService
import com.bansify.browser.browser.gecko.GeckoContextMenuBridge
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserPreferences
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.sync.SyncEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReliabilityFixesTest {

    @Test
    fun `fast boot settings cache preserves critical GeckoRuntime and browser preferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val browserPreferences = BrowserPreferences(context)
        val expected = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STRICT,
            geckoTotalCookieProtection = false,
            geckoHttpsOnlyMode = true,
            geckoResistFingerprinting = true,
            safeBrowsingLevel = SafeBrowsingLevel.ENHANCED,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL,
            openExternalLinksInNewTab = false,
            javascriptEnabled = false,
            textZoomPercent = 140,
            forceEnableZoom = true,
            backgroundMediaPlaybackEnabled = false,
            developerModeUnlocked = true,
            developerOptionsEnabled = true,
            remoteDebuggingEnabled = true
        )

        val prefs = mutablePreferencesOf()
        browserPreferences.writeSettings(prefs, expected)

        val fastBoot = browserPreferences.readFastBootSettings()
        assertEquals(expected.geckoEtpLevel, fastBoot.geckoEtpLevel)
        assertEquals(expected.geckoTotalCookieProtection, fastBoot.geckoTotalCookieProtection)
        assertEquals(expected.geckoHttpsOnlyMode, fastBoot.geckoHttpsOnlyMode)
        assertEquals(expected.geckoResistFingerprinting, fastBoot.geckoResistFingerprinting)
        assertEquals(expected.safeBrowsingLevel, fastBoot.safeBrowsingLevel)
        assertEquals(expected.thirdPartyCookiePolicy, fastBoot.thirdPartyCookiePolicy)
        assertEquals(expected.openExternalLinksInNewTab, fastBoot.openExternalLinksInNewTab)
        assertEquals(expected.javascriptEnabled, fastBoot.javascriptEnabled)
        assertEquals(expected.textZoomPercent, fastBoot.textZoomPercent)
        assertEquals(expected.forceEnableZoom, fastBoot.forceEnableZoom)
        assertEquals(expected.backgroundMediaPlaybackEnabled, fastBoot.backgroundMediaPlaybackEnabled)
        assertEquals(expected.developerModeUnlocked, fastBoot.developerModeUnlocked)
        assertEquals(expected.developerOptionsEnabled, fastBoot.developerOptionsEnabled)
        assertEquals(expected.remoteDebuggingEnabled, fastBoot.remoteDebuggingEnabled)
    }

    @Test
    fun `GeckoContextMenuBridge queues concurrent Android permission prompts sequentially and clears by tabId`() {
        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-a")
        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-b")

        val outcomes = mutableListOf<String>()
        GeckoContextMenuBridge.requestAndroidPermissions(
            tabId = "tab-a",
            permissions = listOf(android.Manifest.permission.CAMERA)
        ) { granted -> outcomes.add("a:$granted") }

        GeckoContextMenuBridge.requestAndroidPermissions(
            tabId = "tab-b",
            permissions = listOf(android.Manifest.permission.RECORD_AUDIO)
        ) { granted -> outcomes.add("b:$granted") }

        assertEquals("tab-a", GeckoContextMenuBridge.pendingAndroidPermission.value?.tabId)

        GeckoContextMenuBridge.resolveAndroidPermissions(true)
        assertEquals(listOf("a:true"), outcomes)
        assertEquals("tab-b", GeckoContextMenuBridge.pendingAndroidPermission.value?.tabId)

        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-b")
        assertEquals(listOf("a:true", "b:false"), outcomes)
        assertNull(GeckoContextMenuBridge.pendingAndroidPermission.value)
    }

    @Test
    fun `MediaPlaybackForegroundService stays warm when paused with active session`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = false
        )
        assertFalse(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = true,
            hasActiveSession = true
        )
        assertTrue(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = true
        )
        assertTrue(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = false
        )
        assertFalse(MediaPlaybackForegroundService.isServiceActive)
    }

    @Test
    fun `SyncEngine decodes legacy shortcut arrays and semantic JSON equality ignores key order`() {
        val legacyJson = """[{"title":"Bansify","url":"https://bansify.com","colorHex":1234}]"""
        val decodedLegacy = SyncEngine.decodeShortcutBackup(legacyJson)
        assertTrue(decodedLegacy.isLegacyFormat)
        assertEquals(1, decodedLegacy.items.size)
        assertEquals("https://bansify.com", decodedLegacy.items.single().url)
        assertTrue(decodedLegacy.tombstones.isEmpty())

        val encodedV2 = SyncEngine.encodeShortcutBackupV2(
            items = decodedLegacy.items,
            tombstones = mapOf("https://old.test" to 1_700_000_000_000L)
        )
        val decodedV2 = SyncEngine.decodeShortcutBackup(encodedV2)
        assertFalse(decodedV2.isLegacyFormat)
        assertEquals(1, decodedV2.items.size)
        assertEquals(1_700_000_000_000L, decodedV2.tombstones["https://old.test"])

        val objA = JSONObject().apply {
            put("alpha", 1)
            put("beta", true)
        }
        val objB = JSONObject().apply {
            put("beta", true)
            put("alpha", 1)
        }
        assertTrue(SyncEngine.jsonObjectsEqual(objA, objB))
    }

    @Test
    fun `GeckoSessionRegistry keeps two MRU detached tabs warm and spares active or playing tabs`() {
        val candidates = listOf(
            Triple("tab_active", 50L, false),
            Triple("tab_playing", 60L, true),
            Triple("tab_older", 100L, false),
            Triple("tab_recent_2", 200L, false),
            Triple("tab_recent_1", 300L, false)
        )

        val toDemote = GeckoSessionRegistry.selectDetachedTabIdsToDropPriority(
            detachedCandidates = candidates,
            activeTabId = "tab_active",
            maxWarmDetachedTabs = 2
        )

        assertEquals(listOf("tab_older"), toDemote)
        assertFalse(toDemote.contains("tab_active"))
        assertFalse(toDemote.contains("tab_playing"))
        assertFalse(toDemote.contains("tab_recent_1"))
        assertFalse(toDemote.contains("tab_recent_2"))
    }

    @Test
    fun `FaviconCache retains crisp high-res icons instead of overwriting with small ico`() {
        val url = "https://highres-icon-test.example/workspace"
        val crisp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        crisp.eraseColor(android.graphics.Color.BLUE)
        FaviconCache.put(url, crisp)
        assertEquals(96, FaviconCache.get(url)?.width)

        val blurry = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        blurry.eraseColor(android.graphics.Color.RED)
        FaviconCache.put(url, blurry)
        assertEquals(96, FaviconCache.get(url)?.width)

        val sharper = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        sharper.eraseColor(android.graphics.Color.GREEN)
        FaviconCache.put(url, sharper)
        assertEquals(128, FaviconCache.get(url)?.width)
    }
}
