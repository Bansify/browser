package com.bansify.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.browser.AdBlocker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit and Robolectric tests for [AdBlocker] host matching:
 * exact hosts, subdomains, wildcard rules, allowlist exemptions, and main-frame protection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdBlockerTest {

    private val sampleBlocklist = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "*.wildcard-tracker.org"
    )

    @Test
    fun `matches exact blocked hosts and subdomains`() {
        assertTrue(AdBlocker.matchHost("doubleclick.net", sampleBlocklist))
        assertTrue(AdBlocker.matchHost("ad.doubleclick.net", sampleBlocklist))
        assertTrue(AdBlocker.matchHost("stats.g.doubleclick.net.", sampleBlocklist))
        assertFalse(AdBlocker.matchHost("notdoubleclick.net", sampleBlocklist))
        assertFalse(AdBlocker.matchHost("bansify.com", sampleBlocklist))
    }

    @Test
    fun `matches wildcard rules and respects allowlist`() {
        assertTrue(AdBlocker.matchHost("pixel.wildcard-tracker.org", sampleBlocklist))
        assertTrue(AdBlocker.matchHost("a.b.wildcard-tracker.org", sampleBlocklist))

        val allowlist = setOf("doubleclick.net")
        assertFalse(
            AdBlocker.matchHost(
                host = "ad.doubleclick.net",
                blockedHosts = sampleBlocklist,
                allowlistedHosts = allowlist
            )
        )
    }

    @Test
    fun `never blocks main frame requests even when host is in blocklist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val blocker = AdBlocker(context)
        assertTrue(blocker.isBlockedHost("doubleclick.net"))
        assertFalse(blocker.shouldBlock("https://doubleclick.net/landing", isForMainFrame = true))
        assertTrue(blocker.shouldBlock("https://ad.doubleclick.net/pixel.js", isForMainFrame = false))
    }
}
