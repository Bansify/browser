package com.bansify.browser

import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.browser.gecko.TranslationLanguageInfo
import com.bansify.browser.browser.gecko.TranslationModelInfo
import com.bansify.browser.browser.gecko.TranslationPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.geckoview.TranslationsController

class TranslationPlannerTest {

    private val languages = listOf(
        TranslationLanguageInfo("es", "Spanish"),
        TranslationLanguageInfo("hi", "Hindi"),
        TranslationLanguageInfo("en", "English"),
        TranslationLanguageInfo("fr", "French"),
        TranslationLanguageInfo("ar", "Arabic"),
        TranslationLanguageInfo("ja", "Japanese")
    )

    @Test
    fun isTranslatableUrlAcceptsOnlyHttpAndHttps() {
        assertTrue(TranslationPlanner.isTranslatableUrl("https://example.com/article"))
        assertTrue(TranslationPlanner.isTranslatableUrl("http://news.example.org"))
        assertFalse(TranslationPlanner.isTranslatableUrl("bansify://newtab"))
        assertFalse(TranslationPlanner.isTranslatableUrl("about:blank"))
        assertFalse(TranslationPlanner.isTranslatableUrl("moz-extension://abc/popup.html"))
        assertFalse(TranslationPlanner.isTranslatableUrl(""))
        assertFalse(TranslationPlanner.isTranslatableUrl(null))
    }

    @Test
    fun normalizeBaseCodeStripsRegionAndLowercases() {
        assertEquals("hi", TranslationPlanner.normalizeBaseCode("hi-IN"))
        assertEquals("en", TranslationPlanner.normalizeBaseCode("EN_US"))
        assertEquals("zh", TranslationPlanner.normalizeBaseCode("zh-Hans-CN"))
        assertEquals("", TranslationPlanner.normalizeBaseCode("   "))
    }

    @Test
    fun resolveDefaultTargetAvoidsTranslatingIntoSameLanguage() {
        val targetForEnglish = TranslationPlanner.resolveDefaultTargetLanguage(
            detectedFromCode = "en",
            requestedToCode = null,
            preferredCodes = listOf("en-US", "hi-IN"),
            availableTo = languages,
            deviceLanguageTag = "en"
        )
        assertEquals("hi", targetForEnglish)

        val targetForJapanese = TranslationPlanner.resolveDefaultTargetLanguage(
            detectedFromCode = "ja",
            requestedToCode = null,
            preferredCodes = listOf("en"),
            availableTo = languages,
            deviceLanguageTag = "hi"
        )
        assertEquals("en", targetForJapanese)
    }

    @Test
    fun sortLanguagesPlacesPreferredAndPopularFirst() {
        val sorted = TranslationPlanner.sortLanguagesForPicker(
            languages = languages,
            preferredCodes = listOf("hi-IN")
        )
        assertEquals("hi", sorted.first().code)
        assertEquals("en", sorted[1].code)
        assertEquals("es", sorted[2].code)
    }

    @Test
    fun formatSizeBytesProducesReadableUnits() {
        assertEquals("0 MB", TranslationPlanner.formatSizeBytes(0L))
        assertEquals("512 B", TranslationPlanner.formatSizeBytes(512L))
        assertEquals("200 KB", TranslationPlanner.formatSizeBytes(200L * 1024L))
        assertEquals("24.5 MB", TranslationPlanner.formatSizeBytes((24.5 * 1024 * 1024).toLong()))
        assertEquals("1.2 GB", TranslationPlanner.formatSizeBytes((1.2 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun mapExceptionCodeReturnsClearUserCopy() {
        assertTrue(
            TranslationPlanner.mapExceptionCodeToMessage(
                TranslationsController.TranslationsException.ERROR_ENGINE_NOT_SUPPORTED
            ).contains("not supported", ignoreCase = true) ||
                TranslationPlanner.mapExceptionCodeToMessage(
                    TranslationsController.TranslationsException.ERROR_ENGINE_NOT_SUPPORTED
                ).contains("isn't supported", ignoreCase = true)
        )
        assertTrue(
            TranslationPlanner.mapExceptionCodeToMessage(
                TranslationsController.TranslationsException.ERROR_MODEL_COULD_NOT_DOWNLOAD
            ).contains("download", ignoreCase = true)
        )
    }

    @Test
    fun engineStateComputesDownloadedAndStorageTotals() {
        val state = TranslationEngineState(
            isSupported = true,
            models = listOf(
                TranslationModelInfo(TranslationLanguageInfo("hi", "Hindi"), isDownloaded = true, sizeBytes = 10_000L),
                TranslationModelInfo(TranslationLanguageInfo("en", "English"), isDownloaded = true, sizeBytes = 25_000L),
                TranslationModelInfo(TranslationLanguageInfo("es", "Spanish"), isDownloaded = false, sizeBytes = 18_000L)
            )
        )
        assertEquals(listOf("en", "hi"), state.downloadedModels.map { it.language.code })
        assertEquals(listOf("es"), state.availableModels.map { it.language.code })
        assertEquals(35_000L, state.totalDownloadedBytes)
    }

    @Test
    fun tabTranslationStateReportsIsTranslatedOnlyWhenVisibleAndIdle() {
        val active = TabTranslationState(
            tabId = "t1",
            requestedToLanguage = "hi",
            hasVisibleChange = true,
            isTranslating = false
        )
        assertTrue(active.isTranslated)
        assertFalse(active.copy(isTranslating = true).isTranslated)
        assertFalse(active.copy(hasVisibleChange = false).isTranslated)
    }
}
