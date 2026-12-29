package com.bansify.browser

import com.bansify.browser.data.SyncPinCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncPinCryptoTest {

    @Test
    fun pinFormatAndWeakPinValidation() {
        assertTrue(SyncPinCrypto.isValidPinFormat("482915"))
        assertFalse(SyncPinCrypto.isValidPinFormat("12345"))
        assertFalse(SyncPinCrypto.isValidPinFormat("1234567"))
        assertFalse(SyncPinCrypto.isValidPinFormat("12ab56"))

        assertTrue(SyncPinCrypto.isWeakPin("123456"))
        assertTrue(SyncPinCrypto.isWeakPin("234567"))
        assertTrue(SyncPinCrypto.isWeakPin("987654"))
        assertTrue(SyncPinCrypto.isWeakPin("777777"))
        assertFalse(SyncPinCrypto.isWeakPin("482915"))
    }

    @Test
    fun backupBlobRoundTripsOnlyWithMatchingPin() {
        val payload = "name,url,username,password,note\nTest,https://example.com,u,s3cr3t,\n"
        val blob = SyncPinCrypto.encryptBackupBlob(payload, "482915")
        assertTrue(blob.startsWith(SyncPinCrypto.BACKUP_BLOB_PREFIX))
        assertFalse(blob.contains("s3cr3t"))
        assertNull(SyncPinCrypto.decryptBackupBlob(blob, "999999"))
        assertEquals(payload, SyncPinCrypto.decryptBackupBlob(blob, "482915"))
    }

    @Test
    fun wrapUnwrapRoundTripAndDomainSeparation() {
        val masterKey = SyncPinCrypto.generateMasterKey()
        assertTrue(masterKey.length >= 43)
        assertNotEquals(masterKey, SyncPinCrypto.generateMasterKey())

        val envelope = SyncPinCrypto.wrapMasterKey(
            masterKey = masterKey,
            accountId = "user_99",
            pin = "482915"
        )
        assertFalse(envelope.wrappedKey.contains(masterKey))
        assertFalse(envelope.pinAuthHash.contains("482915"))

        val unwrapped = SyncPinCrypto.unwrapMasterKey(
            wrappedKeyBase64 = envelope.wrappedKey,
            saltBase64 = envelope.salt,
            ivBase64 = envelope.iv,
            accountId = "user_99",
            pin = "482915"
        )
        assertEquals(masterKey, unwrapped)

        // Wrong PIN must fail decryption.
        assertNull(
            SyncPinCrypto.unwrapMasterKey(
                wrappedKeyBase64 = envelope.wrappedKey,
                saltBase64 = envelope.salt,
                ivBase64 = envelope.iv,
                accountId = "user_99",
                pin = "999999"
            )
        )

        // Wrong account ID (AAD mismatch) must fail decryption even with the right PIN.
        assertNull(
            SyncPinCrypto.unwrapMasterKey(
                wrappedKeyBase64 = envelope.wrappedKey,
                saltBase64 = envelope.salt,
                ivBase64 = envelope.iv,
                accountId = "attacker_account",
                pin = "482915"
            )
        )

        // Domain-separated wrap key & server verifier hash must never collide.
        val pair = SyncPinCrypto.derivePinKeyPair("user_99", "482915", envelope.salt)
        assertEquals(envelope.pinAuthHash, pair.pinAuthHash)
    }

    @Test
    fun parsesIsoAndNumericTimestampsFromAccounts() {
        val isoJson = org.json.JSONObject()
            .put("lockedUntil", "2026-12-29T12:00:00.000Z")
            .put("updatedAt", "2026-12-29T11:30:00Z")
        val lockedMs = com.bansify.browser.sync.SyncKeyApi.parseLockedUntilMs(isoJson, retryAfterSec = 0, nowMs = 1_000L)
        assertEquals(1_798_545_600_000L, lockedMs)
        val updatedMs = com.bansify.browser.sync.SyncKeyApi.parseEpochMillis(isoJson, "updatedAt")
        assertEquals(1_798_543_800_000L, updatedMs)

        val numJson = org.json.JSONObject().put("lockedUntil", 1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, com.bansify.browser.sync.SyncKeyApi.parseLockedUntilMs(numJson, nowMs = 1_000L))

        val nullJson = org.json.JSONObject().put("lockedUntil", org.json.JSONObject.NULL)
        assertEquals(121_000L, com.bansify.browser.sync.SyncKeyApi.parseLockedUntilMs(nullJson, retryAfterSec = 120, nowMs = 1_000L))
        assertEquals(0L, com.bansify.browser.sync.SyncKeyApi.parseLockedUntilMs(nullJson, retryAfterSec = 0, nowMs = 1_000L))
    }
}
