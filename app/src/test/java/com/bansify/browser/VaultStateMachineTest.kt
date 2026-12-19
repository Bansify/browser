package com.bansify.browser

import com.bansify.browser.data.RecoveryKeyCrypto
import com.bansify.browser.data.VaultBadge
import com.bansify.browser.data.VaultEvent
import com.bansify.browser.data.VaultSnapshot
import com.bansify.browser.data.VaultState
import com.bansify.browser.data.VaultStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultStateMachineTest {

    @Test
    fun fullLifecycleKeepsLocalVaultAlwaysAvailable() {
        var state = VaultSnapshot()
        assertEquals(VaultState.NOT_SET_UP, state.state)
        assertEquals(VaultBadge.OFF, state.badge)
        assertTrue(state.localVaultAvailable)
        assertFalse(state.syncEnabled)

        state = VaultStateMachine.reduce(state, VaultEvent.BeginCreateKey)
        assertEquals(VaultState.KEY_CREATED, state.state)
        assertTrue(state.localVaultAvailable)

        val verifier = RecoveryKeyCrypto.createVerifier(RecoveryKeyCrypto.generateWords())
        state = VaultStateMachine.reduce(
            state,
            VaultEvent.ConfirmKeyCreated(verifier = verifier, wrapOnThisDevice = true)
        )
        assertEquals(VaultState.UNLOCKED, state.state)
        assertEquals(VaultBadge.ON, state.badge)
        assertTrue(state.syncEnabled)
        assertTrue(state.localVaultAvailable)

        state = VaultStateMachine.reduce(state, VaultEvent.DeviceMissingWrappedKey)
        assertEquals(VaultState.LOCKED, state.state)
        assertEquals(VaultBadge.LOCKED, state.badge)
        assertFalse(state.syncEnabled)
        assertTrue(state.localVaultAvailable)

        // Failed unlock attempt stays LOCKED.
        state = VaultStateMachine.reduce(state, VaultEvent.UnlockWithKey(keyVerified = false, wrapOnThisDevice = true))
        assertEquals(VaultState.LOCKED, state.state)
        assertTrue(state.localVaultAvailable)

        // Verified unlock restores UNLOCKED.
        state = VaultStateMachine.reduce(state, VaultEvent.UnlockWithKey(keyVerified = true, wrapOnThisDevice = true))
        assertEquals(VaultState.UNLOCKED, state.state)
        assertTrue(state.syncEnabled)
        assertTrue(state.localVaultAvailable)

        // Reset clears sync key while keeping local vault working.
        state = VaultStateMachine.reduce(state, VaultEvent.ResetVault)
        assertEquals(VaultState.RESET, state.state)
        assertEquals(VaultBadge.OFF, state.badge)
        assertFalse(state.syncEnabled)
        assertTrue(state.localVaultAvailable)
    }

    @Test
    fun keepDeviceOnlyLeavesSyncOffAndLocalVaultActive() {
        val state = VaultStateMachine.reduce(VaultSnapshot(), VaultEvent.KeepDeviceOnly)
        assertEquals(VaultBadge.OFF, state.badge)
        assertFalse(state.syncEnabled)
        assertTrue(state.localVaultAvailable)
    }
}
