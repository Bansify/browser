package com.bansify.browser.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.GeckoPromptBridge
import com.bansify.browser.browser.gecko.GeckoPromptBridge.PendingPrompt

@Composable
fun GeckoPromptDialogHost() {
    val context = LocalContext.current
    val activePrompt by GeckoPromptBridge.activePrompt.collectAsState()

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val current = GeckoPromptBridge.activePrompt.value as? PendingPrompt.FilePicker
        if (current != null) {
            if (uri != null) current.confirm(context, listOf(uri))
            else current.dismiss()
        }
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val current = GeckoPromptBridge.activePrompt.value as? PendingPrompt.FilePicker
        if (current != null) {
            current.confirm(context, uris)
        }
    }

    when (val prompt = activePrompt) {
        null -> Unit

        is PendingPrompt.FilePicker -> {
            LaunchedEffect(prompt) {
                val mimes = prompt.mimeTypes
                    .map { it.trim() }
                    .filter { it.isNotBlank() && it.contains('/') }
                    .ifEmpty { listOf("*/*") }
                    .toTypedArray()
                runCatching {
                    if (prompt.allowMultiple) {
                        multiFileLauncher.launch(mimes)
                    } else {
                        singleFileLauncher.launch(mimes)
                    }
                }.onFailure {
                    prompt.dismiss()
                }
            }
        }

        is PendingPrompt.Alert -> {
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(onClick = { prompt.dismiss() }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }

        is PendingPrompt.Confirm -> {
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(onClick = { prompt.confirm(true) }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.confirm(false) }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.TextInput -> {
            var draft by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (prompt.message.isNotBlank()) {
                            Text(prompt.message, style = MaterialTheme.typography.bodyMedium)
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { prompt.confirm(draft) }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.dismiss() }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.Choice -> {
            var selectedIds by remember(prompt) {
                mutableStateOf(prompt.items.filter { it.selected }.map { it.id }.toSet())
            }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(prompt.items, key = { it.id }) { item ->
                            val isSelected = item.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !item.disabled) {
                                        if (prompt.isMultiple) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else {
                                            prompt.confirmSingle(item.id)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (prompt.isMultiple) {
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = !item.disabled,
                                        onCheckedChange = null
                                    )
                                } else {
                                    RadioButton(
                                        selected = isSelected,
                                        enabled = !item.disabled,
                                        onClick = null
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = item.label,
                                    color = if (item.disabled) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    if (prompt.isMultiple) {
                        TextButton(onClick = { prompt.confirmMultiple(selectedIds.toTypedArray()) }) {
                            Text(stringResource(R.string.ok))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.dismiss() }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.Auth -> {
            var username by remember(prompt) { mutableStateOf(prompt.defaultUsername) }
            var password by remember(prompt) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (prompt.message.isNotBlank()) {
                            Text(prompt.message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!prompt.passwordOnly) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { prompt.confirm(username, password) }) {
                        Text("Sign in")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.dismiss() }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        is PendingPrompt.DateTime -> {
            var draft by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.dismiss() },
                title = { Text(prompt.title) },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Date / Time (ISO)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = { prompt.confirm(draft) }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.dismiss() }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}
