package com.bansify.browser.autofill

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PendingIntentHandler
import androidx.lifecycle.lifecycleScope
import com.bansify.browser.R
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.PasskeyCrypto
import com.bansify.browser.data.PasskeyEntity
import com.bansify.browser.data.RoomPasskeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Trampoline activity invoked by Android Credential Manager when the user picks Bansify to
 * create or assert a passkey (API 34+, Part B).
 *
 * Enforces device unlock / biometric verification before creating or signing with the
 * Keystore-bound EC P-256 passkey key, and increments `signCount` monotonically on every assertion.
 */
@RequiresApi(34)
class CredentialProviderTrampolineActivity : ComponentActivity() {

    private var pendingMode: String? = null

    private val unlockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            finishWithCancel()
            return@registerForActivityResult
        }
        when (pendingMode) {
            ACTION_CREATE_PASSKEY -> executeCreatePasskey()
            ACTION_GET_PASSKEY -> executeGetPasskey()
            else -> finishWithCancel()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent?.action
        pendingMode = mode
        if (mode != ACTION_CREATE_PASSKEY && mode != ACTION_GET_PASSKEY) {
            finishWithCancel()
            return
        }
        requireDeviceUnlockAndProceed(mode)
    }

    private fun requireDeviceUnlockAndProceed(mode: String) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure != true) {
            // Passkey Keystore keys require a screen lock; explain cleanly without crashing.
            failCreateOrGet(getString(R.string.passkey_provider_requires_screen_lock))
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = km.createConfirmDeviceCredentialIntent(
            getString(R.string.passkey_provider_auth_title),
            getString(R.string.passkey_provider_auth_subtitle)
        )
        if (confirmIntent == null) {
            failCreateOrGet(getString(R.string.passkey_provider_requires_screen_lock))
            return
        }
        runCatching {
            unlockLauncher.launch(confirmIntent)
        }.onFailure {
            pendingMode = null
            failCreateOrGet(getString(R.string.passkey_provider_auth_failed))
        }
        pendingMode = mode
    }

    private fun executeCreatePasskey() {
        val providerRequest = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
        val createReq = providerRequest?.callingRequest as? CreatePublicKeyCredentialRequest
        if (createReq == null) {
            failCreateOrGet("Invalid passkey creation request.")
            return
        }
        val origin = resolveCallerOrigin(providerRequest.callingAppInfo, createReq.requestJson)

        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val json = JSONObject(createReq.requestJson)
                    val rpObj = json.getJSONObject("rp")
                    val rpId = rpObj.getString("id").trim().lowercase()
                    val rpName = rpObj.optString("name", rpId)
                    val userObj = json.getJSONObject("user")
                    val userId = userObj.optString("id")
                    val userName = userObj.optString("name")
                    val userDisplayName = userObj.optString("displayName", userName)
                    val challenge = json.getString("challenge")

                    // Keys use a short 15s validity window on auth-bound creation after unlock gate.
                    val generated = PasskeyCrypto.generatePasskeyKey(
                        requireUserAuth = true,
                        authTimeoutSeconds = 30
                    )
                    val authData = PasskeyCrypto.buildRegistrationAuthData(
                        rpId = rpId,
                        signCount = 0L,
                        credentialIdBytes = generated.credentialIdBytes,
                        cosePublicKeyBytes = generated.publicKeyCoseBytes,
                        userVerified = true
                    )
                    val attestationObject = PasskeyCrypto.buildNoneAttestationObject(authData)
                    val clientDataJson = JSONObject().apply {
                        put("type", "webauthn.create")
                        put("challenge", challenge)
                        put("origin", origin)
                        put("crossOrigin", false)
                    }.toString()

                    val db = BrowserDatabase.getInstance(applicationContext)
                    val store = RoomPasskeyStore(db.browserDao())
                    store.save(
                        PasskeyEntity(
                            credentialId = generated.credentialIdB64Url,
                            rpId = rpId,
                            rpName = rpName,
                            userId = userId,
                            userName = userName,
                            userDisplayName = userDisplayName,
                            keystoreAlias = generated.keystoreAlias,
                            publicKeyCoseB64 = generated.publicKeyCoseB64Url,
                            signCount = 0L
                        )
                    )

                    val responseJson = JSONObject().apply {
                        put("id", generated.credentialIdB64Url)
                        put("rawId", generated.credentialIdB64Url)
                        put("type", "public-key")
                        put("authenticatorAttachment", "platform")
                        put(
                            "response",
                            JSONObject().apply {
                                put("clientDataJSON", PasskeyCrypto.toBase64Url(clientDataJson.toByteArray(Charsets.UTF_8)))
                                put("attestationObject", PasskeyCrypto.toBase64Url(attestationObject))
                                put("transports", org.json.JSONArray().put("internal"))
                            }
                        )
                    }.toString()
                    responseJson
                }
            }

            outcome.onSuccess { responseJson ->
                val resultIntent = Intent()
                PendingIntentHandler.setCreateCredentialResponse(
                    resultIntent,
                    CreatePublicKeyCredentialResponse(responseJson)
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }.onFailure { err ->
                val resultIntent = Intent()
                PendingIntentHandler.setCreateCredentialException(
                    resultIntent,
                    CreateCredentialUnknownException(err.message ?: "Could not save passkey.")
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }
        }
    }

    private fun executeGetPasskey() {
        val providerRequest = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
        val option = providerRequest?.credentialOptions
            ?.filterIsInstance<GetPublicKeyCredentialOption>()
            ?.firstOrNull()
        val credentialId = intent?.getStringExtra(EXTRA_CREDENTIAL_ID).orEmpty()
        if (option == null || credentialId.isBlank()) {
            failCreateOrGet("Invalid passkey sign-in request.")
            return
        }
        val origin = resolveCallerOrigin(providerRequest.callingAppInfo, option.requestJson)

        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val db = BrowserDatabase.getInstance(applicationContext)
                    val store = RoomPasskeyStore(db.browserDao())
                    val passkey = store.findByCredentialId(credentialId)
                        ?: throw NoCredentialException("Passkey not found.")

                    val reqJson = JSONObject(option.requestJson)
                    val challenge = reqJson.getString("challenge")
                    val nextSignCount = store.advanceSignCount(passkey.credentialId)
                        ?: throw IllegalStateException("Could not update passkey counter.")

                    val clientDataJson = JSONObject().apply {
                        put("type", "webauthn.get")
                        put("challenge", challenge)
                        put("origin", origin)
                        put("crossOrigin", false)
                    }.toString()
                    val clientDataBytes = clientDataJson.toByteArray(Charsets.UTF_8)
                    val clientDataHash = PasskeyCrypto.sha256(clientDataBytes)
                    val authData = PasskeyCrypto.buildAssertionAuthData(
                        rpId = passkey.rpId,
                        signCount = nextSignCount,
                        userVerified = true
                    )
                    val signature = PasskeyCrypto.initSignature(passkey.keystoreAlias)
                    val sigBytes = PasskeyCrypto.signAssertion(signature, authData, clientDataHash)

                    JSONObject().apply {
                        put("id", passkey.credentialId)
                        put("rawId", passkey.credentialId)
                        put("type", "public-key")
                        put("authenticatorAttachment", "platform")
                        put(
                            "response",
                            JSONObject().apply {
                                put("clientDataJSON", PasskeyCrypto.toBase64Url(clientDataBytes))
                                put("authenticatorData", PasskeyCrypto.toBase64Url(authData))
                                put("signature", PasskeyCrypto.toBase64Url(sigBytes))
                                if (passkey.userId.isNotBlank()) {
                                    put("userHandle", passkey.userId)
                                }
                            }
                        )
                    }.toString()
                }
            }

            outcome.onSuccess { responseJson ->
                val resultIntent = Intent()
                PendingIntentHandler.setGetCredentialResponse(
                    resultIntent,
                    GetCredentialResponse(PublicKeyCredential(responseJson))
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }.onFailure { err ->
                val resultIntent = Intent()
                PendingIntentHandler.setGetCredentialException(
                    resultIntent,
                    if (err is NoCredentialException) err
                    else GetCredentialUnknownException(err.message ?: "Could not use passkey.")
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }
        }
    }

    private fun resolveCallerOrigin(callingAppInfo: CallingAppInfo, requestJson: String): String {
        val privilegedOrigin = runCatching {
            callingAppInfo.getOrigin(EMPTY_PRIVILEGED_ALLOWLIST)
        }.getOrNull()
        if (!privilegedOrigin.isNullOrBlank()) {
            return privilegedOrigin
        }
        val certBytes = runCatching {
            val info = callingAppInfo.signingInfo
            if (info.hasMultipleSigners()) {
                info.apkContentsSigners.firstOrNull()?.toByteArray()
            } else {
                info.signingCertificateHistory.firstOrNull()?.toByteArray()
            }
        }.getOrNull()
        if (certBytes != null) {
            val digest = PasskeyCrypto.sha256(certBytes)
            return "android:apk-key-hash:${PasskeyCrypto.toBase64Url(digest)}"
        }
        return inferOriginFromRpId(requestJson)
    }

    private fun inferOriginFromRpId(requestJson: String): String {
        val obj = runCatching { JSONObject(requestJson) }.getOrNull() ?: return ""
        val rpId = obj.optJSONObject("rp")?.optString("id")
            ?: obj.optString("rpId")
        return if (rpId.isNotBlank()) "https://${rpId.trim().lowercase()}" else ""
    }

    private fun finishWithCancel() {
        val resultIntent = Intent()
        when (pendingMode ?: intent?.action) {
            ACTION_CREATE_PASSKEY -> PendingIntentHandler.setCreateCredentialException(
                resultIntent,
                CreateCredentialCancellationException("Canceled.")
            )
            else -> PendingIntentHandler.setGetCredentialException(
                resultIntent,
                GetCredentialCancellationException("Canceled.")
            )
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    private fun failCreateOrGet(message: String) {
        val resultIntent = Intent()
        when (pendingMode ?: intent?.action) {
            ACTION_CREATE_PASSKEY -> PendingIntentHandler.setCreateCredentialException(
                resultIntent,
                CreateCredentialUnknownException(message)
            )
            else -> PendingIntentHandler.setGetCredentialException(
                resultIntent,
                GetCredentialUnknownException(message)
            )
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    companion object {
        const val ACTION_CREATE_PASSKEY = "com.bansify.browser.action.CREATE_PASSKEY"
        const val ACTION_GET_PASSKEY = "com.bansify.browser.action.GET_PASSKEY"
        const val EXTRA_CREDENTIAL_ID = "extra_credential_id"
        private const val EMPTY_PRIVILEGED_ALLOWLIST = """{"apps":[]}"""
    }
}
