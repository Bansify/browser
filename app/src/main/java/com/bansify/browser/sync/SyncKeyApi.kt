package com.bansify.browser.sync

import com.bansify.browser.data.BansifyOAuth
import com.bansify.browser.data.SyncPinCrypto
import com.bansify.browser.util.suspendRunCatching
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Client for account-level `/api/sync/key/...` endpoints on Bansify Accounts
 * (`accounts.bansify.com`) plus Browser's encrypted cloud-vault wipe endpoint
 * (`/v1/sync/vault` on `api.browser.bansify.com`).
 *
 * Never transmits plaintext Sync PINs or the unwrapped Master Sync Key (`kSync`).
 */
object SyncKeyApi {

    const val ACCOUNTS_KEY_BASE_URL = "${BansifyOAuth.ACCOUNTS_BASE}/api/sync/key"
    const val BROWSER_VAULT_URL = "${SyncApi.BASE_URL}/v1/sync/vault"
    private const val WIPE_CONFIRM_HEADER = "X-Confirm-Vault-Wipe"
    private const val WIPE_CONFIRM_VALUE = "WIPE_MY_SYNC_VAULT"

    data class VaultStatus(
        val exists: Boolean,
        val version: Int = 0,
        val kdfAlgo: String = SyncPinCrypto.KDF_ALGO,
        val kdfIterations: Int = SyncPinCrypto.DEFAULT_KDF_ITERATIONS,
        val pepperProtected: Boolean = false,
        val failedAttempts: Int = 0,
        val maxAttempts: Int = 10,
        val attemptsRemaining: Int = 10,
        val lockedUntil: Long = 0L,
        val retryAfterSec: Int = 0,
        val permanentlyLocked: Boolean = false,
        val updatedAt: Long = 0L
    )

    data class VaultParams(
        val salt: String,
        val version: Int,
        val kdfAlgo: String,
        val kdfIterations: Int,
        val pepperProtected: Boolean,
        val failedAttempts: Int,
        val maxAttempts: Int,
        val attemptsRemaining: Int,
        val lockedUntil: Long,
        val retryAfterSec: Int,
        val permanentlyLocked: Boolean
    )

    data class UnlockPayload(
        val wrappedKey: String,
        val salt: String,
        val iv: String,
        val version: Int,
        val kdfAlgo: String = SyncPinCrypto.KDF_ALGO,
        val kdfIterations: Int = SyncPinCrypto.DEFAULT_KDF_ITERATIONS,
        val pepperProtected: Boolean = false
    )

    data class VaultMutationResult(
        val version: Int,
        val pepperProtected: Boolean
    )

    data class ResetVaultResult(
        val accountKeyReset: Boolean,
        val browserDataWiped: Boolean,
        val browserWipeError: String? = null
    )

    class PinApiException(
        val statusCode: Int,
        val errorCode: String,
        override val message: String,
        val attemptsRemaining: Int? = null,
        val lockedUntil: Long = 0L,
        val retryAfterSec: Int = 0,
        val permanentlyLocked: Boolean = false
    ) : RuntimeException(message)

    suspend fun getStatus(token: String): Result<VaultStatus> = suspendRunCatching {
        val json = call("$ACCOUNTS_KEY_BASE_URL/status", "GET", token, null)
        VaultStatus(
            exists = json.optBoolean("exists", false),
            version = json.optInt("version", 0),
            kdfAlgo = json.optString("kdfAlgo", SyncPinCrypto.KDF_ALGO),
            kdfIterations = SyncPinCrypto.normalizeIterations(
                json.optInt("kdfIterations", SyncPinCrypto.DEFAULT_KDF_ITERATIONS)
            ),
            pepperProtected = json.optBoolean("pepperProtected", false),
            failedAttempts = json.optInt("failedAttempts", 0),
            maxAttempts = json.optInt("maxAttempts", 10),
            attemptsRemaining = json.optInt("attemptsRemaining", 10),
            lockedUntil = parseLockedUntilMs(json, retryAfterSec = json.optInt("retryAfterSec", 0)),
            retryAfterSec = json.optInt("retryAfterSec", 0),
            permanentlyLocked = json.optBoolean("permanentlyLocked", false),
            updatedAt = parseEpochMillis(json, "updatedAt")
        )
    }

    suspend fun getParams(token: String): Result<VaultParams> = suspendRunCatching {
        val json = call("$ACCOUNTS_KEY_BASE_URL/params", "GET", token, null)
        val retryAfter = json.optInt("retryAfterSec", 0)
        VaultParams(
            salt = json.getString("salt"),
            version = json.optInt("version", 1),
            kdfAlgo = json.optString("kdfAlgo", SyncPinCrypto.KDF_ALGO),
            kdfIterations = SyncPinCrypto.normalizeIterations(
                json.optInt("kdfIterations", SyncPinCrypto.DEFAULT_KDF_ITERATIONS)
            ),
            pepperProtected = json.optBoolean("pepperProtected", false),
            failedAttempts = json.optInt("failedAttempts", 0),
            maxAttempts = json.optInt("maxAttempts", 10),
            attemptsRemaining = json.optInt("attemptsRemaining", 10),
            lockedUntil = parseLockedUntilMs(json, retryAfterSec = retryAfter),
            retryAfterSec = retryAfter,
            permanentlyLocked = json.optBoolean("permanentlyLocked", false)
        )
    }

    suspend fun createVault(
        token: String,
        envelope: SyncPinCrypto.WrappedKeyEnvelope
    ): Result<VaultMutationResult> = suspendRunCatching {
        val body = JSONObject()
            .put("wrappedKey", envelope.wrappedKey)
            .put("salt", envelope.salt)
            .put("iv", envelope.iv)
            .put("pinAuthHash", envelope.pinAuthHash)
            .put("kdfAlgo", envelope.kdfAlgo)
            .put("kdfIterations", envelope.kdfIterations)
            .toString()
        val json = call(ACCOUNTS_KEY_BASE_URL, "PUT", token, body)
        VaultMutationResult(
            version = json.optInt("version", 1),
            pepperProtected = json.optBoolean("pepperProtected", false)
        )
    }

    suspend fun unlockVault(
        token: String,
        pinAuthHash: String
    ): Result<UnlockPayload> = suspendRunCatching {
        val body = JSONObject().put("pinAuthHash", pinAuthHash).toString()
        val json = call("$ACCOUNTS_KEY_BASE_URL/unlock", "POST", token, body)
        UnlockPayload(
            wrappedKey = json.getString("wrappedKey"),
            salt = json.getString("salt"),
            iv = json.getString("iv"),
            version = json.optInt("version", 1),
            kdfAlgo = json.optString("kdfAlgo", SyncPinCrypto.KDF_ALGO),
            kdfIterations = SyncPinCrypto.normalizeIterations(
                json.optInt("kdfIterations", SyncPinCrypto.DEFAULT_KDF_ITERATIONS)
            ),
            pepperProtected = json.optBoolean("pepperProtected", false)
        )
    }

    suspend fun changePin(
        token: String,
        currentPinAuthHash: String,
        newEnvelope: SyncPinCrypto.WrappedKeyEnvelope
    ): Result<VaultMutationResult> = suspendRunCatching {
        val body = JSONObject()
            .put("currentPinAuthHash", currentPinAuthHash)
            .put("wrappedKey", newEnvelope.wrappedKey)
            .put("salt", newEnvelope.salt)
            .put("iv", newEnvelope.iv)
            .put("newPinAuthHash", newEnvelope.pinAuthHash)
            .put("kdfAlgo", newEnvelope.kdfAlgo)
            .put("kdfIterations", newEnvelope.kdfIterations)
            .toString()
        val json = call("$ACCOUNTS_KEY_BASE_URL/change", "POST", token, body)
        VaultMutationResult(
            version = json.optInt("version", 1),
            pepperProtected = json.optBoolean("pepperProtected", false)
        )
    }

    suspend fun resetVault(token: String, wipeRemoteVaultData: Boolean): Result<ResetVaultResult> = suspendRunCatching {
        val suffix = if (wipeRemoteVaultData) "?wipeVault=1" else ""
        val extraHeaders = if (wipeRemoteVaultData) {
            mapOf(WIPE_CONFIRM_HEADER to WIPE_CONFIRM_VALUE)
        } else {
            emptyMap()
        }
        call("$ACCOUNTS_KEY_BASE_URL$suffix", "DELETE", token, null, extraHeaders)
        if (!wipeRemoteVaultData) {
            return@suspendRunCatching ResetVaultResult(
                accountKeyReset = true,
                browserDataWiped = false
            )
        }
        val browserWipe = wipeBrowserCloudVault(token)
        ResetVaultResult(
            accountKeyReset = true,
            browserDataWiped = browserWipe.isSuccess,
            browserWipeError = browserWipe.exceptionOrNull()?.message
        )
    }

    /** Wipes only encrypted Browser credentials and autofill entries on `api.browser.bansify.com`. */
    suspend fun wipeBrowserCloudVault(token: String): Result<Unit> = suspendRunCatching {
        call(
            url = BROWSER_VAULT_URL,
            method = "DELETE",
            token = token,
            body = null,
            extraHeaders = mapOf(WIPE_CONFIRM_HEADER to WIPE_CONFIRM_VALUE)
        )
    }

    private suspend fun call(
        url: String,
        method: String,
        token: String,
        body: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", SyncApi.USER_AGENT)
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                if (body != null) {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val parsed = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
                if (code !in 200..299) {
                    val headerRetrySec = conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val bodyRetrySec = parsed.optInt("retryAfterSec", 0).coerceAtLeast(0)
                    val retryAfter = maxOf(headerRetrySec, bodyRetrySec)
                    throw PinApiException(
                        statusCode = code,
                        errorCode = parsed.optString("error", "http_$code"),
                        message = parsed.optString("message", "Sync PIN request failed (HTTP $code)."),
                        attemptsRemaining = if (parsed.has("attemptsRemaining") && !parsed.isNull("attemptsRemaining")) {
                            parsed.optInt("attemptsRemaining")
                        } else null,
                        lockedUntil = parseLockedUntilMs(parsed, retryAfterSec = retryAfter),
                        retryAfterSec = retryAfter,
                        permanentlyLocked = parsed.optBoolean("permanentlyLocked", false)
                    )
                }
                parsed
            } finally {
                conn.disconnect()
            }
        }

    internal fun parseLockedUntilMs(
        json: JSONObject,
        retryAfterSec: Int = 0,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        val parsed = parseEpochMillis(json, "lockedUntil")
        if (parsed > 0L) return parsed
        return if (retryAfterSec > 0) nowMs + retryAfterSec * 1000L else 0L
    }

    internal fun parseEpochMillis(json: JSONObject, key: String): Long {
        if (!json.has(key) || json.isNull(key)) return 0L
        val raw = json.opt(key) ?: return 0L
        return parseTimestampValue(raw)
    }

    internal fun parseTimestampValue(raw: Any): Long = when (raw) {
        is Number -> raw.toLong().coerceAtLeast(0L)
        is String -> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return 0L
            trimmed.toLongOrNull()?.let { return it.coerceAtLeast(0L) }
            parseIso8601ToMillis(trimmed)
        }
        else -> 0L
    }

    private fun parseIso8601ToMillis(value: String): Long {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(value)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }
}
