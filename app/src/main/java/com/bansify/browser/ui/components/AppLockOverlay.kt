package com.bansify.browser.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AppLockState
import com.bansify.browser.data.BrowserProfile
import com.bansify.browser.data.PinVerifyResult
import com.bansify.browser.feedback.BansifyFeedback
import kotlinx.coroutines.delay

@Composable
fun AppLockOverlay(
    lockState: AppLockState,
    activeProfile: BrowserProfile,
    unlockedProfiles: List<BrowserProfile>,
    onVerifyPin: (String) -> PinVerifyResult,
    onUnlockedByDeviceCredential: () -> Unit,
    onSwitchToUnlockedProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var enteredPin by remember(lockState.pinLength) { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<LockMessage?>(null) }
    // Resolved during composition so callbacks never read resources via LocalContext.
    val deviceCredentialTitle = stringResource(R.string.app_lock_device_prompt_title)
    val deviceCredentialSubtitle = stringResource(R.string.app_lock_device_prompt_subtitle)

    // Swallow back press so locked screens cannot be bypassed.
    BackHandler { /* intentionally blocked while locked */ }

    var cooldownSec by remember(lockState.lockedUntilMs) {
        mutableLongStateOf(((lockState.lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(lockState.lockedUntilMs) {
        while (lockState.lockedUntilMs > System.currentTimeMillis()) {
            cooldownSec = ((lockState.lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
        cooldownSec = 0L
    }

    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val canUseDeviceCredential = lockState.biometricEnabled && keyguard?.isDeviceSecure == true

    val unlockLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            errorMessage = null
            enteredPin = ""
            onUnlockedByDeviceCredential()
        } else {
            errorMessage = LockMessage(R.string.app_lock_biometric_cancelled)
        }
    }

    fun requestDeviceCredential() {
        val manager = keyguard ?: return
        if (!canUseDeviceCredential) return
        @Suppress("DEPRECATION")
        val intent = runCatching {
            manager.createConfirmDeviceCredentialIntent(
                deviceCredentialTitle,
                deviceCredentialSubtitle
            )
        }.getOrNull()
        if (intent != null) {
            runCatching {
                errorMessage = null
                unlockLauncher.launch(intent)
            }.onFailure {
                errorMessage = LockMessage(R.string.app_lock_biometric_unavailable)
            }
        } else {
            errorMessage = LockMessage(R.string.app_lock_biometric_unavailable)
        }
    }

    fun onDigitPressed(digit: String) {
        if (cooldownSec > 0L) return
        if (enteredPin.length >= lockState.pinLength) return
        BansifyFeedback.click()
        val next = enteredPin + digit
        enteredPin = next
        errorMessage = null
        if (next.length == lockState.pinLength) {
            when (val res = onVerifyPin(next)) {
                PinVerifyResult.Success -> {
                    enteredPin = ""
                    errorMessage = null
                }
                is PinVerifyResult.Cooldown -> {
                    enteredPin = ""
                    val secs = ((res.lockedUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
                    errorMessage = LockMessage(R.string.app_lock_cooldown_message, listOf(formatLockCooldown(secs)))
                }
                is PinVerifyResult.WrongPin -> {
                    enteredPin = ""
                    errorMessage = LockMessage(R.string.app_lock_wrong_pin)
                }
                PinVerifyResult.NotConfigured -> {
                    enteredPin = ""
                    onUnlockedByDeviceCredential()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { /* absorb all touches beneath lock screen */ }
            .safeDrawingPadding()
            .testTag("app_lock_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Lock emblem + Active profile identity
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.app_lock_title),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_lock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(activeProfile.avatarColorHex)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeProfile.initial,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeProfile.isDefault) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = stringResource(R.string.profile_main_badge),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Dynamic 4- or 6-digit PIN indicator boxes
            AppLockPinBoxesRow(
                pinLength = enteredPin.length,
                total = lockState.pinLength,
                isError = errorMessage != null || cooldownSec > 0L
            )

            // Status / Cooldown / Error line
            val helperText = when {
                cooldownSec > 0L -> stringResource(R.string.app_lock_cooldown_message, formatLockCooldown(cooldownSec))
                errorMessage != null -> errorMessage?.let { msg ->
                    stringResource(msg.resId, *msg.args.toTypedArray())
                }.orEmpty()
                else -> stringResource(R.string.app_lock_enter_pin_prompt, lockState.pinLength)
            }
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (cooldownSec > 0L || errorMessage != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_lock_status_text")
            )

            // Numeric Keypad
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 310.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowDigits.forEach { digit ->
                            KeypadDigitButton(
                                digit = digit,
                                enabled = cooldownSec == 0L,
                                onClick = { onDigitPressed(digit) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canUseDeviceCredential) {
                        Surface(
                            onClick = {
                                BansifyFeedback.click()
                                requestDeviceCredential()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("app_lock_biometric_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Fingerprint,
                                    contentDescription = stringResource(R.string.app_lock_use_biometric),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.size(68.dp))
                    }

                    KeypadDigitButton(
                        digit = "0",
                        enabled = cooldownSec == 0L,
                        onClick = { onDigitPressed("0") }
                    )

                    Surface(
                        onClick = {
                            if (enteredPin.isNotEmpty()) {
                                BansifyFeedback.click()
                                enteredPin = enteredPin.dropLast(1)
                                errorMessage = null
                            }
                        },
                        enabled = enteredPin.isNotEmpty(),
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("app_lock_backspace_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = stringResource(R.string.app_lock_backspace),
                                tint = if (enteredPin.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // One-tap switch to an unlocked profile when available
            val firstUnlocked = unlockedProfiles.firstOrNull { it.id != activeProfile.id }
            if (firstUnlocked != null) {
                OutlinedButton(
                    onClick = {
                        BansifyFeedback.selection()
                        enteredPin = ""
                        errorMessage = null
                        onSwitchToUnlockedProfile(firstUnlocked.id)
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_lock_switch_unlocked_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.app_lock_switch_to_profile, firstUnlocked.name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLockPinBoxesRow(
    pinLength: Int,
    total: Int,
    isError: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .semantics { contentDescription = "$pinLength of $total digits entered" }
            .testTag("app_lock_pin_boxes")
    ) {
        repeat(total) { idx ->
            val filled = idx < pinLength
            val active = idx == pinLength && pinLength < total
            val borderColor = when {
                isError -> MaterialTheme.colorScheme.error
                active -> MaterialTheme.colorScheme.primary
                filled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (filled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    .border(
                        width = if (active || isError) 2.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (filled) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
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

@Composable
private fun KeypadDigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .size(68.dp)
            .testTag("app_lock_key_$digit")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                }
            )
        }
    }
}

internal fun formatLockCooldown(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins > 0L) String.format("%d:%02d", mins, secs) else "${secs}s"
}

/** A status message as a resource reference, resolved with stringResource() at composition. */
private class LockMessage(val resId: Int, val args: List<Any> = emptyList())
