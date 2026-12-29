package com.bansify.browser.data

import android.content.Context
import android.util.Base64
import android.util.Log
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLockTimeout(
    val storageKey: String,
    val label: String,
    val durationMs: Long
) {
    IMMEDIATE("immediate", "Immediately", 0L),
    SECONDS_30("30s", "After 30 sec", 30_000L),
    MINUTES_1("1m", "After 1 min", 60_000L),
    MINUTES_5("5m", "After 5 min", 300_000L);

    companion object {
        fun fromKey(raw: String?): AppLockTimeout =
            entries.firstOrNull { it.storageKey == raw } ?: SECONDS_30
    }
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class WrongPin(val failedAttempts: Int, val lockedUntilMs: Long) : PinVerifyResult
    data class Cooldown(val lockedUntilMs: Long) : PinVerifyResult
    data object NotConfigured : PinVerifyResult
}

data class AppLockState(
    val isConfigured: Boolean = false,
    val isEnabled: Boolean = false,
    val pinLength: Int = AppLockStore.DEFAULT_PIN_LENGTH,
    val applyToAllProfiles: Boolean = true,
    val exemptProfileIds: Set<String> = emptySet(),
    val lockedProfileIds: Set<String> = emptySet(),
    val biometricEnabled: Boolean = true,
    val timeout: AppLockTimeout = AppLockTimeout.SECONDS_30,
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L,
    val isSessionUnlocked: Boolean = false
) {
    fun isProfileProtected(profileId: String): Boolean {
        if (!isConfigured || !isEnabled) return false
        return if (applyToAllProfiles) {
            profileId !in exemptProfileIds
        } else {
            profileId in lockedProfileIds
        }
    }

    fun shouldShowLockOverlay(activeProfileId: String): Boolean =
        isProfileProtected(activeProfileId) && !isSessionUnlocked

    fun summaryLabel(): String {
        if (!isConfigured || !isEnabled) return "Off"
        val scope = if (applyToAllProfiles && exemptProfileIds.isEmpty()) {
            "All profiles"
        } else if (applyToAllProfiles) {
            "All except ${exemptProfileIds.size}"
        } else {
            "${lockedProfileIds.size} profile${if (lockedProfileIds.size == 1) "" else "s"}"
        }
        return "$pinLength-digit PIN · $scope"
    }
}

/**
 * Local-only browser App Lock store.
 *
 * Security notes:
 * - Never stores the plaintext PIN anywhere on disk or logs.
 * - Stores a random 16-byte salt + PBKDF2-HMAC-SHA256 verifier (210,000 iterations in production).
 * - Persists brute-force cooldown timestamps synchronously so force-closing cannot bypass lockout.
 * - Excluded from Auto Backup and Device Transfer in backup_rules.xml and data_extraction_rules.xml.
 * - Completely separate from the 6-digit cloud Sync PIN used for E2EE credential sync.
 */
class AppLockStore(
    context: Context,
    private val pbkdf2Iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var backgroundedAtMs: Long = 0L

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<AppLockState> = _state.asStateFlow()

    private fun loadState(): AppLockState {
        val hash = prefs.getString(KEY_PIN_HASH, null).orEmpty()
        val salt = prefs.getString(KEY_PIN_SALT, null).orEmpty()
        val storedIterations = prefs.getInt(KEY_PBKDF2_ITERATIONS, pbkdf2Iterations)
        val configured = hash.isNotBlank() && salt.isNotBlank() && storedIterations > 0
        val pinLength = normalizePinLength(prefs.getInt(KEY_PIN_LENGTH, DEFAULT_PIN_LENGTH))
        val enabled = configured && prefs.getBoolean(KEY_ENABLED, false)
        val applyToAll = prefs.getBoolean(KEY_APPLY_TO_ALL, true)
        val exemptIds = prefs.getStringSet(KEY_EXEMPT_PROFILE_IDS, emptySet())?.toSet().orEmpty()
        val lockedIds = prefs.getStringSet(KEY_LOCKED_PROFILE_IDS, emptySet())?.toSet().orEmpty()
        val biometric = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
        val timeout = AppLockTimeout.fromKey(prefs.getString(KEY_TIMEOUT, AppLockTimeout.SECONDS_30.storageKey))
        val failed = prefs.getInt(KEY_FAILED_ATTEMPTS, 0).coerceAtLeast(0)
        val lockedUntil = prefs.getLong(KEY_LOCKED_UNTIL_MS, 0L).coerceAtLeast(0L)
        return AppLockState(
            isConfigured = configured,
            isEnabled = enabled,
            pinLength = pinLength,
            applyToAllProfiles = applyToAll,
            exemptProfileIds = exemptIds,
            lockedProfileIds = lockedIds,
            biometricEnabled = biometric,
            timeout = timeout,
            failedAttempts = failed,
            lockedUntilMs = lockedUntil,
            // Never start unlocked on a cold launch when App Lock is enabled.
            isSessionUnlocked = !enabled
        )
    }

    fun enableWithNewPin(
        pin: String,
        pinLength: Int = pin.length,
        applyToAllProfiles: Boolean = true,
        biometricEnabled: Boolean = _state.value.biometricEnabled,
        timeout: AppLockTimeout = _state.value.timeout
    ): Boolean {
        val targetLength = normalizePinLength(pinLength)
        if (!isValidPin(pin, targetLength)) return false
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derivePinHash(pin, salt, pbkdf2Iterations)
        val saved = prefs.edit()
            .putString(KEY_PIN_SALT, encodeBase64(salt))
            .putString(KEY_PIN_HASH, encodeBase64(hash))
            .putInt(KEY_PBKDF2_ITERATIONS, pbkdf2Iterations)
            .putInt(KEY_PIN_LENGTH, targetLength)
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_APPLY_TO_ALL, applyToAllProfiles)
            .putBoolean(KEY_BIOMETRIC_ENABLED, biometricEnabled)
            .putString(KEY_TIMEOUT, timeout.storageKey)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKED_UNTIL_MS, 0L)
            .commit()
        if (!saved) return false
        backgroundedAtMs = 0L
        _state.value = _state.value.copy(
            isConfigured = true,
            isEnabled = true,
            pinLength = targetLength,
            applyToAllProfiles = applyToAllProfiles,
            biometricEnabled = biometricEnabled,
            timeout = timeout,
            failedAttempts = 0,
            lockedUntilMs = 0L,
            isSessionUnlocked = true
        )
        return true
    }

    fun changePin(currentPin: String, newPin: String, newPinLength: Int = newPin.length): PinVerifyResult {
        val check = verifyPin(currentPin, unlockSessionOnSuccess = true)
        if (check !is PinVerifyResult.Success) return check
        val targetLength = normalizePinLength(newPinLength)
        if (!isValidPin(newPin, targetLength)) {
            return PinVerifyResult.WrongPin(_state.value.failedAttempts, _state.value.lockedUntilMs)
        }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derivePinHash(newPin, salt, pbkdf2Iterations)
        prefs.edit()
            .putString(KEY_PIN_SALT, encodeBase64(salt))
            .putString(KEY_PIN_HASH, encodeBase64(hash))
            .putInt(KEY_PBKDF2_ITERATIONS, pbkdf2Iterations)
            .putInt(KEY_PIN_LENGTH, targetLength)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKED_UNTIL_MS, 0L)
            .commit()
        _state.value = _state.value.copy(
            isConfigured = true,
            pinLength = targetLength,
            failedAttempts = 0,
            lockedUntilMs = 0L,
            isSessionUnlocked = true
        )
        return PinVerifyResult.Success
    }

    fun verifyPin(pin: String, unlockSessionOnSuccess: Boolean = true): PinVerifyResult {
        val current = _state.value
        val hashB64 = prefs.getString(KEY_PIN_HASH, null).orEmpty()
        val saltB64 = prefs.getString(KEY_PIN_SALT, null).orEmpty()
        val iterations = prefs.getInt(KEY_PBKDF2_ITERATIONS, pbkdf2Iterations)
        if (!current.isConfigured || hashB64.isBlank() || saltB64.isBlank()) {
            return PinVerifyResult.NotConfigured
        }
        val now = clock()
        if (current.lockedUntilMs > now) {
            return PinVerifyResult.Cooldown(current.lockedUntilMs)
        }
        val expectedHash = decodeBase64(hashB64)
        val salt = decodeBase64(saltB64)
        if (expectedHash.isEmpty() || salt.isEmpty()) {
            return PinVerifyResult.NotConfigured
        }
        val matches = if (isValidPin(pin, current.pinLength)) {
            val candidate = derivePinHash(pin, salt, iterations)
            MessageDigest.isEqual(expectedHash, candidate)
        } else {
            false
        }
        return if (matches) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKED_UNTIL_MS, 0L)
                .commit()
            backgroundedAtMs = 0L
            _state.value = current.copy(
                failedAttempts = 0,
                lockedUntilMs = 0L,
                isSessionUnlocked = if (unlockSessionOnSuccess) true else current.isSessionUnlocked
            )
            PinVerifyResult.Success
        } else {
            val nextFailed = current.failedAttempts + 1
            val cooldownMs = cooldownDurationMs(nextFailed)
            val nextLockedUntil = if (cooldownMs > 0L) now + cooldownMs else 0L
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, nextFailed)
                .putLong(KEY_LOCKED_UNTIL_MS, nextLockedUntil)
                .commit()
            _state.value = current.copy(
                failedAttempts = nextFailed,
                lockedUntilMs = nextLockedUntil
            )
            if (nextLockedUntil > now) {
                PinVerifyResult.Cooldown(nextLockedUntil)
            } else {
                PinVerifyResult.WrongPin(nextFailed, nextLockedUntil)
            }
        }
    }

    fun markUnlockedByDeviceCredential() {
        val current = _state.value
        if (!current.isConfigured || !current.isEnabled) return
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKED_UNTIL_MS, 0L)
            .commit()
        backgroundedAtMs = 0L
        _state.value = current.copy(
            failedAttempts = 0,
            lockedUntilMs = 0L,
            isSessionUnlocked = true
        )
    }

    fun disableLock() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_PBKDF2_ITERATIONS)
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_APPLY_TO_ALL, true)
            .putStringSet(KEY_EXEMPT_PROFILE_IDS, emptySet())
            .putStringSet(KEY_LOCKED_PROFILE_IDS, emptySet())
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKED_UNTIL_MS, 0L)
            .commit()
        backgroundedAtMs = 0L
        _state.value = AppLockState(
            isConfigured = false,
            isEnabled = false,
            pinLength = _state.value.pinLength,
            applyToAllProfiles = true,
            biometricEnabled = _state.value.biometricEnabled,
            timeout = _state.value.timeout,
            isSessionUnlocked = true
        )
    }

    fun setApplyToAllProfiles(applyToAll: Boolean, allProfileIds: Collection<String>) {
        val current = _state.value
        val nextExempt: Set<String>
        val nextLocked: Set<String>
        if (applyToAll) {
            nextExempt = emptySet()
            nextLocked = emptySet()
        } else {
            nextLocked = allProfileIds.filter { current.isProfileProtected(it) }.toSet()
            nextExempt = emptySet()
        }
        prefs.edit()
            .putBoolean(KEY_APPLY_TO_ALL, applyToAll)
            .putStringSet(KEY_EXEMPT_PROFILE_IDS, nextExempt)
            .putStringSet(KEY_LOCKED_PROFILE_IDS, nextLocked)
            .apply()
        _state.value = current.copy(
            applyToAllProfiles = applyToAll,
            exemptProfileIds = nextExempt,
            lockedProfileIds = nextLocked
        )
    }

    fun setProfileLocked(profileId: String, locked: Boolean) {
        val current = _state.value
        if (current.applyToAllProfiles) {
            val nextExempt = if (locked) {
                current.exemptProfileIds - profileId
            } else {
                current.exemptProfileIds + profileId
            }
            prefs.edit().putStringSet(KEY_EXEMPT_PROFILE_IDS, nextExempt).apply()
            _state.value = current.copy(exemptProfileIds = nextExempt)
        } else {
            val nextLocked = if (locked) {
                current.lockedProfileIds + profileId
            } else {
                current.lockedProfileIds - profileId
            }
            prefs.edit().putStringSet(KEY_LOCKED_PROFILE_IDS, nextLocked).apply()
            _state.value = current.copy(lockedProfileIds = nextLocked)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _state.value = _state.value.copy(biometricEnabled = enabled)
    }

    fun setTimeout(timeout: AppLockTimeout) {
        prefs.edit().putString(KEY_TIMEOUT, timeout.storageKey).apply()
        _state.value = _state.value.copy(timeout = timeout)
    }

    fun removeProfile(profileId: String) {
        val current = _state.value
        val nextExempt = current.exemptProfileIds - profileId
        val nextLocked = current.lockedProfileIds - profileId
        if (nextExempt != current.exemptProfileIds || nextLocked != current.lockedProfileIds) {
            prefs.edit()
                .putStringSet(KEY_EXEMPT_PROFILE_IDS, nextExempt)
                .putStringSet(KEY_LOCKED_PROFILE_IDS, nextLocked)
                .apply()
            _state.value = current.copy(exemptProfileIds = nextExempt, lockedProfileIds = nextLocked)
        }
    }

    fun markBackgrounded() {
        val current = _state.value
        if (!current.isEnabled || !current.isConfigured) return
        backgroundedAtMs = clock()
    }

    fun evaluateLockOnResume() {
        val current = _state.value
        if (!current.isEnabled || !current.isConfigured) return
        val bgAt = backgroundedAtMs
        backgroundedAtMs = 0L
        if (!current.isSessionUnlocked) return
        if (bgAt <= 0L) return
        val elapsed = clock() - bgAt
        // Fail closed on clock rollback (elapsed < 0) or elapsed >= timeout.
        if (elapsed < 0L || elapsed >= current.timeout.durationMs) {
            _state.value = current.copy(isSessionUnlocked = false)
        }
    }

    fun lockNow() {
        val current = _state.value
        if (!current.isEnabled || !current.isConfigured) return
        backgroundedAtMs = 0L
        _state.value = current.copy(isSessionUnlocked = false)
    }

    companion object {
        const val PREFS_NAME = "bansify_app_lock_prefs"
        const val DEFAULT_PIN_LENGTH = 6
        const val DEFAULT_PBKDF2_ITERATIONS = 210_000
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256

        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PBKDF2_ITERATIONS = "pin_iterations"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_APPLY_TO_ALL = "apply_to_all_profiles"
        private const val KEY_EXEMPT_PROFILE_IDS = "exempt_profile_ids"
        private const val KEY_LOCKED_PROFILE_IDS = "locked_profile_ids"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_TIMEOUT = "timeout"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKED_UNTIL_MS = "locked_until_ms"

        fun normalizePinLength(length: Int): Int = if (length == 4) 4 else 6

        fun isValidPin(pin: String, requiredLength: Int? = null): Boolean {
            if (requiredLength != null && pin.length != requiredLength) return false
            if (pin.length != 4 && pin.length != 6) return false
            return pin.all { it in '0'..'9' }
        }

        fun cooldownDurationMs(failedAttempts: Int): Long = when {
            failedAttempts >= 10 -> 5L * 60_000L
            failedAttempts >= 8 -> 2L * 60_000L
            failedAttempts >= 5 -> 30_000L
            else -> 0L
        }

        internal fun derivePinHash(pin: String, salt: ByteArray, iterations: Int): ByteArray {
            val chars = pin.toCharArray()
            return try {
                val spec = PBEKeySpec(chars, salt, iterations, HASH_BITS)
                try {
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
                } finally {
                    spec.clearPassword()
                }
            } finally {
                chars.fill('\u0000')
            }
        }

        private fun encodeBase64(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.NO_WRAP)

        private fun decodeBase64(raw: String): ByteArray = try {
            Base64.decode(raw, Base64.NO_WRAP)
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w("AppLockStore", "Failed to decode stored PIN verifier", t)
            ByteArray(0)
        }
    }
}
