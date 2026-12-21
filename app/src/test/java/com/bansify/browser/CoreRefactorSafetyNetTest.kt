package com.bansify.browser

import android.net.Uri
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.sync.SyncEngine
import com.bansify.browser.sync.SyncedRemoteTab
import com.bansify.browser.viewmodel.resolveTabSecurityOnLocationChange
import com.bansify.browser.viewmodel.resolveTabSecurityOnPageStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 1 refactor safety net covering pure internal helpers inside the Phase 2–3
 * monolith targets (GeckoSessionRegistry, ExtensionManager, SyncEngine, BrowserViewModelTabs).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoreRefactorSafetyNetTest {

    @Test
    fun selectDetachedTabIdsToDropPriorityProtectsActiveAndMediaTabs() {
        val candidates = listOf(
            Triple("active", 10L, false),
            Triple("media", 20L, true),
            Triple("newest", 500L, false),
            Triple("middle", 300L, false),
            Triple("oldest", 100L, false)
        )
        val toDemote = GeckoSessionRegistry.selectDetachedTabIdsToDropPriority(
            detachedCandidates = candidates,
            activeTabId = "active",
            maxWarmDetachedTabs = 1
        )
        assertEquals(listOf("middle", "oldest"), toDemote)
        assertFalse(toDemote.contains("active"))
        assertFalse(toDemote.contains("media"))
    }

    @Test
    fun shouldDeferProcessRecoveryRequiresAttachedAndResumedSurface() {
        assertFalse(
            GeckoSessionRegistry.shouldDeferProcessRecovery(
                hasAttachedView = true,
                isActivityPaused = false,
                isActivityStopped = false
            )
        )
        assertTrue(
            GeckoSessionRegistry.shouldDeferProcessRecovery(
                hasAttachedView = false,
                isActivityPaused = false,
                isActivityStopped = false
            )
        )
        assertTrue(
            GeckoSessionRegistry.shouldDeferProcessRecovery(
                hasAttachedView = true,
                isActivityPaused = true,
                isActivityStopped = false
            )
        )
        assertTrue(
            GeckoSessionRegistry.shouldDeferProcessRecovery(
                hasAttachedView = true,
                isActivityPaused = false,
                isActivityStopped = true
            )
        )
    }

    @Test
    fun shouldCheckHttpAppLinksSkipsOAuthSsoDirectAndSameHostLinks() {
        val current = "https://example.com/feed"

        // Direct address-bar load never hijacks into another app.
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = current,
                targetUri = Uri.parse("https://youtube.com/watch?v=123"),
                isDirectNavigation = true,
                hasUserGesture = true,
                isRedirect = false
            )
        )
        // Background navigation without user gesture or redirect is ignored.
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = current,
                targetUri = Uri.parse("https://youtube.com/watch?v=123"),
                isDirectNavigation = false,
                hasUserGesture = false,
                isRedirect = false
            )
        )
        // OAuth/SSO providers and auth paths always stay in-browser.
        for (ssoUrl in listOf(
            "https://accounts.google.com/o/oauth2/v2/auth",
            "https://github.com/login/oauth/authorize",
            "https://login.microsoftonline.com/common/oauth2",
            "https://tenant.auth0.com/authorize",
            "https://acme.okta.com/login",
            "https://example.org/sso/callback"
        )) {
            assertFalse(
                "SSO URL should never trigger external app prompt: $ssoUrl",
                GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                    currentPageUrl = current,
                    targetUri = Uri.parse(ssoUrl),
                    isDirectNavigation = false,
                    hasUserGesture = true,
                    isRedirect = true
                )
            )
        }
        // Same-host non-redirect stays in-browser.
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = "https://www.example.com/home",
                targetUri = Uri.parse("https://m.example.com/article"),
                isDirectNavigation = false,
                hasUserGesture = true,
                isRedirect = false
            )
        )
        // Cross-host user-tapped HTTPS link is eligible for App Link check.
        assertTrue(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = current,
                targetUri = Uri.parse("https://youtube.com/watch?v=abc"),
                isDirectNavigation = false,
                hasUserGesture = true,
                isRedirect = false
            )
        )
    }

    @Test
    fun extractAmoXpiUrlFromApiJsonHandlesPrimaryFallbackAndRejectsThirdParty() {
        val primary = """
            {"current_version":{"file":{"url":"https://addons.mozilla.org/firefox/downloads/file/123/ublock.xpi"}}}
        """.trimIndent()
        assertEquals(
            "https://addons.mozilla.org/firefox/downloads/file/123/ublock.xpi",
            ExtensionManager.extractAmoXpiUrlFromApiJson(primary)
        )

        val fallback = """
            {"current_version":{"files":[{"url":"https://addons.mozilla.org/firefox/downloads/file/456/addon.xpi"}]}}
        """.trimIndent()
        assertEquals(
            "https://addons.mozilla.org/firefox/downloads/file/456/addon.xpi",
            ExtensionManager.extractAmoXpiUrlFromApiJson(fallback)
        )

        val thirdParty = """
            {"current_version":{"file":{"url":"https://evil.example/payload.xpi"}}}
        """.trimIndent()
        assertNull(ExtensionManager.extractAmoXpiUrlFromApiJson(thirdParty))
        assertNull(ExtensionManager.extractAmoXpiUrlFromApiJson(""))
        assertNull(ExtensionManager.extractAmoXpiUrlFromApiJson("not-json"))
    }

    @Test
    fun syncEngineRemoteTabsAndCredentialKeysRoundTripSafely() {
        val tabs = listOf(
            SyncedRemoteTab("t1", "dev1", "Pixel", "https://example.com", "Example", 100L),
            SyncedRemoteTab("t2", "dev2", "", "https://bansify.com", "", 200L),
            SyncedRemoteTab("bad", "dev3", "Old", "   ", "Blank URL", 300L)
        )
        val decoded = SyncEngine.decodeRemoteTabs(SyncEngine.encodeRemoteTabs(tabs))
        assertEquals(2, decoded.size)
        assertEquals("Pixel", decoded[0].deviceName)
        assertEquals("Other device", decoded[1].deviceName)
        assertEquals("https://bansify.com", decoded[1].title)
        assertTrue(SyncEngine.decodeRemoteTabs("{broken").isEmpty())

        val keys = setOf("https://a.com" to "alice", "https://b.com" to "bob@example.com")
        assertEquals(keys, SyncEngine.decodeCredentialKeys(SyncEngine.encodeCredentialKeys(keys)))
        assertTrue(SyncEngine.decodeCredentialKeys(null).isEmpty())
    }

    @Test
    fun tabSecurityResolversPreserveStateOnTransientBlankAndPreventStickyInsecure() {
        // Transient blank transitions preserve current lock state.
        assertTrue(
            resolveTabSecurityOnPageStart(
                currentUrl = "https://example.com",
                currentIsSecure = true,
                nextUrl = "about:blank",
                isTransientBlank = true
            )
        )
        assertFalse(
            resolveTabSecurityOnPageStart(
                currentUrl = "https://example.com",
                currentIsSecure = true,
                nextUrl = "http://insecure.example",
                isTransientBlank = false
            )
        )

        // Same-origin HTTPS without explicit flag keeps verified lock.
        assertTrue(
            resolveTabSecurityOnLocationChange(
                currentUrl = "https://example.com/a",
                currentIsSecure = true,
                updatedUrl = "https://example.com/b",
                reportedIsSecure = null,
                isTransientBlank = false
            )
        )
        // Explicit reported security always wins.
        assertFalse(
            resolveTabSecurityOnLocationChange(
                currentUrl = "https://example.com/a",
                currentIsSecure = true,
                updatedUrl = "https://example.com/b",
                reportedIsSecure = false,
                isTransientBlank = false
            )
        )
        // Cross-origin HTTPS without reported flag does not blindly inherit old tab lock.
        assertTrue(
            resolveTabSecurityOnLocationChange(
                currentUrl = "https://example.com/a",
                currentIsSecure = false,
                updatedUrl = "https://other.example/b",
                reportedIsSecure = null,
                isTransientBlank = false
            )
        )
        assertFalse(
            resolveTabSecurityOnLocationChange(
                currentUrl = "https://example.com/a",
                currentIsSecure = true,
                updatedUrl = "http://other.example/b",
                reportedIsSecure = null,
                isTransientBlank = false
            )
        )
    }
}
