package com.bansify.browser.viewmodel

import com.bansify.browser.data.AppLockTimeout
import com.bansify.browser.data.PinVerifyResult
import com.bansify.browser.data.StartupProfileMode

// --- Local Browser App Lock & Profile Startup Settings ---

fun BrowserViewModel.setAppLockSettingsSheetVisible(visible: Boolean) {
    _showAppLockSettingsSheet.value = visible
}

fun BrowserViewModel.onAppBackgrounded() {
    appLockStore.markBackgrounded()
}

fun BrowserViewModel.onAppResumedForLock() {
    appLockStore.evaluateLockOnResume()
}

fun BrowserViewModel.lockBrowserNow() {
    appLockStore.lockNow()
}

fun BrowserViewModel.verifyAppLockPin(pin: String, unlockSessionOnSuccess: Boolean = true): PinVerifyResult {
    return appLockStore.verifyPin(pin, unlockSessionOnSuccess = unlockSessionOnSuccess)
}

fun BrowserViewModel.unlockAppLockViaDeviceCredential() {
    appLockStore.markUnlockedByDeviceCredential()
}

fun BrowserViewModel.setupAppLockPin(
    pin: String,
    pinLength: Int = pin.length,
    applyToAllProfiles: Boolean = true,
    biometricEnabled: Boolean = true,
    timeout: AppLockTimeout = appLockState.value.timeout
): Boolean {
    val ok = appLockStore.enableWithNewPin(
        pin = pin,
        pinLength = pinLength,
        applyToAllProfiles = applyToAllProfiles,
        biometricEnabled = biometricEnabled,
        timeout = timeout
    )
    if (ok) {
        showSnackbar(if (applyToAllProfiles) "App lock enabled for all profiles" else "App lock enabled")
    }
    return ok
}

fun BrowserViewModel.changeAppLockPin(currentPin: String, newPin: String, newPinLength: Int): PinVerifyResult {
    val result = appLockStore.changePin(currentPin, newPin, newPinLength)
    if (result is PinVerifyResult.Success) {
        showSnackbar("App lock PIN updated")
    }
    return result
}

fun BrowserViewModel.disableAppLock() {
    appLockStore.disableLock()
    showSnackbar("App lock turned off")
}

fun BrowserViewModel.setAppLockApplyToAllProfiles(applyToAll: Boolean) {
    val ids = profiles.value.map { it.id }
    appLockStore.setApplyToAllProfiles(applyToAll, ids)
    showSnackbar(
        if (applyToAll) "App lock now applies to all profiles"
        else "Choose which profiles stay locked"
    )
}

fun BrowserViewModel.setProfileAppLockEnabled(profileId: String, locked: Boolean) {
    val profileName = profiles.value.firstOrNull { it.id == profileId }?.name ?: "Profile"
    appLockStore.setProfileLocked(profileId, locked)
    showSnackbar(if (locked) "App lock enabled for $profileName" else "App lock turned off for $profileName")
}

fun BrowserViewModel.setAppLockBiometricEnabled(enabled: Boolean) {
    appLockStore.setBiometricEnabled(enabled)
}

fun BrowserViewModel.setAppLockTimeout(timeout: AppLockTimeout) {
    appLockStore.setTimeout(timeout)
}

fun BrowserViewModel.setDefaultBrowserProfile(profileId: String) {
    val updated = profileStore.setDefaultProfile(profileId) ?: return
    showSnackbar("${updated.name} is now your Main profile")
}

fun BrowserViewModel.setStartupProfileMode(mode: StartupProfileMode) {
    profileStore.setStartupProfileMode(mode)
    showSnackbar(
        when (mode) {
            StartupProfileMode.LAST_OPENED -> "Reopens last used profile"
            StartupProfileMode.DEFAULT_MAIN -> "Always opens Main profile on restart"
        }
    )
}
