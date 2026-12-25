package com.bansify.browser

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BansifyServicesConfig
import com.bansify.browser.data.BansifyServicesPreferences
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ServiceOpenTarget
import com.bansify.browser.data.ServiceViewMode
import com.bansify.browser.ui.screens.BansifyServicesScreen
import com.bansify.browser.ui.screens.ChromeHomeScreen
import com.bansify.browser.ui.screens.HomeScreenActions
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class BansifyServicesSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun servicesPreferences_resolvesPerAppModesAndHomeVisibility() {
        val store = BansifyServicesPreferences(context = null)
        assertEquals(
            listOf(
                ServiceId.MAIL,
                ServiceId.DRIVE,
                ServiceId.ACCOUNTS,
                ServiceId.AI,
                ServiceId.PAY,
                ServiceId.NOTES
            ),
            BansifyServicesConfig.DEFAULT_HOME_DOCK_ORDER
        )
        assertFalse(store.config.value.resolveDesktopMode(ServiceId.AI, globalDefaultDesktop = false))
        assertTrue(store.config.value.resolveDesktopMode(ServiceId.AI, globalDefaultDesktop = true))

        store.setDefaultViewMode(ServiceViewMode.DESKTOP)
        store.setAppViewMode(ServiceId.AI, ServiceViewMode.MOBILE)
        store.setServiceVisibleOnHome(ServiceId.PAY, false)
        store.setOpenTarget(ServiceOpenTarget.BROWSER_TAB)
        store.setMaxCachedApps(2)

        val cfg = store.config.value
        assertTrue(cfg.resolveDesktopMode(ServiceId.MAIL, globalDefaultDesktop = false))
        assertFalse(cfg.resolveDesktopMode(ServiceId.AI, globalDefaultDesktop = true))
        assertFalse(ServiceId.PAY in cfg.visibleHomeDockServices())
        assertEquals(ServiceOpenTarget.BROWSER_TAB, cfg.openTarget)
        assertEquals(2, cfg.maxCachedApps)

        store.resetToDefaults()
        assertEquals(BansifyServicesConfig(), store.config.value)
    }

    @Test
    fun homeDock_replacesFilesWithAiSwapsNotesAndShowsServiceSettingsAction() {
        var serviceSettingsOpened = false
        var openedService: ServiceId? = null
        composeRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false
            ) {
                BansifyBrowserTheme {
                    ChromeHomeScreen(
                        isIncognito = false,
                        settings = BrowserSettings(
                            showNtpShortcuts = false,
                            showNtpBookmarks = false,
                            showNtpBansifyServices = true,
                            showNtpDiscover = false
                        ),
                        shortcuts = emptyList(),
                        actions = HomeScreenActions(
                            onSearchClick = {},
                            onVoiceSearchClick = {},
                            onOpenUrl = {},
                            onAddShortcut = { _, _ -> },
                            onUpdateShortcut = {},
                            onDeleteShortcut = {},
                            onToggleIncognitoBlockThirdParty = {},
                            onOpenService = { openedService = it },
                            onOpenServiceSettings = { serviceSettingsOpened = true }
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("ntp_service_files_tile").assertDoesNotExist()
        val accountsBounds = composeRule.onNodeWithTag("ntp_service_accounts_tile").assertIsDisplayed().getUnclippedBoundsInRoot()
        val aiBounds = composeRule.onNodeWithTag("ntp_service_ai_tile").assertIsDisplayed().getUnclippedBoundsInRoot()
        val payBounds = composeRule.onNodeWithTag("ntp_service_pay_tile").assertIsDisplayed().getUnclippedBoundsInRoot()
        val notesBounds = composeRule.onNodeWithTag("ntp_service_notes_tile").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("AI should be right of Accounts", aiBounds.left > accountsBounds.left)
        assertTrue("Pay should be right of AI", payBounds.left > aiBounds.left)
        assertTrue("Notes should be right of Pay", notesBounds.left > payBounds.left)

        composeRule.onNodeWithTag("ntp_service_ai_tile").performClick()
        assertEquals(ServiceId.AI, openedService)

        composeRule.onNodeWithText("Service Settings").assertIsDisplayed()
        composeRule.onNodeWithTag("ntp_bansify_services_settings").performClick()
        assertTrue(serviceSettingsOpened)
    }

    @Test
    fun servicesSettingsScreen_exposesCacheAndPerAppDisplayControls() {
        var fastCacheVal: Boolean? = null
        var aiMode: ServiceViewMode? = null
        var cacheCleared = false
        composeRule.setContent {
            BansifyBrowserTheme {
                BansifyServicesScreen(
                    accountState = BansifyAccountState(),
                    onBack = {},
                    onUpdateSync = {},
                    servicesConfig = BansifyServicesConfig(),
                    warmCachedAppsCount = 2,
                    onSetFastCacheEnabled = { fastCacheVal = it },
                    onSetAppViewMode = { id, mode -> if (id == ServiceId.AI) aiMode = mode },
                    onClearServicesCache = { cacheCleared = true }
                )
            }
        }

        composeRule.onNodeWithTag("bansify_services_list").performScrollToKey("service_fast_cache")
        composeRule.onNodeWithTag("services_fast_cache_switch").performClick()
        assertEquals(false, fastCacheVal)
        composeRule.onNodeWithTag("bansify_services_list").performScrollToKey("service_app_mode_AI")
        composeRule.onNodeWithTag("services_app_mode_ai_desktop").performClick()
        assertEquals(ServiceViewMode.DESKTOP, aiMode)
        composeRule.onNodeWithTag("bansify_services_list").performScrollToKey("service_clear_cache")
        composeRule.onNodeWithTag("services_clear_cache_button").performClick()
        assertTrue(cacheCleared)
    }
}
