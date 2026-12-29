package com.bansify.browser.ui.components

import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.bansify.browser.R
import com.bansify.browser.data.AppLockStore
import com.bansify.browser.data.PinVerifyResult
import kotlinx.coroutines.delay

enum class AppLockDialogMode {
    NONE,
    SETUP,
    CHANGE,
    VERIFY
}

@Composable
private fun SecureAppLockDialogWindow() {
    val view = LocalView.current
    LaunchedEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

@Composable
fun AppLockSetupOrChangeDialog(
    mode: AppLockDialogMode,
    currentPinLength: Int,
    lockedUntilMs: Long,
    verifyTitle: String = stringResource(R.string.app_lock_verify_title),
    verifyMessage: String = stringResource(R.string.app_lock_verify_subtitle),
    onDismiss: () -> Unit,
    onSetupConfirm: (pin: String, pinLength: Int) -> Boolean,
    onChangeConfirm: (currentPin: String, newPin: String, newPinLength: Int) -> PinVerifyResult,
    onVerifyConfirm: (pin: String) -> PinVerifyResult
) {
    if (mode == AppLockDialogMode.NONE) return
    SecureAppLockDialogWindow()

    var selectedLength by remember(mode, currentPinLength) {
        mutableIntStateOf(if (mode == AppLockDialogMode.SETUP) 4 else currentPinLength)
    }
    var currentPin by remember(mode) { mutableStateOf("") }
    var newPin by remember(mode, selectedLength) { mutableStateOf("") }
    var confirmPin by remember(mode, selectedLength) { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorText by remember(mode) { mutableStateOf<String?>(null) }

    var cooldownSec by remember(lockedUntilMs) {
        mutableLongStateOf(((lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(lockedUntilMs) {
        while (lockedUntilMs > System.currentTimeMillis()) {
            cooldownSec = ((lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
        cooldownSec = 0L
    }

    val titleText = when (mode) {
        AppLockDialogMode.SETUP -> stringResource(R.string.app_lock_setup_title)
        AppLockDialogMode.CHANGE -> stringResource(R.string.app_lock_change_pin)
        AppLockDialogMode.VERIFY -> verifyTitle
        AppLockDialogMode.NONE -> ""
    }

    val visual = if (showPin) VisualTransformation.None else PasswordVisualTransformation()
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(text = titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mode == AppLockDialogMode.VERIFY) {
                    Text(
                        text = verifyMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (mode == AppLockDialogMode.CHANGE || mode == AppLockDialogMode.VERIFY) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { raw ->
                            currentPin = raw.filter { it in '0'..'9' }.take(currentPinLength)
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.app_lock_current_pin_label, currentPinLength)) },
                        singleLine = true,
                        visualTransformation = visual,
                        keyboardOptions = keyboard,
                        trailingIcon = {
                            IconButton(onClick = { showPin = !showPin }) {
                                Icon(
                                    imageVector = if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPin) "Hide PIN" else "Show PIN"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_current_pin_input")
                    )
                }

                if (mode == AppLockDialogMode.SETUP || mode == AppLockDialogMode.CHANGE) {
                    Text(
                        text = stringResource(R.string.app_lock_pin_length_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 6).forEach { length ->
                            FilterChip(
                                selected = selectedLength == length,
                                onClick = {
                                    selectedLength = length
                                    newPin = ""
                                    confirmPin = ""
                                    errorText = null
                                },
                                label = { Text("$length digits") },
                                modifier = Modifier.testTag("app_lock_length_${length}_chip")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { raw ->
                            newPin = raw.filter { it in '0'..'9' }.take(selectedLength)
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.app_lock_new_pin_label, selectedLength)) },
                        singleLine = true,
                        visualTransformation = visual,
                        keyboardOptions = keyboard,
                        trailingIcon = if (mode == AppLockDialogMode.SETUP) {
                            {
                                IconButton(onClick = { showPin = !showPin }) {
                                    Icon(
                                        imageVector = if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showPin) "Hide PIN" else "Show PIN"
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_new_pin_input")
                    )

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { raw ->
                            confirmPin = raw.filter { it in '0'..'9' }.take(selectedLength)
                            errorText = null
                        },
                        label = { Text(stringResource(R.string.app_lock_confirm_pin_label)) },
                        singleLine = true,
                        visualTransformation = visual,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_confirm_pin_input")
                    )
                }

                val displayError = when {
                    cooldownSec > 0L -> stringResource(R.string.app_lock_cooldown_message, formatLockCooldown(cooldownSec))
                    else -> errorText
                }
                if (!displayError.isNullOrBlank()) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            val actionEnabled = cooldownSec == 0L && when (mode) {
                AppLockDialogMode.SETUP -> AppLockStore.isValidPin(newPin, selectedLength) && confirmPin.length == selectedLength
                AppLockDialogMode.CHANGE -> currentPin.length == currentPinLength &&
                    AppLockStore.isValidPin(newPin, selectedLength) &&
                    confirmPin.length == selectedLength
                AppLockDialogMode.VERIFY -> currentPin.length == currentPinLength
                AppLockDialogMode.NONE -> false
            }
            Button(
                enabled = actionEnabled,
                onClick = {
                    when (mode) {
                        AppLockDialogMode.SETUP -> {
                            if (newPin != confirmPin) {
                                errorText = "PINs do not match"
                            } else if (onSetupConfirm(newPin, selectedLength)) {
                                onDismiss()
                            } else {
                                errorText = "Enter a valid $selectedLength-digit PIN"
                            }
                        }
                        AppLockDialogMode.CHANGE -> {
                            if (newPin != confirmPin) {
                                errorText = "New PINs do not match"
                            } else {
                                when (val res = onChangeConfirm(currentPin, newPin, selectedLength)) {
                                    PinVerifyResult.Success -> onDismiss()
                                    is PinVerifyResult.Cooldown -> {
                                        val secs = ((res.lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
                                        errorText = "Too many wrong attempts. Try again in ${formatLockCooldown(secs)}."
                                    }
                                    is PinVerifyResult.WrongPin -> errorText = "Current PIN is incorrect"
                                    PinVerifyResult.NotConfigured -> onDismiss()
                                }
                            }
                        }
                        AppLockDialogMode.VERIFY -> {
                            when (val res = onVerifyConfirm(currentPin)) {
                                PinVerifyResult.Success -> onDismiss()
                                is PinVerifyResult.Cooldown -> {
                                    val secs = ((res.lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
                                    errorText = "Too many wrong attempts. Try again in ${formatLockCooldown(secs)}."
                                }
                                is PinVerifyResult.WrongPin -> errorText = "Incorrect PIN"
                                PinVerifyResult.NotConfigured -> onDismiss()
                            }
                        }
                        AppLockDialogMode.NONE -> Unit
                    }
                },
                modifier = Modifier.testTag("app_lock_dialog_confirm_button")
            ) {
                Text(
                    when (mode) {
                        AppLockDialogMode.SETUP -> "Save PIN"
                        AppLockDialogMode.CHANGE -> "Update PIN"
                        AppLockDialogMode.VERIFY -> "Verify"
                        AppLockDialogMode.NONE -> ""
                    }
                )
            }
        }
    )
}
