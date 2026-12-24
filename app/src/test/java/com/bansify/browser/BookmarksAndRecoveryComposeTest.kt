package com.bansify.browser

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.VaultSnapshot
import com.bansify.browser.data.VaultState
import com.bansify.browser.ui.screens.BookmarksScreen
import com.bansify.browser.ui.screens.RecoveryKeyEntryRow
import com.bansify.browser.ui.screens.RecoveryWordGrid
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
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
    fun recoveryKeyEntryRow_displaysStateBadgesAndDispatchesClick() {
        var clicks = 0
        val context = ApplicationProvider.getApplicationContext<Context>()

        composeTestRule.setContent {
            MaterialTheme {
                RecoveryKeyEntryRow(
                    snapshot = VaultSnapshot(state = VaultState.LOCKED),
                    onClick = { clicks++ }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("recovery_key_entry_row").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.recovery_key_badge_locked)).assertIsDisplayed()
        composeTestRule.waitForIdle()

        assertEquals(1, clicks)
    }

    @Test
    fun recoveryWordGrid_rendersAll24NumberedWordsWithTalkBackDescriptions() {
        val words = (1..24).map { "word$it" }
        val context = ApplicationProvider.getApplicationContext<Context>()

        composeTestRule.setContent {
            MaterialTheme {
                RecoveryWordGrid(words = words)
            }
        }

        composeTestRule.waitForIdle()
        val firstCd = context.getString(R.string.recovery_key_word_cd_fmt, 1, "word1")
        val lastCd = context.getString(R.string.recovery_key_word_cd_fmt, 24, "word24")
        composeTestRule.onNodeWithContentDescription(firstCd).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(lastCd).assertIsDisplayed()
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
