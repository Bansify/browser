package com.bansify.browser.ui.screens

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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.DeviceFormFactor
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.detectAutoDeviceFormFactor
import com.bansify.browser.ui.theme.readDeviceDefaultDpi
import com.bansify.browser.ui.theme.resolveDeviceFormFactor
import kotlin.math.roundToInt

private const val MIN_CUSTOM_DPI = 160
private const val MAX_CUSTOM_DPI = 640
private const val SAFE_LOW_DPI_THRESHOLD = 240
private const val SAFE_HIGH_DPI_THRESHOLD = 520

@Composable
fun DeviceDisplaySettingsSection(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val tokens = BansifyTokens
    val isDark = LocalIsDarkBrowserTheme.current
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    val autoDetected = detectAutoDeviceFormFactor(context, config)
    val activeFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)

    val deviceDefaultDpi = remember(config.densityDpi) { readDeviceDefaultDpi(context, config) }
    val currentDeviceDpi = config.densityDpi.coerceAtLeast(MIN_CUSTOM_DPI)
    val appActiveDpi = if (settings.followDeviceDpi || settings.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
        currentDeviceDpi
    } else {
        settings.customDpi
    }

    var draftDpi by remember(appActiveDpi) { mutableIntStateOf(appActiveDpi) }
    var manualInput by remember(appActiveDpi) { mutableStateOf(appActiveDpi.toString()) }
    var pendingRiskyDpi by remember { mutableStateOf<Int?>(null) }

    fun applyDpiWithGuard(targetDpi: Int) {
        val clamped = targetDpi.coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI)
        if (clamped < SAFE_LOW_DPI_THRESHOLD || clamped > SAFE_HIGH_DPI_THRESHOLD) {
            pendingRiskyDpi = clamped
        } else {
            draftDpi = clamped
            manualInput = clamped.toString()
            onUpdateSettings { it.copy(followDeviceDpi = false, customDpi = clamped) }
        }
    }

    // 1. Device Type Selector
    ExpressiveSettingsSectionTitle("Device type")

    val deviceOptions = listOf(
        Triple(DeviceFormFactor.AUTO, Icons.Outlined.AutoAwesome, BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple)),
        Triple(DeviceFormFactor.PHONE, Icons.Outlined.Smartphone, BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue)),
        Triple(DeviceFormFactor.TABLET, Icons.Outlined.TabletAndroid, BansifyPastelPair(tokens.CardMint, tokens.OnCardMint)),
        Triple(DeviceFormFactor.DESKTOP, Icons.Outlined.DesktopWindows, BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan)),
        Triple(DeviceFormFactor.ANDROID_TV, Icons.Outlined.Tv, BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach))
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        deviceOptions.forEachIndexed { idx, (formFactor, icon, pastel) ->
            val isSelected = settings.deviceFormFactor == formFactor
            val subtitleText = if (formFactor == DeviceFormFactor.AUTO) {
                "Auto-detected: ${autoDetected.displayName} (${config.screenWidthDp}dp wide)"
            } else {
                formFactor.subtitle
            }
            ExpressiveGroupedCard(
                index = idx,
                totalCount = deviceOptions.size,
                artSeed = 1
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onUpdateSettings { it.copy(deviceFormFactor = formFactor) }
                        }
                        .testTag("device_type_${formFactor.name.lowercase()}")
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressivePastelIconBadge(icon = icon, pastel = pastel)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formFactor.displayName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = onSurface
                            )
                            if (formFactor == activeFormFactor && settings.deviceFormFactor == DeviceFormFactor.AUTO) {
                                Box(
                                    modifier = Modifier
                                        .clip(tokens.FullShape)
                                        .background(pastel.container)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Detected",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pastel.onContainer
                                    )
                                }
                            }
                        }
                        Text(
                            text = subtitleText,
                            fontSize = 13.sp,
                            color = onVariant
                        )
                    }
                    RadioButton(
                        selected = isSelected,
                        onClick = {
                            onUpdateSettings { it.copy(deviceFormFactor = formFactor) }
                        }
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // 2. Display DPI Live Status Bento Row (Default DPI, Current Device DPI, App DPI)
    ExpressiveSettingsSectionTitle("Display DPI overview")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DpiStatTile(
            label = "Device default",
            value = "$deviceDefaultDpi",
            caption = "Factory DPI",
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            modifier = Modifier.weight(1f)
        )
        DpiStatTile(
            label = "Device set",
            value = "$currentDeviceDpi",
            caption = "System DPI",
            pastel = BansifyPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            modifier = Modifier.weight(1f)
        )
        DpiStatTile(
            label = "Bansify app",
            value = "$appActiveDpi",
            caption = if (settings.followDeviceDpi) "Following" else "Custom",
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            highlighted = !settings.followDeviceDpi,
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    // 3. Follow Device DPI Toggle + Independent Custom DPI Controls
    ExpressiveSettingsSectionTitle("App DPI scaling")

    val totalDpiCards = if (settings.followDeviceDpi) 1 else 2

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ExpressiveGroupedCard(
            index = 0,
            totalCount = totalDpiCards,
            artSeed = 2
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val nextFollow = !settings.followDeviceDpi
                        onUpdateSettings {
                            it.copy(
                                followDeviceDpi = nextFollow,
                                customDpi = if (!nextFollow && it.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                    currentDeviceDpi
                                } else {
                                    it.customDpi
                                }
                            )
                        }
                    }
                    .testTag("device_follow_dpi_switch")
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.DisplaySettings,
                    pastel = BansifyPastelPair(tokens.CardCyan, tokens.OnCardCyan)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Follow device DPI",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = if (settings.followDeviceDpi) {
                            "Syncs automatically with Android display size ($currentDeviceDpi DPI)"
                        } else {
                            "Independent mode active — Bansify runs at $appActiveDpi DPI"
                        },
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                BansifyPillSwitch(
                    checked = settings.followDeviceDpi,
                    onCheckedChange = { follow ->
                        onUpdateSettings {
                            it.copy(
                                followDeviceDpi = follow,
                                customDpi = if (!follow && it.customDpi !in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                    currentDeviceDpi
                                } else {
                                    it.customDpi
                                }
                            )
                        }
                    }
                )
            }
        }

        if (!settings.followDeviceDpi) {
            ExpressiveGroupedCard(
                index = 1,
                totalCount = totalDpiCards,
                artSeed = 2
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val scalePercent = ((draftDpi.toFloat() / currentDeviceDpi.toFloat()) * 100f).roundToInt()
                    val isExtremeDraft = draftDpi < SAFE_LOW_DPI_THRESHOLD || draftDpi > SAFE_HIGH_DPI_THRESHOLD

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Custom app DPI",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = onSurface
                            )
                            Text(
                                text = "Scale: $scalePercent% of device ($currentDeviceDpi DPI)",
                                fontSize = 12.sp,
                                color = onVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(tokens.FullShape)
                                .background(
                                    if (isExtremeDraft) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        tokens.CardCyan
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "$draftDpi DPI",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (isExtremeDraft) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    tokens.OnCardCyan
                                }
                            )
                        }
                    }

                    Slider(
                        value = draftDpi.toFloat().coerceIn(MIN_CUSTOM_DPI.toFloat(), MAX_CUSTOM_DPI.toFloat()),
                        onValueChange = { v ->
                            val snapped = ((v / 10f).roundToInt() * 10).coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI)
                            draftDpi = snapped
                            manualInput = snapped.toString()
                        },
                        valueRange = MIN_CUSTOM_DPI.toFloat()..MAX_CUSTOM_DPI.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_dpi_slider")
                    )

                    // Quick safe presets
                    val presets = listOf(
                        "Compact" to 320,
                        "Standard" to 400,
                        "Default" to deviceDefaultDpi.coerceIn(MIN_CUSTOM_DPI, MAX_CUSTOM_DPI),
                        "Large" to 480
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (label, presetDpi) ->
                            val selectedPreset = draftDpi == presetDpi
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selectedPreset) primaryColor else tokens.surfaceContainerHighest()
                                    )
                                    .clickable {
                                        draftDpi = presetDpi
                                        manualInput = presetDpi.toString()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selectedPreset) onPrimaryColor else onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$presetDpi",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (selectedPreset) onPrimaryColor.copy(alpha = 0.85f) else onVariant
                                    )
                                }
                            }
                        }
                    }

                    // Manual DPI entry + Apply button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                manualInput = digits
                                digits.toIntOrNull()?.let { parsed ->
                                    if (parsed in MIN_CUSTOM_DPI..MAX_CUSTOM_DPI) {
                                        draftDpi = parsed
                                    }
                                }
                            },
                            label = { Text("DPI ($MIN_CUSTOM_DPI–$MAX_CUSTOM_DPI)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_dpi_input")
                        )

                        Button(
                            onClick = {
                                val parsed = manualInput.toIntOrNull() ?: draftDpi
                                applyDpiWithGuard(parsed)
                            },
                            shape = tokens.FullShape,
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("apply_custom_dpi_button")
                        ) {
                            Text("Apply")
                        }
                    }

                    // One-tap Reset button
                    OutlinedButton(
                        onClick = {
                            draftDpi = deviceDefaultDpi
                            manualInput = deviceDefaultDpi.toString()
                            onUpdateSettings {
                                it.copy(followDeviceDpi = true, customDpi = deviceDefaultDpi)
                            }
                        },
                        shape = tokens.FullShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_device_dpi_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset to device DPI ($currentDeviceDpi DPI)")
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // 4. Explicit Safety Warning Banner (Always visible so users understand extreme DPI risks)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "DPI Warning",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Important DPI safety warning",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = "Do not drastically lower or raise custom DPI (especially below $SAFE_LOW_DPI_THRESHOLD or above $SAFE_HIGH_DPI_THRESHOLD DPI). Extreme values can shrink, clip, or hide UI controls off-screen. If buttons become unreachable, you may need to clear app data in Android Settings or uninstall and reinstall Bansify to recover.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f)
                )
            }
        }
    }

    // Confirmation dialog before applying extreme DPI values
    val riskyDpi = pendingRiskyDpi
    if (riskyDpi != null) {
        AlertDialog(
            onDismissRequest = { pendingRiskyDpi = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Apply extreme DPI ($riskyDpi DPI)?") },
            text = {
                Text(
                    "Setting $riskyDpi DPI is outside the recommended safe range ($SAFE_LOW_DPI_THRESHOLD–$SAFE_HIGH_DPI_THRESHOLD DPI). " +
                        "The interface may become too small, oversized, or cut off so buttons cannot be tapped. " +
                        "If that happens, recovering requires clearing Bansify app data or uninstalling and reinstalling the app."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        draftDpi = riskyDpi
                        manualInput = riskyDpi.toString()
                        onUpdateSettings { it.copy(followDeviceDpi = false, customDpi = riskyDpi) }
                        pendingRiskyDpi = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Apply anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRiskyDpi = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DpiStatTile(
    label: String,
    value: String,
    caption: String,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bgColor = if (isDark) BansifyTokens.DarkContainer else pastel.container.copy(alpha = 0.72f)
    val valueColor = if (isDark) pastel.container else pastel.onContainer
    val labelColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else pastel.onContainer.copy(alpha = 0.80f)
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else if (isDark) {
        pastel.container.copy(alpha = 0.20f)
    } else {
        pastel.onContainer.copy(alpha = 0.12f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        modifier = modifier.border(
            width = if (highlighted) 1.6.dp else 1.dp,
            color = borderColor,
            shape = RoundedCornerShape(18.dp)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1
            )
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = valueColor,
                maxLines = 1
            )
            Text(
                text = caption,
                fontSize = 10.5.sp,
                color = labelColor.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}
