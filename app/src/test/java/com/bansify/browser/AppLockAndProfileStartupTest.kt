package com.bansify.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.data.AppLockStore
import com.bansify.browser.data.AppLockTimeout
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.PinVerifyResult
import com.bansify.browser.data.StartupProfileMode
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
class AppLockAndProfileStartupTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppLockStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("bansify_profiles_store", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun pinValidationAllowsOnlyFourOrSixDigits() {
        assertTrue(AppLockStore.isValidPin("1234", 4))
        assertTrue(AppLockStore.isValidPin("482910", 6))
        assertFalse(AppLockStore.isValidPin("123", 4))
        assertFalse(AppLockStore.isValidPin("12345", 6))
        assertFalse(AppLockStore.isValidPin("12a4", 4))
        assertFalse(AppLockStore.isValidPin("1234", 6))
    }

    @Test
    fun appLockPersistsVerifierWithoutPlaintextAndStartsLockedOnColdRestart() {
        var now = 1_000_000L
        val store = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now })

        assertTrue(store.enableWithNewPin(pin = "2580", pinLength = 4, timeout = AppLockTimeout.SECONDS_30))
        assertTrue(store.state.value.applyToAllProfiles)
        assertTrue(store.state.value.isEnabled)
        assertTrue(store.state.value.isSessionUnlocked)

        // Plaintext PIN must never be stored in SharedPreferences.
        val prefs = context.getSharedPreferences(AppLockStore.PREFS_NAME, Context.MODE_PRIVATE)
        val rawDump = prefs.all.values.joinToString("|") { it.toString() }
        assertFalse("Plaintext PIN leaked into SharedPreferences", rawDump.contains("2580"))

        // Cold restart starts locked with applyToAllProfiles still ON.
        val restarted = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now })
        assertTrue(restarted.state.value.isEnabled)
        assertTrue(restarted.state.value.applyToAllProfiles)
        assertFalse(restarted.state.value.isSessionUnlocked)
        assertTrue(restarted.state.value.shouldShowLockOverlay("profile_personal"))
        assertTrue(restarted.state.value.shouldShowLockOverlay("brand_new_profile"))

        assertEquals(PinVerifyResult.Success, restarted.verifyPin("2580"))
        assertTrue(restarted.state.value.isSessionUnlocked)
        assertFalse(restarted.state.value.shouldShowLockOverlay("profile_personal"))
    }

    @Test
    fun wrongAttemptsPersistCooldownAcrossRestartAndResetOnSuccess() {
        var now = 10_000_000L
        val store = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now })
        assertTrue(store.enableWithNewPin(pin = "739154", pinLength = 6))

        repeat(4) { idx ->
            val res = store.verifyPin("000000", unlockSessionOnSuccess = false)
            assertTrue(res is PinVerifyResult.WrongPin)
            assertEquals(idx + 1, (res as PinVerifyResult.WrongPin).failedAttempts)
        }
        val fifth = store.verifyPin("000000", unlockSessionOnSuccess = false)
        assertTrue(fifth is PinVerifyResult.Cooldown)
        val lockedUntil = (fifth as PinVerifyResult.Cooldown).lockedUntilMs
        assertEquals(now + 30_000L, lockedUntil)

        // Force-close/restart cannot bypass active cooldown.
        val restarted = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now + 5_000L })
        assertTrue(restarted.verifyPin("739154") is PinVerifyResult.Cooldown)

        // After cooldown elapses, correct PIN unlocks and resets failed counter.
        now += 31_000L
        val afterCooldown = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now })
        assertEquals(PinVerifyResult.Success, afterCooldown.verifyPin("739154"))
        assertEquals(0, afterCooldown.state.value.failedAttempts)
        assertEquals(0L, afterCooldown.state.value.lockedUntilMs)
    }

    @Test
    fun perProfileExemptionsAndApplyToAllToggleWorkCleanly() {
        val store = AppLockStore(context, pbkdf2Iterations = 1_000)
        assertTrue(store.enableWithNewPin(pin = "4321", pinLength = 4, applyToAllProfiles = true))
        store.lockNow()

        // Default ON protects all profiles including newly created ones.
        assertTrue(store.state.value.shouldShowLockOverlay("profile_a"))
        assertTrue(store.state.value.shouldShowLockOverlay("profile_b"))

        // Exempting one profile keeps others protected.
        store.setProfileLocked("profile_b", locked = false)
        assertTrue(store.state.value.shouldShowLockOverlay("profile_a"))
        assertFalse(store.state.value.shouldShowLockOverlay("profile_b"))

        // Switching applyToAll OFF preserves currently locked set.
        store.setApplyToAllProfiles(false, listOf("profile_a", "profile_b", "profile_c"))
        assertTrue(store.state.value.isProfileProtected("profile_a"))
        assertFalse(store.state.value.isProfileProtected("profile_b"))
        assertTrue(store.state.value.isProfileProtected("profile_c"))

        // Turning applyToAll back ON clears exemptions and protects everyone again.
        store.setApplyToAllProfiles(true, listOf("profile_a", "profile_b", "profile_c"))
        assertTrue(store.state.value.isProfileProtected("profile_b"))
    }

    @Test
    fun backgroundTimeoutLocksOnResumeAndHandlesClockRollback() {
        var now = 500_000L
        val store = AppLockStore(context, pbkdf2Iterations = 1_000, clock = { now })
        assertTrue(store.enableWithNewPin(pin = "1357", pinLength = 4, timeout = AppLockTimeout.SECONDS_30))

        // Return before timeout stays unlocked.
        store.markBackgrounded()
        now += 15_000L
        store.evaluateLockOnResume()
        assertTrue(store.state.value.isSessionUnlocked)

        // Return after timeout locks again.
        store.markBackgrounded()
        now += 35_000L
        store.evaluateLockOnResume()
        assertFalse(store.state.value.isSessionUnlocked)

        // Unlock and test clock rollback fails closed.
        assertEquals(PinVerifyResult.Success, store.verifyPin("1357"))
        store.markBackgrounded()
        now -= 5_000L
        store.evaluateLockOnResume()
        assertFalse(store.state.value.isSessionUnlocked)
    }

    @Test
    fun profileStoreEnforcesSingleDefaultAndRespectsStartupProfileMode() {
        val store = BrowserProfileStore(context)
        val main = store.profiles.value.first()
        assertTrue(main.isDefault)
        assertEquals(StartupProfileMode.LAST_OPENED, store.startupProfileMode.value)

        val work = store.addProfile(name = "Work", avatarColorHex = 0xFF1A73E8L)
        store.selectProfile(work.id)
        assertEquals(work.id, store.activeProfile.value.id)

        // Default LAST_OPENED reopens Work.
        val reopenedLast = BrowserProfileStore(context)
        assertEquals(work.id, reopenedLast.activeProfile.value.id)

        // Switching startup mode to DEFAULT_MAIN reopens Main profile on cold start.
        reopenedLast.setStartupProfileMode(StartupProfileMode.DEFAULT_MAIN)
        val reopenedMain = BrowserProfileStore(context)
        assertEquals(main.id, reopenedMain.activeProfile.value.id)

        // Changing Main profile guarantees exactly one default profile.
        reopenedMain.setDefaultProfile(work.id)
        assertEquals(1, reopenedMain.profiles.value.count { it.isDefault })
        assertEquals(work.id, reopenedMain.profiles.value.first { it.isDefault }.id)

        // Cold restart now opens Work as the new Main profile.
        val reopenedNewMain = BrowserProfileStore(context)
        assertEquals(work.id, reopenedNewMain.activeProfile.value.id)
    }
}
