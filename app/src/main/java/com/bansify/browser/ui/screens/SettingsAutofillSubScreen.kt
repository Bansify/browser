package com.bansify.browser.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.SavedAddress
import com.bansify.browser.data.SavedAddressStore
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.viewmodel.SyncPinUiState

internal fun LazyListScope.settingsAutofillItems(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit,
    savedAddresses: List<SavedAddress>? = null,
    onSaveAddress: ((SavedAddress) -> Unit)? = null,
    onDeleteAddress: ((String) -> Unit)? = null,
    activeTab: BrowserTab = BrowserTab(),
    onShowSnackbar: (String) -> Unit = {},
    isSignedIn: Boolean = false,
    syncPinUiState: SyncPinUiState = SyncPinUiState(),
    onOpenAccountSettings: (() -> Unit)? = null,
    onSetupSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onUnlockSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onChangeSyncPin: (currentPin: String, newPin: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onResetSyncPinVault: (onDone: (Boolean) -> Unit) -> Unit = { cb -> cb(false) },
    onClearSyncPinError: () -> Unit = {}
) {
    val tokens = BansifyTokens
    item {
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.autofill_save_forms_title),
            subtitle = stringResource(R.string.autofill_save_forms_subtitle),
            checked = settings.saveFormDataEnabled,
            icon = Icons.Outlined.Edit,
            pastel = BansifyPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v -> onUpdateSettings { it.copy(saveFormDataEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.autofill_addresses_title),
            subtitle = stringResource(R.string.autofill_addresses_subtitle),
            checked = settings.autofillAddressesEnabled,
            icon = Icons.Outlined.Home,
            pastel = BansifyPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(autofillAddressesEnabled = v) } }
        )
    }

    if (settings.autofillAddressesEnabled) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            SavedAddressesSection(
                savedAddresses = savedAddresses,
                onSaveAddress = onSaveAddress,
                onDeleteAddress = onDeleteAddress,
                activeTab = activeTab,
                onShowSnackbar = onShowSnackbar
            )
        }
    }

    item {
        AutofillHardeningAndRecoverySection(
            settings = settings,
            credentials = credentials,
            onUpdateSettings = onUpdateSettings,
            onSaveCredential = onSaveCredential,
            onShowSnackbar = onShowSnackbar,
            isSignedIn = isSignedIn,
            syncPinUiState = syncPinUiState,
            onOpenAccountSettings = onOpenAccountSettings,
            onSetupSyncPin = onSetupSyncPin,
            onUnlockSyncPin = onUnlockSyncPin,
            onChangeSyncPin = onChangeSyncPin,
            onResetSyncPinVault = onResetSyncPinVault,
            onClearSyncPinError = onClearSyncPinError
        )
    }

    item {
        PasswordManagerSection(
            credentials = credentials,
            onSaveCredential = onSaveCredential,
            onDeleteCredential = onDeleteCredential,
            onDeleteAllCredentials = onDeleteAllCredentials
        )
    }
}

@Composable
private fun SavedAddressesSection(
    savedAddresses: List<SavedAddress>? = null,
    onSaveAddress: ((SavedAddress) -> Unit)? = null,
    onDeleteAddress: ((String) -> Unit)? = null,
    activeTab: BrowserTab,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val fallbackStore = remember(context, savedAddresses == null) {
        if (savedAddresses == null) SavedAddressStore(context.applicationContext) else null
    }
    val fallbackAddresses by (fallbackStore?.addresses?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) })
    val addresses = savedAddresses ?: fallbackAddresses
    var showAddDialog by remember { mutableStateOf(false) }

    ExpressiveSettingsSectionTitle("Saved addresses")

    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (addresses.isEmpty()) {
                Text(
                    text = "No saved addresses yet. Add an address to quickly fill checkout and contact forms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                addresses.forEach { addr ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = addr.fullName.ifBlank { "Saved address" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val line = addr.summaryLine
                            if (line.isNotBlank()) {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!activeTab.isNewTab) {
                            TextButton(
                                onClick = {
                                    val session = GeckoSessionRegistry.getSession(activeTab.id)
                                    if (session != null) {
                                        val js = SavedAddressStore.buildAutofillJs(addr)
                                        session.loadUri("javascript:$js")
                                        onShowSnackbar("Address autofill sent to current page")
                                    } else {
                                        onShowSnackbar("Open a webpage first to autofill an address")
                                    }
                                },
                                modifier = Modifier.testTag("autofill_address_fill_button")
                            ) {
                                Text("Fill")
                            }
                        }
                        IconButton(
                            onClick = {
                                if (onDeleteAddress != null) {
                                    onDeleteAddress(addr.id)
                                } else {
                                    fallbackStore?.deleteAddress(addr.id)
                                    onShowSnackbar("Address removed")
                                }
                            },
                            modifier = Modifier.testTag("autofill_address_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete address",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.testTag("autofill_add_address_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add address")
            }
        }
    }

    if (showAddDialog) {
        var fullName by remember { mutableStateOf("") }
        var street by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("") }
        var state by remember { mutableStateOf("") }
        var postalCode by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add address") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it.take(80) },
                        label = { Text("Full name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = street,
                        onValueChange = { street = it.take(160) },
                        label = { Text("Street address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it.take(60) },
                            label = { Text("City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = postalCode,
                            onValueChange = { postalCode = it.take(20) },
                            label = { Text("PIN / ZIP") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = state,
                        onValueChange = { state = it.take(60) },
                        label = { Text("State / Region") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(30) },
                        label = { Text("Phone (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.take(100) },
                        label = { Text("Email (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = fullName.isNotBlank() || street.isNotBlank(),
                    onClick = {
                        val newAddr = SavedAddress(
                            fullName = fullName,
                            street = street,
                            city = city,
                            state = state,
                            postalCode = postalCode,
                            phone = phone,
                            email = email
                        )
                        if (onSaveAddress != null) {
                            onSaveAddress(newAddr)
                        } else {
                            fallbackStore?.saveAddress(newAddr)
                            onShowSnackbar("Address saved")
                        }
                        showAddDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
