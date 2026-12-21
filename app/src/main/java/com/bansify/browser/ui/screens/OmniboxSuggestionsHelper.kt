package com.bansify.browser.ui.screens

/**
 * Pure Kotlin helpers for Omnibox autocomplete, keyboard highlight navigation,
 * and responsive Android Desktop homepage layout sizing.
 *
 * Intentionally free of Android/Compose imports so JVM unit tests run cleanly
 * without Robolectric.
 */
object OmniboxSuggestionsHelper {

    fun stripDisplayUrl(url: String): String =
        url.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')

    /**
     * Returns true when inline domain autocomplete should be offered for the current input.
     */
    fun canOfferInlineAutocomplete(
        rawText: String,
        suppressInlineAutocomplete: Boolean,
        selectionCollapsed: Boolean,
        selectionEnd: Int
    ): Boolean = !suppressInlineAutocomplete &&
        rawText.length >= 2 &&
        !rawText.contains(' ') &&
        !rawText.startsWith("http", ignoreCase = true) &&
        selectionCollapsed &&
        selectionEnd == rawText.length

    /**
     * Steps the active keyboard highlight index for desktop Up/Down arrow navigation.
     * Index `-1` represents "no suggestion highlighted (submit raw input)".
     */
    fun moveHighlightIndex(currentIndex: Int, delta: Int, itemCount: Int): Int {
        if (itemCount <= 0) return -1
        if (delta == 0) return currentIndex.coerceIn(-1, itemCount - 1)
        if (currentIndex < 0) {
            return if (delta > 0) 0 else itemCount - 1
        }
        val next = currentIndex + delta
        return when {
            next >= itemCount -> -1
            next < 0 -> -1
            else -> next
        }
    }

    /**
     * Returns whether the desktop omnibox should accept a typed URL query as a website.
     */
    fun isLikelyUrlQuery(query: String): Boolean {
        val trimmed = query.trim()
        return trimmed.contains('.') && !trimmed.contains(' ')
    }
}

/**
 * Layout decisions for the dedicated Android Desktop New Tab / Home dashboard.
 */
data class DesktopHomeLayoutPlan(
    val useTwoColumnWorkspace: Boolean,
    val discoverColumns: Int,
    val maxContentWidthDp: Int,
    val maxSearchBarWidthDp: Int
)

fun resolveDesktopHomeLayoutPlan(availableWidthDp: Int): DesktopHomeLayoutPlan = DesktopHomeLayoutPlan(
    useTwoColumnWorkspace = availableWidthDp >= 900,
    discoverColumns = when {
        availableWidthDp >= 1240 -> 4
        availableWidthDp >= 920 -> 3
        availableWidthDp >= 600 -> 2
        else -> 1
    },
    maxContentWidthDp = 1280,
    maxSearchBarWidthDp = 680
)
