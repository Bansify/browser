package com.bansify.browser

import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.viewmodel.OverlayBackStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayBackStackTest {

    @Test
    fun homeShortcutToHelpAndFeedback_returnsToHelpThenHomeNotSettingsMain() {
        val stack = OverlayBackStack()
        var current: BrowserOverlay = BrowserOverlay.None

        // Home shortcut opens Help & support directly (even without explicit closeOnBack)
        current = stack.open(current, BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT))
        assertTrue((current as BrowserOverlay.Settings).closeOnBack)

        // User dives into Feedback from Help & support
        current = stack.navigateSettingsSubScreen(current, SettingsSubScreen.FEEDBACK)
        assertEquals(SettingsSubScreen.FEEDBACK, (current as BrowserOverlay.Settings).subScreen)

        // Back #1 returns to Help & support
        current = stack.navigateSettingsBack(current)
        assertEquals(SettingsSubScreen.HELP_SUPPORT, (current as BrowserOverlay.Settings).subScreen)

        // Back #2 returns directly to Home (None), never Settings MAIN
        current = stack.navigateSettingsBack(current)
        assertEquals(BrowserOverlay.None, current)
    }

    @Test
    fun settingsMainToCommunityCredits_returnsToMainNotAbout() {
        val stack = OverlayBackStack()
        var current: BrowserOverlay = BrowserOverlay.None

        current = stack.open(current, BrowserOverlay.Settings(SettingsSubScreen.MAIN))
        current = stack.navigateSettingsSubScreen(current, SettingsSubScreen.COMMUNITY_CREDITS)

        current = stack.navigateSettingsBack(current)
        assertEquals(BrowserOverlay.Settings(SettingsSubScreen.MAIN), current)

        // Empty-stack fallback also returns to MAIN instead of ABOUT
        stack.clear()
        val fallback = stack.navigateSettingsBack(BrowserOverlay.Settings(SettingsSubScreen.COMMUNITY_CREDITS))
        assertEquals(BrowserOverlay.Settings(SettingsSubScreen.MAIN), fallback)
    }

    @Test
    fun tabSwitcherToSettings_returnsToTabSwitcherThenHome() {
        val stack = OverlayBackStack()
        var current: BrowserOverlay = BrowserOverlay.None

        current = stack.open(current, BrowserOverlay.TabSwitcher(showIncognito = false))
        current = stack.open(current, BrowserOverlay.Settings(SettingsSubScreen.MAIN))

        current = stack.navigateSettingsBack(current)
        assertEquals(BrowserOverlay.TabSwitcher(showIncognito = false), current)

        current = stack.pop(current)
        assertEquals(BrowserOverlay.None, current)
    }

    @Test
    fun historyToDeleteBrowsingData_returnsToHistoryThenHome() {
        val stack = OverlayBackStack()
        var current: BrowserOverlay = BrowserOverlay.None

        current = stack.open(current, BrowserOverlay.History)
        current = stack.open(current, BrowserOverlay.DeleteBrowsingData)

        current = stack.pop(current)
        assertEquals(BrowserOverlay.History, current)

        current = stack.pop(current)
        assertEquals(BrowserOverlay.None, current)
    }

    @Test
    fun nestedPerformanceToUsageInsights_andBrowserAlertsToNotifications_popExactCaller() {
        val stack = OverlayBackStack()
        var current: BrowserOverlay = BrowserOverlay.None

        current = stack.open(current, BrowserOverlay.Settings(SettingsSubScreen.MAIN))
        current = stack.navigateSettingsSubScreen(current, SettingsSubScreen.PERFORMANCE)
        current = stack.navigateSettingsSubScreen(current, SettingsSubScreen.USAGE_INSIGHTS)

        current = stack.navigateSettingsBack(current)
        assertEquals(SettingsSubScreen.PERFORMANCE, (current as BrowserOverlay.Settings).subScreen)
        current = stack.navigateSettingsBack(current)
        assertEquals(SettingsSubScreen.MAIN, (current as BrowserOverlay.Settings).subScreen)
        current = stack.navigateSettingsBack(current)
        assertEquals(BrowserOverlay.None, current)

        // BrowserAlerts -> Notifications Settings -> Back returns to BrowserAlerts
        current = stack.open(current, BrowserOverlay.BrowserAlerts())
        current = stack.open(current, BrowserOverlay.Settings(SettingsSubScreen.NOTIFICATIONS, closeOnBack = true))
        current = stack.navigateSettingsBack(current)
        assertTrue(current is BrowserOverlay.BrowserAlerts)
        current = stack.pop(current)
        assertEquals(BrowserOverlay.None, current)
    }

    @Test
    fun directHomeShortcutToAccountOrExtensions_returnsDirectlyToHome() {
        val stack = OverlayBackStack()
        val account = stack.open(BrowserOverlay.None, BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
        assertEquals(BrowserOverlay.None, stack.navigateSettingsBack(account))

        val fromOmnibox = stack.open(BrowserOverlay.Omnibox(), BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
        assertEquals(BrowserOverlay.None, stack.navigateSettingsBack(fromOmnibox))
    }
}
