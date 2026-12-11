package com.bansify.browser.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.CredentialEntity
import com.bansify.browser.data.PasswordCrypto

@Composable
internal fun PasswordManagerSection(
    credentials: List<CredentialEntity>,
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit,
    onDeleteCredential: (Long) -> Unit,
    onDeleteAllCredentials: () -> Unit
) {
    val context = LocalContext.current
    val grouped = remember(credentials) {
        credentials.groupBy { it.origin }
    }

    val revealedPasswords = remember { mutableStateMapOf<Long, String>() }
    // Track both reveal and edit behind the same device-credential gate
    var pendingVaultAction by remember { mutableStateOf<Pair<Boolean, CredentialEntity>?>(null) } // first: isEdit
    var editingCredential by remember { mutableStateOf<CredentialEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            revealedPasswords.clear()
        }
    }

    val authTitle = stringResource(R.string.password_manager_auth_title)
    val authSubtitle = stringResource(R.string.password_manager_auth_subtitle)
    val copiedToast = stringResource(R.string.password_manager_username_copied)

    fun applyAuthorizedAction(isEdit: Boolean, cred: CredentialEntity) {
        if (isEdit) {
            editingCredential = cred
        } else {
            val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
            if (plain != null) {
                revealedPasswords[cred.id] = plain
            }
        }
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingVaultAction
        pendingVaultAction = null
        if (result.resultCode == Activity.RESULT_OK && action != null) {
            applyAuthorizedAction(isEdit = action.first, cred = action.second)
        }
    }

    fun requestAuthenticatedAccess(cred: CredentialEntity, isEdit: Boolean) {
        if (!isEdit && revealedPasswords.containsKey(cred.id)) {
            revealedPasswords.remove(cred.id)
            return
        }
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val deviceSecure = keyguardManager?.isDeviceSecure == true
        if (!deviceSecure) {
            applyAuthorizedAction(isEdit = isEdit, cred = cred)
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = keyguardManager?.createConfirmDeviceCredentialIntent(authTitle, authSubtitle)
        if (confirmIntent == null) {
            Toast.makeText(context, authSubtitle, Toast.LENGTH_SHORT).show()
            return
        }
        pendingVaultAction = isEdit to cred
        runCatching {
            deviceCredentialLauncher.launch(confirmIntent)
        }.onFailure {
            pendingVaultAction = null
            Toast.makeText(context, authSubtitle, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ExpressiveSettingsSectionTitle(stringResource(R.string.password_manager_section_title))
            }
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("password_manager_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.password_manager_add_action))
            }
            if (credentials.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = { showDeleteAllConfirm = true },
                    modifier = Modifier.testTag("password_manager_delete_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.clear_all),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (credentials.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_manager_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            grouped.entries.forEach { (origin, siteCreds) ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = origin.removePrefix("https://").removePrefix("http://"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        siteCreds.forEachIndexed { idx, cred ->
                            val isRevealed = revealedPasswords.containsKey(cred.id)
                            val passwordText = revealedPasswords[cred.id] ?: "••••••••••••"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("credential_item_${cred.id}")
                                    .padding(vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cred.username.ifBlank {
                                                stringResource(R.string.password_manager_no_username)
                                            },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = passwordText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isRevealed) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("username", cred.username))
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("credential_copy_user_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.password_manager_copy_username),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestAuthenticatedAccess(cred, isEdit = false) },
                                        modifier = Modifier.testTag("credential_reveal_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = stringResource(R.string.password_manager_reveal),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestAuthenticatedAccess(cred, isEdit = true) },
                                        modifier = Modifier.testTag("credential_edit_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.edit),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            revealedPasswords.remove(cred.id)
                                            onDeleteCredential(cred.id)
                                        },
                                        modifier = Modifier.testTag("credential_delete_${cred.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.delete),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < siteCreds.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingCredential != null) {
        val current = editingCredential
        var originDraft by remember(current) { mutableStateOf(current?.origin ?: "https://") }
        var usernameDraft by remember(current) { mutableStateOf(current?.username.orEmpty()) }
        var passwordDraft by remember(current) {
            mutableStateOf(
                if (current != null) {
                    PasswordCrypto.decrypt(current.passwordCipher, current.iv).orEmpty()
                } else {
                    ""
                }
            )
        }
        var showPlain by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                editingCredential = null
            },
            title = {
                Text(
                    stringResource(
                        if (current == null) R.string.password_manager_add_title else R.string.password_manager_edit_title
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = originDraft,
                        onValueChange = { originDraft = it },
                        label = { Text(stringResource(R.string.field_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = usernameDraft,
                        onValueChange = { usernameDraft = it },
                        label = { Text(stringResource(R.string.password_manager_username_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text(stringResource(R.string.password_manager_password_label)) },
                        singleLine = true,
                        visualTransformation = if (showPlain) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPlain = !showPlain }) {
                                Icon(
                                    imageVector = if (showPlain) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = stringResource(R.string.password_manager_reveal)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (originDraft.isNotBlank() && passwordDraft.isNotBlank()) {
                            onSaveCredential(
                                current?.id ?: 0L,
                                originDraft.trim(),
                                usernameDraft.trim(),
                                passwordDraft
                            )
                            if (current != null) {
                                revealedPasswords.remove(current.id)
                            }
                            showAddDialog = false
                            editingCredential = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    editingCredential = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text(stringResource(R.string.password_manager_delete_all_title)) },
            text = { Text(stringResource(R.string.password_manager_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revealedPasswords.clear()
                        onDeleteAllCredentials()
                        showDeleteAllConfirm = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
