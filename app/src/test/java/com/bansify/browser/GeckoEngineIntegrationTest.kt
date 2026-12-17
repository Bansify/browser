package com.bansify.browser

import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoJsBridge
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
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
            geckoEtpLevel = GeckoEtpLevel.STRICT
        )
        assertEquals(
            ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(strictSettings)
        )

        val standardSettings = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STANDARD
        )
        assertEquals(
            ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(standardSettings)
        )

        val offSettings = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.OFF
        )
        assertEquals(
            ContentBlocking.AntiTracking.NONE,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(offSettings)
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

    @Test
    fun `GeckoSessionSettingsMapper maps website dark mode and HTTPS-Only mode accurately`() {
        val lightSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.LIGHT)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT,
            GeckoSessionSettingsMapper.resolvePreferredColorScheme(lightSettings)
        )
        assertFalse(GeckoSessionSettingsMapper.isWebsiteDarkModeActive(lightSettings, isSystemDark = true))

        val darkSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.DARK)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK,
            GeckoSessionSettingsMapper.resolvePreferredColorScheme(darkSettings)
        )
        assertTrue(GeckoSessionSettingsMapper.isWebsiteDarkModeActive(darkSettings, isSystemDark = false))

        val systemSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.SYSTEM)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM,
            GeckoSessionSettingsMapper.resolvePreferredColorScheme(systemSettings)
        )
        assertTrue(GeckoSessionSettingsMapper.isWebsiteDarkModeActive(systemSettings, isSystemDark = true))
        assertFalse(GeckoSessionSettingsMapper.isWebsiteDarkModeActive(systemSettings, isSystemDark = false))

        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.HTTPS_ONLY,
            GeckoSessionSettingsMapper.resolveAllowInsecureConnections(BrowserSettings(geckoHttpsOnlyMode = true))
        )
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.ALLOW_ALL,
            GeckoSessionSettingsMapper.resolveAllowInsecureConnections(BrowserSettings(geckoHttpsOnlyMode = false))
        )
    }

    @Test
    fun `GeckoEngineController buildEngineDomBridgeJs honors GPC and Resist Fingerprinting flags`() {
        val standardBridge = GeckoEngineController.buildEngineDomBridgeJs(
            isDesktop = false,
            resistFingerprinting = false,
            globalPrivacyControl = true
        )
        assertTrue(standardBridge.contains("defineNav('globalPrivacyControl', true)"))
        assertTrue(standardBridge.contains("if (false)"))

        val rfpBridge = GeckoEngineController.buildEngineDomBridgeJs(
            isDesktop = true,
            resistFingerprinting = true,
            globalPrivacyControl = false
        )
        assertTrue(rfpBridge.contains("Linux x86_64"))
        assertTrue(rfpBridge.contains("defineNav('globalPrivacyControl', false)"))
        assertTrue(rfpBridge.contains("if (true)"))
    }

    @Test
    fun `bundled default uBlock Origin asset is a valid Firefox xpi archive`() {
        val assetFile = File("src/main/assets/extensions/ublock_origin.xpi")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/extensions/ublock_origin.xpi")
        assertTrue("Expected bundled ublock_origin.xpi asset at ${assetFile.path}", assetFile.exists())
        assertNull(ExtensionManager.validateXpiPackage(assetFile, "uBlock Origin"))
    }

    @Test
    fun `default BrowserSettings leaves strict Gecko HTTPS-Only off so passive http images load`() {
        val defaults = BrowserSettings()
        assertFalse(defaults.geckoHttpsOnlyMode)
        assertTrue(defaults.httpsFirstEnabled)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.ALLOW_ALL,
            GeckoSessionSettingsMapper.resolveAllowInsecureConnections(defaults)
        )
    }

    @Test
    fun `native GlobalPrivacyControl resolves from DNT or ETP and GeckoJsBridge skips non-RFP pages`() {
        val defaults = BrowserSettings()
        assertTrue(GeckoSessionSettingsMapper.resolveGlobalPrivacyControl(defaults))
        assertFalse(GeckoJsBridge.shouldInjectPrivacyDomBridge(defaults))

        val dntOffEtpOff = BrowserSettings(doNotTrackEnabled = false, geckoEtpLevel = GeckoEtpLevel.OFF)
        assertFalse(GeckoSessionSettingsMapper.resolveGlobalPrivacyControl(dntOffEtpOff))
        assertFalse(GeckoJsBridge.shouldInjectPrivacyDomBridge(dntOffEtpOff))

        val rfpEnabled = BrowserSettings(geckoResistFingerprinting = true, javascriptEnabled = true)
        assertTrue(GeckoJsBridge.shouldInjectPrivacyDomBridge(rfpEnabled))

        val rfpJsOff = BrowserSettings(geckoResistFingerprinting = true, javascriptEnabled = false)
        assertFalse(GeckoJsBridge.shouldInjectPrivacyDomBridge(rfpJsOff))

        // Verify GeckoRuntimeProvider static object can be safely referenced on JVM without Looper crash.
        assertFalse(GeckoRuntimeProvider.isInitialized)
    }

    @Test
    fun `GitHub login and asset hosts are protected from ETP breakage and storage access denial`() {
        val defaults = BrowserSettings()
        assertTrue(UrlUtils.isProtectedSsoHost("github.com"))
        assertTrue(UrlUtils.isProtectedSsoHost("gist.github.com"))
        assertTrue(UrlUtils.isProtectedSsoHost("accounts.google.com"))
        assertTrue(GeckoSessionSettingsMapper.isSsoIdentityHost("github.com"))
        assertTrue(GeckoSessionSettingsMapper.isProtectedAssetCdnHost("avatars.githubusercontent.com"))

        val githubTab = BrowserTab(id = "gh1", url = "https://github.com/login")
        assertFalse(
            GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(githubTab, defaults)
        )

        val newsTab = BrowserTab(id = "n1", url = "https://example.org/article")
        assertTrue(
            GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(newsTab, defaults)
        )

        val allowVal = org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        val denyVal = org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY

        // Cross-origin SSO/CDN storage access on GitHub normal tab -> ALLOW
        assertEquals(
            allowVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                pageUri = "https://github.com/login",
                thirdPartyOrigin = "https://accounts.google.com",
                privateMode = false,
                settings = defaults
            )
        )
        // Third-party cookies blocked globally -> DENY
        assertEquals(
            denyVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                pageUri = "https://example.com",
                thirdPartyOrigin = "https://cdn.example.net",
                privateMode = false,
                settings = BrowserSettings(thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL)
            )
        )
        // Non-SSO third-party storage access in Incognito with BLOCK_INCOGNITO -> DENY
        assertEquals(
            denyVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                pageUri = "https://example.com",
                thirdPartyOrigin = "https://tracker.example.net",
                privateMode = true,
                settings = defaults
            )
        )
        // Tracking permission allowed on protected SSO hosts and denied elsewhere when ETP active
        assertEquals(
            allowVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                pageUri = "https://github.com/login",
                thirdPartyOrigin = null,
                privateMode = false,
                settings = defaults
            )
        )
        assertEquals(
            denyVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                pageUri = "https://example.org",
                thirdPartyOrigin = null,
                privateMode = false,
                settings = defaults
            )
        )
    }
}
