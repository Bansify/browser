package com.bansify.browser

import android.net.Uri
import com.bansify.browser.data.BansifyOAuth
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecurityHardeningRegressionTest {

    @Test
    fun oauthCallbackMatchesAppSchemeOnlyAndNeverHijacksWebAdminCallback() {
        assertTrue(
            BansifyOAuth.isAppSchemeCallback(Uri.parse("com.bansify.browser:/oauth/callback?code=abc&state=xyz"))
        )
        assertTrue(
            BansifyOAuth.isCallback(Uri.parse("com.bansify.browser:/oauth/callback?code=abc&state=xyz"))
        )
        assertTrue(
            BansifyOAuth.isAppSchemeCallback(Uri.parse("com.bansify.browser://oauth/callback?code=abc&state=xyz"))
        )

        // Web portal admin callback MUST load in the browser tab and never be hijacked by the app.
        assertFalse(
            BansifyOAuth.isAppSchemeCallback(Uri.parse("https://browser.bansify.com/oauth/callback?code=abc&state=xyz"))
        )
        assertFalse(
            BansifyOAuth.isCallback(Uri.parse("https://browser.bansify.com/oauth/callback?code=abc&state=xyz"))
        )

        // Lookalike schemes must be rejected.
        assertFalse(
            BansifyOAuth.isCallback(Uri.parse("com.bansify.browser.evil:/oauth/callback?code=abc&state=xyz"))
        )
        assertFalse(
            BansifyOAuth.isCallback(Uri.parse("https://other.bansify.com/oauth/callback?code=abc&state=xyz"))
        )
    }
}
