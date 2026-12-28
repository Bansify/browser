package com.bansify.browser.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserDatabase
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.CredentialCsvCodec
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasskeyCrypto
import com.bansify.browser.data.PasskeyEntity
import com.bansify.browser.data.PasswordCrypto
import com.bansify.browser.data.RoomPasskeyStore
import com.bansify.browser.data.SyncPinCrypto
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.viewmodel.SyncPinUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Houses Sync PIN status/actions, auto-save, system autofill, passkeys, PIN-encrypted CSV backup,
 * and the never-save list inside Settings → Autofill and passwords.
 */
@Composable
internal fun AutofillHardeningAndRecoverySection(
    settings: BrowserSettings,
    credentials: List<CredentialEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    isSignedIn: Boolean = false,
    syncPinUiState: SyncPinUiState = SyncPinUiState(),
    onOpenAccountSettings: (() -> Unit)? = null,
    onSetupSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onUnlockSyncPin: (pin: String, onDone: (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onChangeSyncPin: (currentPin: String, newPin: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onResetSyncPinVault: (onDone: (Boolean) -> Unit) -> Unit = { cb -> cb(false) },
    onClearSyncPinError: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = BansifyTokens

    var syncPinDialogMode by remember { mutableStateOf(SyncPinDialogMode.NONE) }
    var isImporting by remember { mutableStateOf(false) }
    var showPlainExportWarning by remember { mutableStateOf(false) }
    var plainExportConfirmText by remember { mutableStateOf("") }
    var pendingExportPin by remember { mutableStateOf<String?>(null) }
    var showExportPinDialog by remember { mutableStateOf(false) }
    var pendingEncryptedImportRaw by remember { mutableStateOf<String?>(null) }
    var savedPasskeys by remember { mutableStateOf<List<PasskeyEntity>>(emptyList()) }

    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            val db = BrowserDatabase.getInstance(context.applicationContext)
            savedPasskeys = runCatching { db.browserDao().getAllPasskeys().first() }.getOrDefault(emptyList())
        }
    }

    val exportDoneMsg = stringResource(R.string.password_export_done)
    val exportFailMsg = stringResource(R.string.password_export_failed)
    val importFailMsg = stringResource(R.string.password_import_failed)
    val importSummaryFmt = stringResource(R.string.password_import_summary_fmt)
    val passkeyDeletedMsg = stringResource(R.string.passkey_deleted)

    suspend fun persistImportedSummary(summary: CredentialCsvCodec.ImportSummary) {
        withContext(Dispatchers.IO) {
            val dao = BrowserDatabase.getInstance(context.applicationContext).browserDao()
            summary.rows.forEach { row ->
                val cleanOrigin = PasswordCrypto.extractOrigin(row.origin)
                if (cleanOrigin.isBlank() || row.password.isBlank()) return@forEach
                val encrypted = runCatching { PasswordCrypto.encrypt(row.password) }.getOrNull() ?: return@forEach
                val existing = dao.getCredentialByOriginAndUsername(cleanOrigin, row.username)
                if (existing != null) {
                    dao.updateCredential(
                        existing.copy(
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64,
                            createdAt = row.updatedAtMs
                        )
                    )
                } else {
                    dao.insertCredential(
                        CredentialEntity(
                            origin = cleanOrigin,
                            username = row.username,
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64,
                            createdAt = row.updatedAtMs
                        )
                    )
                }
            }
        }
    }

    val plainCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val rows = credentials.mapNotNull { c ->
                        val plain = PasswordCrypto.decrypt(c.passwordCipher, c.iv) ?: return@mapNotNull null
                        CredentialCsvCodec.PlainCredentialRow(
                            origin = c.origin,
                            username = c.username,
                            password = plain,
                            updatedAtMs = c.createdAt
                        )
                    }
                    val csv = CredentialCsvCodec.exportPlainCsv(rows)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onShowSnackbar(if (ok) exportDoneMsg else exportFailMsg)
        }
    }

    val encryptedCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pin = pendingExportPin
        pendingExportPin = null
        if (uri == null || pin == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val rows = credentials.mapNotNull { c ->
                        val plain = PasswordCrypto.decrypt(c.passwordCipher, c.iv) ?: return@mapNotNull null
                        CredentialCsvCodec.PlainCredentialRow(
                            origin = c.origin,
                            username = c.username,
                            password = plain,
                            updatedAtMs = c.createdAt
                        )
                    }
                    val blob = CredentialCsvCodec.exportEncryptedCsv(rows, pin)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(blob.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            onShowSnackbar(if (ok) exportDoneMsg else exportFailMsg)
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    }.orEmpty()
                }.getOrDefault("")
            }
            if (raw.isBlank()) {
                isImporting = false
                onShowSnackbar(importFailMsg)
                return@launch
            }
            if (raw.trimStart().startsWith(SyncPinCrypto.BACKUP_BLOB_PREFIX)) {
                isImporting = false
                pendingEncryptedImportRaw = raw
                return@launch
            }
            val summary = withContext(Dispatchers.IO) {
                runCatching {
                    val existingKeys = credentials.associate { c ->
                        CredentialCsvCodec.dedupeKey(c.origin, c.username) to c.createdAt
                    }
                    CredentialCsvCodec.importCsv(raw, existingKeysToTimestamp = existingKeys)
                }.getOrNull()
            }
            if (summary == null) {
                isImporting = false
                onShowSnackbar(importFailMsg)
            } else {
                persistImportedSummary(summary)
                isImporting = false
                onShowSnackbar(
                    String.format(
                        Locale.getDefault(),
                        importSummaryFmt,
                        summary.importedCount,
                        summary.updatedCount,
                        summary.skippedCount
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        if (isSignedIn) {
            SyncPinEntryCard(
                uiState = syncPinUiState,
                onActionClick = {
                    onClearSyncPinError()
                    syncPinDialogMode = when {
                        syncPinUiState.permanentlyLocked -> SyncPinDialogMode.RESET_CONFIRM
                        syncPinUiState.isUnlockedLocally -> SyncPinDialogMode.CHANGE
                        syncPinUiState.vaultExistsOnServer -> SyncPinDialogMode.UNLOCK
                        else -> SyncPinDialogMode.SETUP
                    }
                },
                onResetClick = {
                    onClearSyncPinError()
                    syncPinDialogMode = SyncPinDialogMode.RESET_CONFIRM
                },
                testTag = "autofill_sync_pin_card"
            )
        } else if (onOpenAccountSettings != null) {
            Surface(
                onClick = onOpenAccountSettings,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("autofill_signin_sync_pin_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Encrypted password sync",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Sign in with Bansify Account and set a 6-digit Sync PIN to sync logins securely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.password_autosave_title),
            subtitle = stringResource(R.string.password_autosave_subtitle),
            checked = settings.autoSavePasswords,
            icon = Icons.Outlined.AutoMode,
            pastel = BansifyPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSavePasswords = enabled) } }
        )

        Surface(
            onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                }
            },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("password_system_autofill_button")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhonelinkSetup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.password_system_autofill_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.password_system_autofill_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        SettingsPasskeysSection(
            settings = settings,
            savedPasskeys = savedPasskeys,
            onUpdateSettings = onUpdateSettings,
            onDeletePasskey = { pk ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        PasskeyCrypto.deleteKey(pk.keystoreAlias)
                        val dao = BrowserDatabase.getInstance(context.applicationContext).browserDao()
                        RoomPasskeyStore(dao).delete(pk.id)
                    }
                    savedPasskeys = savedPasskeys.filterNot { it.id == pk.id }
                    onShowSnackbar(passkeyDeletedMsg)
                }
            },
            onShowSnackbar = onShowSnackbar
        )

        ExpressiveSettingsSectionTitle(stringResource(R.string.password_import_export_title))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.password_import_progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { importCsvLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_import_csv_button")
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_import_csv))
                }
                OutlinedButton(
                    onClick = { showExportPinDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_export_encrypted_button")
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_export_encrypted))
                }
                TextButton(
                    onClick = {
                        plainExportConfirmText = ""
                        showPlainExportWarning = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_export_plain_button")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.password_export_plain))
                }
            }
        }

        if (settings.neverSavePasswordOrigins.isNotEmpty()) {
            ExpressiveSettingsSectionTitle(stringResource(R.string.password_never_save_section))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    settings.neverSavePasswordOrigins.sorted().forEach { origin ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = origin.removePrefix("https://").removePrefix("http://"),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onUpdateSettings { s ->
                                        s.copy(neverSavePasswordOrigins = s.neverSavePasswordOrigins - origin)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportPinDialog) {
        BackupPinDialog(
            title = "Encrypt backup with 6-digit PIN",
            description = "Choose a 6-digit PIN to lock your exported logins file. You will need the same PIN to import it later.",
            confirmLabel = "Export",
            onDismiss = { showExportPinDialog = false },
            onConfirm = { pin ->
                showExportPinDialog = false
                pendingExportPin = pin
                encryptedCsvExportLauncher.launch("bansify-logins.csv.enc")
            }
        )
    }

    val encryptedRaw = pendingEncryptedImportRaw
    if (encryptedRaw != null) {
        BackupPinDialog(
            title = "Unlock encrypted backup",
            description = "Enter the 6-digit PIN used when this backup file was exported.",
            confirmLabel = "Import",
            onDismiss = { pendingEncryptedImportRaw = null },
            onConfirm = { pin ->
                pendingEncryptedImportRaw = null
                isImporting = true
                scope.launch {
                    val summary = withContext(Dispatchers.IO) {
                        runCatching { CredentialCsvCodec.importEncryptedCsv(encryptedRaw, pin) }.getOrNull()
                    }
                    if (summary == null) {
                        isImporting = false
                        onShowSnackbar("Wrong backup PIN or corrupted file.")
                    } else {
                        persistImportedSummary(summary)
                        isImporting = false
                        onShowSnackbar(
                            String.format(
                                Locale.getDefault(),
                                importSummaryFmt,
                                summary.importedCount,
                                summary.updatedCount,
                                summary.skippedCount
                            )
                        )
                    }
                }
            }
        )
    }

    if (showPlainExportWarning) {
        AlertDialog(
            onDismissRequest = { showPlainExportWarning = false },
            title = { Text(stringResource(R.string.password_export_plain_warning_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.password_export_plain_warning_body))
                    OutlinedTextField(
                        value = plainExportConfirmText,
                        onValueChange = { plainExportConfirmText = it },
                        label = { Text(stringResource(R.string.password_export_plain_confirm_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = plainExportConfirmText.trim().equals("EXPORT", ignoreCase = true),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showPlainExportWarning = false
                        plainCsvExportLauncher.launch("bansify-logins.csv")
                    }
                ) {
                    Text(stringResource(R.string.password_export_plain))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPlainExportWarning = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    when (syncPinDialogMode) {
        SyncPinDialogMode.SETUP -> SyncPinSetupDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onConfirm = { pin -> onSetupSyncPin(pin) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } }
        )
        SyncPinDialogMode.UNLOCK -> SyncPinUnlockDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onUnlock = { pin -> onUnlockSyncPin(pin) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } },
            onForgotPin = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.RESET_CONFIRM }
        )
        SyncPinDialogMode.CHANGE -> SyncPinChangeDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onChange = { cur, next -> onChangeSyncPin(cur, next) { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.NONE } }
        )
        SyncPinDialogMode.RESET_CONFIRM -> SyncPinResetConfirmDialog(
            uiState = syncPinUiState,
            onDismiss = { onClearSyncPinError(); syncPinDialogMode = SyncPinDialogMode.NONE },
            onConfirmReset = { onResetSyncPinVault { ok -> if (ok) syncPinDialogMode = SyncPinDialogMode.SETUP } }
        )
        SyncPinDialogMode.NONE -> Unit
    }
}
