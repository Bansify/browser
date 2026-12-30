package com.bansify.browser

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import com.bansify.browser.browser.gecko.AppMemoryBreakdown
import com.bansify.browser.browser.gecko.AppProcessMemoryMonitor
import com.bansify.browser.data.DeviceRamSnapshot
import com.bansify.browser.data.PerformanceConfig
import com.bansify.browser.data.PerformanceMode
import com.bansify.browser.data.PerformancePreferences
import com.bansify.browser.data.ProcessRamInfo
import com.bansify.browser.data.UsageInsightsStore
import com.bansify.browser.data.UsageTimeframe
import com.bansify.browser.ui.screens.PerformanceSettingsScreen
import com.bansify.browser.ui.screens.UsageInsightsScreen
import com.bansify.browser.ui.theme.BansifyBrowserTheme
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class PerformanceAndInsightsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun performanceConfig_resolvesAutoLiteAndCapacitySafely() {
        val prefs = PerformancePreferences(context = null)
        val fourGb = 4L * 1024L * 1024L * 1024L
        val eightGb = 8L * 1024L * 1024L * 1024L

        assertTrue(PerformanceConfig.resolveEffectiveLiteMode(prefs.config.value, fourGb, isLowRamDevice = false))
        assertFalse(PerformanceConfig.resolveEffectiveLiteMode(prefs.config.value, eightGb, isLowRamDevice = false))
        assertEquals(
            4,
            PerformanceConfig.resolveEffectiveSessionCapacity(prefs.config.value, baseCapacity = 8, totalRamBytes = fourGb, isLowRamDevice = false)
        )

        prefs.setMode(PerformanceMode.LITE_LOW_RAM)
        assertTrue(PerformanceConfig.resolveEffectiveLiteMode(prefs.config.value, eightGb, isLowRamDevice = false))
        assertEquals(
            3,
            PerformanceConfig.resolveEffectiveSessionCapacity(prefs.config.value, baseCapacity = 8, totalRamBytes = eightGb, isLowRamDevice = false)
        )

        prefs.setMode(PerformanceMode.MAX_PERFORMANCE)
        assertEquals(
            10,
            PerformanceConfig.resolveEffectiveSessionCapacity(prefs.config.value, baseCapacity = 8, totalRamBytes = eightGb, isLowRamDevice = false)
        )

        prefs.setMaxLiveTabsOverride(5)
        assertEquals(
            5,
            PerformanceConfig.resolveEffectiveSessionCapacity(prefs.config.value, baseCapacity = 10, totalRamBytes = eightGb, isLowRamDevice = false)
        )

        prefs.setIdleSuspendMinutes(10)
        assertEquals(600_000L, PerformanceConfig.resolveIdleHibernationMs(prefs.config.value))

        assertTrue(prefs.config.value.collapseProcessesInLite)
        prefs.setCollapseProcessesInLite(false)
        assertFalse(prefs.config.value.collapseProcessesInLite)

        prefs.resetToDefaults()
        assertEquals(PerformanceConfig(), prefs.config.value)
    }

    @Test
    fun appProcessMemoryMonitor_classifiesRolesAndComputesSharedAverage() {
        val pkg = "com.bansify.browser"
        assertEquals(
            "Main / UI & Gecko" to ProcessRamInfo.ROLE_MAIN,
            AppProcessMemoryMonitor.classifyProcessLabel(pkg, pkg)
        )
        assertEquals(
            "Web content #2" to ProcessRamInfo.ROLE_CONTENT,
            AppProcessMemoryMonitor.classifyProcessLabel("$pkg:tab2", pkg)
        )
        assertEquals(
            "GPU compositor" to ProcessRamInfo.ROLE_GPU,
            AppProcessMemoryMonitor.classifyProcessLabel("$pkg:gpu", pkg)
        )
        assertEquals(
            "Extensions" to ProcessRamInfo.ROLE_EXTENSION,
            AppProcessMemoryMonitor.classifyProcessLabel("$pkg:extprocess", pkg)
        )
        assertEquals(
            "Media" to ProcessRamInfo.ROLE_MEDIA,
            AppProcessMemoryMonitor.classifyProcessLabel("$pkg:media", pkg)
        )

        val emptyBreakdown = AppMemoryBreakdown(totalAppPssMb = 180, contentProcessPssMb = 0, liveWebTabsCount = 2)
        assertNull(emptyBreakdown.estimatedSharedMbPerLiveTab)

        val activeBreakdown = AppMemoryBreakdown(totalAppPssMb = 420, contentProcessPssMb = 240, liveWebTabsCount = 3)
        assertEquals(80, activeBreakdown.estimatedSharedMbPerLiveTab)
    }

    @Test
    fun usageInsightsStore_excludesIncognitoAndAggregatesTimeframes() {
        val utc = TimeZone.getTimeZone("UTC")
        var nowMs = Calendar.getInstance(utc, Locale.US).apply {
            set(2026, Calendar.DECEMBER, 24, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val store = UsageInsightsStore(
            context = null,
            clockMs = { nowMs },
            timeZoneProvider = { utc }
        )

        assertNull(UsageInsightsStore.normalizeTrackableDomain("about:blank"))
        assertNull(UsageInsightsStore.normalizeTrackableDomain("bansify://settings"))
        assertEquals("github.com", UsageInsightsStore.normalizeTrackableDomain("https://www.github.com/bansify/browser"))

        // Incognito and internal URLs must never be recorded.
        store.recordHeartbeat("https://secret.example.com", isIncognito = true, deltaMs = 30_000L)
        store.recordPageVisit("https://secret.example.com", isIncognito = true)
        store.recordHeartbeat("about:newtab", isIncognito = false, deltaMs = 30_000L)
        assertEquals(0L, store.buildReport(UsageTimeframe.TODAY).totalMs)

        // Day 1 (3 days before final day)
        store.recordPageVisit("https://docs.example.org/guide", isIncognito = false)
        store.recordHeartbeat("https://docs.example.org/guide", isIncognito = false, deltaMs = 60_000L)

        // Advance to Dec 25, 2026 20:00 (Evening)
        nowMs = Calendar.getInstance(utc, Locale.US).apply {
            set(2026, Calendar.DECEMBER, 25, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Heartbeat clamp caps giant jumps to 60s
        store.recordPageVisit("https://www.youtube.com/watch?v=1", isIncognito = false)
        store.recordHeartbeat("https://www.youtube.com/watch?v=1", isIncognito = false, deltaMs = 3_600_000L)
        store.recordHeartbeat("https://www.youtube.com/watch?v=1", isIncognito = false, deltaMs = 45_000L)

        val today = store.buildReport(UsageTimeframe.TODAY)
        assertEquals(105_000L, today.totalMs)
        assertEquals(1, today.totalVisits)
        assertEquals("youtube.com", today.topDomains.first().domain)
        assertEquals(20, today.peakHour)

        val week = store.buildReport(UsageTimeframe.WEEK)
        assertEquals(165_000L, week.totalMs)
        assertEquals(2, week.totalVisits)
        assertEquals(2, week.uniqueDomainsCount)
        assertEquals(7, week.last7Days.size)
        assertEquals("1m", UsageInsightsStore.formatDurationCompact(60_000L))
        assertEquals("1h 5m", UsageInsightsStore.formatDurationCompact(3_900_000L))

        // Pause tracking stops new entries
        store.setTrackingEnabled(false)
        store.recordHeartbeat("https://github.com", isIncognito = false, deltaMs = 20_000L)
        assertEquals(165_000L, store.buildReport(UsageTimeframe.WEEK).totalMs)

        // Clear wipes stats completely
        store.clearAll()
        assertEquals(0L, store.buildReport(UsageTimeframe.MONTH).totalMs)
        assertTrue(store.buildReport(UsageTimeframe.MONTH).topDomains.isEmpty())
    }

    @Test
    fun performanceSettingsScreen_triggersModeAndFreeRamActions() {
        var freedClicked = false
        var selectedMode: PerformanceMode? = null
        var openedInsights = false

        composeRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false
            ) {
                BansifyBrowserTheme {
                    PerformanceSettingsScreen(
                        config = PerformanceConfig(),
                        ramSnapshot = DeviceRamSnapshot(
                            totalRamBytes = 4L * 1024L * 1024L * 1024L,
                            availableRamBytes = 1536L * 1024L * 1024L,
                            isLowRamDevice = true,
                            liveSessionsCount = 4,
                            liveSessionCapacity = 4,
                            hibernatedStatesCount = 2,
                            warmServiceAppsCount = 1
                        ),
                        onBack = {},
                        onFreeUpRamNow = { freedClicked = true },
                        onSetMode = { selectedMode = it },
                        onOpenUsageInsights = { openedInsights = true }
                    )
                }
            }
        }

        val backBounds = composeRule.onNodeWithTag("perf_back_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(16f, backBounds.left.value, 1.5f)
        assertEquals(8f, backBounds.top.value, 1.5f)

        composeRule.onNodeWithTag("perf_free_ram_button").assertIsDisplayed().performClick()
        assertTrue(freedClicked)

        composeRule.onNodeWithTag("perf_mode_lite").assertIsDisplayed().performClick()
        assertEquals(PerformanceMode.LITE_LOW_RAM, selectedMode)

        composeRule.onNodeWithTag("performance_settings_list").performScrollToKey("usage_link")
        val backBoundsAfterScroll = composeRule.onNodeWithTag("perf_back_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(8f, backBoundsAfterScroll.top.value, 1.5f)
        composeRule.onNodeWithTag("perf_open_usage_insights_row").assertIsDisplayed().performClick()
        assertTrue(openedInsights)
    }

    @Test
    fun usageInsightsScreen_displaysTopDomainsAndClearsWithConfirmation() {
        val store = UsageInsightsStore(context = null)
        store.recordPageVisit("https://github.com/bansify/browser", isIncognito = false)
        store.recordHeartbeat("https://github.com/bansify/browser", isIncognito = false, deltaMs = 60_000L)
        store.recordHeartbeat("https://github.com/bansify/browser", isIncognito = false, deltaMs = 60_000L)

        var cleared = false
        var openedUrl: String? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalIsDarkBrowserTheme provides false,
                LocalIsSimpleTheme provides false
            ) {
                BansifyBrowserTheme {
                    val usageVersion by store.version.collectAsState()
                    UsageInsightsScreen(
                        usageVersion = usageVersion,
                        trackingEnabled = true,
                        etpBlockedCount = 42L,
                        openTabsCount = 5,
                        bookmarksCount = 12,
                        downloadsCount = 3,
                        loadReport = { store.buildReport(it) },
                        onBack = {},
                        onClearUsageReport = { cleared = true },
                        onOpenUrl = { openedUrl = it }
                    )
                }
            }
        }

        val backBounds = composeRule.onNodeWithTag("usage_back_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(16f, backBounds.left.value, 1.5f)
        assertEquals(8f, backBounds.top.value, 1.5f)

        composeRule.onNodeWithTag("usage_total_time_value").assertIsDisplayed().assertTextEquals("2m")
        composeRule.onNodeWithTag("usage_insights_list").performScrollToKey("top_domains")
        composeRule.onNodeWithText("github.com").assertIsDisplayed().performClick()
        assertEquals("https://github.com", openedUrl)

        composeRule.onNodeWithTag("usage_insights_list").performScrollToKey("privacy_controls")
        composeRule.onNodeWithTag("usage_clear_button").performClick()
        composeRule.onNodeWithTag("usage_clear_confirm_button").assertIsDisplayed().performClick()
        assertTrue(cleared)
    }
}
