package com.bansify.browser

import com.bansify.browser.ui.screens.OmniboxSuggestionsHelper
import com.bansify.browser.ui.screens.resolveDesktopHomeLayoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopOmniboxAndHomeTest {

    @Test
    fun `stripDisplayUrl removes scheme, www, and trailing slash`() {
        assertEquals(
            "bansify.com/docs",
            OmniboxSuggestionsHelper.stripDisplayUrl("https://www.bansify.com/docs/")
        )
        assertEquals(
            "example.org",
            OmniboxSuggestionsHelper.stripDisplayUrl("http://example.org/")
        )
    }

    @Test
    fun `canOfferInlineAutocomplete gates suppressed, space, http, and mid-string edits`() {
        assertTrue(
            OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
                rawText = "ban",
                suppressInlineAutocomplete = false,
                selectionCollapsed = true,
                selectionEnd = 3
            )
        )
        assertFalse(
            OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
                rawText = "ban",
                suppressInlineAutocomplete = true,
                selectionCollapsed = true,
                selectionEnd = 3
            )
        )
        assertFalse(
            OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
                rawText = "https://ban",
                suppressInlineAutocomplete = false,
                selectionCollapsed = true,
                selectionEnd = 11
            )
        )
        assertFalse(
            OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
                rawText = "ban site",
                suppressInlineAutocomplete = false,
                selectionCollapsed = true,
                selectionEnd = 8
            )
        )
        assertFalse(
            OmniboxSuggestionsHelper.canOfferInlineAutocomplete(
                rawText = "ban",
                suppressInlineAutocomplete = false,
                selectionCollapsed = true,
                selectionEnd = 2
            )
        )
    }

    @Test
    fun `moveHighlightIndex cycles cleanly through suggestions and returns to raw input`() {
        assertEquals(-1, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = -1, delta = 1, itemCount = 0))
        assertEquals(0, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = -1, delta = 1, itemCount = 3))
        assertEquals(2, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = -1, delta = -1, itemCount = 3))
        assertEquals(1, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = 0, delta = 1, itemCount = 3))
        assertEquals(-1, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = 2, delta = 1, itemCount = 3))
        assertEquals(-1, OmniboxSuggestionsHelper.moveHighlightIndex(currentIndex = 0, delta = -1, itemCount = 3))
    }

    @Test
    fun `resolveDesktopHomeLayoutPlan adapts columns and workspace across window widths`() {
        val wide = resolveDesktopHomeLayoutPlan(1360)
        assertTrue(wide.useTwoColumnWorkspace)
        assertEquals(4, wide.discoverColumns)

        val medium = resolveDesktopHomeLayoutPlan(1024)
        assertTrue(medium.useTwoColumnWorkspace)
        assertEquals(3, medium.discoverColumns)

        val narrow = resolveDesktopHomeLayoutPlan(720)
        assertFalse(narrow.useTwoColumnWorkspace)
        assertEquals(2, narrow.discoverColumns)

        val compact = resolveDesktopHomeLayoutPlan(480)
        assertFalse(compact.useTwoColumnWorkspace)
        assertEquals(1, compact.discoverColumns)
    }

    @Test
    fun `isLikelyUrlQuery distinguishes domains from search phrases`() {
        assertTrue(OmniboxSuggestionsHelper.isLikelyUrlQuery("bansify.com"))
        assertTrue(OmniboxSuggestionsHelper.isLikelyUrlQuery("docs.mozilla.org/en"))
        assertFalse(OmniboxSuggestionsHelper.isLikelyUrlQuery("bansify browser"))
        assertFalse(OmniboxSuggestionsHelper.isLikelyUrlQuery("kotlin docs.com guide"))
    }
}
