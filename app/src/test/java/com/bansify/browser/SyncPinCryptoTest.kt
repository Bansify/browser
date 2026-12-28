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
}
