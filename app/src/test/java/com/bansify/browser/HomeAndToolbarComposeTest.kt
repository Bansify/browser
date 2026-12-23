package com.bansify.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.data.FindInPageState
import com.bansify.browser.data.SearchBarPosition
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.components.ChromeToolbar
import com.bansify.browser.ui.components.ChromeToolbarActions
import com.bansify.browser.ui.components.ChromeToolbarState
import com.bansify.browser.ui.screens.ChromeHomeScreen
import com.bansify.browser.ui.screens.HomeScreenActions
import com.bansify.browser.ui.theme.LocalDeviceFormFactor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class HomeAndToolbarComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun noopToolbarActions(
        onHomeClick: () -> Unit = {},
        onOmniboxClick: () -> Unit = {},
        onVoiceSearchClick: () -> Unit = {},
        onTabSwitcherClick: () -> Unit = {}
    ) = ChromeToolbarActions(
        onHomeClick = onHomeClick,
        onAccountClick = {},
        onOmniboxClick = onOmniboxClick,
        onPageInfoClick = {},
        onTabSwitcherClick = onTabSwitcherClick,
        onNewTabClick = {},
        onNewIncognitoTabClick = {},
        onCloseActiveTabClick = {},
        onShareClick = {},
        onToggleBookmarkClick = {},
        onFindQueryChange = {},
        onFindNext = {},
        onCloseFindInPage = {},
        onVoiceSearchClick = onVoiceSearchClick
    )

    private fun noopHomeActions(
        onSearchClick: () -> Unit = {},
        onVoiceSearchClick: () -> Unit = {}
    ) = HomeScreenActions(
        onSearchClick = onSearchClick,
        onVoiceSearchClick = onVoiceSearchClick,
        onOpenUrl = {},
        onAddShortcut = { _, _ -> },
        onUpdateShortcut = {},
        onDeleteShortcut = {},
        onToggleIncognitoBlockThirdParty = {}
    )

    @Test
    fun mobileNewTabToolbar_rendersCoreControlsAndDispatchesClicks() {
        var homeClicks = 0
        var tabSwitcherClicks = 0
        var overflowOpened = false

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false,
                LocalDeviceFormFactor provides DeviceFormFactor.PHONE
            ) {
                MaterialTheme {
                    ChromeToolbar(
                        state = ChromeToolbarState(
                            activeTab = BrowserTab(id = "t1", url = BrowserTab.NEW_TAB_URL),
                            tabCount = 3,
                            isBookmarked = false,
                            findInPage = FindInPageState(),
                            isBottomPlacement = false,
                            isTvMode = false
                        ),
                        settings = BrowserSettings(homepageEnabled = true),
                        accountState = BansifyAccountState(),
                        actions = noopToolbarActions(
                            onHomeClick = { homeClicks++ },
                            onTabSwitcherClick = { tabSwitcherClicks++ }
                        ),
                        overflowMenuExpanded = false,
                        onOverflowMenuChange = { overflowOpened = it },
                        overflowMenuContent = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toolbar_home_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("toolbar_profile_switcher_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_switcher_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("overflow_menu_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("tv_header_search_pill").assertDoesNotExist()
        composeTestRule.waitForIdle()

        assertEquals(1, homeClicks)
        assertEquals(1, tabSwitcherClicks)
        assertTrue(overflowOpened)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    fun tvNewTabToolbar_showsHeaderSearchPillAndVoiceButton() {
        var omniboxClicks = 0
        var voiceClicks = 0

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false,
                LocalDeviceFormFactor provides DeviceFormFactor.ANDROID_TV
            ) {
                MaterialTheme {
                    ChromeToolbar(
                        state = ChromeToolbarState(
                            activeTab = BrowserTab(id = "t_tv", url = BrowserTab.NEW_TAB_URL),
                            tabCount = 1,
                            isBookmarked = false,
                            findInPage = FindInPageState(),
                            isBottomPlacement = false,
                            isTvMode = true
                        ),
                        settings = BrowserSettings(homepageEnabled = true),
                        accountState = BansifyAccountState(),
                        actions = noopToolbarActions(
                            onOmniboxClick = { omniboxClicks++ },
                            onVoiceSearchClick = { voiceClicks++ }
                        ),
                        overflowMenuExpanded = false,
                        onOverflowMenuChange = {},
                        overflowMenuContent = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tv_header_search_pill").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("tv_header_voice_search_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, omniboxClicks)
        assertEquals(1, voiceClicks)
    }

    @Test
    fun chromeHomeScreen_standardMode_rendersInlineSearchAndTriggersSearch() {
        var searchClicks = 0
        val shortcuts = listOf(
            ShortcutEntity(id = 1, title = "Example", url = "https://example.com")
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false,
                LocalDeviceFormFactor provides DeviceFormFactor.PHONE
            ) {
                MaterialTheme {
                    ChromeHomeScreen(
                        isIncognito = false,
                        settings = BrowserSettings(
                            searchBarPosition = SearchBarPosition.TOP,
                            showNtpShortcuts = true,
                            showNtpDiscover = false
                        ),
                        shortcuts = shortcuts,
                        hideInlineSearchBar = false,
                        actions = noopHomeActions(onSearchClick = { searchClicks++ })
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ntp_brand_big_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ntp_search_bar").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, searchClicks)
    }

    @Test
    fun chromeHomeScreen_tvMode_hidesDuplicateInlineSearchBar() {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false,
                LocalDeviceFormFactor provides DeviceFormFactor.ANDROID_TV
            ) {
                MaterialTheme {
                    ChromeHomeScreen(
                        isIncognito = false,
                        settings = BrowserSettings(
                            searchBarPosition = SearchBarPosition.TOP,
                            showNtpShortcuts = true,
                            showNtpDiscover = false
                        ),
                        shortcuts = emptyList(),
                        hideInlineSearchBar = true,
                        actions = noopHomeActions()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ntp_brand_big_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ntp_search_bar").assertDoesNotExist()
    }
}
