package com.bansify.browser.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.browser.gecko.TranslationModelInfo
import com.bansify.browser.browser.gecko.TranslationPlanner
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.theme.SecureGreen
import java.util.Locale

@Composable
fun TranslationModelsSettingsSection(
    engineState: TranslationEngineState,
    activeOperationLangs: Set<String>,
    onRefresh: () -> Unit,
    onDownloadModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onDeleteAllModels: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val downloaded = remember(engineState.models, query) {
        filterModels(engineState.downloadedModels, query)
    }
    val available = remember(engineState.models, query) {
        filterModels(engineState.availableModels, query)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("translation_settings_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SecureGreen.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = SecureGreen,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.translate_privacy_badge),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.translate_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(
                    R.string.translation_models_summary_fmt,
                    engineState.downloadedModels.size,
                    TranslationPlanner.formatSizeBytes(engineState.totalDownloadedBytes)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (engineState.downloadedModels.isNotEmpty()) {
                    TextButton(
                        onClick = { showDeleteAllConfirm = true },
                        enabled = "__all__" !in activeOperationLangs,
                        modifier = Modifier.testTag("translation_delete_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.translation_models_delete_all),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !engineState.isLoadingModels,
                    modifier = Modifier.testTag("translation_refresh_models_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_translate_refresh_models)
                    )
                }
            }
        }

        if (engineState.isLoadingModels && engineState.models.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.translate_loading_languages),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (engineState.isSupported == false) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.translate_engine_unsupported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else if (engineState.errorMessage != null && engineState.models.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = engineState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.translation_models_refresh))
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.translate_picker_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("translation_models_search_input")
            )

            ExpressiveSettingsSectionTitle(stringResource(R.string.translation_models_downloaded_section))
            if (downloaded.isEmpty()) {
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    Text(
                        text = stringResource(R.string.translation_models_none_downloaded),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                downloaded.forEachIndexed { idx, model ->
                    TranslationModelRow(
                        index = idx,
                        totalCount = downloaded.size,
                        model = model,
                        isBusy = model.language.code in activeOperationLangs || "__all__" in activeOperationLangs,
                        onAction = { onDeleteModel(model.language.code) }
                    )
                }
            }

            if (available.isNotEmpty()) {
                ExpressiveSettingsSectionTitle(stringResource(R.string.translation_models_available_section))
                available.forEachIndexed { idx, model ->
                    TranslationModelRow(
                        index = idx,
                        totalCount = available.size,
                        model = model,
                        isBusy = model.language.code in activeOperationLangs,
                        onAction = { onDownloadModel(model.language.code) }
                    )
                }
            }
        }
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text(stringResource(R.string.translation_models_delete_all_title)) },
            text = { Text(stringResource(R.string.translation_models_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAllModels()
                    },
                    modifier = Modifier.testTag("translation_delete_all_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.translation_models_delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text(stringResource(R.string.translation_models_cancel))
                }
            }
        )
    }
}

@Composable
private fun TranslationModelRow(
    index: Int,
    totalCount: Int,
    model: TranslationModelInfo,
    isBusy: Boolean,
    onAction: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("translation_model_row_${model.language.code}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.language.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append(model.language.code.uppercase(Locale.ROOT))
                        if (model.sizeBytes > 0L) {
                            append(" · ")
                            append(TranslationPlanner.formatSizeBytes(model.sizeBytes))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp
                )
            } else if (model.isDownloaded) {
                IconButton(
                    onClick = onAction,
                    modifier = Modifier.testTag("translation_delete_pack_${model.language.code}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(
                            R.string.cd_translate_delete_pack_fmt,
                            model.language.displayName
                        ),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                IconButton(
                    onClick = onAction,
                    modifier = Modifier.testTag("translation_download_pack_${model.language.code}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(
                            R.string.cd_translate_download_pack_fmt,
                            model.language.displayName
                        ),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun filterModels(models: List<TranslationModelInfo>, query: String): List<TranslationModelInfo> {
    if (query.isBlank()) return models
    val q = query.trim().lowercase(Locale.ROOT)
    return models.filter {
        it.language.displayName.lowercase(Locale.ROOT).contains(q) ||
            it.language.code.lowercase(Locale.ROOT).contains(q)
    }
}
