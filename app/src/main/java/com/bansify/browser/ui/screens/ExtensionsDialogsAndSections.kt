package com.bansify.browser.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.browser.gecko.ExtensionManager
import com.bansify.browser.browser.gecko.UserscriptManager
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.UserscriptEditorDialog
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import org.mozilla.geckoview.WebExtension

@Composable
internal fun ExtensionsActionsRow(
    onBrowseAmo: () -> Unit,
    onImportXpi: () -> Unit,
    onImportUserscript: () -> Unit,
    onNewUserscript: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    BansifyFeedback.click()
                    onBrowseAmo()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("extensions_browse_amo_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.TravelExplore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Browse AMO Store",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = {
                    BansifyFeedback.click()
                    onImportXpi()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("extensions_import_xpi_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Import .xpi File",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    BansifyFeedback.click()
                    onImportUserscript()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("extensions_import_userscript_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Code,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Import .user.js",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = {
                    BansifyFeedback.click()
                    onNewUserscript()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("extensions_new_userscript_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "New / Paste Script",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ExtensionsInstallingBanner(isDark: Boolean) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = "Verifying & installing Firefox WebExtension...",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun ExtensionsEmptyStateCard(isDark: Boolean) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extensions_empty_state_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(BansifyPastelPalette.Peach.container),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Extension,
                    contentDescription = null,
                    tint = BansifyPastelPalette.Peach.onContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = "No additional extensions installed",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Browse official add-ons from addons.mozilla.org or import a signed .xpi package from your device.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun UserscriptsEmptyStateCard(isDark: Boolean) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("userscripts_empty_state_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BansifyPastelPalette.Mint.container),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Code,
                    contentDescription = null,
                    tint = BansifyPastelPalette.Mint.onContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "No userscripts installed",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Supports ==UserScript== headers (@match, @include, @exclude, @run-at) and GM_* APIs.",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun QuickAmoChip(
    label: String,
    slugUrl: String,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                BansifyFeedback.click()
                onClick(slugUrl)
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun ExtensionsDialogsHost(
    context: Context,
    extensionToRemove: WebExtension?,
    userscriptToRemove: UserscriptManager.InstalledUserscript?,
    editorTargetScript: UserscriptManager.InstalledUserscript?,
    editorInitialCode: String?,
    onDismissExtensionRemove: () -> Unit,
    onDismissUserscriptRemove: () -> Unit,
    onDismissEditor: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    extensionToRemove?.let { target ->
        val name = target.metaData?.name?.takeIf { it.isNotBlank() } ?: target.id
        AlertDialog(
            onDismissRequest = onDismissExtensionRemove,
            title = { Text("Remove \"$name\"?") },
            text = {
                Text("This will uninstall the extension and remove its stored data from GeckoView.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissExtensionRemove()
                        ExtensionManager.uninstall(context, target) { res ->
                            res.onFailure { e ->
                                onShowSnackbar(e.message ?: "Failed to remove extension")
                            }
                        }
                    },
                    modifier = Modifier.testTag("extension_remove_confirm_btn")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissExtensionRemove) {
                    Text("Cancel")
                }
            }
        )
    }

    userscriptToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissUserscriptRemove,
            title = { Text("Remove \"${target.name}\"?") },
            text = {
                Text("This will delete the userscript from Bansify Browser and stop running it on websites.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val scriptId = target.id
                        onDismissUserscriptRemove()
                        UserscriptManager.removeScript(context, scriptId)
                    },
                    modifier = Modifier.testTag("userscript_remove_confirm_btn")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUserscriptRemove) {
                    Text("Cancel")
                }
            }
        )
    }

    editorInitialCode?.let { initialCode ->
        val target = editorTargetScript
        UserscriptEditorDialog(
            title = if (target != null) "Edit \"${target.name}\"" else "New / Paste Userscript",
            initialCode = initialCode,
            onDismiss = onDismissEditor,
            onSave = { updatedCode ->
                if (target != null) {
                    UserscriptManager.updateScriptCode(context, target.id, updatedCode)
                        .onSuccess { onDismissEditor() }
                        .onFailure { err ->
                            onShowSnackbar(err.message ?: "Failed to update userscript")
                        }
                } else {
                    UserscriptManager.promptAndSaveScript(
                        context = context,
                        rawCode = updatedCode,
                        fileName = "custom.user.js",
                        requireConfirmation = false
                    ) { res ->
                        res.onSuccess { onDismissEditor() }
                            .onFailure { err ->
                                onShowSnackbar(err.message ?: "Failed to save userscript")
                            }
                    }
                }
            }
        )
    }
}
