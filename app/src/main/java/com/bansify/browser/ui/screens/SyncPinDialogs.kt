package com.bansify.browser.ui.screens

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.bansify.browser.R
import com.bansify.browser.data.SyncPinCrypto
import com.bansify.browser.viewmodel.SyncPinUiState
import kotlinx.coroutines.delay

internal enum class SyncPinDialogMode {
    NONE,
    SETUP,
    UNLOCK,
    CHANGE,
    RESET_CONFIRM
}

@Composable
internal fun SecureDialogWindowEffect() {
    val view = LocalView.current
    LaunchedEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

@Composable
internal fun rememberCooldownRemainingSeconds(lockedUntilMs: Long): Long {
    var remainingSec by remember(lockedUntilMs) {
        mutableLongStateOf(((lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(lockedUntilMs) {
        while (lockedUntilMs > System.currentTimeMillis()) {
            remainingSec = ((lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
        remainingSec = 0L
    }
    return remainingSec
}

internal fun formatCooldownTime(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins > 0L) String.format("%d:%02d", mins, secs) else "${secs}s"
}

@Composable
internal fun PinBoxesRow(
    pin: String,
    revealDigits: Boolean = false,
    isError: Boolean = false,
    total: Int = SyncPinCrypto.PIN_LENGTH
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .semantics {
                contentDescription = "${pin.length} of $total digits entered"
            }
            .testTag("sync_pin_boxes_row")
    ) {
        repeat(total) { index ->
            val filled = index < pin.length
            val active = index == pin.length && pin.length < total
            val borderColor = when {
                isError -> MaterialTheme.colorScheme.error
                active -> MaterialTheme.colorScheme.primary
                filled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            val bgColor = when {
                isError && filled -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                filled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgColor)
                    .border(width = if (active || isError) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (filled) {
                    if (revealDigits) {
                        Text(
                            text = pin[index].toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    if (isError) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary
                                )
                        )
                    }
                }
            }
        }
    }
}

private fun filterDigits(raw: String): String =
    raw.filter { it in '0'..'9' }.take(SyncPinCrypto.PIN_LENGTH)

@Composable
private fun PinVisibilityTrailingIcon(visible: Boolean, onToggle: () -> Unit, testTag: String) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = if (visible) "Hide PIN" else "Show PIN"
        )
    }
}

@Composable
internal fun SyncPinSetupDialog(
    uiState: SyncPinUiState,
    onDismiss: () -> Unit,
    onConfirm: (pin: String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val showWeakWarning = pin.length == SyncPinCrypto.PIN_LENGTH && SyncPinCrypto.isWeakPin(pin)
    val err = localError ?: uiState.errorMessage
    val transformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!uiState.isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Create 6-digit Sync PIN") },
        text = {
            SecureDialogWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "End-to-end encrypts synced passwords and autofills. Even if you reset your Bansify password, your saved logins stay safe — just enter this PIN on any new device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PinBoxesRow(pin = pin, revealDigits = showPin, isError = !err.isNullOrBlank())
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = filterDigits(it)
                        localError = null
                    },
                    label = { Text("New 6-digit PIN") },
                    singleLine = true,
                    enabled = !uiState.isBusy,
                    visualTransformation = transformation,
                    trailingIcon = {
                        PinVisibilityTrailingIcon(showPin, { showPin = !showPin }, "sync_pin_setup_visibility")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_setup_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = filterDigits(it)
                        localError = null
                    },
                    label = { Text("Confirm 6-digit PIN") },
                    singleLine = true,
                    enabled = !uiState.isBusy,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_setup_confirm_input")
                )
                if (showWeakWarning) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tip: Avoid easy patterns like 123456, 234567, or repeated digits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                if (!err.isNullOrBlank()) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uiState.isBusy,
                onClick = {
                    when {
                        !SyncPinCrypto.isValidPinFormat(pin) -> localError = "Enter exactly 6 digits."
                        pin != confirmPin -> localError = "PINs do not match."
                        else -> onConfirm(pin)
                    }
                },
                modifier = Modifier.testTag("sync_pin_setup_save")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Enable Sync PIN")
            }
        },
        dismissButton = {
            TextButton(enabled = !uiState.isBusy, onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun SyncPinUnlockDialog(
    uiState: SyncPinUiState,
    onDismiss: () -> Unit,
    onUnlock: (pin: String) -> Unit,
    onForgotPin: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var trimmedExtraDigit by remember { mutableStateOf(false) }
    val cooldownSec = rememberCooldownRemainingSeconds(uiState.lockedUntil)
    val inCooldown = cooldownSec > 0L && !uiState.permanentlyLocked
    val blocked = uiState.permanentlyLocked || inCooldown

    AlertDialog(
        onDismissRequest = { if (!uiState.isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Enter Sync PIN") },
        text = {
            SecureDialogWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your 6-digit Sync PIN once to unlock encrypted passwords and autofills on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PinBoxesRow(
                        pin = pin,
                        revealDigits = showPin,
                        isError = !uiState.errorMessage.isNullOrBlank() || uiState.permanentlyLocked
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        val digitsOnly = raw.filter { it in '0'..'9' }
                        trimmedExtraDigit = digitsOnly.length > SyncPinCrypto.PIN_LENGTH
                        pin = digitsOnly.take(SyncPinCrypto.PIN_LENGTH)
                    },
                    label = { Text("6-digit Sync PIN") },
                    supportingText = if (trimmedExtraDigit) {
                        { Text("Sync PIN uses exactly 6 digits — extra digit ignored.") }
                    } else null,
                    singleLine = true,
                    enabled = !uiState.isBusy && !blocked,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        PinVisibilityTrailingIcon(showPin, { showPin = !showPin }, "sync_pin_unlock_visibility")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_unlock_input")
                )
                if (inCooldown) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Too many wrong attempts. Try again in ${formatCooldownTime(cooldownSec)}.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                } else if (uiState.failedAttempts > 0 || uiState.permanentlyLocked) {
                    Text(
                        text = if (uiState.permanentlyLocked) {
                            "Locked after ${uiState.maxAttempts} failed attempts. Reset vault to create a new PIN."
                        } else {
                            "${uiState.attemptsRemaining} of ${uiState.maxAttempts} attempts remaining before lockout."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.permanentlyLocked) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.tertiary
                    )
                }
                if (!uiState.errorMessage.isNullOrBlank() && !inCooldown) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uiState.isBusy && !blocked && pin.length == SyncPinCrypto.PIN_LENGTH,
                onClick = { onUnlock(pin) },
                modifier = Modifier.testTag("sync_pin_unlock_submit")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Unlock")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !uiState.isBusy,
                    onClick = onForgotPin,
                    modifier = Modifier.testTag("sync_pin_forgot_button")
                ) {
                    Text("Forgot PIN?")
                }
                TextButton(enabled = !uiState.isBusy, onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
internal fun SyncPinChangeDialog(
    uiState: SyncPinUiState,
    onDismiss: () -> Unit,
    onChange: (currentPin: String, newPin: String) -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val cooldownSec = rememberCooldownRemainingSeconds(uiState.lockedUntil)
    val blocked = uiState.permanentlyLocked || cooldownSec > 0L
    val err = localError ?: uiState.errorMessage
    val transformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!uiState.isBusy) onDismiss() },
        title = { Text("Change Sync PIN") },
        text = {
            SecureDialogWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Re-wraps your encryption key instantly without re-encrypting saved passwords.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { currentPin = filterDigits(it); localError = null },
                    label = { Text("Current 6-digit PIN") },
                    singleLine = true,
                    enabled = !uiState.isBusy && !blocked,
                    visualTransformation = transformation,
                    trailingIcon = {
                        PinVisibilityTrailingIcon(showPin, { showPin = !showPin }, "sync_pin_change_visibility")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_current_input")
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = filterDigits(it); localError = null },
                    label = { Text("New 6-digit PIN") },
                    singleLine = true,
                    enabled = !uiState.isBusy && !blocked,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_new_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = filterDigits(it); localError = null },
                    label = { Text("Confirm new PIN") },
                    singleLine = true,
                    enabled = !uiState.isBusy && !blocked,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sync_pin_new_confirm_input")
                )
                if (cooldownSec > 0L) {
                    Text(
                        text = "Try again in ${formatCooldownTime(cooldownSec)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                } else if (!err.isNullOrBlank()) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uiState.isBusy && !blocked,
                onClick = {
                    when {
                        !SyncPinCrypto.isValidPinFormat(currentPin) || !SyncPinCrypto.isValidPinFormat(newPin) ->
                            localError = "Enter 6 digits for both PINs."
                        newPin == currentPin ->
                            localError = "Choose a different new PIN."
                        newPin != confirmPin ->
                            localError = "New PINs do not match."
                        else -> onChange(currentPin, newPin)
                    }
                },
                modifier = Modifier.testTag("sync_pin_change_save")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Update PIN")
            }
        },
        dismissButton = {
            TextButton(enabled = !uiState.isBusy, onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun SyncPinResetConfirmDialog(
    uiState: SyncPinUiState,
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    var acknowledged by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!uiState.isBusy) onDismiss() },
        title = { Text("Reset Sync PIN vault?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Because Bansify cannot read your encrypted logins without your PIN, resetting clears the encrypted cloud copy of passwords & autofills so you can create a new PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Passwords saved on this phone are NOT deleted — they will re-sync safely after you set a new PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !uiState.isBusy) { acknowledged = !acknowledged }
                        .padding(vertical = 4.dp)
                        .testTag("sync_pin_reset_checkbox_row")
                ) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = { acknowledged = it },
                        enabled = !uiState.isBusy
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "I understand cloud copies will be reset",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!uiState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uiState.isBusy && acknowledged,
                onClick = onConfirmReset,
                modifier = Modifier.testTag("sync_pin_reset_confirm")
            ) {
                if (uiState.isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Reset Vault", color = if (acknowledged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
            }
        },
        dismissButton = {
            TextButton(enabled = !uiState.isBusy, onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun BackupPinDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (pin: String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SecureDialogWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PinBoxesRow(pin = pin, revealDigits = showPin)
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = filterDigits(it) },
                    label = { Text("6-digit backup PIN") },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        PinVisibilityTrailingIcon(showPin, { showPin = !showPin }, "backup_pin_visibility")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("backup_pin_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = pin.length == SyncPinCrypto.PIN_LENGTH,
                onClick = { onConfirm(pin) },
                modifier = Modifier.testTag("backup_pin_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
