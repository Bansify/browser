package com.bansify.browser

import com.bansify.browser.browser.TabHygieneHelper
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.HomeWallpaperConfig
import com.bansify.browser.data.HomeWallpaperPreset
import com.bansify.browser.data.HomeWallpaperStore
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.ui.components.CommandPaletteCategory
import com.bansify.browser.ui.components.CommandPaletteItem
import com.bansify.browser.ui.components.SplitPane
import com.bansify.browser.ui.components.SplitViewState
import com.bansify.browser.ui.components.filterCommandPaletteItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DelightFeaturesTest {

    @Test
    fun cookieBannerAutoRejectDefaultsOffToProtectLogins() {
        val defaults = BrowserSettings()
        assertFalse(defaults.cookieBannerAutoReject)
    }

    @Test
    fun normalizeTabUrlForDuplicateIgnoresWwwTrailingSlashAndFragment() {
        val a = TabHygieneHelper.normalizeTabUrlForDuplicate("https://www.Example.com/docs/#section")
        val b = TabHygieneHelper.normalizeTabUrlForDuplicate("https://example.com/docs")
        val c = TabHygieneHelper.normalizeTabUrlForDuplicate("https://example.com:443/docs/")
        assertEquals("https://example.com/docs", a)
        assertEquals(a, b)
        assertEquals(a, c)
        assertEquals("", TabHygieneHelper.normalizeTabUrlForDuplicate(BrowserTab.NEW_TAB_URL))
    }

    @Test
    fun findDuplicateTabIdsKeepsActiveAndPinnedTabs() {
        val tabs = listOf(
            BrowserTab(id = "t1", url = "https://example.com/a", title = "A1"),
            BrowserTab(id = "t2", url = "https://www.example.com/a/", title = "A2"),
            BrowserTab(id = "t3", url = "https://example.com/a#top", title = "A3", isPinned = true),
            BrowserTab(id = "t4", url = "https://other.com", title = "Other"),
            BrowserTab(id = "t5", url = "https://example.com/a", title = "Incog", isIncognito = true)
        )
        val duplicates = TabHygieneHelper.findDuplicateTabIds(
            tabs = tabs,
            activeTabId = "t2",
            incognitoOnly = false
        )
        // t2 is active (kept), t3 is pinned (never closed), t5 is incognito (excluded), so only t1 is redundant.
        assertEquals(listOf("t1"), duplicates)
    }

    @Test
    fun partitionInactiveTabsRespectsAgeActivePinnedAndIncognito() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val eightDaysAgo = now - (8L * 24L * 60L * 60L * 1000L)
        val twoDaysAgo = now - (2L * 24L * 60L * 60L * 1000L)

        val tabs = listOf(
            BrowserTab(id = "old_normal", url = "https://a.com", lastAccessedAt = eightDaysAgo),
            BrowserTab(id = "old_active", url = "https://b.com", lastAccessedAt = eightDaysAgo),
            BrowserTab(id = "old_pinned", url = "https://c.com", isPinned = true, lastAccessedAt = eightDaysAgo),
            BrowserTab(id = "old_incog", url = "https://d.com", isIncognito = true, lastAccessedAt = eightDaysAgo),
            BrowserTab(id = "recent", url = "https://e.com", lastAccessedAt = twoDaysAgo),
            BrowserTab(id = "ntp", url = BrowserTab.NEW_TAB_URL, lastAccessedAt = eightDaysAgo)
        )

        val result = TabHygieneHelper.partitionInactiveTabs(
            tabs = tabs,
            activeTabId = "old_active",
            nowMs = now
        )
        assertEquals(listOf("old_normal"), result.inactiveTabs.map { it.id })
        assertEquals(
            listOf("old_active", "old_pinned", "old_incog", "recent", "ntp"),
            result.recentTabs.map { it.id }
        )
    }

    @Test
    fun filterTabsAndReorderShortcutsWorkCorrectly() {
        val tabs = listOf(
            BrowserTab(id = "1", title = "Docs", url = "https://kotlinlang.org", groupName = "Dev"),
            BrowserTab(id = "2", title = "News", url = "https://example.org", groupName = "Reading")
        )
        assertEquals(listOf("1"), TabHygieneHelper.filterTabsByQuery(tabs, "dev").map { it.id })
        assertEquals(listOf("2"), TabHygieneHelper.filterTabsByQuery(tabs, "example").map { it.id })
        assertEquals(2, TabHygieneHelper.filterTabsByQuery(tabs, "  ").size)

        val shortcuts = listOf(
            ShortcutEntity(id = 1L, title = "A", url = "https://a.com"),
            ShortcutEntity(id = 2L, title = "B", url = "https://b.com"),
            ShortcutEntity(id = 3L, title = "C", url = "https://c.com")
        )
        val reordered = TabHygieneHelper.reorderShortcuts(shortcuts, fromId = 1L, toId = 3L)
        assertEquals(listOf(2L, 3L, 1L), reordered.map { it.id })
    }

    @Test
    fun splitViewStateClampsDividerFocusAndResolvesClose() {
        val initial = SplitViewState()
        assertFalse(initial.isActive)
        // Cannot split tab with itself
        assertFalse(initial.openWith("t1", "t1").isActive)

        val opened = initial.openWith("t2", "t1")
        assertTrue(opened.isActive)
        assertEquals("t2", opened.secondaryTabId)
        assertEquals(SplitPane.SECONDARY, opened.focusedPane)

        val clampedLow = opened.updateDivider(-10f)
        assertEquals(SplitViewState.MIN_FRACTION, clampedLow.dividerFraction, 0.0001f)
        val clampedHigh = opened.updateDivider(10f)
        assertEquals(SplitViewState.MAX_FRACTION, clampedHigh.dividerFraction, 0.0001f)

        val focused = opened.focus(SplitPane.PRIMARY)
        assertEquals(SplitPane.PRIMARY, focused.focusedPane)

        assertTrue(focused.resolveAfterTabClosed("t999").isActive)
        val closed = focused.resolveAfterTabClosed("t2")
        assertFalse(closed.isActive)
        assertNull(closed.secondaryTabId)
    }

    @Test
    fun commandPaletteFiltersByTitleSubtitleAndCategory() {
        val items = listOf(
            CommandPaletteItem("1", "GitHub", "github.com", CommandPaletteCategory.OPEN_TAB) {},
            CommandPaletteItem("2", "Close duplicates", "Clean repeated tabs", CommandPaletteCategory.ACTION) {},
            CommandPaletteItem("3", "Android Docs", "developer.android.com", CommandPaletteCategory.BOOKMARK) {}
        )
        assertEquals(3, filterCommandPaletteItems(items, "").size)
        assertEquals(listOf("1"), filterCommandPaletteItems(items, "git").map { it.id })
        assertEquals(listOf("2"), filterCommandPaletteItems(items, "action").map { it.id })
        assertEquals(listOf("3"), filterCommandPaletteItems(items, "developer.android").map { it.id })
    }

    @Test
    fun homeWallpaperConfigAndInSampleSizeBehaveAsExpected() {
        assertFalse(HomeWallpaperConfig().isActive)
        assertTrue(HomeWallpaperConfig(preset = HomeWallpaperPreset.OCEAN).isActive)
        assertTrue(HomeWallpaperConfig(customImagePath = "/tmp/wall.jpg").hasCustomImage)
        assertTrue(HomeWallpaperConfig(customImagePath = "/tmp/wall.jpg").isActive)

        assertEquals(1, HomeWallpaperStore.computeInSampleSize(1200, 900, 1600))
        assertEquals(2, HomeWallpaperStore.computeInSampleSize(3200, 2400, 1600))
        assertEquals(4, HomeWallpaperStore.computeInSampleSize(6400, 4800, 1600))
    }
}
