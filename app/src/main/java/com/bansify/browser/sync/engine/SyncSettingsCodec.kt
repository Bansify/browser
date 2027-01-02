package com.bansify.browser.sync.engine

import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.AppFontStyle
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.ExternalAppLinksMode
import com.bansify.browser.data.GeckoEtpLevel
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.ToolbarShortcut
import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned allowlist codec for cross-device [BrowserSettings] backup sync.
 *
 * Every property on [BrowserSettings] MUST be listed in either [SYNCED_SETTING_FIELDS]
 * or [DEVICE_LOCAL_SETTING_FIELDS]; enforced by `SyncReliabilityRegressionTest`.
 */
internal object SyncSettingsCodec {

    const val SCHEMA_VERSION = 2

    val SYNCED_SETTING_FIELDS: Set<String> = setOf(
        // Engine & Privacy
        "geckoEtpLevel",
        "geckoTotalCookieProtection",
        "geckoHttpsOnlyMode",
        "geckoResistFingerprinting",
        "safeBrowsingLevel",
        "httpsFirstEnabled",
        "doNotTrackEnabled",
        "stripTrackingParamsEnabled",
        "cookieBannerAutoReject",
        "thirdPartyCookiePolicy",
        "lockIncognitoOnLeave",
        "saveBrowsingHistory",
        "saveSearchHistory",
        "clearDataOnExitEnabled",
        "clearOnExitHistory",
        "clearOnExitCookies",
        "clearOnExitCache",
        "clearOnExitTabs",
        "saveFormDataEnabled",
        "autoSavePasswords",
        "neverSavePasswordOrigins",
        "builtInPasskeysEnabled",
        "autofillAddressesEnabled",
        "sitePermissionPromptsEnabled",
        // Search & Navigation
        "searchEngine",
        "searchSuggestionsEnabled",
        "customSearchName",
        "customSearchTemplate",
        "addressBarPosition",
        "homeToolbarPosition",
        "searchBarPosition",
        "homepageEnabled",
        "useCustomHomepage",
        "customHomepageUrl",
        "toolbarShortcut",
        "openExternalLinksInNewTab",
        "externalAppLinksMode",
        "autoCloseTabsDays",
        "edgeSwipeTabsEnabled",
        // Appearance & Display
        "themeMode",
        "forceDarkWebsites",
        "themeStyle",
        "appFontStyle",
        "accentPalette",
        "expressivePastelCards",
        "compactDensity",
        "useDynamicColor",
        // Notifications
        "notificationsEnabled",
        "downloadNotificationsEnabled",
        "webNotificationSoundEnabled",
        "webNotificationVibrateEnabled",
        "quietNotificationPrompts",
        "updateNotificationsEnabled",
        "backgroundReportChecksEnabled",
        "incognitoHideNotificationContent",
        // Web Content, Media & Downloads
        "javascriptEnabled",
        "cookiesEnabled",
        "popupsAllowed",
        "defaultDesktopSite",
        "mediaAutoplayEnabled",
        "backgroundMediaPlaybackEnabled",
        "pipVideoEnabled",
        "textZoomPercent",
        "forceEnableZoom",
        "simplifiedViewEnabled",
        "askWhereToSaveDownloads",
        // Home / NTP Sections
        "showNtpShortcuts",
        "showNtpBookmarks",
        "showNtpBansifyServices",
        "showNtpDiscover"
    )

    val DEVICE_LOCAL_SETTING_FIELDS: Set<String> = setOf(
        // Hardware / form factor / per-screen calibration
        "deviceFormFactor",
        "followDeviceDpi",
        "customDpi",
        // Developer diagnostics (never propagate across devices)
        "developerModeUnlocked",
        "developerOptionsEnabled",
        "showDeveloperToolsInMenu",
        "remoteDebuggingEnabled",
        // Local tactile & audio feedback preferences
        "soundEnabled",
        "soundVolume",
        "hapticEnabled",
        "hapticIntensity",
        "followSystemTouchSounds",
        "soundInIncognito",
        "soundClick",
        "soundScroll",
        "soundDialTick",
        "soundTabEvents",
        "soundBookmarkEvents",
        "soundDownloadEvents",
        "soundPullRefresh",
        "soundPageLoaded",
        "soundAccountUpdates",
        // Android TV & remote pointer calibration
        "tvPointerEnabled",
        "tvAutoPausePointerOnKeyboard",
        "tvPointerSpeed",
        "tvPointerAcceleration",
        "tvPointerSize",
        "tvPointerStyle",
        "tvPointerColor",
        "tvEdgeScrollSpeed",
        "tvPointerAutoHideSec",
        "tvOverscanMarginDp",
        "tvShowQuickBar",
        "tvForceDesktopSite",
        // Device-specific first-run completion state
        "onboardingCompleted"
    )

    fun encode(current: BrowserSettings): JSONObject = JSONObject().apply {
        put("v", SCHEMA_VERSION)
        // Engine & Privacy
        put("geckoEtpLevel", current.geckoEtpLevel.name)
        put("geckoTotalCookieProtection", current.geckoTotalCookieProtection)
        put("geckoHttpsOnlyMode", current.geckoHttpsOnlyMode)
        put("geckoResistFingerprinting", current.geckoResistFingerprinting)
        put("safeBrowsingLevel", current.safeBrowsingLevel.name)
        put("httpsFirstEnabled", current.httpsFirstEnabled)
        put("doNotTrackEnabled", current.doNotTrackEnabled)
        put("stripTrackingParamsEnabled", current.stripTrackingParamsEnabled)
        put("cookieBannerAutoReject", current.cookieBannerAutoReject)
        put("thirdPartyCookiePolicy", current.thirdPartyCookiePolicy.name)
        put("lockIncognitoOnLeave", current.lockIncognitoOnLeave)
        put("saveBrowsingHistory", current.saveBrowsingHistory)
        put("saveSearchHistory", current.saveSearchHistory)
        put("clearDataOnExitEnabled", current.clearDataOnExitEnabled)
        put("clearOnExitHistory", current.clearOnExitHistory)
        put("clearOnExitCookies", current.clearOnExitCookies)
        put("clearOnExitCache", current.clearOnExitCache)
        put("clearOnExitTabs", current.clearOnExitTabs)
        put("saveFormDataEnabled", current.saveFormDataEnabled)
        put("autoSavePasswords", current.autoSavePasswords)
        put("neverSavePasswordOrigins", JSONArray(current.neverSavePasswordOrigins.sorted()))
        put("builtInPasskeysEnabled", current.builtInPasskeysEnabled)
        put("autofillAddressesEnabled", current.autofillAddressesEnabled)
        put("sitePermissionPromptsEnabled", current.sitePermissionPromptsEnabled)
        // Search & Navigation
        put("searchEngine", current.searchEngine.name)
        put("searchSuggestionsEnabled", current.searchSuggestionsEnabled)
        put("customSearchName", current.customSearchName)
        put("customSearchTemplate", current.customSearchTemplate)
        put("addressBarPosition", current.addressBarPosition.name)
        put("homeToolbarPosition", current.homeToolbarPosition.name)
        put("searchBarPosition", current.searchBarPosition.name)
        put("homepageEnabled", current.homepageEnabled)
        put("useCustomHomepage", current.useCustomHomepage)
        put("customHomepageUrl", current.customHomepageUrl)
        put("toolbarShortcut", current.toolbarShortcut.name)
        put("openExternalLinksInNewTab", current.openExternalLinksInNewTab)
        put("externalAppLinksMode", current.externalAppLinksMode.name)
        put("autoCloseTabsDays", current.autoCloseTabsDays)
        put("edgeSwipeTabsEnabled", current.edgeSwipeTabsEnabled)
        // Appearance & Display
        put("themeMode", current.themeMode.name)
        put("forceDarkWebsites", current.forceDarkWebsites)
        put("themeStyle", current.themeStyle.name)
        put("appFontStyle", current.appFontStyle.name)
        put("accentPalette", current.accentPalette.name)
        put("expressivePastelCards", current.expressivePastelCards)
        put("compactDensity", current.compactDensity)
        put("useDynamicColor", current.useDynamicColor)
        // Notifications
        put("notificationsEnabled", current.notificationsEnabled)
        put("downloadNotificationsEnabled", current.downloadNotificationsEnabled)
        put("webNotificationSoundEnabled", current.webNotificationSoundEnabled)
        put("webNotificationVibrateEnabled", current.webNotificationVibrateEnabled)
        put("quietNotificationPrompts", current.quietNotificationPrompts)
        put("updateNotificationsEnabled", current.updateNotificationsEnabled)
        put("backgroundReportChecksEnabled", current.backgroundReportChecksEnabled)
        put("incognitoHideNotificationContent", current.incognitoHideNotificationContent)
        // Web Content, Media & Downloads
        put("javascriptEnabled", current.javascriptEnabled)
        put("cookiesEnabled", current.cookiesEnabled)
        put("popupsAllowed", current.popupsAllowed)
        put("defaultDesktopSite", current.defaultDesktopSite)
        put("mediaAutoplayEnabled", current.mediaAutoplayEnabled)
        put("backgroundMediaPlaybackEnabled", current.backgroundMediaPlaybackEnabled)
        put("pipVideoEnabled", current.pipVideoEnabled)
        put("textZoomPercent", current.textZoomPercent)
        put("forceEnableZoom", current.forceEnableZoom)
        put("simplifiedViewEnabled", current.simplifiedViewEnabled)
        put("askWhereToSaveDownloads", current.askWhereToSaveDownloads)
        // Home / NTP Sections
        put("showNtpShortcuts", current.showNtpShortcuts)
        put("showNtpBookmarks", current.showNtpBookmarks)
        put("showNtpBansifyServices", current.showNtpBansifyServices)
        put("showNtpDiscover", current.showNtpDiscover)
    }

    fun applyRemote(cur: BrowserSettings, obj: JSONObject): BrowserSettings = cur.copy(
        // Engine & Privacy
        geckoEtpLevel = enumOrDefault(obj, "geckoEtpLevel", cur.geckoEtpLevel),
        geckoTotalCookieProtection = obj.optBoolean("geckoTotalCookieProtection", cur.geckoTotalCookieProtection),
        geckoHttpsOnlyMode = obj.optBoolean("geckoHttpsOnlyMode", cur.geckoHttpsOnlyMode),
        geckoResistFingerprinting = obj.optBoolean("geckoResistFingerprinting", cur.geckoResistFingerprinting),
        safeBrowsingLevel = enumOrDefault(obj, "safeBrowsingLevel", cur.safeBrowsingLevel),
        httpsFirstEnabled = obj.optBoolean("httpsFirstEnabled", cur.httpsFirstEnabled),
        doNotTrackEnabled = obj.optBoolean("doNotTrackEnabled", cur.doNotTrackEnabled),
        stripTrackingParamsEnabled = obj.optBoolean("stripTrackingParamsEnabled", cur.stripTrackingParamsEnabled),
        cookieBannerAutoReject = obj.optBoolean("cookieBannerAutoReject", cur.cookieBannerAutoReject),
        thirdPartyCookiePolicy = enumOrDefault(obj, "thirdPartyCookiePolicy", cur.thirdPartyCookiePolicy),
        lockIncognitoOnLeave = obj.optBoolean("lockIncognitoOnLeave", cur.lockIncognitoOnLeave),
        saveBrowsingHistory = obj.optBoolean("saveBrowsingHistory", cur.saveBrowsingHistory),
        saveSearchHistory = obj.optBoolean("saveSearchHistory", cur.saveSearchHistory),
        clearDataOnExitEnabled = obj.optBoolean("clearDataOnExitEnabled", cur.clearDataOnExitEnabled),
        clearOnExitHistory = obj.optBoolean("clearOnExitHistory", cur.clearOnExitHistory),
        clearOnExitCookies = obj.optBoolean("clearOnExitCookies", cur.clearOnExitCookies),
        clearOnExitCache = obj.optBoolean("clearOnExitCache", cur.clearOnExitCache),
        clearOnExitTabs = obj.optBoolean("clearOnExitTabs", cur.clearOnExitTabs),
        saveFormDataEnabled = obj.optBoolean("saveFormDataEnabled", cur.saveFormDataEnabled),
        autoSavePasswords = obj.optBoolean("autoSavePasswords", cur.autoSavePasswords),
        neverSavePasswordOrigins = stringSetOrDefault(obj, "neverSavePasswordOrigins", cur.neverSavePasswordOrigins),
        builtInPasskeysEnabled = obj.optBoolean("builtInPasskeysEnabled", cur.builtInPasskeysEnabled),
        autofillAddressesEnabled = obj.optBoolean("autofillAddressesEnabled", cur.autofillAddressesEnabled),
        sitePermissionPromptsEnabled = obj.optBoolean("sitePermissionPromptsEnabled", cur.sitePermissionPromptsEnabled),
        // Search & Navigation
        searchEngine = enumOrDefault(obj, "searchEngine", cur.searchEngine),
        searchSuggestionsEnabled = obj.optBoolean("searchSuggestionsEnabled", cur.searchSuggestionsEnabled),
        customSearchName = obj.optString("customSearchName", cur.customSearchName).take(80),
        customSearchTemplate = sanitizeSearchTemplate(obj.optString("customSearchTemplate", cur.customSearchTemplate), cur.customSearchTemplate),
        addressBarPosition = enumOrDefault(obj, "addressBarPosition", cur.addressBarPosition),
        homeToolbarPosition = enumOrDefault(obj, "homeToolbarPosition", cur.homeToolbarPosition),
        searchBarPosition = enumOrDefault(obj, "searchBarPosition", cur.searchBarPosition),
        homepageEnabled = obj.optBoolean("homepageEnabled", cur.homepageEnabled),
        useCustomHomepage = obj.optBoolean("useCustomHomepage", cur.useCustomHomepage),
        customHomepageUrl = sanitizeHttpUrl(obj.optString("customHomepageUrl", cur.customHomepageUrl), cur.customHomepageUrl),
        toolbarShortcut = enumOrDefault(obj, "toolbarShortcut", cur.toolbarShortcut),
        openExternalLinksInNewTab = obj.optBoolean("openExternalLinksInNewTab", cur.openExternalLinksInNewTab),
        externalAppLinksMode = enumOrDefault(obj, "externalAppLinksMode", cur.externalAppLinksMode),
        autoCloseTabsDays = obj.optInt("autoCloseTabsDays", cur.autoCloseTabsDays).coerceIn(0, 365),
        edgeSwipeTabsEnabled = obj.optBoolean("edgeSwipeTabsEnabled", cur.edgeSwipeTabsEnabled),
        // Appearance & Display
        themeMode = enumOrDefault(obj, "themeMode", cur.themeMode),
        forceDarkWebsites = obj.optBoolean("forceDarkWebsites", cur.forceDarkWebsites),
        themeStyle = enumOrDefault(obj, "themeStyle", cur.themeStyle),
        appFontStyle = enumOrDefault(obj, "appFontStyle", cur.appFontStyle),
        accentPalette = enumOrDefault(obj, "accentPalette", cur.accentPalette),
        expressivePastelCards = obj.optBoolean("expressivePastelCards", cur.expressivePastelCards),
        compactDensity = obj.optBoolean("compactDensity", cur.compactDensity),
        useDynamicColor = obj.optBoolean("useDynamicColor", cur.useDynamicColor),
        // Notifications
        notificationsEnabled = obj.optBoolean("notificationsEnabled", cur.notificationsEnabled),
        downloadNotificationsEnabled = obj.optBoolean("downloadNotificationsEnabled", cur.downloadNotificationsEnabled),
        webNotificationSoundEnabled = obj.optBoolean("webNotificationSoundEnabled", cur.webNotificationSoundEnabled),
        webNotificationVibrateEnabled = obj.optBoolean("webNotificationVibrateEnabled", cur.webNotificationVibrateEnabled),
        quietNotificationPrompts = obj.optBoolean("quietNotificationPrompts", cur.quietNotificationPrompts),
        updateNotificationsEnabled = obj.optBoolean("updateNotificationsEnabled", cur.updateNotificationsEnabled),
        backgroundReportChecksEnabled = obj.optBoolean("backgroundReportChecksEnabled", cur.backgroundReportChecksEnabled),
        incognitoHideNotificationContent = obj.optBoolean("incognitoHideNotificationContent", cur.incognitoHideNotificationContent),
        // Web Content, Media & Downloads
        javascriptEnabled = obj.optBoolean("javascriptEnabled", cur.javascriptEnabled),
        cookiesEnabled = obj.optBoolean("cookiesEnabled", cur.cookiesEnabled),
        popupsAllowed = obj.optBoolean("popupsAllowed", cur.popupsAllowed),
        defaultDesktopSite = obj.optBoolean("defaultDesktopSite", cur.defaultDesktopSite),
        mediaAutoplayEnabled = obj.optBoolean("mediaAutoplayEnabled", cur.mediaAutoplayEnabled),
        backgroundMediaPlaybackEnabled = obj.optBoolean("backgroundMediaPlaybackEnabled", cur.backgroundMediaPlaybackEnabled),
        pipVideoEnabled = obj.optBoolean("pipVideoEnabled", cur.pipVideoEnabled),
        textZoomPercent = obj.optInt("textZoomPercent", cur.textZoomPercent).coerceIn(50, 200),
        forceEnableZoom = obj.optBoolean("forceEnableZoom", cur.forceEnableZoom),
        simplifiedViewEnabled = obj.optBoolean("simplifiedViewEnabled", cur.simplifiedViewEnabled),
        askWhereToSaveDownloads = obj.optBoolean("askWhereToSaveDownloads", cur.askWhereToSaveDownloads),
        // Home / NTP Sections
        showNtpShortcuts = obj.optBoolean("showNtpShortcuts", cur.showNtpShortcuts),
        showNtpBookmarks = obj.optBoolean("showNtpBookmarks", cur.showNtpBookmarks),
        showNtpBansifyServices = obj.optBoolean("showNtpBansifyServices", cur.showNtpBansifyServices),
        showNtpDiscover = obj.optBoolean("showNtpDiscover", cur.showNtpDiscover)
    )

    private inline fun <reified E : Enum<E>> enumOrDefault(obj: JSONObject, key: String, fallback: E): E {
        val raw = obj.optString(key, fallback.name)
        return runCatching { enumValueOf<E>(raw) }.getOrDefault(fallback)
    }

    private fun stringSetOrDefault(obj: JSONObject, key: String, fallback: Set<String>): Set<String> {
        if (!obj.has(key)) return fallback
        val arr = obj.optJSONArray(key) ?: return fallback
        return buildSet {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim().lowercase()
                if (item.isNotEmpty() && item.length <= 256) add(item)
            }
        }
    }

    internal fun sanitizeHttpUrl(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length in 1..2048 &&
            (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true))
        ) trimmed else fallback
    }

    internal fun sanitizeSearchTemplate(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.length in 1..2048 &&
            trimmed.contains("%s") &&
            (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true))
        ) trimmed else fallback
    }
}
