package com.bansify.browser.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import com.bansify.browser.R
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.RoomPasskeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Android 14+ (API 34+) CredentialProviderService exposing Bansify's Keystore-backed passkeys
 * across the device (Part B). Gracefully unavailable below API 34.
 */
@RequiresApi(34)
class BansifyCredentialProviderService : CredentialProviderService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>
    ) {
        if (request !is BeginCreatePublicKeyCredentialRequest) {
            callback.onError(CreateCredentialUnsupportedException("Only passkeys are supported."))
            return
        }
        val reqJson = runCatching { JSONObject(request.requestJson) }.getOrNull()
        val userObj = reqJson?.optJSONObject("user")
        val accountLabel = userObj?.optString("name")?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)

        val intent = Intent(this, CredentialProviderTrampolineActivity::class.java).apply {
            action = CredentialProviderTrampolineActivity.ACTION_CREATE_PASSKEY
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQ_CREATE_PASSKEY,
            intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val entry = CreateEntry(
            accountName = accountLabel,
            pendingIntent = pendingIntent,
            description = getString(R.string.passkey_provider_create_subtitle)
        )
        callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(entry)))
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        val pkOptions = request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>()
        if (pkOptions.isEmpty()) {
            callback.onError(GetCredentialUnsupportedException("Only passkeys are supported."))
            return
        }

        val job = scope.launch {
            val db = BrowserDatabase.getInstance(applicationContext)
            val store = RoomPasskeyStore(db.browserDao())
            val entries = mutableListOf<PublicKeyCredentialEntry>()

            for ((optIdx, option) in pkOptions.withIndex()) {
                val json = runCatching { JSONObject(option.requestJson) }.getOrNull() ?: continue
                val rpId = json.optString("rpId").trim().lowercase()
                if (rpId.isBlank()) continue
                val allowList = json.optJSONArray("allowCredentials")?.let { arr ->
                    buildSet {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.orEmpty()

                val matches = store.findByRpId(rpId).filter { entity ->
                    allowList.isEmpty() || allowList.contains(entity.credentialId)
                }

                for ((credIdx, passkey) in matches.withIndex()) {
                    val intent = Intent(this@BansifyCredentialProviderService, CredentialProviderTrampolineActivity::class.java).apply {
                        action = CredentialProviderTrampolineActivity.ACTION_GET_PASSKEY
                        putExtra(CredentialProviderTrampolineActivity.EXTRA_CREDENTIAL_ID, passkey.credentialId)
                    }
                    val pi = PendingIntent.getActivity(
                        this@BansifyCredentialProviderService,
                        REQ_GET_PASSKEY_BASE + optIdx * 100 + credIdx,
                        intent,
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    entries.add(
                        PublicKeyCredentialEntry(
                            context = this@BansifyCredentialProviderService,
                            username = passkey.userName.ifBlank { rpId },
                            pendingIntent = pi,
                            beginGetPublicKeyCredentialOption = option,
                            displayName = passkey.userDisplayName.ifBlank { passkey.rpName.ifBlank { rpId } }
                        )
                    )
                }
            }

            if (entries.isEmpty()) {
                callback.onError(NoCredentialException("No saved passkey found for this site."))
            } else {
                callback.onResult(BeginGetCredentialResponse(credentialEntries = entries))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        callback.onResult(null)
    }

    companion object {
        private const val REQ_CREATE_PASSKEY = 41001
        private const val REQ_GET_PASSKEY_BASE = 42000
    }
}
