package com.bansify.browser.viewmodel

import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.SettingsSubScreen

/**
 * Pure navigation stack for browser overlays and nested Settings sub-screens.
 *
 * Guarantees both hardware Back and in-UI back buttons return to the exact caller screen:
 * - Opening a non-MAIN Settings sub-screen directly from Home/Omnibox sets `closeOnBack = true`
 *   so Back returns to Home/active tab instead of jumping to Settings MAIN.
 * - Navigating across overlays (`TabSwitcher -> Settings`, `History -> DeleteBrowsingData`,
 *   `Bookmarks -> Sync Settings`, `Downloads -> Downloads Settings`, `BrowserAlerts -> Notifications`)
 *   pushes the caller so Back pops back to it cleanly.
 */
internal class OverlayBackStack(private val maxDepth: Int = 24) {
    private val stack = ArrayDeque<BrowserOverlay>()

    fun open(current: BrowserOverlay, target: BrowserOverlay): BrowserOverlay {
        val nextOverlay = if (
            target is BrowserOverlay.Settings &&
            target.subScreen != SettingsSubScreen.MAIN &&
            (current == BrowserOverlay.None || current is BrowserOverlay.Omnibox)
        ) {
            target.copy(closeOnBack = true)
        } else {
            target
        }
        when {
            nextOverlay == BrowserOverlay.None -> stack.clear()
            current == BrowserOverlay.None -> stack.clear()
            current !is BrowserOverlay.Omnibox && current != nextOverlay -> push(current)
        }
        return nextOverlay
    }

    fun navigateSettingsSubScreen(
        current: BrowserOverlay,
        subScreen: SettingsSubScreen
    ): BrowserOverlay {
        if (current is BrowserOverlay.Settings && current.subScreen != subScreen) {
            push(current)
        }
        return BrowserOverlay.Settings(subScreen = subScreen, closeOnBack = false)
    }

    fun pop(current: BrowserOverlay): BrowserOverlay {
        while (stack.isNotEmpty()) {
            val previous = stack.removeLast()
            if (previous != current) return previous
        }
        return BrowserOverlay.None
    }

    fun navigateSettingsBack(current: BrowserOverlay): BrowserOverlay {
        if (stack.isNotEmpty()) return pop(current)
        if (current !is BrowserOverlay.Settings) return BrowserOverlay.None
        if (current.closeOnBack) return BrowserOverlay.None
        return when (current.subScreen) {
            SettingsSubScreen.MAIN -> BrowserOverlay.None
            SettingsSubScreen.SAFE_BROWSING,
            SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                BrowserOverlay.Settings(SettingsSubScreen.PRIVACY_SECURITY)
            }
            SettingsSubScreen.THEME,
            SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                BrowserOverlay.Settings(SettingsSubScreen.APPEARANCE)
            }
            SettingsSubScreen.USAGE_INSIGHTS -> {
                BrowserOverlay.Settings(SettingsSubScreen.PERFORMANCE)
            }
            SettingsSubScreen.FEEDBACK,
            SettingsSubScreen.BUG_REPORT,
            SettingsSubScreen.MY_REPORTS -> {
                BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT)
            }
            SettingsSubScreen.COMMUNITY_CREDITS -> {
                BrowserOverlay.Settings(SettingsSubScreen.MAIN)
            }
            SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            SettingsSubScreen.DEV_JS_CONSOLE,
            SettingsSubScreen.DEV_PAGE_SOURCE,
            SettingsSubScreen.DEV_DEVICE_INFO,
            SettingsSubScreen.DEV_USER_AGENT,
            SettingsSubScreen.DEV_SITE_DATA,
            SettingsSubScreen.DEV_ERROR_LOG -> {
                BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS)
            }
            else -> BrowserOverlay.Settings(SettingsSubScreen.MAIN)
        }
    }

    fun clear() {
        stack.clear()
    }

    private fun push(overlay: BrowserOverlay) {
        if (stack.lastOrNull() == overlay) return
        if (stack.size >= maxDepth) stack.removeFirst()
        stack.addLast(overlay)
    }
}
