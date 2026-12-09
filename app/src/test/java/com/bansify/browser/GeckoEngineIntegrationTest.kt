package com.bansify.browser

import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.BrowserEngine
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.geckoview.ContentBlocking

class GeckoEngineIntegrationTest {

    @Test
    fun `GeckoSessionSettingsMapper maps ETP levels to ContentBlocking AntiTracking flags`() {
        val strictSettings = BrowserSettings(
            adBlockEnabled = true,
            geckoEtpLevel = GeckoEtpLevel.STRICT
        )
        assertEquals(
            ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(strictSettings)
        )

        val standardSettings = BrowserSettings(
            adBlockEnabled = true,
            geckoEtpLevel = GeckoEtpLevel.STANDARD
        )
        assertEquals(
            ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(standardSettings)
        )

        val offSettings = BrowserSettings(
            adBlockEnabled = true,
            geckoEtpLevel = GeckoEtpLevel.OFF
        )
        assertEquals(
            ContentBlocking.AntiTracking.NONE,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(offSettings)
        )

        val adBlockDisabled = BrowserSettings(
            adBlockEnabled = false,
            geckoEtpLevel = GeckoEtpLevel.STRICT
        )
        assertEquals(
            ContentBlocking.AntiTracking.NONE,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(adBlockDisabled)
        )
    }

    @Test
    fun `GeckoSessionSettingsMapper maps cookie policy and Total Cookie Protection`() {
        val disabledCookies = BrowserSettings(cookiesEnabled = false)
        assertEquals(
            ContentBlocking.CookieBehavior.ACCEPT_NONE,
            GeckoSessionSettingsMapper.resolveCookieBehavior(disabledCookies)
        )

        val blockAll3p = BrowserSettings(
            cookiesEnabled = true,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL
        )
        assertEquals(
            ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY,
            GeckoSessionSettingsMapper.resolveCookieBehavior(blockAll3p)
        )

        val tcpEnabled = BrowserSettings(
            cookiesEnabled = true,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.ALLOW,
            geckoTotalCookieProtection = true
        )
        assertEquals(
            ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS,
            GeckoSessionSettingsMapper.resolveCookieBehavior(tcpEnabled)
        )

        val allowAllNoTcp = BrowserSettings(
            cookiesEnabled = true,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.ALLOW,
            geckoTotalCookieProtection = false
        )
        assertEquals(
            ContentBlocking.CookieBehavior.ACCEPT_ALL,
            GeckoSessionSettingsMapper.resolveCookieBehavior(allowAllNoTcp)
        )

        val blockIncognitoOnIncognitoTab = BrowserSettings(
            cookiesEnabled = true,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_INCOGNITO,
            geckoTotalCookieProtection = true
        )
        assertEquals(
            ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY,
            GeckoSessionSettingsMapper.resolveCookieBehavior(
                blockIncognitoOnIncognitoTab,
                isIncognitoTab = true
            )
        )
    }

    @Test
    fun `GeckoSessionSettingsMapper maps SafeBrowsing levels`() {
        assertEquals(
            ContentBlocking.SafeBrowsing.DEFAULT,
            GeckoSessionSettingsMapper.resolveSafeBrowsingFlags(SafeBrowsingLevel.ENHANCED)
        )
        assertEquals(
            ContentBlocking.SafeBrowsing.DEFAULT,
            GeckoSessionSettingsMapper.resolveSafeBrowsingFlags(SafeBrowsingLevel.STANDARD)
        )
        assertEquals(
            ContentBlocking.SafeBrowsing.NONE,
            GeckoSessionSettingsMapper.resolveSafeBrowsingFlags(SafeBrowsingLevel.NONE)
        )
    }

    @Test
    fun `BrowserTab effectiveEngine respects per-tab override and default settings`() {
        val defaultWebViewSettings = BrowserSettings(browserEngine = BrowserEngine.WEBVIEW)
        val defaultGeckoSettings = BrowserSettings(browserEngine = BrowserEngine.GECKOVIEW)

        val inheritedTab = BrowserTab(id = "t1", title = "Tab", url = "https://example.com", engineOverride = null)
        assertEquals(BrowserEngine.WEBVIEW, inheritedTab.effectiveEngine(defaultWebViewSettings))
        assertEquals(BrowserEngine.GECKOVIEW, inheritedTab.effectiveEngine(defaultGeckoSettings))

        val forcedGeckoTab = inheritedTab.copy(engineOverride = BrowserEngine.GECKOVIEW)
        assertEquals(BrowserEngine.GECKOVIEW, forcedGeckoTab.effectiveEngine(defaultWebViewSettings))

        val forcedWebViewTab = inheritedTab.copy(engineOverride = BrowserEngine.WEBVIEW)
        assertEquals(BrowserEngine.WEBVIEW, forcedWebViewTab.effectiveEngine(defaultGeckoSettings))
    }

    @Test
    fun `ExtensionManager recognizes official AMO xpi download URLs and rejects third-party hosts`() {
        assertTrue(
            ExtensionManager.isAmoInstallUrl(
                "https://addons.mozilla.org/firefox/downloads/file/4321000/ublock_origin-1.60.0.xpi"
            )
        )
        assertTrue(
            ExtensionManager.isAmoInstallUrl(
                "https://addons.mozilla.org/android/downloads/latest/darkreader/addon-456-latest.xpi?src=search"
            )
        )
        assertFalse(
            ExtensionManager.isAmoInstallUrl(
                "https://addons.mozilla.org/en-US/firefox/addon/ublock-origin/"
            )
        )
        assertFalse(
            ExtensionManager.isAmoInstallUrl(
                "https://evil-mirror.example.com/ublock_origin.xpi"
            )
        )
    }

    @Test
    fun `ExtensionManager validateXpiPackage checks ZIP header and manifest json presence`() {
        val tempDir = kotlin.io.path.createTempDirectory("bansify_xpi_test").toFile()
        try {
            val missingFile = File(tempDir, "missing.xpi")
            assertNotNull(ExtensionManager.validateXpiPackage(missingFile))

            val invalidZip = File(tempDir, "not_a_zip.xpi").apply {
                writeText("plain text pretending to be an xpi")
            }
            val invalidMsg = ExtensionManager.validateXpiPackage(invalidZip)
            assertNotNull(invalidMsg)
            assertTrue(invalidMsg!!.contains("ZIP", ignoreCase = true))

            val zipWithoutManifest = File(tempDir, "no_manifest.xpi")
            ZipOutputStream(FileOutputStream(zipWithoutManifest)).use { zos ->
                zos.putNextEntry(ZipEntry("background.js"))
                zos.write("console.log('hi');".toByteArray())
                zos.closeEntry()
            }
            val noManifestMsg = ExtensionManager.validateXpiPackage(zipWithoutManifest)
            assertNotNull(noManifestMsg)
            assertTrue(noManifestMsg!!.contains("manifest.json", ignoreCase = true))

            val validXpi = File(tempDir, "valid_addon.xpi")
            ZipOutputStream(FileOutputStream(validXpi)).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write("""{"manifest_version":2,"name":"Test Addon","version":"1.0"}""".toByteArray())
                zos.closeEntry()
            }
            assertNull(ExtensionManager.validateXpiPackage(validXpi))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `GeckoEngineController records native ContentBlocking category hits`() {
        GeckoEngineController.resetEtpBlockedCount()
        GeckoEngineController.recordNativeGeckoContentBlock(ContentBlocking.AntiTracking.AD)
        GeckoEngineController.recordNativeGeckoContentBlock(ContentBlocking.AntiTracking.FINGERPRINTING)
        GeckoEngineController.recordNativeGeckoContentBlock(ContentBlocking.AntiTracking.CRYPTOMINING)
        GeckoEngineController.recordNativeGeckoContentBlock(ContentBlocking.AntiTracking.SOCIAL)

        assertEquals(4L, GeckoEngineController.etpBlockedCount.value)
        val snap = GeckoEngineController.etpStats.value
        assertEquals(1L, snap.crossSiteTrackers)
        assertEquals(1L, snap.fingerprinters)
        assertEquals(1L, snap.cryptominers)
        assertEquals(1L, snap.socialTrackers)
    }
}
