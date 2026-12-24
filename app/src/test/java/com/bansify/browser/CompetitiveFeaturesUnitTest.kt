package com.bansify.browser

import com.bansify.browser.browser.ReaderTtsController
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.browser.gecko.GeckoResumableDownloadHelper
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.SiteViewOverride
import com.bansify.browser.data.SiteViewPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitiveFeaturesUnitTest {

    @Test
    fun readerTtsSpeedCyclingAndFormatting() {
        assertEquals(1.0f, ReaderTtsController.nextPlaybackSpeed(0.75f), 0.001f)
        assertEquals(1.25f, ReaderTtsController.nextPlaybackSpeed(1.0f), 0.001f)
        assertEquals(1.5f, ReaderTtsController.nextPlaybackSpeed(1.25f), 0.001f)
        assertEquals(2.0f, ReaderTtsController.nextPlaybackSpeed(1.5f), 0.001f)
        assertEquals(0.75f, ReaderTtsController.nextPlaybackSpeed(2.0f), 0.001f)

        assertEquals("0.75x", ReaderTtsController.formatSpeedLabel(0.75f))
        assertEquals("1x", ReaderTtsController.formatSpeedLabel(1.0f))
        assertEquals("1.25x", ReaderTtsController.formatSpeedLabel(1.25f))
        assertEquals("1.5x", ReaderTtsController.formatSpeedLabel(1.5f))
        assertEquals("2x", ReaderTtsController.formatSpeedLabel(2.0f))
    }

    @Test
    fun siteViewPreferences_encodeDecodeAndResolveOverrides() {
        val store = SiteViewPreferencesStore(context = null)
        assertEquals("example.com", SiteViewPreferencesStore.normalizeHostKey("https://WWW.Example.com/path?a=1"))
        assertEquals(SiteViewOverride(), store.getOverrideForHost("https://example.com"))
        assertFalse(store.resolveDesktopMode("https://example.com", globalDefault = false))
        assertTrue(store.resolveForceDark("https://example.com", globalDefault = true))

        store.setDesktopOverride("https://www.example.com/news", true)
        store.setForceDarkOverride("example.com", false)
        assertTrue(store.resolveDesktopMode("https://example.com/other", globalDefault = false))
        assertFalse(store.resolveForceDark("https://example.com", globalDefault = true))
        assertEquals(mapOf("example.com" to false), store.forceDarkOverridesMap())

        val encoded = SiteViewPreferencesStore.encodeOverride(SiteViewOverride(desktopOverride = true, forceDarkOverride = false))
        assertEquals("1,0", encoded)
        assertEquals(SiteViewOverride(true, false), SiteViewPreferencesStore.decodeOverride(encoded))

        store.clearHost("https://example.com")
        assertNull(store.getOverrideForHost("example.com").desktopOverride)
        assertTrue(store.forceDarkOverridesMap().isEmpty())
    }

    @Test
    fun inferDownloadCategory_coversAllExpandedCategories() {
        assertEquals("Images", UrlUtils.inferDownloadCategory("photo.webp", "application/octet-stream"))
        assertEquals("Videos", UrlUtils.inferDownloadCategory("clip.mp4", "video/mp4"))
        assertEquals("Audio", UrlUtils.inferDownloadCategory("song.mp3", "audio/mpeg"))
        assertEquals("APKs", UrlUtils.inferDownloadCategory("bansify-update.apk", "application/vnd.android.package-archive"))
        assertEquals("Archives", UrlUtils.inferDownloadCategory("bundle.zip", "application/zip"))
        assertEquals("Pages", UrlUtils.inferDownloadCategory("article.mhtml", "multipart/related"))
        assertEquals("Documents", UrlUtils.inferDownloadCategory("report.pdf", "application/pdf"))
        assertEquals("Other", UrlUtils.inferDownloadCategory("unknown.bin", "application/octet-stream"))
    }

    @Test
    fun parseTotalSizeFromContentRange_parsesValidAndInvalidHeaders() {
        assertEquals(123456L, GeckoResumableDownloadHelper.parseTotalSizeFromContentRange("bytes 1024-2047/123456"))
        assertEquals(0L, GeckoResumableDownloadHelper.parseTotalSizeFromContentRange("bytes 0-100/*"))
        assertEquals(0L, GeckoResumableDownloadHelper.parseTotalSizeFromContentRange(null))
    }

    @Test
    fun stripTrackingParameters_removesTrackersAndKeepsFunctionalParams() {
        val dirty = "https://example.com/product?id=42&utm_source=twitter&utm_medium=social&fbclid=abc123&gclid=xyz&twclid=t1#reviews"
        assertEquals("https://example.com/product?id=42#reviews", UrlUtils.stripTrackingParameters(dirty))

        val onlyTrackers = "https://example.com/post?utm_campaign=launch&msclkid=999&yclid=888&igshid=foo"
        assertEquals("https://example.com/post", UrlUtils.stripTrackingParameters(onlyTrackers))

        val oauth = "https://auth.example.com/callback?code=abc&state=xyz123&redirect_uri=https%3A%2F%2Fapp.example.com"
        assertEquals(oauth, UrlUtils.stripTrackingParameters(oauth))

        val internal = "about:blank?utm_source=test"
        assertEquals(internal, UrlUtils.stripTrackingParameters(internal))

        assertFalse(BrowserSettings().stripTrackingParamsEnabled)
    }
}
