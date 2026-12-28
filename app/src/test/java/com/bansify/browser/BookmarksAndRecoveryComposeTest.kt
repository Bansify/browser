package com.bansify.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.ui.screens.BookmarksScreen
import com.bansify.browser.ui.screens.PinBoxesRow
import com.bansify.browser.ui.screens.SyncPinEntryCard
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.viewmodel.SyncPinUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class BookmarksAndRecoveryComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun syncPinEntryCard_displaysActiveAndLockedStatesAndDispatchesActions() {
        var actions = 0
        var resets = 0

        composeTestRule.setContent {
            CompositionLocalProvider(LocalIsDarkBrowserTheme provides false) {
                MaterialTheme {
                    SyncPinEntryCard(
                        uiState = SyncPinUiState(
                            vaultExistsOnServer = true,
                            isUnlockedLocally = false,
                            permanentlyLocked = true,
                            failedAttempts = 10,
                            maxAttempts = 10,
                            attemptsRemaining = 0
                        ),
                        onActionClick = { actions++ },
                        onResetClick = { resets++ },
                        testTag = "test_sync_pin_card"
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Locked").assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_sync_pin_card_action_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("test_sync_pin_card_reset_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, actions)
        assertEquals(1, resets)
    }

    @Test
    fun pinBoxesRow_exposesAccessibleDigitCountDescription() {
        composeTestRule.setContent {
            MaterialTheme {
                PinBoxesRow(pin = "482")
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("3 of 6 digits entered").assertIsDisplayed()
    }

    @Test
    fun bookmarksScreen_rendersBookmarksAndOpensClickedItem() {
        var openedUrl: String? = null
        val bookmarks = listOf(
            BookmarkEntity(id = 10L, title = "Bansify Docs", url = "https://bansify.com/docs", folder = "Favorites"),
            BookmarkEntity(id = 20L, title = "Kotlin Lang", url = "https://kotlinlang.org", folder = "Mobile bookmarks")
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false
            ) {
                MaterialTheme {
                    BookmarksScreen(
                        bookmarks = bookmarks,
                        accountState = BansifyAccountState(),
                        onClose = {},
                        onOpenUrl = { openedUrl = it },
                        onOpenInNewTab = { _, _ -> },
                        onAddBookmark = {},
                        onEditBookmark = {},
                        onDeleteBookmark = {},
                        onCopyUrl = {},
                        onOpenSyncSettings = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bookmark_row_10").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("bookmark_row_20").assertIsDisplayed()
        composeTestRule.waitForIdle()

        assertEquals("https://bansify.com/docs", openedUrl)
    }
}
