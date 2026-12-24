package com.bansify.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.browser.gecko.TranslationLanguageInfo
import com.bansify.browser.browser.gecko.TranslationModelInfo
import com.bansify.browser.ui.components.TranslatePageSheet
import com.bansify.browser.ui.screens.settings.TranslationModelsSettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class TranslateUiComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleLangs = listOf(
        TranslationLanguageInfo("en", "English"),
        TranslationLanguageInfo("hi", "Hindi"),
        TranslationLanguageInfo("es", "Spanish")
    )

    @Test
    fun translateSheetShowsPairAndTriggersTranslateAndManagePacks() {
        var translatedPair: Pair<String, String>? = null
        var openedPacks = false

        composeRule.setContent {
            MaterialTheme {
                TranslatePageSheet(
                    tabTranslationState = TabTranslationState(
                        tabId = "tab-1",
                        pageUrl = "https://example.com",
                        detectedLanguageCode = "es",
                        isDetectedLanguageSupported = true
                    ),
                    engineState = TranslationEngineState(
                        isSupported = true,
                        fromLanguages = sampleLangs,
                        toLanguages = sampleLangs,
                        preferredLanguageCodes = listOf("hi", "en")
                    ),
                    pairDownloadSizeBytes = 24L * 1024L * 1024L,
                    onDismiss = {},
                    onSelectPair = { _, _ -> },
                    onTranslate = { from, to -> translatedPair = from to to },
                    onRestoreOriginal = {},
                    onRetryLoad = {},
                    onOpenLanguagePacks = { openedPacks = true }
                )
            }
        }

        composeRule.onNodeWithTag("translate_page_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("On-device · Private").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads 24.0 MB language pack once for offline use").assertIsDisplayed()
        composeRule.onNodeWithTag("translate_confirm_button").assertIsEnabled().performClick()
        assertEquals("es" to "hi", translatedPair)

        composeRule.onNodeWithTag("translate_manage_packs_button").performClick()
        assertTrue(openedPacks)
    }

    @Test
    fun translateSheetShowsOriginalButtonWhenPageAlreadyTranslated() {
        var restored = false

        composeRule.setContent {
            MaterialTheme {
                TranslatePageSheet(
                    tabTranslationState = TabTranslationState(
                        tabId = "tab-1",
                        pageUrl = "https://example.com",
                        detectedLanguageCode = "en",
                        isDetectedLanguageSupported = true,
                        requestedFromLanguage = "en",
                        requestedToLanguage = "hi",
                        hasVisibleChange = true
                    ),
                    engineState = TranslationEngineState(
                        isSupported = true,
                        fromLanguages = sampleLangs,
                        toLanguages = sampleLangs
                    ),
                    pairDownloadSizeBytes = 0L,
                    onDismiss = {},
                    onSelectPair = { _, _ -> },
                    onTranslate = { _, _ -> },
                    onRestoreOriginal = { restored = true },
                    onRetryLoad = {},
                    onOpenLanguagePacks = {}
                )
            }
        }

        composeRule.onNodeWithTag("translate_active_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Translated to Hindi").assertIsDisplayed()
        composeRule.onNodeWithTag("translate_show_original_button").assertIsDisplayed().performClick()
        assertTrue(restored)
    }

    @Test
    fun translateSheetDisplaysUnsupportedBannerWhenEngineUnavailable() {
        composeRule.setContent {
            MaterialTheme {
                TranslatePageSheet(
                    tabTranslationState = null,
                    engineState = TranslationEngineState(isSupported = false),
                    pairDownloadSizeBytes = 0L,
                    onDismiss = {},
                    onSelectPair = { _, _ -> },
                    onTranslate = { _, _ -> },
                    onRestoreOriginal = {},
                    onRetryLoad = {},
                    onOpenLanguagePacks = {}
                )
            }
        }

        composeRule.onNodeWithTag("translate_unsupported_banner").assertIsDisplayed()
    }

    @Test
    fun translationSettingsSectionTriggersDownloadAndDeleteCallbacks() {
        var downloadedLang: String? = null
        var deletedLang: String? = null
        var deletedAll = false
        var refreshed = false

        composeRule.setContent {
            MaterialTheme {
                TranslationModelsSettingsSection(
                    engineState = TranslationEngineState(
                        isSupported = true,
                        models = listOf(
                            TranslationModelInfo(TranslationLanguageInfo("hi", "Hindi"), isDownloaded = true, sizeBytes = 20L * 1024L * 1024L),
                            TranslationModelInfo(TranslationLanguageInfo("es", "Spanish"), isDownloaded = false, sizeBytes = 15L * 1024L * 1024L)
                        )
                    ),
                    activeOperationLangs = emptySet(),
                    onRefresh = { refreshed = true },
                    onDownloadModel = { downloadedLang = it },
                    onDeleteModel = { deletedLang = it },
                    onDeleteAllModels = { deletedAll = true }
                )
            }
        }

        assertTrue(refreshed)
        composeRule.onNodeWithTag("translation_delete_pack_hi").performClick()
        assertEquals("hi", deletedLang)

        composeRule.onNodeWithTag("translation_download_pack_es").performClick()
        assertEquals("es", downloadedLang)

        composeRule.onNodeWithTag("translation_delete_all_button").performClick()
        composeRule.onNodeWithTag("translation_delete_all_confirm").performClick()
        assertTrue(deletedAll)
    }
}
