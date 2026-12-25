package com.bansify.browser

import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.ServiceId
import com.bansify.browser.ui.screens.ServiceNavAction
import com.bansify.browser.ui.screens.classifyServiceNavigation
import com.bansify.browser.ui.screens.isBansifyServiceHost
import com.bansify.browser.ui.screens.stripServiceEmbedParam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceHubTest {

    @Test
    fun servicesContainAiAndNotesInUpdatedOrder() {
        assertEquals(
            listOf(
                ServiceId.MAIL,
                ServiceId.ACCOUNTS,
                ServiceId.DRIVE,
                ServiceId.AI,
                ServiceId.PAY,
                ServiceId.NOTES
            ),
            ServiceId.entries
        )
        assertEquals("Mail", ServiceId.MAIL.title)
        assertEquals("https://mail.bansify.com/?embed=1", ServiceId.MAIL.url)
        assertEquals("Accounts", ServiceId.ACCOUNTS.title)
        assertEquals("https://accounts.bansify.com/?embed=1", ServiceId.ACCOUNTS.url)
        assertEquals("Drive", ServiceId.DRIVE.title)
        assertEquals("https://drive.bansify.com/?embed=1", ServiceId.DRIVE.url)
        assertEquals("AI", ServiceId.AI.title)
        assertEquals("https://ai.bansify.com/?embed=1", ServiceId.AI.url)
        assertEquals("Pay", ServiceId.PAY.title)
        assertEquals("https://pay.bansify.com/?embed=1", ServiceId.PAY.url)
        assertEquals("Notes", ServiceId.NOTES.title)
        assertEquals("https://notes.bansify.com/?embed=1", ServiceId.NOTES.url)
        assertEquals(ServiceId.MAIL, BrowserOverlay.Service(ServiceId.MAIL).id)
    }

    @Test
    fun bansifyHostsStayInsideContainer() {
        assertTrue(isBansifyServiceHost("bansify.com"))
        assertTrue(isBansifyServiceHost("mail.bansify.com"))
        assertTrue(isBansifyServiceHost("accounts.bansify.com"))
        assertTrue(isBansifyServiceHost("API.SUB.BANSIFY.COM"))

        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://mail.bansify.com/?embed=1")
        )
        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://accounts.bansify.com/oauth/authorize?client_id=browser")
        )
        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://bansify.com/privacy")
        )
    }

    @Test
    fun nonBansifyHostsOpenInRealBrowserTab() {
        assertFalse(isBansifyServiceHost("evilbansify.com"))
        assertFalse(isBansifyServiceHost("bansify.com.evil.org"))
        assertFalse(isBansifyServiceHost("google.com"))
        assertFalse(isBansifyServiceHost(""))
        assertFalse(isBansifyServiceHost(null))

        assertEquals(
            ServiceNavAction.OpenInBrowserTab("https://github.com/bansify/browser"),
            classifyServiceNavigation("https://github.com/bansify/browser")
        )
        assertEquals(
            ServiceNavAction.OpenInBrowserTab("https://evilbansify.com/phish"),
            classifyServiceNavigation("https://evilbansify.com/phish")
        )
    }

    @Test
    fun mailtoAndTelOpenExternalSystemHandler() {
        assertEquals(
            ServiceNavAction.OpenExternalScheme("mailto:support@bansify.com"),
            classifyServiceNavigation("mailto:support@bansify.com")
        )
        assertEquals(
            ServiceNavAction.OpenExternalScheme("tel:+911234567890"),
            classifyServiceNavigation("tel:+911234567890")
        )
    }

    @Test
    fun stripServiceEmbedParamRemovesEmbedFlagCleanly() {
        assertEquals(
            "https://mail.bansify.com/",
            stripServiceEmbedParam("https://mail.bansify.com/?embed=1")
        )
        assertEquals(
            "https://mail.bansify.com/?folder=inbox",
            stripServiceEmbedParam("https://mail.bansify.com/?embed=1&folder=inbox")
        )
        assertEquals(
            "https://mail.bansify.com/?folder=inbox",
            stripServiceEmbedParam("https://mail.bansify.com/?folder=inbox&embed=1")
        )
        assertEquals(
            "https://mail.bansify.com/inbox",
            stripServiceEmbedParam("https://mail.bansify.com/inbox")
        )
    }
}
