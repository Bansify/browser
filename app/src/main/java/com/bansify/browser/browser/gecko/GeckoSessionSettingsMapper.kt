package com.bansify.browser.browser.gecko

import android.net.Uri
import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.UserAgentUtils
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.UserAgentPreset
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

    private val protectedAssetCdnHosts = setOf(
        "github.com",
        "githubusercontent.com",
        "githubassets.com",
        "ghcr.io",
        "googleusercontent.com",
        "gstatic.com",
        "ggpht.com",
        "ytimg.com",
        "googleapis.com",
        "cloudflare.com",
        "fastly.net",
        "jsdelivr.net",
        "unpkg.com",
        "akamaihd.net",
        "bansify.com"
    )

    fun isSsoIdentityHost(host: String): Boolean = UrlUtils.isProtectedSsoHost(host)

    fun isProtectedAssetCdnHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val clean = host.trim().lowercase().trimEnd('.')
        return protectedAssetCdnHosts.any { cdn ->
            clean == cdn || clean.endsWith(".$cdn")
        }
    }

    /**
     * Resolves whether GeckoView should natively send `Sec-GPC: 1` and expose
     * `navigator.globalPrivacyControl = true`.
     */
    fun resolveGlobalPrivacyControl(settings: BrowserSettings): Boolean =
        settings.doNotTrackEnabled || settings.geckoEtpLevel != GeckoEtpLevel.OFF

    /**
     * Resolves GeckoView `PermissionDelegate.onContentPermissionRequest` outcomes for non-hardware
     * permissions (`PERMISSION_STORAGE_ACCESS`, `PERMISSION_TRACKING`, `PERMISSION_AUTOPLAY_*`)
     * instead of returning unhandled `VALUE_PROMPT`.
     */
    fun resolveContentPermissionValue(
        permission: Int,
        pageUri: String?,
        thirdPartyOrigin: String?,
        privateMode: Boolean,
        settings: BrowserSettings
    ): Int {
        val pageHost = extractHost(pageUri)
        val thirdPartyHost = extractHost(thirdPartyOrigin)
        val allowValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        val denyValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        val promptValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT

        return when (permission) {
            GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> {
                if (!settings.cookiesEnabled || settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_ALL) {
                    return denyValue
                }
                val ssoOrBypassed = isSsoIdentityHost(pageHost) ||
                    isSsoIdentityHost(thirdPartyHost) ||
                    GeckoEngineController.isHostEtpBypassed(pageHost)
                if (privateMode && settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_INCOGNITO) {
                    return if (ssoOrBypassed) allowValue else denyValue
                }
                if (ssoOrBypassed ||
                    isProtectedAssetCdnHost(thirdPartyHost) ||
                    settings.geckoEtpLevel != GeckoEtpLevel.STRICT
                ) {
                    allowValue
                } else {
                    denyValue
                }
            }
            GeckoSession.PermissionDelegate.PERMISSION_TRACKING -> {
                if (settings.geckoEtpLevel == GeckoEtpLevel.OFF ||
                    isSsoIdentityHost(pageHost) ||
                    GeckoEngineController.isHostEtpBypassed(pageHost)
                ) {
                    allowValue
                } else {
                    denyValue
                }
            }
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> allowValue
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE ->
                if (settings.mediaAutoplayEnabled) allowValue else denyValue
            else -> promptValue
        }
    }

    private fun extractHost(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        return (
            runCatching { java.net.URI(rawUrl.trim()).host }.getOrNull()
                ?: runCatching { Uri.parse(rawUrl.trim())?.host }.getOrNull()
            )?.lowercase().orEmpty().trimEnd('.')
    }

    /**
     * Determines whether Gecko Enhanced Tracking Protection should be active for [url] on [tab]
     * under [settings], respecting per-domain ETP bypasses in [GeckoEngineController] and
     * protecting core SSO/OAuth login origins from cookie/script breakage.
     */
    fun shouldUseTrackingProtectionForTab(
        tab: BrowserTab,
        settings: BrowserSettings,
        currentUrl: String = tab.url
    ): Boolean {
        val trimmedUrl = currentUrl.trim()
        if (trimmedUrl.startsWith("moz-extension://", ignoreCase = true) ||
            trimmedUrl.startsWith("about:", ignoreCase = true) ||
            trimmedUrl.startsWith("data:", ignoreCase = true) ||
            trimmedUrl.startsWith("resource:", ignoreCase = true) ||
            trimmedUrl.startsWith("chrome:", ignoreCase = true)
        ) {
            return false
        }
        val host = (
            runCatching { java.net.URI(trimmedUrl).host }.getOrNull()
                ?: runCatching { Uri.parse(trimmedUrl)?.host }.getOrNull()
            )?.lowercase().orEmpty()
        if (host.isNotBlank() && (GeckoEngineController.isHostEtpBypassed(host) || isSsoIdentityHost(host))) {
            return false
        }
        if (tab.isIncognito && settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_INCOGNITO) {
            return true
        }
        if (settings.geckoEtpLevel == GeckoEtpLevel.OFF) {
            return false
        }
        return true
    }

    /**
     * Resolves GeckoView's HTTPS-Only policy from [BrowserSettings.geckoHttpsOnlyMode].
     */
    fun resolveAllowInsecureConnections(settings: BrowserSettings): Int {
        return if (settings.geckoHttpsOnlyMode) {
            org.mozilla.geckoview.GeckoRuntimeSettings.HTTPS_ONLY
        } else {
            org.mozilla.geckoview.GeckoRuntimeSettings.ALLOW_ALL
        }
    }

    /**
     * Maps Bansify [com.bansify.browser.data.ThemeMode] to GeckoView `prefers-color-scheme`.
     */
    fun resolvePreferredColorScheme(settings: BrowserSettings): Int {
        return when (settings.themeMode) {
            com.bansify.browser.data.ThemeMode.DARK -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK
            com.bansify.browser.data.ThemeMode.LIGHT -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            com.bansify.browser.data.ThemeMode.SYSTEM -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
    }

    /**
     * Returns true when websites should render in dark mode (explicit Dark theme, or System theme
     * while the device is currently in dark mode).
     */
    fun isWebsiteDarkModeActive(settings: BrowserSettings, isSystemDark: Boolean): Boolean {
        return when (settings.themeMode) {
            com.bansify.browser.data.ThemeMode.DARK -> true
            com.bansify.browser.data.ThemeMode.LIGHT -> false
            com.bansify.browser.data.ThemeMode.SYSTEM -> isSystemDark
        }
    }

    /**
     * Applies runtime-wide [BrowserSettings] to an initialized [GeckoRuntime].
     */
    fun applyRuntimeSettings(
        runtime: GeckoRuntime,
        settings: BrowserSettings,
        isIncognitoActive: Boolean = false
    ) {
        val rs = runtime.settings
        runCatching { rs.javaScriptEnabled = settings.javascriptEnabled }
        runCatching { rs.remoteDebuggingEnabled = settings.isRemoteDebuggingActive }
        runCatching { rs.setAboutConfigEnabled(settings.developerModeUnlocked && settings.developerOptionsEnabled) }
        runCatching { rs.forceUserScalableEnabled = settings.forceEnableZoom }
        runCatching {
            if (rs.automaticFontSizeAdjustment) {
                rs.automaticFontSizeAdjustment = false
            }
            // When JavaScript is enabled, the built-in GeckoView extension applies full-page CSS
            // zoom so text + layout scale cleanly without double-zooming; fall back to native
            // fontSizeFactor when JavaScript is disabled.
            val desiredFactor = if (settings.javascriptEnabled) {
                1.0f
            } else {
                settings.textZoomPercent.coerceIn(50, 200) / 100f
            }
            rs.fontSizeFactor = desiredFactor
        }
        runCatching { rs.setAllowInsecureConnections(resolveAllowInsecureConnections(settings)) }
        runCatching { rs.setPreferredColorScheme(resolvePreferredColorScheme(settings)) }
        runCatching { rs.setGlobalPrivacyControl(resolveGlobalPrivacyControl(settings)) }
        runCatching { rs.setFingerprintingProtection(settings.geckoResistFingerprinting) }
        runCatching { rs.contentBlocking.setAntiTracking(resolveAntiTrackingFlags(settings)) }
        runCatching { rs.contentBlocking.setCookieBehavior(resolveCookieBehavior(settings, isIncognitoActive)) }
        runCatching { rs.contentBlocking.setSafeBrowsing(resolveSafeBrowsingFlags(settings.safeBrowsingLevel)) }
    }

    /**
     * Resolves an explicit GeckoView `userAgentOverride` string when the user selects a custom
     * or non-default UA preset in Developer Mode, or `null` when standard GeckoView mobile/desktop
     * behavior should be used.
     */
    fun resolveUserAgentOverride(tab: BrowserTab): String? {
        return when (tab.userAgentPreset) {
            UserAgentPreset.DEFAULT -> null
            UserAgentPreset.FIREFOX_ANDROID -> null
            UserAgentPreset.DESKTOP_FIREFOX -> null
            UserAgentPreset.CHROME_ANDROID -> UserAgentUtils.FALLBACK_CHROME_ANDROID_UA
            UserAgentPreset.DESKTOP_CHROME -> UserAgentUtils.FALLBACK_DESKTOP_CHROME_UA
            UserAgentPreset.CUSTOM -> {
                val trimmed = tab.customUserAgent.trim()
                if (UserAgentUtils.isValidCustomUserAgent(trimmed)) trimmed else null
            }
        }
    }

    /**
     * Returns the human-readable effective User-Agent currently active for [tab] (used in Developer
     * Options diagnostics & User-Agent screen).
     */
    fun resolveEffectiveUserAgent(tab: BrowserTab): String {
        resolveUserAgentOverride(tab)?.let { return it }
        val isDesktop = tab.isDesktopSite || tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX
        return GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktop)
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
            val wantDesktop = tab.isDesktopSite ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_CHROME ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX
            s.userAgentMode = if (wantDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            s.viewportMode = if (wantDesktop) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            s.userAgentOverride = resolveUserAgentOverride(tab)
        }
    }
}
