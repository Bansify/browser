package com.bansify.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.bansify.browser.data.RealBansifyAccountProvider
import com.bansify.browser.data.SyncPinCrypto
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.SoundEvent
import com.bansify.browser.sync.SyncKeyApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state for the Signal/WhatsApp-style 6-digit Sync PIN vault. */
data class SyncPinUiState(
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val vaultExistsOnServer: Boolean = false,
    val isUnlockedLocally: Boolean = false,
    val statusChecked: Boolean = false,
    val failedAttempts: Int = 0,
    val maxAttempts: Int = 10,
    val attemptsRemaining: Int = 10,
    val lockedUntil: Long = 0L,
    val permanentlyLocked: Boolean = false,
    val pepperProtected: Boolean = false,
    val errorMessage: String? = null
)

fun BrowserViewModel.clearSyncPinError() {
    _syncPinUiState.value = _syncPinUiState.value.copy(errorMessage = null)
}

fun BrowserViewModel.refreshSyncPinStatus() {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return
    if (!accountState.value.isSignedIn) {
        _syncPinUiState.value = SyncPinUiState()
        return
    }
    viewModelScope.launch {
        _syncPinUiState.value = _syncPinUiState.value.copy(isLoading = true, errorMessage = null)
        val hasLocalKey = !provider.getSyncMasterKey().isNullOrBlank()
        val tokenRes = provider.resolveAccessToken()
        if (tokenRes !is RealBansifyAccountProvider.TokenResult.Success) {
            _syncPinUiState.value = _syncPinUiState.value.copy(
                isLoading = false,
                isUnlockedLocally = hasLocalKey
            )
            return@launch
        }
        SyncKeyApi.getStatus(tokenRes.accessToken)
            .onSuccess { status ->
                if (!status.exists && hasLocalKey) {
                    runCatching { provider.setSyncMasterKey(null) }
                }
                _syncPinUiState.value = SyncPinUiState(
                    isLoading = false,
                    vaultExistsOnServer = status.exists,
                    isUnlockedLocally = hasLocalKey && status.exists,
                    statusChecked = true,
                    failedAttempts = status.failedAttempts,
                    maxAttempts = status.maxAttempts,
                    attemptsRemaining = status.attemptsRemaining,
                    lockedUntil = status.lockedUntil,
                    permanentlyLocked = status.permanentlyLocked,
                    pepperProtected = status.pepperProtected
                )
            }
            .onFailure {
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isLoading = false,
                    isUnlockedLocally = hasLocalKey
                )
            }
    }
}

fun BrowserViewModel.setupSyncPin(pin: String, onDone: (Boolean) -> Unit = {}) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return onDone(false)
    val accountId = accountState.value.userId.ifBlank { accountState.value.email }
    if (!SyncPinCrypto.isValidPinFormat(pin)) {
        _syncPinUiState.value = _syncPinUiState.value.copy(errorMessage = "Enter a 6-digit numeric PIN.")
        return onDone(false)
    }
    viewModelScope.launch {
        _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = true, errorMessage = null)
        val tokenRes = provider.resolveAccessToken()
        if (tokenRes !is RealBansifyAccountProvider.TokenResult.Success) {
            _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = false, errorMessage = "Please sign in again.")
            return@launch onDone(false)
        }
        val masterKey = SyncPinCrypto.generateMasterKey()
        val envelope = withContext(Dispatchers.Default) {
            SyncPinCrypto.wrapMasterKey(masterKey, accountId, pin)
        }
        SyncKeyApi.createVault(tokenRes.accessToken, envelope)
            .onSuccess { created ->
                provider.setSyncMasterKey(masterKey)
                runCatching { syncEngine.onPassphraseChanged(accountId, activeProfile.value.id) }
                _syncPinUiState.value = SyncPinUiState(
                    vaultExistsOnServer = true,
                    isUnlockedLocally = true,
                    statusChecked = true,
                    pepperProtected = created.pepperProtected
                )
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                showSnackbar("Sync PIN created — end-to-end encryption is active")
                scheduleAutoSync(debounceMs = 600L, force = true)
                onDone(true)
            }
            .onFailure { err ->
                val pinErr = err as? SyncKeyApi.PinApiException
                if (pinErr?.statusCode == 409) {
                    _syncPinUiState.value = _syncPinUiState.value.copy(
                        isBusy = false,
                        vaultExistsOnServer = true,
                        statusChecked = true,
                        errorMessage = "A Sync PIN already exists on your account. Enter it to unlock."
                    )
                    refreshSyncPinStatus()
                } else {
                    _syncPinUiState.value = _syncPinUiState.value.copy(
                        isBusy = false,
                        errorMessage = pinErr?.message ?: "Could not create Sync PIN. Please try again."
                    )
                }
                BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                onDone(false)
            }
    }
}

fun BrowserViewModel.unlockSyncPin(pin: String, onDone: (Boolean) -> Unit = {}) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return onDone(false)
    val accountId = accountState.value.userId.ifBlank { accountState.value.email }
    if (!SyncPinCrypto.isValidPinFormat(pin)) {
        _syncPinUiState.value = _syncPinUiState.value.copy(errorMessage = "Enter your 6-digit Sync PIN.")
        return onDone(false)
    }
    viewModelScope.launch {
        _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = true, errorMessage = null)
        val tokenRes = provider.resolveAccessToken()
        if (tokenRes !is RealBansifyAccountProvider.TokenResult.Success) {
            _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = false, errorMessage = "Please sign in again.")
            return@launch onDone(false)
        }
        val paramsRes = SyncKeyApi.getParams(tokenRes.accessToken)
        val params = paramsRes.getOrNull()
        if (params == null) {
            val err = paramsRes.exceptionOrNull() as? SyncKeyApi.PinApiException
            if (err?.statusCode == 404) {
                runCatching { provider.setSyncMasterKey(null) }
                _syncPinUiState.value = SyncPinUiState(
                    vaultExistsOnServer = false,
                    isUnlockedLocally = false,
                    statusChecked = true,
                    errorMessage = "No Sync PIN found. Create a new 6-digit Sync PIN."
                )
            } else if (err?.statusCode == 423 || err?.statusCode == 429) {
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isBusy = false,
                    attemptsRemaining = err.attemptsRemaining ?: _syncPinUiState.value.attemptsRemaining,
                    lockedUntil = err.lockedUntil,
                    permanentlyLocked = err.permanentlyLocked,
                    errorMessage = err.message
                )
            } else {
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isBusy = false,
                    errorMessage = err?.message ?: "Could not reach sync server."
                )
            }
            return@launch onDone(false)
        }
        if (params.permanentlyLocked) {
            _syncPinUiState.value = _syncPinUiState.value.copy(
                isBusy = false,
                permanentlyLocked = true,
                attemptsRemaining = 0,
                errorMessage = "Sync PIN locked after too many wrong attempts. Reset vault to create a new PIN."
            )
            return@launch onDone(false)
        }
        val keyPair = withContext(Dispatchers.Default) {
            SyncPinCrypto.derivePinKeyPair(accountId, pin, params.salt, params.kdfIterations)
        }
        SyncKeyApi.unlockVault(tokenRes.accessToken, keyPair.pinAuthHash)
            .onSuccess { unlocked ->
                val masterKey = withContext(Dispatchers.Default) {
                    SyncPinCrypto.unwrapMasterKey(
                        wrappedKeyBase64 = unlocked.wrappedKey,
                        saltBase64 = unlocked.salt,
                        ivBase64 = unlocked.iv,
                        accountId = accountId,
                        pin = pin,
                        kdfIterations = unlocked.kdfIterations
                    )
                }
                if (masterKey.isNullOrBlank()) {
                    _syncPinUiState.value = _syncPinUiState.value.copy(
                        isBusy = false,
                        errorMessage = "Could not decrypt your Sync key on this device."
                    )
                    BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                    onDone(false)
                    return@onSuccess
                }
                provider.setSyncMasterKey(masterKey)
                _syncPinUiState.value = SyncPinUiState(
                    vaultExistsOnServer = true,
                    isUnlockedLocally = true,
                    statusChecked = true,
                    pepperProtected = unlocked.pepperProtected
                )
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                showSnackbar("Passwords & autofills unlocked")
                scheduleAutoSync(debounceMs = 400L, force = true)
                onDone(true)
            }
            .onFailure { err ->
                val pinErr = err as? SyncKeyApi.PinApiException
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isBusy = false,
                    attemptsRemaining = pinErr?.attemptsRemaining ?: _syncPinUiState.value.attemptsRemaining,
                    lockedUntil = pinErr?.lockedUntil ?: 0L,
                    permanentlyLocked = pinErr?.permanentlyLocked ?: false,
                    errorMessage = pinErr?.message ?: "Incorrect Sync PIN."
                )
                BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                onDone(false)
            }
    }
}

fun BrowserViewModel.changeSyncPin(currentPin: String, newPin: String, onDone: (Boolean) -> Unit = {}) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return onDone(false)
    val accountId = accountState.value.userId.ifBlank { accountState.value.email }
    if (!SyncPinCrypto.isValidPinFormat(currentPin) || !SyncPinCrypto.isValidPinFormat(newPin)) {
        _syncPinUiState.value = _syncPinUiState.value.copy(errorMessage = "Both PINs must be 6 digits.")
        return onDone(false)
    }
    viewModelScope.launch {
        _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = true, errorMessage = null)
        val tokenRes = provider.resolveAccessToken()
        if (tokenRes !is RealBansifyAccountProvider.TokenResult.Success) {
            _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = false, errorMessage = "Please sign in again.")
            return@launch onDone(false)
        }
        val params = SyncKeyApi.getParams(tokenRes.accessToken).getOrNull()
        val masterKey = provider.getSyncMasterKey()
        if (params == null || masterKey.isNullOrBlank()) {
            _syncPinUiState.value = _syncPinUiState.value.copy(
                isBusy = false,
                errorMessage = "Unlock your Sync PIN first before changing it."
            )
            return@launch onDone(false)
        }
        val (currentPair, newEnvelope) = withContext(Dispatchers.Default) {
            SyncPinCrypto.derivePinKeyPair(accountId, currentPin, params.salt, params.kdfIterations) to
                SyncPinCrypto.wrapMasterKey(masterKey, accountId, newPin)
        }
        SyncKeyApi.changePin(tokenRes.accessToken, currentPair.pinAuthHash, newEnvelope)
            .onSuccess { changed ->
                _syncPinUiState.value = SyncPinUiState(
                    vaultExistsOnServer = true,
                    isUnlockedLocally = true,
                    statusChecked = true,
                    pepperProtected = changed.pepperProtected
                )
                BansifyFeedback.event(SoundEvent.SIGN_IN_OK)
                showSnackbar("Sync PIN updated — no passwords needed re-encryption")
                onDone(true)
            }
            .onFailure { err ->
                val pinErr = err as? SyncKeyApi.PinApiException
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isBusy = false,
                    attemptsRemaining = pinErr?.attemptsRemaining ?: _syncPinUiState.value.attemptsRemaining,
                    lockedUntil = pinErr?.lockedUntil ?: 0L,
                    permanentlyLocked = pinErr?.permanentlyLocked ?: false,
                    errorMessage = pinErr?.message ?: "Could not change Sync PIN."
                )
                BansifyFeedback.event(SoundEvent.SIGN_IN_FAIL)
                onDone(false)
            }
    }
}

fun BrowserViewModel.resetSyncPinVault(onDone: (Boolean) -> Unit = {}) {
    val provider = accountProvider as? RealBansifyAccountProvider ?: return onDone(false)
    viewModelScope.launch {
        _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = true, errorMessage = null)
        val tokenRes = provider.resolveAccessToken()
        if (tokenRes !is RealBansifyAccountProvider.TokenResult.Success) {
            _syncPinUiState.value = _syncPinUiState.value.copy(isBusy = false, errorMessage = "Please sign in again.")
            return@launch onDone(false)
        }
        SyncKeyApi.resetVault(tokenRes.accessToken, wipeRemoteVaultData = true)
            .onSuccess { result ->
                provider.setSyncMasterKey(null)
                val wipeWarning = if (!result.browserDataWiped) {
                    "Sync PIN was reset on your account, but old encrypted browser passwords could not be cleared yet."
                } else {
                    null
                }
                _syncPinUiState.value = SyncPinUiState(
                    vaultExistsOnServer = false,
                    isUnlockedLocally = false,
                    statusChecked = true,
                    errorMessage = wipeWarning
                )
                if (result.browserDataWiped) {
                    showSnackbar("Sync PIN & encrypted cloud vault reset. Set a new Sync PIN anytime.")
                } else {
                    showSnackbar("Sync PIN reset on account — retry clearing cloud passwords if needed.")
                }
                onDone(true)
            }
            .onFailure { err ->
                _syncPinUiState.value = _syncPinUiState.value.copy(
                    isBusy = false,
                    errorMessage = err.message ?: "Could not reset sync vault."
                )
                onDone(false)
            }
    }
}
