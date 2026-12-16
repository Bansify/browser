package com.bansify.browser.data

import android.graphics.Bitmap
import android.webkit.JsPromptResult
import android.webkit.JsResult
import java.util.UUID

enum class SearchEngine(
    val displayName: String,
    val domain: String,
    val queryUrlTemplate: String
) {
    GOOGLE("Google", "google.com", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "duckduckgo.com", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "bing.com", "https://www.bing.com/search?q=%s"),
    YAHOO("Yahoo!", "search.yahoo.com", "https://search.yahoo.com/search?p=%s"),
    BRAVE("Brave Search", "search.brave.com", "https://search.brave.com/search?q=%s"),
    ECOSIA("Ecosia", "ecosia.org", "https://www.ecosia.org/search?q=%s"),
    CUSTOM("Custom", "", "https://www.google.com/search?q=%s")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class BrowserThemeStyle(val displayName: String, val subtitle: String) {
    EXPRESSIVE("Bansify Expressive", "Pastel artwork & custom colors"),
    SIMPLE("Bansify Simple", "Clean Chrome minimal")
}

enum class AccentPalette(val displayName: String, val subtitle: String) {
    INDIGO("Bansify Indigo", "Signature expressive"),
    CHROME("Chrome Blue", "Google blue & slate"),
    FIREFOX("Firefox Flame", "Warm orange & violet"),
    INDIAN("Bharat Tiranga", "Saffron, Green & Chakra"),
    OCEAN("Ocean Lagoon", "Arctic teal & reef"),
    LAVENDER("Lavender", "Soft pastel amethyst"),
    MINT("Mint", "Fresh emerald")
}

enum class DeviceFormFactor(val displayName: String, val subtitle: String) {
    AUTO("Auto", "Automatically detect Phone, Tablet, Desktop, or Android TV"),
    PHONE("Phone", "Compact single-column mobile layout"),
    TABLET("Tablet", "Wide layout with top tab strip"),
    DESKTOP("Desktop", "Desktop workspace with top tab strip and top toolbar"),
    ANDROID_TV("Android TV", "TV overscan-safe margins and remote-friendly targets")
}

enum class AddressBarPosition(val label: String, val description: String) {
    TOP("Top", "Show address bar at the top of the screen"),
    BOTTOM("Bottom", "Move address bar to the bottom for easier one-handed reach")
}

enum class SearchBarPosition(val label: String, val description: String) {
    TOP("Top", "Show search bar at the top of the New Tab page"),
    BOTTOM("Bottom", "Pin search bar at the bottom of the New Tab page")
}

enum class SafeBrowsingLevel(val label: String, val summary: String) {
    ENHANCED(
        "Enhanced protection",
        "Faster, proactive protection against dangerous websites, downloads, and extensions"
    ),
    STANDARD(
        "Standard protection",
        "Standard protection against websites, downloads, and extensions known to be dangerous"
    ),
    NONE(
        "No protection (not recommended)",
        "Does not protect you against dangerous websites, downloads, and extensions"
    )
}

enum class ThirdPartyCookiePolicy(val label: String, val summary: String) {
    ALLOW("Allow third-party cookies", "Sites can use cookies to improve your browsing experience"),
    BLOCK_INCOGNITO(
        "Block third-party cookies in Incognito",
        "Features on some sites may break in Incognito mode"
    ),
    BLOCK_ALL(
        "Block third-party cookies",
        "Sites can't use cookies that track you across the web"
    )
}

enum class ToolbarShortcut(val label: String) {
    NEW_TAB("New tab"),
    SHARE("Share"),
    BOOKMARK("Bookmark"),
    NONE("None")
}

enum class TimeRange(val label: String, val durationMillis: Long) {
    LAST_15_MIN("Last 15 minutes", 15L * 60L * 1000L),
    LAST_HOUR("Last hour", 60L * 60L * 1000L),
    LAST_24_HOURS("Last 24 hours", 24L * 60L * 60L * 1000L),
    LAST_7_DAYS("Last 7 days", 7L * 24L * 60L * 60L * 1000L),
    LAST_4_WEEKS("Last 4 weeks", 28L * 24L * 60L * 60L * 1000L),
    ALL_TIME("All time", Long.MAX_VALUE)
}

enum class UserAgentPreset {
    DEFAULT,
    CHROME_ANDROID,
    DESKTOP_CHROME,
    FIREFOX_ANDROID,
    DESKTOP_FIREFOX,
    CUSTOM
}

enum class BrowserEngine(
    val displayName: String,
    val shortLabel: String,
    val badgeLabel: String,
    val engineFamily: String,
    val subtitle: String
) {
    WEBVIEW(
        displayName = "Android WebView (Blink / V8)",
        shortLabel = "WebView (Blink)",
        badgeLabel = "BLINK",
        engineFamily = "Chromium Blink + V8",
        subtitle = "System Chromium engine with low memory footprint & instant cold-start"
    ),
    GECKOVIEW(
        displayName = "Mozilla GeckoView (Quantum / SpiderMonkey)",
        shortLabel = "GeckoView (Quantum)",
        badgeLabel = "GECKO",
        engineFamily = "Mozilla Gecko 133 + SpiderMonkey",
        subtitle = "Firefox Quantum rendering profile with Enhanced Tracking Protection (ETP) & Total Cookie Protection"
    )
}

enum class GeckoEtpLevel(
    val label: String,
    val summary: String
) {
    STANDARD(
        "Standard (Balanced)",
        "Blocks social trackers, cross-site tracking cookies, cryptominers, and known fingerprinters"
    ),
    STRICT(
        "Strict (Maximum privacy)",
        "Aggressively blocks hidden trackers, fingerprinters, analytics beacons, and embedded third-party scripts"
    ),
    OFF(
        "Off",
        "Disables Gecko Enhanced Tracking Protection (standard host adblocker still applies if enabled)"
    )
}

data class BrowserSettings(
    val browserEngine: BrowserEngine = BrowserEngine.WEBVIEW,
    val geckoEtpLevel: GeckoEtpLevel = GeckoEtpLevel.STANDARD,
    val geckoTotalCookieProtection: Boolean = true,
    val geckoHttpsOnlyMode: Boolean = true,
    val geckoResistFingerprinting: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val homeToolbarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val searchBarPosition: SearchBarPosition = SearchBarPosition.TOP,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeStyle: BrowserThemeStyle = BrowserThemeStyle.EXPRESSIVE,
    val accentPalette: AccentPalette = AccentPalette.INDIGO,
    val expressivePastelCards: Boolean = true,
    val compactDensity: Boolean = false,
    val deviceFormFactor: DeviceFormFactor = DeviceFormFactor.AUTO,
    val followDeviceDpi: Boolean = true,
    val customDpi: Int = 0,
    val useDynamicColor: Boolean = true,
    val homepageEnabled: Boolean = true,
    val useCustomHomepage: Boolean = false,
    val customHomepageUrl: String = "https://www.google.com",
    val toolbarShortcut: ToolbarShortcut = ToolbarShortcut.NEW_TAB,
    val openExternalLinksInNewTab: Boolean = true,
    val autoCloseTabsDays: Int = 0,
    val safeBrowsingLevel: SafeBrowsingLevel = SafeBrowsingLevel.STANDARD,
    val httpsFirstEnabled: Boolean = true,
    val doNotTrackEnabled: Boolean = true,
    val thirdPartyCookiePolicy: ThirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_INCOGNITO,
    val lockIncognitoOnLeave: Boolean = false,
    val saveBrowsingHistory: Boolean = true,
    val saveSearchHistory: Boolean = true,
    val clearDataOnExitEnabled: Boolean = false,
    val clearOnExitHistory: Boolean = true,
    val clearOnExitCookies: Boolean = true,
    val clearOnExitCache: Boolean = true,
    val clearOnExitTabs: Boolean = false,
    val saveFormDataEnabled: Boolean = true,
    val autofillAddressesEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val downloadNotificationsEnabled: Boolean = true,
    val preferredLanguage: String = "English (United States)",
    val offerTranslatePages: Boolean = true,
    val javascriptEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val popupsAllowed: Boolean = false,
    val loadImagesEnabled: Boolean = true,
    val defaultDesktopSite: Boolean = false,
    val mediaAutoplayEnabled: Boolean = true,
    val textZoomPercent: Int = 100,
    val forceEnableZoom: Boolean = false,
    val simplifiedViewEnabled: Boolean = false,
    val askWhereToSaveDownloads: Boolean = false,
    /** Home Page / New Tab Page section visibility switches. */
    val showNtpShortcuts: Boolean = true,
    val showNtpBookmarks: Boolean = false,
    val showNtpBansifyServices: Boolean = true,
    val showNtpDiscover: Boolean = false,
    /** Domain -> BrowserEngine automatic routing rules (e.g. "addons.mozilla.org" -> GECKOVIEW). */
    val siteEngineRules: Map<String, BrowserEngine> = emptyMap(),
    /** Background audio playback & Picture-in-Picture (PiP) media controls. */
    val backgroundMediaPlaybackEnabled: Boolean = true,
    val pipVideoEnabled: Boolean = true,
    /** Host-based ad and tracker blocking, on by default, user can turn it off in Settings. */
    val adBlockEnabled: Boolean = true,
    /** Ask the user before a site gets camera, microphone or location. */
    val sitePermissionPromptsEnabled: Boolean = true,
    /** Name shown for a user-supplied search engine. */
    val customSearchName: String = "",
    /** Query template for the custom engine; %s is replaced with the query. */
    val customSearchTemplate: String = "",
    /** Developer Mode state persisted in DataStore. Off by default; unlocked via 7-tap About. */
    val developerModeUnlocked: Boolean = false,
    val developerOptionsEnabled: Boolean = false,
    val showDeveloperToolsInMenu: Boolean = false,
    val remoteDebuggingEnabled: Boolean = false,
    /** Sound & Haptics engine controls persisted in DataStore. */
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.1f,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.8f,
    val followSystemTouchSounds: Boolean = false,
    val soundInIncognito: Boolean = false,
    val soundClick: Boolean = true,
    val soundScroll: Boolean = true,
    val soundDialTick: Boolean = true,
    val soundTabEvents: Boolean = true,
    val soundBookmarkEvents: Boolean = true,
    val soundDownloadEvents: Boolean = true,
    val soundPullRefresh: Boolean = true,
    val soundPageLoaded: Boolean = true,
    val soundAccountUpdates: Boolean = true,
    /** Android TV Mode & Virtual Pointer settings persisted in DataStore. */
    val tvPointerEnabled: Boolean = true,
    val tvAutoPausePointerOnKeyboard: Boolean = true,
    val tvPointerSpeed: Float = 1.0f,
    val tvPointerAcceleration: Boolean = true,
    val tvPointerSize: TvPointerSize = TvPointerSize.MEDIUM,
    val tvPointerStyle: TvPointerStyle = TvPointerStyle.ARROW,
    val tvPointerColor: TvPointerColor = TvPointerColor.INDIGO,
    val tvEdgeScrollSpeed: Float = 1.0f,
    val tvPointerAutoHideSec: Int = 8,
    val tvOverscanMarginDp: Int = 0,
    val tvShowQuickBar: Boolean = true,
    val tvForceDesktopSite: Boolean = true,
    val onboardingCompleted: Boolean = false
) {
    /** Template to use for searches: the custom one when selected and valid, else the engine's. */
    val effectiveSearchTemplate: String
        get() = if (searchEngine == SearchEngine.CUSTOM &&
            customSearchTemplate.contains("%s")
        ) {
            customSearchTemplate
        } else if (searchEngine == SearchEngine.CUSTOM) {
            SearchEngine.GOOGLE.queryUrlTemplate
        } else {
            searchEngine.queryUrlTemplate
        }

    val isRemoteDebuggingActive: Boolean
        get() = developerModeUnlocked && developerOptionsEnabled && remoteDebuggingEnabled

    /**
     * Resolves the per-site engine rule for [url] if one matches the host or parent domain,
     * falling back to the global [browserEngine].
     */
    fun resolveEngineForUrl(url: String): BrowserEngine {
        if (!com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            return BrowserEngine.WEBVIEW
        }
        if (siteEngineRules.isEmpty() || url.isBlank() || url == BrowserTab.NEW_TAB_URL) {
            return browserEngine
        }
        val host = normalizeRuleHost(url)
        if (host.isBlank()) return browserEngine
        siteEngineRules[host]?.let { return it }
        // Match subdomains against registered parent domain rules
        for ((ruleHost, engine) in siteEngineRules) {
            if (host == ruleHost || host.endsWith(".$ruleHost")) {
                return engine
            }
        }
        return browserEngine
    }

    fun siteEngineRuleForHost(rawHostOrUrl: String): BrowserEngine? {
        val host = normalizeRuleHost(rawHostOrUrl)
        if (host.isBlank()) return null
        return siteEngineRules[host] ?: siteEngineRules.entries.firstOrNull { (ruleHost, _) ->
            host == ruleHost || host.endsWith(".$ruleHost")
        }?.value
    }

    companion object {
        fun normalizeRuleHost(rawHostOrUrl: String): String {
            val trimmed = rawHostOrUrl.trim().lowercase()
            if (trimmed.isBlank()) return ""
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            val parsedHost = runCatching { java.net.URI(withScheme).host }.getOrNull()
                ?: trimmed.substringAfter("://").substringBefore('/').substringBefore(':')
            return parsedHost.trim().lowercase().removePrefix("www.").trim('.')
        }
    }
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = NEW_TAB_URL,
    val title: String = "New tab",
    val isIncognito: Boolean = false,
    val isDesktopSite: Boolean = false,
    val engineOverride: BrowserEngine? = null,
    val openerTabId: String? = null,
    val userAgentPreset: UserAgentPreset = UserAgentPreset.DEFAULT,
    val customUserAgent: String = "",
    val groupName: String? = null,
    val groupColor: Long? = null,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false,
    val favicon: Bitmap? = null,
    val thumbnail: Bitmap? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis()
) {
    val isNewTab: Boolean
        get() = url.isBlank() || url == NEW_TAB_URL

    fun effectiveEngine(settings: BrowserSettings): BrowserEngine {
        if (!com.bansify.browser.BuildConfig.HAS_GECKOVIEW) {
            return BrowserEngine.WEBVIEW
        }
        if (engineOverride != null) return engineOverride
        // Route Incognito tabs to Mozilla GeckoView private mode (ephemeral isolated cookies/storage)
        // whenever GeckoView is available, preventing Android WebView's global CookieManager leak.
        if (isIncognito &&
            com.bansify.browser.browser.gecko.GeckoRuntimeProvider.status.value !=
            com.bansify.browser.browser.gecko.GeckoRuntimeProvider.RuntimeStatus.FAILED
        ) {
            return BrowserEngine.GECKOVIEW
        }
        return settings.resolveEngineForUrl(url)
    }

    companion object {
        const val NEW_TAB_URL = "bansify://newtab"
    }
}

data class InAppDocumentItem(
    val title: String,
    val localPath: String,
    val mimeType: String,
    val sourceUrl: String = ""
) {
    val isPdf: Boolean
        get() = mimeType.equals("application/pdf", ignoreCase = true) ||
            localPath.endsWith(".pdf", ignoreCase = true) ||
            title.endsWith(".pdf", ignoreCase = true)
}

data class ClosedTab(
    val title: String,
    val url: String,
    val closedAt: Long = System.currentTimeMillis()
)

data class ReadingModeContent(
    val title: String,
    val domain: String,
    val url: String,
    val paragraphs: List<String>
)

/**
 * Ephemeral in-memory prompt state when a login form or fetch/XHR with a password field is detected.
 * Plaintext password is only kept while the bottom sheet is open and encrypted via AES-GCM on save.
 */
data class PendingPasswordCapture(
    val origin: String,
    val username: String,
    val plainPassword: String,
    val existingCredentialId: Long? = null
) {
    val isUpdate: Boolean
        get() = existingCredentialId != null
}

/**
 * Parsed Web App Manifest + page metadata for the "Add to Home screen" (honest PWA-lite) flow.
 */
data class WebAppManifestInfo(
    val name: String,
    val shortName: String,
    val startUrl: String,
    val iconUrl: String? = null,
    val iconBitmap: Bitmap? = null,
    val themeColor: String? = null,
    val hasManifest: Boolean = false
)

enum class SettingsSubScreen(val title: String) {
    MAIN("Settings"),
    BANSIFY_ACCOUNT("Bansify Account & sync"),
    BANSIFY_SERVICES("Bansify services"),
    BROWSER_ENGINE("Browser engine"),
    EXTENSIONS("Extensions"),
    DEVICE_DISPLAY("Device & display"),
    TV_SETTINGS("Android TV & remote"),
    SEARCH_ENGINE("Search engine"),
    ADDRESS_BAR("Address bar"),
    PRIVACY_SECURITY("Privacy and security"),
    SAFE_BROWSING("Safe Browsing"),
    BLOCKING_PERMISSIONS("Ad blocking and permissions"),
    THIRD_PARTY_COOKIES("Third-party cookies"),
    SAFETY_CHECK("Safety check"),
    DEFAULT_BROWSER("Default browser"),
    AUTOFILL("Autofill and passwords"),
    TABS("Tabs and tab groups"),
    HOMEPAGE("Homepage"),
    NOTIFICATIONS("Notifications"),
    APPEARANCE("Appearance"),
    SOUND_VIBRATION("Sound & vibration"),
    TOOLBAR_SHORTCUT("Toolbar shortcut"),
    THEME("Theme"),
    ACCESSIBILITY("Accessibility"),
    SITE_SETTINGS("Site settings"),
    LANGUAGES("Languages"),
    DOWNLOADS_SETTINGS("Downloads"),
    HELP_SUPPORT("Help & support"),
    FEEDBACK("Send feedback"),
    BUG_REPORT("Report bug & contribute"),
    ABOUT("About Bansify"),
    DEVELOPER_OPTIONS("Developer options"),
    DEV_REMOTE_DEBUGGING("Remote debugging"),
    DEV_JS_CONSOLE("JavaScript console"),
    DEV_PAGE_SOURCE("Page source"),
    DEV_DEVICE_WEBVIEW_INFO("Device and WebView info"),
    DEV_USER_AGENT("User agent"),
    DEV_SITE_DATA("Site data"),
    DEV_ERROR_LOG("Website error log"),
    APP_CRASH_LOGS("Crash logs & diagnostics")
}

enum class ServiceId(val title: String, val url: String) {
    MAIL("Mail", "https://mail.bansify.com/?embed=1"),
    ACCOUNTS("Accounts", "https://accounts.bansify.com/?embed=1"),
    DRIVE("Drive", "https://drive.bansify.com/?embed=1"),
    NOTES("Notes", "https://notes.bansify.com/?embed=1"),
    PAY("Pay", "https://pay.bansify.com/?embed=1")
}

sealed interface BrowserOverlay {
    data object None : BrowserOverlay
    data class TabSwitcher(val showIncognito: Boolean = false) : BrowserOverlay
    data class Omnibox(val initialQuery: String = "") : BrowserOverlay
    data object Bookmarks : BrowserOverlay
    data object ReadingList : BrowserOverlay
    data object History : BrowserOverlay
    data object Downloads : BrowserOverlay
    data object RecentTabs : BrowserOverlay
    data object DeleteBrowsingData : BrowserOverlay
    data class Settings(
        val subScreen: SettingsSubScreen = SettingsSubScreen.MAIN,
        val closeOnBack: Boolean = false
    ) : BrowserOverlay
    data class Service(val id: ServiceId) : BrowserOverlay
    data object BrowserAlerts : BrowserOverlay
}

sealed interface JsDialogState {
    data class Alert(val url: String, val message: String, val result: JsResult) : JsDialogState
    data class Confirm(val url: String, val message: String, val result: JsResult) : JsDialogState
    data class Prompt(
        val url: String,
        val message: String,
        val defaultValue: String,
        val result: JsPromptResult
    ) : JsDialogState
}

data class FindInPageState(
    val isActive: Boolean = false,
    val query: String = "",
    val activeMatchOrdinal: Int = 0,
    val numberOfMatches: Int = 0
)

data class SnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)
