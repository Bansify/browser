package com.bansify.browser

import android.content.Context
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserPreferences
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.SafeBrowsingLevel
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.data.ThirdPartyCookiePolicy
import com.bansify.browser.data.ToolbarShortcut
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies that every single field in [BrowserSettings] round-trips through [BrowserPreferences]
 * DataStore preferences without loss or silent fallback to defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsPersistenceTest {

    @Test
    fun `every field in BrowserSettings round-trips through DataStore preferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val browserPreferences = BrowserPreferences(context)

        val custom = BrowserSettings(
            searchEngine = SearchEngine.DUCKDUCKGO,
            addressBarPosition = AddressBarPosition.BOTTOM,
            themeMode = ThemeMode.DARK,
            accentPalette = AccentPalette.EMERALD,
            expressivePastelCards = false,
            compactDensity = true,
            deviceFormFactor = DeviceFormFactor.TABLET,
            followDeviceDpi = false,
            customDpi = 320,
            useDynamicColor = false,
            homepageEnabled = false,
            useCustomHomepage = true,
            customHomepageUrl = "https://bansify.com/start",
            toolbarShortcut = ToolbarShortcut.SHARE,
            openExternalLinksInNewTab = false,
            autoCloseTabsDays = 7,
            safeBrowsingLevel = SafeBrowsingLevel.ENHANCED,
            httpsFirstEnabled = false,
            doNotTrackEnabled = false,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL,
            lockIncognitoOnLeave = true,
            saveFormDataEnabled = false,
            autofillAddressesEnabled = false,
            notificationsEnabled = false,
            downloadNotificationsEnabled = false,
            preferredLanguage = "Hindi (India)",
            offerTranslatePages = false,
            javascriptEnabled = false,
            cookiesEnabled = false,
            popupsAllowed = true,
            loadImagesEnabled = false,
            defaultDesktopSite = true,
            mediaAutoplayEnabled = false,
            textZoomPercent = 135,
            forceEnableZoom = true,
            simplifiedViewEnabled = true,
            askWhereToSaveDownloads = true,
            showRecentCardsOnNtp = false,
            showFeedRecentlyVisited = false,
            showFeedBookmarks = false,
            showFeedDownloads = false,
            showFeedReadingList = false,
            adBlockEnabled = false,
            sitePermissionPromptsEnabled = false,
            customSearchName = "Kagi",
            customSearchTemplate = "https://kagi.com/search?q=%s",
            developerModeUnlocked = false,
            developerOptionsEnabled = false,
            remoteDebuggingEnabled = true,
            soundEnabled = false,
            soundVolume = 0.65f,
            hapticEnabled = false,
            hapticIntensity = 0.45f,
            followSystemTouchSounds = true,
            soundInIncognito = true,
            soundClick = false,
            soundScroll = false,
            soundDialTick = false,
            soundTabEvents = false,
            soundBookmarkEvents = false,
            soundDownloadEvents = false,
            soundPullRefresh = false,
            soundPageLoaded = false,
            soundAccountUpdates = false,
            onboardingCompleted = true
        )

        val prefs = mutablePreferencesOf()
        browserPreferences.writeSettings(prefs, custom)
        val restored = browserPreferences.readSettings(prefs)

        assertEquals(custom, restored)
    }
}
