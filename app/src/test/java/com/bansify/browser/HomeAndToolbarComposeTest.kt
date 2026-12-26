package com.bansify.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import com.bansify.browser.ui.screens.OmniboxOverlay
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
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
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
    fun mobileNewTabToolbar_bottomSearchDefault_hidesHomeAndPlacesNotificationsBesideProfileOnLeft() {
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
                            tabCount = 2,
                            isBookmarked = false,
                            findInPage = FindInPageState(),
                            isBottomPlacement = false,
                            isTvMode = false
                        ),
                        settings = BrowserSettings(homepageEnabled = true),
                        accountState = BansifyAccountState(),
                        actions = noopToolbarActions(),
                        overflowMenuExpanded = false,
                        onOverflowMenuChange = {},
                        overflowMenuContent = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toolbar_home_button").assertDoesNotExist()
        val profileBounds = composeTestRule.onNodeWithTag("toolbar_profile_switcher_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val notificationBounds = composeTestRule.onNodeWithTag("toolbar_browser_notifications_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val tabSwitcherBounds = composeTestRule.onNodeWithTag("tab_switcher_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Notifications beside Profile on left side, got profile=${profileBounds.right} notif=${notificationBounds.left}",
            notificationBounds.left >= profileBounds.right && (notificationBounds.left - profileBounds.right).value < 24f
        )
        assertTrue(
            "Expected Notifications on left of tab switcher, got notif=${notificationBounds.right} tabSwitcher=${tabSwitcherBounds.left}",
            notificationBounds.right < tabSwitcherBounds.left
        )
    }

    @Test
    fun mobileNewTabToolbar_topSearch_rendersCoreControlsAndDispatchesClicks() {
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
                        settings = BrowserSettings(
                            homepageEnabled = true,
                            searchBarPosition = SearchBarPosition.TOP
                        ),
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

    @Test
    fun chromeHomeScreen_bottomSearchDefault_rendersGapAndBottomPill() {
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
                            showNtpShortcuts = true,
                            showNtpDiscover = false
                        ),
                        shortcuts = emptyList(),
                        hideInlineSearchBar = false,
                        actions = noopHomeActions()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ntp_wordmark_top_gap").assertExists()
        composeTestRule.onNodeWithTag("ntp_top_search_bar_container").assertDoesNotExist()
        composeTestRule.onNodeWithTag("ntp_bottom_search_bar_container").assertIsDisplayed()
    }

    @Test
    fun omniboxOverlay_anchorsPillAtBottomWithTopDownSuggestions() {
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false,
                LocalDeviceFormFactor provides DeviceFormFactor.PHONE
            ) {
                MaterialTheme {
                    OmniboxOverlay(
                        activeTab = BrowserTab(id = "t1", url = BrowserTab.NEW_TAB_URL),
                        openTabs = emptyList(),
                        bookmarks = emptyList(),
                        history = emptyList(),
                        shortcuts = emptyList(),
                        recentSearches = listOf("first best query", "second older query"),
                        settings = BrowserSettings(searchSuggestionsEnabled = false),
                        onDismiss = {},
                        onSubmitUrl = {},
                        onVoiceSearchClick = {},
                        onNewTabClick = {},
                        onSwitchToTab = {},
                        onShareCurrentUrl = {},
                        onCopyCurrentUrl = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val listBounds = composeTestRule.onNodeWithTag("omnibox_suggestions_list")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val pillBounds = composeTestRule.onNodeWithTag("omnibox_pill_bar")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val firstBounds = composeTestRule.onNodeWithText("first best query")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val secondBounds = composeTestRule.onNodeWithText("second older query")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue(
            "Expected omnibox pill below suggestions list, got list.bottom=${listBounds.bottom} pill.top=${pillBounds.top}",
            pillBounds.top >= listBounds.bottom
        )
        assertTrue(
            "Expected best suggestion ('first best query') above lower suggestion ('second older query'), got first.top=${firstBounds.top} second.top=${secondBounds.top}",
            firstBounds.top < secondBounds.top
        )
    }
}
