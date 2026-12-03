package com.bansify.browser

import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.SupportedTranslationLanguage
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.ui.components.QrAction
import com.bansify.browser.ui.components.QrResultClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1FeaturesTest {

    @Test
    fun `useDynamicColor defaults to true in BrowserSettings`() {
        val settings = BrowserSettings()
        assertTrue(settings.useDynamicColor)
    }

    @Test
    fun `qr classifier routes http and https urls to new tab`() {
        assertEquals(
            QrAction.OpenUrlInNewTab("https://bansify.com/docs"),
            QrResultClassifier.classify("https://bansify.com/docs")
        )
        assertEquals(
            QrAction.OpenUrlInNewTab("http://example.org/path?q=1"),
            QrResultClassifier.classify("  http://example.org/path?q=1  ")
        )
        assertEquals(
            QrAction.OpenUrlInNewTab("HTTPS://BANSIFY.COM"),
            QrResultClassifier.classify("HTTPS://BANSIFY.COM")
        )
    }

    @Test
    fun `qr classifier routes non-http payloads to search`() {
        assertEquals(
            QrAction.SearchQuery("9780134685991"),
            QrResultClassifier.classify("9780134685991")
        )
        assertEquals(
            QrAction.SearchQuery("Bansify Browser release notes"),
            QrResultClassifier.classify("  Bansify Browser release notes ")
        )
        assertEquals(
            QrAction.SearchQuery("javascript:alert(1)"),
            QrResultClassifier.classify("javascript:alert(1)")
        )
    }

    @Test
    fun `qr classifier ignores blank input`() {
        assertNull(QrResultClassifier.classify(""))
        assertNull(QrResultClassifier.classify("   "))
    }

    @Test
    fun `supported translation languages include all 11 required languages`() {
        val requiredCodes = listOf("hi", "mr", "en", "bn", "ta", "te", "gu", "kn", "ml", "pa", "ur")
        for (code in requiredCodes) {
            val lang = SupportedTranslationLanguage.fromCode(code)
            assertNotNull("Missing required language code: $code", lang)
        }
    }

    @Test
    fun `page translator parses extracted json payload`() {
        // The extraction JS sends a flat, order-preserving list of text nodes.
        val rawJson = """{"langAttr":"hi","sample":"नमस्ते दुनिया","texts":["नमस्ते","दुनिया"]}"""
        val payload = PageTranslator.parseExtractedPayload(rawJson)
        assertEquals("hi", payload.langAttr)
        assertEquals("नमस्ते दुनिया", payload.sample)
        assertEquals(2, payload.texts.size)
        assertEquals("नमस्ते", payload.texts[0])
        assertEquals("दुनिया", payload.texts[1])
    }

    @Test
    fun `page translator builds safe batch replacement js`() {
        // The batch is a flat list of translated strings; startIndex maps it back onto the
        // records the extraction pass stored, in order.
        val js = PageTranslator.buildApplyTranslationsBatchJs(
            startIndex = 0,
            translatedBatch = listOf("Hello \"world\"", "Line 1\nLine 2")
        )
        assertTrue(js.contains("window.__bansifyTranslationRecords"))
        assertTrue(js.contains("var start = 0"))
        assertTrue(js.contains("rec.leading + batch[i] + rec.trailing"))
        assertTrue(js.contains("Hello \\\"world\\\""))
    }
}
