package com.bansify.browser

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.ui.screens.settings.BansifySettingsHome
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SettingsHeaderPinnedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsHome_hidesHeaderHelpButton_pinsHeaderWhileSearchScrolls_andShowsBottomHelpRow() {
        var navigatedTo: SettingsSubScreen? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false
            ) {
                BansifyBrowserTheme {
                    BansifySettingsHome(
                        settings = BrowserSettings(),
                        appVersion = "1.1.0",
                        preferenceCount = 20,
                        onBack = {},
                        onNavigate = { navigatedTo = it }
                    )
                }
            }
        }

        // Right-side '?' help button removed from Settings header
        assertTrue(composeRule.onAllNodesWithTag("settings_help_button").fetchSemanticsNodes().isEmpty())

        // Top section above Account does NOT contain Help & support anymore
        composeRule.onNodeWithTag("settings_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_bansify_account").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("settings_help_support").fetchSemanticsNodes().isEmpty())

        // Header stays pinned at exact top/left while search bar scrolls off-screen
        val backBefore = composeRule.onNodeWithTag("settings_back").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(16f, backBefore.left.value, 1.5f)
        assertEquals(8f, backBefore.top.value, 1.5f)

        composeRule.onNodeWithTag("settings_home_list").performScrollToKey("footer")

        val backAfter = composeRule.onNodeWithTag("settings_back").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(backBefore.left.value, backAfter.left.value, 1.5f)
        assertEquals(backBefore.top.value, backAfter.top.value, 1.5f)

        // Help & support lives in the bottom Support & feedback section and navigates cleanly
        composeRule.onNodeWithTag("settings_help_support").assertIsDisplayed().performClick()
        assertEquals(SettingsSubScreen.HELP_SUPPORT, navigatedTo)
    }
}
