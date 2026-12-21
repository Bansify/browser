package com.bansify.browser.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.widget.RemoteViews
import com.bansify.browser.R
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.BrowserProfileStore
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasswordCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * System-wide Android AutofillService (Part C4).
 *
 * Works independently of whether Bansify is set as the default browser.
 * Plaintext passwords are **never** placed into unauthenticated `FillResponse` datasets;
 * selecting a suggestion launches [AutofillAuthActivity] behind device unlock / biometric auth.
 */
class BansifyAutofillService : AutofillService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }
        val parsed = parseStructure(structure)
        if (parsed.passwordId == null && parsed.usernameId == null) {
            callback.onSuccess(null)
            return
        }

        val callerPackage = structure.activityComponent?.packageName?.takeIf {
            it.isNotBlank() && it != packageName
        }
        val saveOrigin = CredentialOriginMatcher.storageOriginForSave(parsed.webDomain, callerPackage)
        if (parsed.webDomain.isNullOrBlank() && callerPackage.isNullOrBlank()) {
            callback.onSuccess(null)
            return
        }

        val job = scope.launch {
            val profileId = BrowserProfileStore.getActiveProfileId(applicationContext)
            val blockedOrigins = CredentialOriginMatcher.readNeverSaveOrigins(applicationContext)
            val allowSave = saveOrigin.isNotBlank() &&
                !CredentialOriginMatcher.isBlockedOrigin(saveOrigin, blockedOrigins)

            val db = BrowserDatabase.getInstance(applicationContext)
            val dao = db.browserDao()
            val allCreds = dao.getAllCredentialsSnapshot(profileId)
            val scoredMatches = allCreds
                .mapNotNull { cred ->
                    val score = CredentialOriginMatcher.matchScore(
                        savedOrigin = cred.origin,
                        webDomain = parsed.webDomain,
                        packageName = callerPackage
                    )
                    if (score > 0) cred to score else null
                }
                .sortedWith(
                    compareByDescending<Pair<CredentialEntity, Int>> { it.second }
                        .thenByDescending { it.first.createdAt }
                )
                .map { it.first }
                .distinctBy { it.id }
                .take(5)

            if (scoredMatches.isEmpty()) {
                val saveInfo = if (allowSave) buildSaveInfo(parsed) else null
                if (saveInfo != null) {
                    callback.onSuccess(FillResponse.Builder().setSaveInfo(saveInfo).build())
                } else {
                    callback.onSuccess(null)
                }
                return@launch
            }

            val responseBuilder = FillResponse.Builder()
            for ((index, cred) in scoredMatches.withIndex()) {
                val subtitle = CredentialOriginMatcher.displayHost(cred.origin)
                val label = cred.username.ifBlank { subtitle }
                val presentation = buildPresentation(label, subtitle)

                val authIntent = Intent(this@BansifyAutofillService, AutofillAuthActivity::class.java).apply {
                    putExtra(AutofillAuthActivity.EXTRA_CREDENTIAL_ID, cred.id)
                    putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, parsed.usernameId)
                    putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, parsed.passwordId)
                    putExtra(AutofillAuthActivity.EXTRA_ORIGIN, cred.origin)
                }
                val pi = PendingIntent.getActivity(
                    this@BansifyAutofillService,
                    REQ_AUTOFILL_BASE + index,
                    authIntent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )

                val dsBuilder = Dataset.Builder(presentation)
                parsed.usernameId?.let { dsBuilder.setValue(it, null) }
                parsed.passwordId?.let { dsBuilder.setValue(it, null) }
                dsBuilder.setAuthentication(pi.intentSender)
                responseBuilder.addDataset(dsBuilder.build())
            }

            if (allowSave) {
                buildSaveInfo(parsed)?.let { responseBuilder.setSaveInfo(it) }
            }
            callback.onSuccess(responseBuilder.build())
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess()
            return
        }
        val parsed = parseStructure(structure)
        val password = parsed.passwordValue
        if (password.isNullOrBlank()) {
            callback.onSuccess()
            return
        }
        val callerPackage = structure.activityComponent?.packageName?.takeIf {
            it.isNotBlank() && it != packageName
        }
        val origin = CredentialOriginMatcher.storageOriginForSave(parsed.webDomain, callerPackage)
        if (origin.isBlank()) {
            callback.onSuccess()
            return
        }
        val blockedOrigins = CredentialOriginMatcher.readNeverSaveOrigins(applicationContext)
        if (CredentialOriginMatcher.isBlockedOrigin(origin, blockedOrigins)) {
            callback.onSuccess()
            return
        }
        val username = parsed.usernameValue.orEmpty().trim()
        val profileId = BrowserProfileStore.getActiveProfileId(applicationContext)

        scope.launch {
            runCatching {
                val encrypted = PasswordCrypto.encrypt(password)
                val dao = BrowserDatabase.getInstance(applicationContext).browserDao()
                val existing = dao.getCredentialByOriginAndUsername(origin, username, profileId)
                if (existing != null) {
                    dao.updateCredential(
                        existing.copy(
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    dao.insertCredential(
                        CredentialEntity(
                            origin = origin,
                            username = username,
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64,
                            profileId = profileId
                        )
                    )
                }
            }
            callback.onSuccess()
        }
    }

    private fun buildSaveInfo(parsed: ParsedForm): SaveInfo? {
        val pwId = parsed.passwordId ?: return null
        val required = if (parsed.usernameId != null) {
            arrayOf(parsed.usernameId, pwId)
        } else {
            arrayOf(pwId)
        }
        return SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_PASSWORD, required).build()
    }

    private fun buildPresentation(title: String, subtitle: String): RemoteViews {
        return RemoteViews(packageName, android.R.layout.simple_list_item_2).apply {
            setTextViewText(android.R.id.text1, title)
            setTextViewText(android.R.id.text2, "${getString(R.string.app_name)} · $subtitle")
        }
    }

    internal data class ParsedForm(
        val webDomain: String? = null,
        val usernameId: AutofillId? = null,
        val passwordId: AutofillId? = null,
        val usernameValue: String? = null,
        val passwordValue: String? = null
    )

    private fun parseStructure(structure: AssistStructure): ParsedForm {
        var domain: String? = null
        var userId: AutofillId? = null
        var passId: AutofillId? = null
        var userVal: String? = null
        var passVal: String? = null

        fun walk(node: AssistStructure.ViewNode) {
            if (domain.isNullOrBlank()) {
                val nodeDomain = node.webDomain?.trim()?.takeIf { it.isNotBlank() }
                if (nodeDomain != null) {
                    domain = nodeDomain
                }
            }

            val id = node.autofillId
            val hints = node.autofillHints?.map { it.lowercase() }.orEmpty()
            val hintText = node.hint?.lowercase().orEmpty()
            val idEntry = node.idEntry?.lowercase().orEmpty()
            val inputType = node.inputType
            val textVal = node.autofillValue?.let { if (it.isText) it.textValue?.toString() else null }

            val isPasswordType = (inputType and InputType.TYPE_MASK_VARIATION).let { variation ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            }
            val isPassword = isPasswordType ||
                hints.any { it.contains(View.AUTOFILL_HINT_PASSWORD.lowercase()) } ||
                hintText.contains("password") ||
                idEntry.contains("password")

            val isUsername = !isPassword && (
                hints.any {
                    it.contains(View.AUTOFILL_HINT_USERNAME.lowercase()) ||
                        it.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS.lowercase())
                } ||
                    (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                    hintText.contains("email") ||
                    hintText.contains("user") ||
                    idEntry.contains("email") ||
                    idEntry.contains("user") ||
                    idEntry.contains("login")
                )

            if (id != null && isPassword && passId == null) {
                passId = id
                passVal = textVal
            } else if (id != null && isUsername && userId == null) {
                userId = id
                userVal = textVal
            }

            for (i in 0 until node.childCount) {
                walk(node.getChildAt(i))
            }
        }

        for (i in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(i).rootViewNode)
        }
        return ParsedForm(domain, userId, passId, userVal, passVal)
    }

    companion object {
        private const val REQ_AUTOFILL_BASE = 51000
    }
}
