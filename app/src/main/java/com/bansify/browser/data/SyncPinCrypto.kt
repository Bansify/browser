package com.bansify.browser.data

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure cryptographic helpers for the Signal/WhatsApp-style 6-digit Sync PIN.
 *
 * A random 256-bit Master Sync Key (`kSync`) encrypts synced passwords and autofill entries.
 * The 6-digit PIN never leaves the device: it derives two domain-separated keys via PBKDF2-HMAC-SHA256:
 * - `wrapKey`: encrypts/decrypts `kSync` with AES-256-GCM and account-bound AAD.
 * - `pinAuthHash`: sent to the sync server for constant-time verification and strict lockout counting.
 *
 * Knowing `pinAuthHash` reveals zero information about `wrapKey` or `kSync`.
 */
object SyncPinCrypto {

    const val PIN_LENGTH = 6
    private const val MASTER_KEY_BYTES = 32
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    const val KDF_ALGO = "pbkdf2-sha256"
    const val DEFAULT_KDF_ITERATIONS = 210_000
    const val MIN_KDF_ITERATIONS = 100_000
    const val MAX_KDF_ITERATIONS = 1_000_000
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = DEFAULT_KDF_ITERATIONS
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val BACKUP_BLOB_PREFIX = "pin1:"
    private const val DOMAIN_WRAP = "bansify.sync.pin.wrap.v1"
    private const val DOMAIN_AUTH = "bansify.sync.pin.verify.v1"
    private const val DOMAIN_BACKUP = "bansify.csv.backup.v1"
    private const val AAD_PREFIX = "sync_pin_v1:"

    private val COMMON_WEAK_PINS = setOf(
        "000000", "111111", "222222", "333333", "444444",
        "555555", "666666", "777777", "888888", "999999",
        "123456", "654321", "123123", "112233", "012345",
        "121212", "101010", "696969", "789456", "147258",
        "258000", "085200", "111222", "222333", "000111"
    )

    private val secureRandom = SecureRandom()

    data class WrappedKeyEnvelope(
        val wrappedKey: String,
        val salt: String,
        val iv: String,
        val pinAuthHash: String,
        val kdfAlgo: String = KDF_ALGO,
        val kdfIterations: Int = DEFAULT_KDF_ITERATIONS
    )

    data class PinKeyPair(
        val wrapKey: SecretKeySpec,
        val pinAuthHash: String,
        val saltBase64: String
    )

    fun isValidPinFormat(pin: String): Boolean {
        val clean = pin.trim()
        return clean.length == PIN_LENGTH && clean.all { it in '0'..'9' }
    }

    fun isWeakPin(pin: String): Boolean {
        val clean = pin.trim()
        if (clean in COMMON_WEAK_PINS) return true
        if (clean.length == PIN_LENGTH && clean.toSet().size == 1) return true
        if (clean.length == PIN_LENGTH && clean.all { it in '0'..'9' }) {
            val asc = (1 until clean.length).all { clean[it] - clean[it - 1] == 1 }
            val desc = (1 until clean.length).all { clean[it - 1] - clean[it] == 1 }
            if (asc || desc) return true
        }
        return false
    }

    fun generateMasterKey(): String {
        val bytes = ByteArray(MASTER_KEY_BYTES).also { secureRandom.nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateSaltBase64(): String {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun normalizeIterations(raw: Int?): Int {
        if (raw == null) return DEFAULT_KDF_ITERATIONS
        return raw.coerceIn(MIN_KDF_ITERATIONS, MAX_KDF_ITERATIONS)
    }

    fun derivePinKeyPair(
        accountId: String,
        pin: String,
        saltBase64: String,
        kdfIterations: Int = DEFAULT_KDF_ITERATIONS
    ): PinKeyPair {
        val cleanPin = pin.trim()
        require(isValidPinFormat(cleanPin)) { "Sync PIN must be exactly $PIN_LENGTH digits." }
        val cleanAccount = accountId.trim().ifBlank { "default" }
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val safeIterations = normalizeIterations(kdfIterations)
        val wrapBytes = pbkdf2("$DOMAIN_WRAP:$cleanAccount:$cleanPin", salt, safeIterations)
        val authBytes = pbkdf2("$DOMAIN_AUTH:$cleanAccount:$cleanPin", salt, safeIterations)
        val authB64 = Base64.encodeToString(authBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return PinKeyPair(
            wrapKey = SecretKeySpec(wrapBytes, "AES"),
            pinAuthHash = authB64,
            saltBase64 = saltBase64
        )
    }

    fun wrapMasterKey(
        masterKey: String,
        accountId: String,
        pin: String,
        saltBase64: String = generateSaltBase64(),
        kdfIterations: Int = DEFAULT_KDF_ITERATIONS
    ): WrappedKeyEnvelope {
        val cleanMaster = masterKey.trim()
        require(cleanMaster.length >= 32) { "Master sync key is invalid." }
        val safeIterations = normalizeIterations(kdfIterations)
        val keyPair = derivePinKeyPair(accountId, pin, saltBase64, safeIterations)
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.wrapKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildAad(accountId))
        val encrypted = cipher.doFinal(cleanMaster.toByteArray(Charsets.UTF_8))
        return WrappedKeyEnvelope(
            wrappedKey = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            salt = saltBase64,
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            pinAuthHash = keyPair.pinAuthHash,
            kdfAlgo = KDF_ALGO,
            kdfIterations = safeIterations
        )
    }

    fun unwrapMasterKey(
        wrappedKeyBase64: String,
        saltBase64: String,
        ivBase64: String,
        accountId: String,
        pin: String,
        kdfIterations: Int = DEFAULT_KDF_ITERATIONS
    ): String? {
        if (!isValidPinFormat(pin)) return null
        return runCatching {
            val keyPair = derivePinKeyPair(accountId, pin, saltBase64, kdfIterations)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val encrypted = Base64.decode(wrappedKeyBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyPair.wrapKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildAad(accountId))
            String(cipher.doFinal(encrypted), Charsets.UTF_8).takeIf { it.length >= 32 }
        }.getOrNull()
    }

    /**
     * Encrypts a credential CSV export using a 6-digit PIN via PBKDF2-HMAC-SHA256 + AES-256-GCM.
     * Wire format: `pin1:<saltB64>:<ivB64>:<cipherB64>`.
     */
    fun encryptBackupBlob(plaintext: String, pin: String): String {
        val cleanPin = pin.trim()
        require(isValidPinFormat(cleanPin)) { "Backup PIN must be exactly $PIN_LENGTH digits." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = SecretKeySpec(pbkdf2("$DOMAIN_BACKUP:$cleanPin", salt), "AES")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(BACKUP_BLOB_PREFIX.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$BACKUP_BLOB_PREFIX$saltB64:$ivB64:$dataB64"
    }

    /** Decrypts a `pin1:` CSV backup encrypted with [encryptBackupBlob]. Returns null on wrong PIN or corruption. */
    fun decryptBackupBlob(blob: String, pin: String): String? {
        val cleanPin = pin.trim()
        val trimmed = blob.trim()
        if (!isValidPinFormat(cleanPin) || !trimmed.startsWith(BACKUP_BLOB_PREFIX)) return null
        val parts = trimmed.removePrefix(BACKUP_BLOB_PREFIX).split(':')
        if (parts.size != 3) return null
        return runCatching {
            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[2], Base64.NO_WRAP)
            val key = SecretKeySpec(pbkdf2("$DOMAIN_BACKUP:$cleanPin", salt), "AES")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(BACKUP_BLOB_PREFIX.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun buildAad(accountId: String): ByteArray {
        val cleanAccount = accountId.trim().ifBlank { "default" }
        return "$AAD_PREFIX$cleanAccount".toByteArray(Charsets.UTF_8)
    }

    private fun pbkdf2(secret: String, salt: ByteArray, iterations: Int = KDF_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
