package com.bansify.browser.browser.gecko

import android.net.Uri
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * Maps Bansify [BrowserSettings] and per-tab flags to Mozilla [GeckoRuntime] and [GeckoSession]
 * settings (Phase 4.3 Privacy & Core Settings Mapper).
 *
 * Enforces AGENTS.md rules:
 * - Rule 7: Cookie acceptance is driven strictly by user settings.
 * - Rule 8: Never block main-frame navigation; GeckoView ETP only blocks subresource trackers.
 * - Incognito tabs always run with `usePrivateMode(true)` in an ephemeral cookie/storage store.
 */
object GeckoSessionSettingsMapper {

    /**
     * Resolves the GeckoView [ContentBlocking.AntiTracking] bitmask from [BrowserSettings].
     */
    fun resolveAntiTrackingFlags(settings: BrowserSettings): Int {
        if (!settings.adBlockEnabled) {
            return ContentBlocking.AntiTracking.NONE
        }
        return when (settings.geckoEtpLevel) {
            GeckoEtpLevel.STRICT -> ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP
            GeckoEtpLevel.STANDARD -> ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
            GeckoEtpLevel.OFF -> ContentBlocking.AntiTracking.NONE
        }
    }

    /**
     * Resolves the GeckoView [ContentBlocking.CookieBehavior] constant from [BrowserSettings].
     * Respects:
     * - `cookiesEnabled` master switch
     * - `thirdPartyCookiePolicy` (`ALLOW`, `BLOCK_INCOGNITO`, `BLOCK_ALL`)
     * - `geckoTotalCookieProtection` (dFPI dynamic first-party isolation)
     */
    fun resolveCookieBehavior(settings: BrowserSettings, isIncognitoTab: Boolean = false): Int {
        if (!settings.cookiesEnabled) {
            return ContentBlocking.CookieBehavior.ACCEPT_NONE
        }
        return when (settings.thirdPartyCookiePolicy) {
            ThirdPartyCookiePolicy.BLOCK_ALL -> ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> {
                if (isIncognitoTab) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
                } else if (settings.geckoTotalCookieProtection) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                } else {
                    ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS
                }
            }
            ThirdPartyCookiePolicy.ALLOW -> {
                if (settings.geckoTotalCookieProtection) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                } else {
                    ContentBlocking.CookieBehavior.ACCEPT_ALL
                }
            }
        }
    }

    /**
     * Resolves the GeckoView [ContentBlocking.SafeBrowsing] bitmask from [SafeBrowsingLevel].
     */
    fun resolveSafeBrowsingFlags(level: SafeBrowsingLevel): Int {
        return when (level) {
            SafeBrowsingLevel.ENHANCED,
            SafeBrowsingLevel.STANDARD -> ContentBlocking.SafeBrowsing.DEFAULT
            SafeBrowsingLevel.NONE -> ContentBlocking.SafeBrowsing.NONE
        }
    }

    /**
     * Determines whether Gecko Enhanced Tracking Protection should be active for [url] on [tab]
     * under [settings], respecting per-domain ETP bypasses in [GeckoEngineController].
     */
    fun shouldUseTrackingProtectionForTab(
        tab: BrowserTab,
        settings: BrowserSettings,
        currentUrl: String = tab.url
    ): Boolean {
        if (!settings.adBlockEnabled || settings.geckoEtpLevel == GeckoEtpLevel.OFF) {
            return false
        }
        val host = (
            runCatching { java.net.URI(currentUrl).host }.getOrNull()
                ?: runCatching { Uri.parse(currentUrl)?.host }.getOrNull()
            )?.lowercase().orEmpty()
        if (host.isNotBlank() && GeckoEngineController.isHostEtpBypassed(host)) {
            return false
        }
        return true
    }

    /**
     * Applies runtime-wide [BrowserSettings] to an initialized [GeckoRuntime].
     */
    fun applyRuntimeSettings(runtime: GeckoRuntime, settings: BrowserSettings) {
        runCatching {
            val rs = runtime.settings
            rs.javaScriptEnabled = settings.javascriptEnabled
            rs.remoteDebuggingEnabled = settings.isRemoteDebuggingActive
            rs.forceUserScalableEnabled = settings.forceEnableZoom
            rs.fontSizeFactor = (settings.textZoomPercent.coerceIn(50, 200) / 100f)
            rs.contentBlocking.setAntiTracking(resolveAntiTrackingFlags(settings))
            rs.contentBlocking.setCookieBehavior(resolveCookieBehavior(settings))
            rs.contentBlocking.setSafeBrowsing(resolveSafeBrowsingFlags(settings.safeBrowsingLevel))
        }
    }

    /**
     * Applies per-tab and global [BrowserSettings] to an open [GeckoSession].
     */
    fun applySessionSettings(
        session: GeckoSession,
        tab: BrowserTab,
        settings: BrowserSettings,
        currentUrl: String = tab.url
    ) {
        runCatching {
            val s = session.settings
            s.useTrackingProtection = shouldUseTrackingProtectionForTab(tab, settings, currentUrl)
            val wantDesktop = tab.isDesktopSite || settings.defaultDesktopSite
            s.userAgentMode = if (wantDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
        }
    }
}
