package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.browser.gecko.TranslationEngineState
import com.bansify.browser.browser.gecko.TranslationLanguageInfo
import com.bansify.browser.browser.gecko.TranslationPlanner
import com.bansify.browser.ui.theme.SecureGreen
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslatePageSheet(
    tabTranslationState: TabTranslationState?,
    engineState: TranslationEngineState,
    pairDownloadSizeBytes: Long,
    onDismiss: () -> Unit,
    onSelectPair: (fromCode: String, toCode: String) -> Unit,
    onTranslate: (fromCode: String, toCode: String) -> Unit,
    onRestoreOriginal: () -> Unit,
    onRetryLoad: () -> Unit,
    onOpenLanguagePacks: () -> Unit
) {
    val deviceLang = remember { Locale.getDefault().language.ifBlank { "en" } }
    val sortedFrom = remember(engineState.fromLanguages, engineState.preferredLanguageCodes) {
        TranslationPlanner.sortLanguagesForPicker(engineState.fromLanguages, engineState.preferredLanguageCodes)
    }
    val sortedTo = remember(engineState.toLanguages, engineState.preferredLanguageCodes) {
        TranslationPlanner.sortLanguagesForPicker(engineState.toLanguages, engineState.preferredLanguageCodes)
    }

    var selectedFrom by remember(
        tabTranslationState?.detectedLanguageCode,
        tabTranslationState?.requestedFromLanguage,
        sortedFrom
    ) {
        val initial = TranslationPlanner.matchLanguageCode(
            tabTranslationState?.requestedFromLanguage ?: tabTranslationState?.detectedLanguageCode,
            sortedFrom
        ) ?: sortedFrom.firstOrNull()?.code.orEmpty()
        mutableStateOf(initial)
    }

    var selectedTo by remember(
        selectedFrom,
        tabTranslationState?.requestedToLanguage,
        engineState.preferredLanguageCodes,
        sortedTo,
        deviceLang
    ) {
        val initial = TranslationPlanner.resolveDefaultTargetLanguage(
            detectedFromCode = selectedFrom,
            requestedToCode = tabTranslationState?.requestedToLanguage,
            preferredCodes = engineState.preferredLanguageCodes,
            availableTo = sortedTo,
            deviceLanguageTag = deviceLang
        ).orEmpty()
        mutableStateOf(initial)
    }

    var pickerMode by remember { mutableStateOf<LanguagePickerMode?>(null) }

    LaunchedEffect(selectedFrom, selectedTo, engineState.isSupported) {
        if (engineState.isSupported == true && selectedFrom.isNotBlank() && selectedTo.isNotBlank()) {
            onSelectPair(selectedFrom, selectedTo)
        }
    }

    val fromLabel = TranslationPlanner.resolveDisplayName(selectedFrom, sortedFrom)
    val toLabel = TranslationPlanner.resolveDisplayName(selectedTo, sortedTo)
    val isTranslating = tabTranslationState?.isTranslating == true
    val isTranslated = tabTranslationState?.isTranslated == true
    val isSameLang = selectedFrom.isNotBlank() && selectedTo.isNotBlank() &&
        TranslationPlanner.normalizeBaseCode(selectedFrom) == TranslationPlanner.normalizeBaseCode(selectedTo)
    val canTranslate = engineState.isSupported == true &&
        selectedFrom.isNotBlank() &&
        selectedTo.isNotBlank() &&
        !isSameLang &&
        !isTranslating

    val quickTargets = remember(sortedTo, selectedFrom) {
        val fromBase = TranslationPlanner.normalizeBaseCode(selectedFrom)
        sortedTo.filter { TranslationPlanner.normalizeBaseCode(it.code) != fromBase }.take(5)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("translate_page_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.translate_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = SecureGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.translate_privacy_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = SecureGreen,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("translate_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_translate_close)
                    )
                }
            }

            if (isTranslated) {
                val targetName = TranslationPlanner.resolveDisplayName(
                    tabTranslationState?.requestedToLanguage,
                    sortedTo
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SecureGreen.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translate_active_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = SecureGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.translate_translated_badge_fmt, targetName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            when {
                engineState.isCheckingSupport || engineState.isLoadingLanguages -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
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
                }

                engineState.isSupported == false -> {
                    TranslateNoticeBanner(
                        message = stringResource(R.string.translate_engine_unsupported),
                        isError = true,
                        testTag = "translate_unsupported_banner"
                    )
                }

                engineState.errorMessage != null && sortedFrom.isEmpty() -> {
                    TranslateNoticeBanner(
                        message = engineState.errorMessage,
                        isError = true,
                        testTag = "translate_error_banner",
                        onRetry = onRetryLoad
                    )
                }

                else -> {
                    if (!tabTranslationState?.detectedLanguageCode.isNullOrBlank()) {
                        val detectedLabel = TranslationPlanner.resolveDisplayName(
                            tabTranslationState?.detectedLanguageCode,
                            sortedFrom
                        )
                        Text(
                            text = stringResource(R.string.translate_detected_fmt, detectedLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LanguageSelectorCard(
                            label = stringResource(R.string.translate_from_label),
                            value = fromLabel,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("translate_from_selector"),
                            onClick = { if (sortedFrom.isNotEmpty()) pickerMode = LanguagePickerMode.FROM }
                        )
                        val canSwap = selectedFrom.isNotBlank() && selectedTo.isNotBlank() &&
                            sortedFrom.any { it.code.equals(selectedTo, ignoreCase = true) } &&
                            sortedTo.any { it.code.equals(selectedFrom, ignoreCase = true) }
                        IconButton(
                            onClick = {
                                val prevFrom = selectedFrom
                                selectedFrom = selectedTo
                                selectedTo = prevFrom
                            },
                            enabled = canSwap && !isTranslating,
                            modifier = Modifier.testTag("translate_swap_button")
                        ) {
                            Icon(
                                imageVector = if (canSwap) Icons.Outlined.SwapHoriz else Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = stringResource(R.string.cd_translate_swap_languages),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LanguageSelectorCard(
                            label = stringResource(R.string.translate_to_label),
                            value = toLabel,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("translate_to_selector"),
                            onClick = { if (sortedTo.isNotEmpty()) pickerMode = LanguagePickerMode.TO }
                        )
                    }

                    if (quickTargets.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickTargets.forEach { lang ->
                                FilterChip(
                                    selected = lang.code.equals(selectedTo, ignoreCase = true),
                                    onClick = { selectedTo = lang.code },
                                    enabled = !isTranslating,
                                    label = { Text(lang.displayName, maxLines = 1) },
                                    modifier = Modifier.testTag("translate_chip_${lang.code}")
                                )
                            }
                        }
                    }

                    if (pairDownloadSizeBytes > 0L && !isTranslating) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.translate_download_size_fmt,
                                        TranslationPlanner.formatSizeBytes(pairDownloadSizeBytes)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isTranslating) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translate_progress_container"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.translate_translating_status),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            tabTranslationState?.errorMessage?.takeIf { it.isNotBlank() && !isTranslating }?.let { err ->
                TranslateNoticeBanner(
                    message = err,
                    isError = true,
                    testTag = "translate_error_banner",
                    onRetry = if (canTranslate) ({ onTranslate(selectedFrom, selectedTo) }) else null
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isTranslated) {
                    OutlinedButton(
                        onClick = onRestoreOriginal,
                        enabled = !isTranslating,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("translate_show_original_button")
                    ) {
                        Text(stringResource(R.string.translate_action_show_original), maxLines = 1)
                    }
                }
                Button(
                    onClick = { onTranslate(selectedFrom, selectedTo) },
                    enabled = canTranslate,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("translate_confirm_button")
                ) {
                    Text(stringResource(R.string.translate_action_translate), maxLines = 1)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        onOpenLanguagePacks()
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("translate_manage_packs_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.translate_action_manage_packs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    pickerMode?.let { mode ->
        val list = if (mode == LanguagePickerMode.FROM) sortedFrom else sortedTo
        val currentCode = if (mode == LanguagePickerMode.FROM) selectedFrom else selectedTo
        LanguagePickerDialog(
            title = stringResource(
                if (mode == LanguagePickerMode.FROM) {
                    R.string.translate_picker_from_title
                } else {
                    R.string.translate_picker_to_title
                }
            ),
            languages = list,
            selectedCode = currentCode,
            onDismiss = { pickerMode = null },
            onSelect = { chosen ->
                if (mode == LanguagePickerMode.FROM) {
                    selectedFrom = chosen.code
                } else {
                    selectedTo = chosen.code
                }
                pickerMode = null
            }
        )
    }
}

private enum class LanguagePickerMode { FROM, TO }

@Composable
private fun LanguageSelectorCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun TranslateNoticeBanner(
    message: String,
    isError: Boolean,
    testTag: String,
    onRetry: (() -> Unit)? = null
) {
    val bg = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val fg = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("translate_retry_button")
                ) {
                    Text(stringResource(R.string.translate_action_retry), color = fg)
                }
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    title: String,
    languages: List<TranslationLanguageInfo>,
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelect: (TranslationLanguageInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(languages, query) {
        if (query.isBlank()) {
            languages
        } else {
            val q = query.trim().lowercase(Locale.ROOT)
            languages.filter {
                it.displayName.lowercase(Locale.ROOT).contains(q) ||
                    it.code.lowercase(Locale.ROOT).contains(q)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.translate_picker_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translate_picker_search")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.translate_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(filtered, key = { it.code }) { lang ->
                            val isSelected = lang.code.equals(selectedCode, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelect(lang) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                    .testTag("translate_option_${lang.code}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = lang.code.uppercase(Locale.ROOT),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_close_button))
            }
        }
    )
}
