package com.bansify.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.autofill.CredentialOriginMatcher
import com.bansify.browser.browser.gecko.EngineCookieSyncBridge
import com.bansify.browser.data.BrowserProfileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutofillAndPasskeyHardeningTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("bansify_boot_cache", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("bansify_profiles_store", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun webDomainMatchingHandlesWwwSubdomainsAndRejectsPublicSuffixes() {
        assertEquals(3, CredentialOriginMatcher.matchScore("https://example.com", "example.com", null))
        assertEquals(2, CredentialOriginMatcher.matchScore("https://www.example.com", "example.com", null))
        assertEquals(2, CredentialOriginMatcher.matchScore("https://example.com", "www.example.com", null))
        assertEquals(1, CredentialOriginMatcher.matchScore("https://accounts.google.com", "myaccount.google.com", null))
        assertEquals(1, CredentialOriginMatcher.matchScore("https://app.example.co.in", "login.example.co.in", null))

        // Unrelated domains and bare public suffixes must never match.
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.com", "example.com", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://alice.github.io", "bob.github.io", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://github.io", "alice.github.io", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.vercel.app", "victim.vercel.app", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.netlify.app", "victim.netlify.app", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.firebaseapp.com", "victim.firebaseapp.com", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.web.app", "victim.web.app", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.azurewebsites.net", "victim.azurewebsites.net", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.gitlab.io", "victim.gitlab.io", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://evil.com.cn", "victim.com.cn", null))
        assertEquals(0, CredentialOriginMatcher.matchScore("https://192.168.1.1", "192.168.1.2", null))
    }

    @Test
    fun nativeAppMatchingUsesExactAndroidAppSchemeWithoutTldGuessing() {
        assertEquals(
            "androidapp://com.example.wallet",
            CredentialOriginMatcher.storageOriginForSave(webDomain = null, packageName = "com.example.wallet")
        )
        assertEquals(
            3,
            CredentialOriginMatcher.matchScore("androidapp://com.example.wallet", null, "com.example.wallet")
        )
        // Must never leak a website login to a similarly named native app package.
        assertEquals(
            0,
            CredentialOriginMatcher.matchScore("https://github.com", null, "com.github.fakeapp")
        )
        assertEquals(
            0,
            CredentialOriginMatcher.matchScore("androidapp://com.example.other", null, "com.example.wallet")
        )
    }

    @Test
    fun neverSaveOriginsBlocksExactAndWwwVariants() {
        context.getSharedPreferences("bansify_boot_cache", Context.MODE_PRIVATE)
            .edit()
            .putString("never_save_origins", "https://www.bank.example\nandroidapp://com.secret.app")
            .commit()

        val blocked = CredentialOriginMatcher.readNeverSaveOrigins(context)
        assertTrue(CredentialOriginMatcher.isBlockedOrigin("https://bank.example", blocked))
        assertTrue(CredentialOriginMatcher.isBlockedOrigin("https://www.bank.example", blocked))
        assertTrue(CredentialOriginMatcher.isBlockedOrigin("androidapp://com.secret.app", blocked))
        assertFalse(CredentialOriginMatcher.isBlockedOrigin("https://github.com", blocked))
    }

    @Test
    fun activeProfileIdReadsPersistedProfileAndFallsBackToDefault() {
        assertEquals(BrowserProfileStore.DEFAULT_PROFILE_ID, BrowserProfileStore.getActiveProfileId(context))
        context.getSharedPreferences("bansify_profiles_store", Context.MODE_PRIVATE)
            .edit()
            .putString("active_profile_id", "profile_work")
            .commit()
        assertEquals("profile_work", BrowserProfileStore.getActiveProfileId(context))
    }

    @Test
    fun securePasswordOriginAllowsHttpsAndLoopbackButRejectsPublicHttp() {
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("https://example.com"))
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("https://github.com/login"))
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("http://localhost:3000"))
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("http://localhost/login"))
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("http://127.0.0.1:8080/login"))
        assertTrue(EngineCookieSyncBridge.isSecurePasswordOrigin("HTTP://LOCALHOST:5173"))

        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("http://example.com"))
        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("http://192.168.1.1"))
        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("http://localhost.evil.com"))
        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("http://127.0.0.1.evil.com"))
        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("http://localhost@evil.com"))
        assertFalse(EngineCookieSyncBridge.isSecurePasswordOrigin("javascript:alert(1)"))
    }
}
