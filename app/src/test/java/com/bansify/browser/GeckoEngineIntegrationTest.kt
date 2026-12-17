package com.bansify.browser

import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoJsBridge
import com.bansify.browser.browser.gecko.GeckoPageHelper
import com.bansify.browser.browser.gecko.GeckoPromptBridge
import com.bansify.browser.browser.gecko.GeckoRuntimeProvider
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.GeckoSessionSettingsMapper
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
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
        assertEquals(
            ContentBlocking.EtpLevel.STRICT,
            GeckoSessionSettingsMapper.resolveEtpLevel(strictSettings)
        )
        assertTrue(GeckoSessionSettingsMapper.resolveStrictSocialTrackingProtection(strictSettings))
        assertTrue(GeckoSessionSettingsMapper.resolveCookiePurging(strictSettings))

        val standardSettings = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STANDARD
        )
        assertEquals(
            ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(standardSettings)
        )
        assertEquals(
            ContentBlocking.EtpLevel.DEFAULT,
            GeckoSessionSettingsMapper.resolveEtpLevel(standardSettings)
        )
        assertFalse(GeckoSessionSettingsMapper.resolveStrictSocialTrackingProtection(standardSettings))
        assertTrue(GeckoSessionSettingsMapper.resolveCookiePurging(standardSettings))

        val offSettings = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.OFF
        )
        assertEquals(
            ContentBlocking.AntiTracking.NONE,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(offSettings)
        )
        assertEquals(
            ContentBlocking.EtpLevel.NONE,
            GeckoSessionSettingsMapper.resolveEtpLevel(offSettings)
        )
        assertFalse(GeckoSessionSettingsMapper.resolveStrictSocialTrackingProtection(offSettings))
        assertFalse(GeckoSessionSettingsMapper.resolveCookiePurging(offSettings))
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
            ContentBlocking.SafeBrowsing.MALWARE or
                ContentBlocking.SafeBrowsing.UNWANTED or
                ContentBlocking.SafeBrowsing.PHISHING,
            GeckoSessionSettingsMapper.resolveSafeBrowsingFlags(SafeBrowsingLevel.STANDARD)
        )
        assertEquals(
            ContentBlocking.SafeBrowsing.NONE,
            GeckoSessionSettingsMapper.resolveSafeBrowsingFlags(SafeBrowsingLevel.NONE)
        )
        val standardSafe = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STANDARD,
            safeBrowsingLevel = SafeBrowsingLevel.STANDARD
        )
        val enhancedSafe = standardSafe.copy(safeBrowsingLevel = SafeBrowsingLevel.ENHANCED)
        assertEquals(
            ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(standardSafe)
        )
        assertEquals(
            ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP,
            GeckoSessionSettingsMapper.resolveAntiTrackingFlags(enhancedSafe)
        )
        assertFalse(GeckoSessionSettingsMapper.resolveStrictSocialTrackingProtection(standardSafe))
        assertTrue(GeckoSessionSettingsMapper.resolveStrictSocialTrackingProtection(enhancedSafe))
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
    fun `uBlock Origin is removed from APK assets and registered in Default Extensions catalog`() {
        val assetFile = File("src/main/assets/extensions/ublock_origin.xpi")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/extensions/ublock_origin.xpi")
        assertFalse("Bundled ublock_origin.xpi must NOT ship in APK assets", assetFile.exists())

        assertTrue(ExtensionManager.isDefaultExtension(ExtensionManager.UBLOCK_ORIGIN_ID))
        assertFalse(ExtensionManager.isDefaultExtension("other@example.org"))

        val spec = ExtensionManager.defaultExtensionSpec(ExtensionManager.UBLOCK_ORIGIN_ID)
        assertNotNull(spec)
        assertEquals(ExtensionManager.DEFAULT_EXTENSIONS_CATEGORY, spec!!.categoryLabel)
        assertTrue(spec.defaultAllowPrivateBrowsing)
        assertTrue(ExtensionManager.isAmoInstallUrl(spec.downloadUrl))

        val amoJson = """
            {"current_version":{"file":{"url":"https://addons.mozilla.org/firefox/downloads/file/4399000/ublock_origin-1.61.2.xpi"}}}
        """.trimIndent()
        assertEquals(
            "https://addons.mozilla.org/firefox/downloads/file/4399000/ublock_origin-1.61.2.xpi",
            ExtensionManager.extractAmoXpiUrlFromApiJson(amoJson)
        )

        val evilJson = """
            {"current_version":{"file":{"url":"https://evil.example.com/ublock_origin.xpi"}}}
        """.trimIndent()
        assertNull(ExtensionManager.extractAmoXpiUrlFromApiJson(evilJson))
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
    fun `ETP and StorageAccess apply Firefox rules uniformly across all websites without SSO allowlists`() {
        val standard = BrowserSettings(geckoEtpLevel = GeckoEtpLevel.STANDARD)
        val strict = BrowserSettings(geckoEtpLevel = GeckoEtpLevel.STRICT)
        val etpOff = BrowserSettings(geckoEtpLevel = GeckoEtpLevel.OFF)

        val sampleLoginTabs = listOf(
            BrowserTab(id = "gh", url = "https://github.com/login"),
            BrowserTab(id = "gl", url = "https://gitlab.com/users/sign_in"),
            BrowserTab(id = "dc", url = "https://discord.com/login"),
            BrowserTab(id = "idp", url = "https://auth.custom-idp.net/oauth/authorize"),
            BrowserTab(id = "news", url = "https://example.org/article")
        )
        sampleLoginTabs.forEach { tab ->
            assertTrue(
                "Expected uniform ETP active for ${tab.url}",
                GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(tab, standard)
            )
            assertFalse(
                "Expected ETP off when user disables ETP globally for ${tab.url}",
                GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(tab, etpOff)
            )
        }

        // Internal browser/extension schemes never get ETP
        assertFalse(
            GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(
                BrowserTab(id = "ext", url = "moz-extension://addon-uuid/popup.html"),
                standard
            )
        )

        // User-controlled per-site shield bypass works for any arbitrary domain, and reverses cleanly
        GeckoEngineController.setHostEtpBypassed("auth.custom-idp.net", true)
        try {
            assertFalse(
                GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(
                    BrowserTab(id = "idp2", url = "https://auth.custom-idp.net/oauth/authorize"),
                    standard
                )
            )
            assertFalse(
                GeckoEngineController.shouldBlockWithGeckoEtp(
                    url = "https://connect.facebook.net/en_US/sdk.js",
                    isMainFrame = false,
                    level = GeckoEtpLevel.STRICT,
                    pageHost = "auth.custom-idp.net"
                )
            )
        } finally {
            GeckoEngineController.setHostEtpBypassed("auth.custom-idp.net", false)
        }
        assertTrue(
            GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(
                BrowserTab(id = "idp3", url = "https://auth.custom-idp.net/oauth/authorize"),
                standard
            )
        )

        val allowVal = org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        val denyVal = org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY

        // Cross-origin Storage Access requests succeed uniformly in both Standard AND Strict ETP
        listOf(
            "https://github.com/login" to "https://accounts.google.com",
            "https://gitlab.com/users/sign_in" to "https://auth.custom-idp.net",
            "https://shop.example.org/checkout" to "https://pay.gateway.example"
        ).forEach { (pageUri, thirdParty) ->
            assertEquals(
                allowVal,
                GeckoSessionSettingsMapper.resolveContentPermissionValue(
                    permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                    pageUri = pageUri,
                    thirdPartyOrigin = thirdParty,
                    privateMode = false,
                    settings = strict
                )
            )
        }

        // Third-party cookies blocked globally -> DENY uniformly
        assertEquals(
            denyVal,
            GeckoSessionSettingsMapper.resolveContentPermissionValue(
                permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                pageUri = "https://github.com/login",
                thirdPartyOrigin = "https://accounts.google.com",
                privateMode = false,
                settings = BrowserSettings(thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL)
            )
        )

        // Private mode with BLOCK_INCOGNITO -> DENY uniformly across all sites unless user bypassed ETP
        listOf("https://github.com/login", "https://auth.custom-idp.net/login").forEach { pageUri ->
            assertEquals(
                denyVal,
                GeckoSessionSettingsMapper.resolveContentPermissionValue(
                    permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                    pageUri = pageUri,
                    thirdPartyOrigin = "https://accounts.google.com",
                    privateMode = true,
                    settings = standard
                )
            )
        }

        // PERMISSION_TRACKING is uniformly denied when ETP is active, allowed only if ETP OFF or user-bypassed
        listOf("https://github.com/login", "https://example.org").forEach { pageUri ->
            assertEquals(
                denyVal,
                GeckoSessionSettingsMapper.resolveContentPermissionValue(
                    permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                    pageUri = pageUri,
                    thirdPartyOrigin = null,
                    privateMode = false,
                    settings = standard
                )
            )
            assertEquals(
                allowVal,
                GeckoSessionSettingsMapper.resolveContentPermissionValue(
                    permission = org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                    pageUri = pageUri,
                    thirdPartyOrigin = null,
                    privateMode = false,
                    settings = etpOff
                )
            )
        }
    }

    @Test
    fun `resolveEffectivePreferredColorScheme resolves explicit DARK or LIGHT for SYSTEM and explicit modes`() {
        val systemSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.SYSTEM)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK,
            GeckoSessionSettingsMapper.resolveEffectivePreferredColorScheme(systemSettings, isSystemDark = true)
        )
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT,
            GeckoSessionSettingsMapper.resolveEffectivePreferredColorScheme(systemSettings, isSystemDark = false)
        )

        val darkSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.DARK)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK,
            GeckoSessionSettingsMapper.resolveEffectivePreferredColorScheme(darkSettings, isSystemDark = false)
        )

        val lightSettings = BrowserSettings(themeMode = com.bansify.browser.data.ThemeMode.LIGHT)
        assertEquals(
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT,
            GeckoSessionSettingsMapper.resolveEffectivePreferredColorScheme(lightSettings, isSystemDark = true)
        )
    }

    @Test
    fun `built-in dark mode extension coordinates overrideContentColorScheme, all-frames, and non-flashing force dark rules`() {
        fun asset(name: String): File =
            File("src/main/assets/extensions/bansify-cookie-sync/$name")
                .takeIf { it.exists() }
                ?: File("app/src/main/assets/extensions/bansify-cookie-sync/$name")

        val manifestText = asset("manifest.json").readText()
        assertTrue(manifestText.contains("\"browserSettings\""))
        assertTrue(manifestText.contains("\"dark_mode.js\""))
        assertTrue(manifestText.contains("\"all_frames\": true"))

        val backgroundText = asset("background.js").readText()
        assertTrue(backgroundText.contains("overrideContentColorScheme"))
        assertTrue(backgroundText.contains("report_top_frame_mode"))

        val darkModeJs = asset("dark_mode.js").readText()
        assertTrue("Expected dynamic dark canvas #131318", darkModeJs.contains("background-color: #131318 !important;"))
        assertFalse("Must not put CSS filter:invert on root html element", darkModeJs.contains("filter: invert(0.92)"))
        assertFalse("Must not blindly counter-invert gradients via [style*=\"background-image\"]", darkModeJs.contains("[style*=\"background-image\"]"))
        assertTrue("Expected selective surface darkening support for mixed pages", darkModeJs.contains("selective"))
    }

    @Test
    fun `resolveSessionContextId isolates secondary profiles while preserving default and private modes`() {
        assertNull(GeckoSessionSettingsMapper.resolveSessionContextId(BrowserProfileStore.DEFAULT_PROFILE_ID, isIncognito = false))
        assertNull(GeckoSessionSettingsMapper.resolveSessionContextId("", isIncognito = false))
        assertNull(GeckoSessionSettingsMapper.resolveSessionContextId(null, isIncognito = false))
        assertNull(GeckoSessionSettingsMapper.resolveSessionContextId("profile_work_123", isIncognito = true))
        assertEquals(
            "profile_work_123",
            GeckoSessionSettingsMapper.resolveSessionContextId("  profile_work_123  ", isIncognito = false)
        )
    }

    @Test
    fun `resolveLocales maps preferredLanguage to ordered BCP-47 fallback lists`() {
        assertArrayEquals(
            arrayOf("en-US", "en"),
            GeckoSessionSettingsMapper.resolveLocales(BrowserSettings(preferredLanguage = "English (US)"))
        )
        assertArrayEquals(
            arrayOf("hi-IN", "hi", "en-US", "en"),
            GeckoSessionSettingsMapper.resolveLocales(BrowserSettings(preferredLanguage = "Hindi (India)"))
        )
        assertArrayEquals(
            arrayOf("mr-IN", "mr", "en-US", "en"),
            GeckoSessionSettingsMapper.resolveLocales(BrowserSettings(preferredLanguage = "Marathi (India)"))
        )
        assertArrayEquals(
            arrayOf("ja-JP", "ja", "en-US", "en"),
            GeckoSessionSettingsMapper.resolveLocales(BrowserSettings(preferredLanguage = "Japanese (Japan)"))
        )
    }

    @Test
    fun `GeckoPromptBridge honors popupsAllowed toggle and clears pending queue cleanly`() {
        try {
            GeckoPromptBridge.popupsAllowed = false
            assertFalse(GeckoPromptBridge.shouldAutoAllowPopup())
            GeckoPromptBridge.popupsAllowed = true
            assertTrue(GeckoPromptBridge.shouldAutoAllowPopup())
            GeckoPromptBridge.dismissAllPrompts()
            assertNull(GeckoPromptBridge.activePrompt.value)
            assertEquals(0, GeckoPromptBridge.pendingQueueCount())
        } finally {
            GeckoPromptBridge.popupsAllowed = false
            GeckoPromptBridge.dismissAllPrompts()
        }
    }

    @Test
    fun `GeckoPageHelper reads full multi-chunk HTML, detects charset, and parses manifest and article blocks`() {
        assertEquals(
            Charsets.ISO_8859_1,
            GeckoPageHelper.resolveCharsetFromContentType("text/html; charset=\"ISO-8859-1\"")
        )
        assertEquals(
            Charsets.UTF_8,
            GeckoPageHelper.resolveCharsetFromContentType("text/html; charset=unknown-encoding-xyz")
        )

        val largeHtml = buildString {
            append("<html><head><title>Long Article</title>")
            append("<link data-x=\"1\" href=\"/app/manifest.webmanifest?a=1&amp;b=2\" rel=\"apple-touch manifest\">")
            append("</head><body>")
            repeat(400) { idx ->
                append("<p>Paragraph number $idx with meaningful body copy that exceeds twenty-four characters.</p>")
            }
            append("<p>Final tail paragraph after 16KB mark that must never be truncated.</p>")
            append("</body></html>")
        }
        assertTrue(largeHtml.length > 25_000)

        val readBack = GeckoPageHelper.readFullyUpTo(StringReader(largeHtml))
        assertEquals(largeHtml.length, readBack.length)
        assertTrue(readBack.contains("Final tail paragraph after 16KB mark"))

        assertEquals(
            "/app/manifest.webmanifest?a=1&b=2",
            GeckoPageHelper.extractManifestHrefFromHtml(readBack)
        )

        val (title, paragraphs) = GeckoPageHelper.extractReadableParagraphsFromHtml(
            html = readBack,
            fallbackTitle = "Fallback"
        )
        assertEquals("Long Article", title)
        assertEquals(80, paragraphs.size)
        assertTrue(paragraphs.first().contains("Paragraph number 0"))
    }

    @Test
    fun `shouldEvictBackgroundSessionsForTrimLevel never evicts tabs on normal UI_HIDDEN app switch`() {
        assertFalse(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertFalse(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertFalse(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))

        assertTrue(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertTrue(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertTrue(GeckoSessionRegistry.shouldEvictBackgroundSessionsForTrimLevel(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    @Test
    fun `GeckoPageHelper isAllowedFetchUrl enforces strict httpsOnly policy`() {
        assertTrue(GeckoPageHelper.isAllowedFetchUrl("https://example.com/article", httpsOnly = true))
        assertFalse(GeckoPageHelper.isAllowedFetchUrl("http://example.com/article", httpsOnly = true))
        assertTrue(GeckoPageHelper.isAllowedFetchUrl("http://example.com/article", httpsOnly = false))
        assertFalse(GeckoPageHelper.isAllowedFetchUrl("file:///etc/passwd", httpsOnly = false))
    }
}
