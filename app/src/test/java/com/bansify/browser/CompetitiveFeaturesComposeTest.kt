package com.bansify.browser

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.DownloadEntity
import com.bansify.browser.data.ReadingModeContent
import com.bansify.browser.data.SiteViewOverride
import com.bansify.browser.ui.components.PageInfoBottomSheet
import com.bansify.browser.ui.components.ReadingModeOverlay
import com.bansify.browser.ui.components.ShareQrDialog
import com.bansify.browser.ui.screens.DownloadsScreen
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class CompetitiveFeaturesComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readingModeOverlay_showsListenButtonAndTtsControls() {
        val article = ReadingModeContent(
            title = "Sample Article",
            url = "https://example.com/article",
            domain = "example.com",
            paragraphs = listOf("First paragraph text.", "Second paragraph text.")
        )
        composeRule.setContent {
            BansifyBrowserTheme {
                ReadingModeOverlay(
                    content = article,
                    initialDark = false,
                    onClose = {},
                    enableTts = true
                )
            }
        }
        composeRule.onNodeWithTag("reading_mode_listen_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("reader_tts_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_tts_speed_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("1.25x").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_tts_stop_button").performClick()
        composeRule.onNodeWithTag("reader_tts_bar").assertDoesNotExist()
    }

    @Test
    fun downloadsScreen_filtersCategoriesAndTriggersPauseResume() {
        var pausedId = -1L
        var resumedId = -1L
        val items = listOf(
            DownloadEntity(id = 1L, fileName = "movie.mp4", url = "https://a.com/movie.mp4", mimeType = "video/mp4", category = "Videos", status = "Downloading"),
            DownloadEntity(id = 2L, fileName = "song.mp3", url = "https://b.com/song.mp3", mimeType = "audio/mpeg", category = "Audio", status = "Paused")
        )
        composeRule.setContent {
            BansifyBrowserTheme {
                DownloadsScreen(
                    downloads = items,
                    onClose = {},
                    onOpenDownloadUrl = {},
                    onShareDownload = {},
                    onDeleteDownload = {},
                    onOpenDownloadsSettings = {},
                    downloadProgress = mapOf(1L to 0.4f, 2L to 0.6f),
                    onPauseDownload = { pausedId = it },
                    onResumeDownload = { resumedId = it }
                )
            }
        }
        composeRule.onNodeWithTag("download_pause_1").assertIsDisplayed().performClick()
        assertEquals(1L, pausedId)
        composeRule.onNodeWithTag("download_resume_2").assertIsDisplayed().performClick()
        assertEquals(2L, resumedId)

        composeRule.onNodeWithTag("downloads_cat_videos").performClick()
        composeRule.onNodeWithText("movie.mp4").assertIsDisplayed()
        composeRule.onNodeWithText("song.mp3").assertDoesNotExist()
    }

    @Test
    fun shareQrDialog_rendersCanvasAndHandlesActions() {
        var copied = false
        var shared = false
        composeRule.setContent {
            BansifyBrowserTheme {
                ShareQrDialog(
                    title = "Bansify",
                    url = "https://bansify.com",
                    onDismiss = {},
                    onCopyLink = { copied = true },
                    onShareLink = { shared = true }
                )
            }
        }
        composeRule.onNodeWithTag("share_qr_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("share_qr_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("qr_copy_link_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("qr_share_link_button").performScrollTo().performClick()
        assertTrue(copied)
        assertTrue(shared)
    }

    @Test
    fun pageInfoBottomSheet_triggersPerSiteOverridesAndQr() {
        var selectedDesktop: Boolean? = null
        var selectedDark: Boolean? = null
        var qrOpened = false
        val tab = BrowserTab(id = "t1", url = "https://example.com", title = "Example", isSecure = true)

        composeRule.setContent {
            BansifyBrowserTheme {
                PageInfoBottomSheet(
                    tab = tab,
                    cookiesAllowed = true,
                    siteViewOverride = SiteViewOverride(),
                    onSetSiteDesktopOverride = { selectedDesktop = it },
                    onSetSiteForceDarkOverride = { selectedDark = it },
                    onDismiss = {},
                    onClearSiteData = {},
                    onOpenSiteSettings = {},
                    onShareUrl = {},
                    onShareQrCode = { qrOpened = true }
                )
            }
        }
        composeRule.onNodeWithTag("page_info_desktop_on").performScrollTo().performClick()
        assertEquals(true, selectedDesktop)
        composeRule.onNodeWithTag("page_info_dark_off").performScrollTo().performClick()
        assertEquals(false, selectedDark)
        composeRule.onNodeWithTag("page_info_share_qr").performScrollTo().performClick()
        assertTrue(qrOpened)
    }
}
