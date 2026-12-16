package com.bansify.browser.viewmodel

import android.webkit.WebView
import androidx.lifecycle.viewModelScope
import com.bansify.browser.R
import com.bansify.browser.browser.PageTranslationState
import com.bansify.browser.browser.PageTranslator
import com.bansify.browser.browser.SupportedTranslationLanguage
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab
import com.bansify.browser.data.ReadingModeContent
import java.net.URLEncoder
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- QR Code Scanner, Translate, Reading Mode & Tab Groups ---

fun BrowserViewModel.setQrScannerVisible(visible: Boolean) {
    _showQrScannerSheet.value = visible
}

fun BrowserViewModel.setTranslateSheetVisible(visible: Boolean) {
    _showTranslateSheet.value = visible
}

fun BrowserViewModel.prepareTranslateSheet(webView: WebView?) {
    val tab = activeTab.value
    if (tab.isNewTab) return
    _showTranslateSheet.value = true
    if (!settings.value.offerTranslatePages) {
        updateTranslationState(tab.id) {
            it.copy(isDetecting = false, errorMessage = getString(R.string.translate_disabled_in_settings))
        }
        return
    }
    if (webView == null || !settings.value.javascriptEnabled) return

    updateTranslationState(tab.id) {
        it.copy(isDetecting = true, errorMessage = null)
    }
    viewModelScope.launch {
        val rawPayload = runCatching {
            PageTranslator.evaluateJs(webView, PageTranslator.COLLECT_TEXT_NODES_JS)
        }.getOrNull()
        val extracted = PageTranslator.parseExtractedPayload(rawPayload)
        val detected = PageTranslator.detectLanguageCode(extracted.sample, extracted.langAttr)
        val defaultTarget = if (detected == "hi") "en" else "hi"
        updateTranslationState(tab.id) { current ->
            current.copy(
                detectedLanguageCode = detected,
                targetLanguageCode = if (current.isTranslated) current.targetLanguageCode else defaultTarget,
                isDetecting = false,
                totalCount = extracted.texts.size
            )
        }
    }
}

fun BrowserViewModel.selectTranslationTargetLanguage(targetCode: String) {
    val tabId = activeTab.value.id
    updateTranslationState(tabId) {
        it.copy(targetLanguageCode = targetCode, errorMessage = null)
    }
}

fun BrowserViewModel.translateActivePageOnDevice(webView: WebView?, targetLangCode: String) {
    val tab = activeTab.value
    if (tab.isNewTab) return
    if (!settings.value.offerTranslatePages) {
        updateTranslationState(tab.id) {
            it.copy(errorMessage = getString(R.string.translate_disabled_in_settings))
        }
        return
    }
    if (!settings.value.javascriptEnabled) {
        updateTranslationState(tab.id) {
            it.copy(errorMessage = getString(R.string.translate_js_disabled_message))
        }
        return
    }
    if (webView == null) {
        // GeckoView tab: translate cleanly via Google Translate proxy URL and allow restoring original URL.
        val encoded = URLEncoder.encode(tab.url, "UTF-8")
        val translateUrl = "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
        val targetDisplay = SupportedTranslationLanguage.fromCode(targetLangCode)?.englishName ?: targetLangCode
        geckoOriginalUrlsBeforeTranslate[tab.id] = tab.url
        updateTranslationState(tab.id) {
            it.copy(
                targetLanguageCode = targetLangCode,
                isDetecting = false,
                isDownloadingModel = false,
                isTranslating = false,
                isTranslated = true,
                errorMessage = null
            )
        }
        _showTranslateSheet.value = false
        openUrlInActiveTab(translateUrl)
        showSnackbar(
            message = getString(R.string.snackbar_page_translated_fmt, targetDisplay),
            actionLabel = getString(R.string.translate_show_original),
            onAction = { restoreOriginalPage(null) }
        )
        return
    }

    val targetLang = SupportedTranslationLanguage.fromCode(targetLangCode)
    if (targetLang != null && !targetLang.isOnDeviceModelSupported) {
        updateTranslationState(tab.id) {
            it.copy(
                targetLanguageCode = targetLangCode,
                errorMessage = getString(
                    R.string.translate_model_unsupported_error_fmt,
                    targetLang.englishName
                )
            )
        }
        return
    }

    viewModelScope.launch {
        updateTranslationState(tab.id) {
            it.copy(
                targetLanguageCode = targetLangCode,
                isDetecting = false,
                isDownloadingModel = true,
                isTranslating = false,
                errorMessage = null
            )
        }

        val rawPayload = runCatching {
            PageTranslator.evaluateJs(webView, PageTranslator.COLLECT_TEXT_NODES_JS)
        }.getOrNull()
        val extracted = PageTranslator.parseExtractedPayload(rawPayload)
        if (extracted.texts.isEmpty()) {
            updateTranslationState(tab.id) {
                it.copy(
                    isDownloadingModel = false,
                    isTranslating = false,
                    errorMessage = getString(R.string.translate_no_text_found_error)
                )
            }
            return@launch
        }

        val detectedSource = PageTranslator.detectLanguageCode(extracted.sample, extracted.langAttr)
        val sourceForModel = if (detectedSource.equals(targetLangCode, ignoreCase = true)) {
            if (targetLangCode.equals("en", ignoreCase = true)) "hi" else "en"
        } else {
            detectedSource
        }

        val translator = PageTranslator.createTranslator(sourceForModel, targetLangCode)
        if (translator == null) {
            updateTranslationState(tab.id) {
                it.copy(
                    isDownloadingModel = false,
                    isTranslating = false,
                    errorMessage = getString(
                        R.string.translate_model_unsupported_error_fmt,
                        targetLang?.englishName ?: targetLangCode
                    )
                )
            }
            return@launch
        }

        try {
            val downloadResult = runCatching {
                PageTranslator.downloadModelIfNeeded(translator)
            }
            if (downloadResult.isFailure) {
                updateTranslationState(tab.id) {
                    it.copy(
                        isDownloadingModel = false,
                        isTranslating = false,
                        errorMessage = getString(R.string.translate_model_unavailable_notice)
                    )
                }
                return@launch
            }

            val texts = extracted.texts
            updateTranslationState(tab.id) {
                it.copy(
                    detectedLanguageCode = detectedSource,
                    isDownloadingModel = false,
                    isTranslating = true,
                    translatedCount = 0,
                    totalCount = texts.size,
                    errorMessage = null
                )
            }

            val initialUrl = tab.url
            val batchSize = 20
            var startIndex = 0
            while (startIndex < texts.size) {
                val liveTab = _tabs.value.firstOrNull { it.id == tab.id }
                if (liveTab == null || liveTab.url != initialUrl) {
                    return@launch
                }
                val end = (startIndex + batchSize).coerceAtMost(texts.size)
                val slice = texts.subList(startIndex, end)
                val translatedBatch = slice.map { segment ->
                    runCatching { PageTranslator.translateText(translator, segment) }
                        .getOrDefault(segment)
                }
                val liveAfterTranslate = _tabs.value.firstOrNull { it.id == tab.id }
                if (liveAfterTranslate == null || liveAfterTranslate.url != initialUrl) {
                    return@launch
                }
                val applyScript = PageTranslator.buildApplyTranslationsBatchJs(
                    startIndex = startIndex,
                    translatedBatch = translatedBatch
                )
                runCatching { PageTranslator.evaluateJs(webView, applyScript) }
                startIndex = end
                updateTranslationState(tab.id) {
                    it.copy(translatedCount = startIndex)
                }
            }

            val targetDisplay = targetLang?.englishName ?: targetLangCode
            updateTranslationState(tab.id) {
                it.copy(
                    isTranslating = false,
                    isTranslated = true,
                    translatedCount = texts.size
                )
            }
            _showTranslateSheet.value = false
            showSnackbar(
                message = getString(R.string.snackbar_page_translated_fmt, targetDisplay),
                actionLabel = getString(R.string.translate_show_original),
                onAction = { restoreOriginalPage(webView) }
            )
        } finally {
            runCatching { translator.close() }
        }
    }
}

private val geckoOriginalUrlsBeforeTranslate = java.util.concurrent.ConcurrentHashMap<String, String>()

fun BrowserViewModel.restoreOriginalPage(webView: WebView?) {
    val tab = activeTab.value
    if (webView == null) {
        val originalUrl = geckoOriginalUrlsBeforeTranslate.remove(tab.id)
        updateTranslationState(tab.id) {
            it.copy(
                isTranslated = false,
                isTranslating = false,
                isDownloadingModel = false,
                translatedCount = 0,
                errorMessage = null
            )
        }
        _showTranslateSheet.value = false
        if (!originalUrl.isNullOrBlank()) {
            openUrlInActiveTab(originalUrl)
        }
        showSnackbar(getString(R.string.snackbar_restored_original_page))
        return
    }
    viewModelScope.launch {
        runCatching {
            PageTranslator.evaluateJs(webView, PageTranslator.RESTORE_ORIGINAL_JS)
        }
        updateTranslationState(tab.id) {
            it.copy(
                isTranslated = false,
                isTranslating = false,
                isDownloadingModel = false,
                translatedCount = 0,
                errorMessage = null
            )
        }
        _showTranslateSheet.value = false
        showSnackbar(getString(R.string.snackbar_restored_original_page))
    }
}

@Deprecated("Replaced by on-device ML Kit translation via translateActivePageOnDevice")
fun BrowserViewModel.translateActivePage(targetLangCode: String, targetLangName: String) {
    val tab = activeTab.value
    _showTranslateSheet.value = false
    if (tab.isNewTab) return
    val encoded = URLEncoder.encode(tab.url, "UTF-8")
    val translateUrl = "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
    openUrlInActiveTab(translateUrl)
    showSnackbar(getString(R.string.snackbar_page_translated_fmt, targetLangName))
}

internal fun BrowserViewModel.updateTranslationState(
    tabId: String,
    transform: (PageTranslationState) -> PageTranslationState
) {
    _translationStates.update { map ->
        val current = map[tabId] ?: PageTranslationState(tabId = tabId)
        map + (tabId to transform(current))
    }
}

internal fun BrowserViewModel.clearTranslationState(tabId: String) {
    _translationStates.update { it - tabId }
}

fun BrowserViewModel.showReadingMode(content: ReadingModeContent) {
    _readingModeContent.value = content
}

fun BrowserViewModel.closeReadingMode() {
    _readingModeContent.value = null
}

fun BrowserViewModel.addActiveTabToNewGroup() {
    val tab = activeTab.value
    val existingNames = _tabs.value.mapNotNull { it.groupName }.toSet()
    var candidateLabel = getString(R.string.tab_group_name_fmt, groupCounter)
    while (existingNames.contains(candidateLabel)) {
        groupCounter++
        candidateLabel = getString(R.string.tab_group_name_fmt, groupCounter)
    }
    val color = groupColors[(groupCounter - 1) % groupColors.size]
    groupCounter++
    updateTab(tab.id) {
        it.copy(groupName = candidateLabel, groupColor = color)
    }
    persistNormalTabs()
    showSnackbar(
        message = getString(R.string.snackbar_added_to_group_fmt, candidateLabel),
        actionLabel = getString(R.string.action_view_tabs),
        onAction = { openOverlay(BrowserOverlay.TabSwitcher(showIncognito = tab.isIncognito)) }
    )
}

fun BrowserViewModel.assignTabToGroup(tabId: String, groupName: String, groupColor: Long? = null) {
    val cleanName = groupName.trim()
    if (cleanName.isBlank()) return
    val resolvedColor = groupColor
        ?: _tabs.value.firstOrNull { it.groupName == cleanName }?.groupColor
        ?: groupColors[(groupCounter - 1) % groupColors.size]
    updateTab(tabId) {
        it.copy(groupName = cleanName, groupColor = resolvedColor)
    }
    persistNormalTabs()
}

fun BrowserViewModel.createTabGroupWithTabs(tabIds: List<String>, groupName: String, groupColor: Long) {
    val cleanName = groupName.trim()
    if (cleanName.isBlank() || tabIds.isEmpty()) return
    val targetSet = tabIds.toSet()
    _tabs.update { list ->
        list.map { tab ->
            if (targetSet.contains(tab.id)) {
                tab.copy(groupName = cleanName, groupColor = groupColor)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.createNewTabInGroup(groupName: String, groupColor: Long, isIncognito: Boolean) {
    val cleanName = groupName.trim()
    if (cleanName.isBlank()) return
    val currentSettings = settings.value
    val newTab = BrowserTab(
        url = BrowserTab.NEW_TAB_URL,
        title = if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab),
        isIncognito = isIncognito,
        isDesktopSite = currentSettings.defaultDesktopSite,
        groupName = cleanName,
        groupColor = groupColor
    )
    _tabs.update { it + newTab }
    _activeTabId.value = newTab.id
    _overlay.value = BrowserOverlay.None
    _findInPage.value = com.bansify.browser.data.FindInPageState()
    _readingModeContent.value = null
    com.bansify.browser.feedback.BansifyFeedback.event(
        com.bansify.browser.feedback.SoundEvent.TAB_OPEN,
        isIncognito = isIncognito
    )
    persistNormalTabs()
}

fun BrowserViewModel.renameTabGroup(oldName: String, newName: String, isIncognito: Boolean) {
    val cleanNew = newName.trim()
    if (cleanNew.isBlank() || cleanNew == oldName) return
    _tabs.update { list ->
        list.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == oldName) {
                tab.copy(groupName = cleanNew)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.recolorTabGroup(groupName: String, newColor: Long, isIncognito: Boolean) {
    _tabs.update { list ->
        list.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                tab.copy(groupColor = newColor)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.removeTabFromGroup(tabId: String) {
    updateTab(tabId) { it.copy(groupName = null, groupColor = null) }
    persistNormalTabs()
}

fun BrowserViewModel.ungroupAllInGroup(groupName: String, isIncognito: Boolean) {
    _tabs.update { list ->
        list.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                tab.copy(groupName = null, groupColor = null)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.closeTabGroup(groupName: String, isIncognito: Boolean) {
    val toClose = _tabs.value.filter { it.isIncognito == isIncognito && it.groupName == groupName }
    if (toClose.isEmpty()) return
    val closeIds = toClose.map { it.id }.toSet()
    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list ->
                listOf(ClosedTab(title = tab.title, url = tab.url)) + list
            }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
        _destroyedTabIds.tryEmit(tab.id)
        viewModelScope.launch { thumbnails.delete(tab.id) }
    }
    val remaining = _tabs.value.filterNot { closeIds.contains(it.id) }
    if (remaining.isEmpty()) {
        val fresh = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
    } else {
        _tabs.value = remaining
        if (closeIds.contains(_activeTabId.value)) {
            val sameMode = remaining.lastOrNull { it.isIncognito == isIncognito }
            _activeTabId.value = (sameMode ?: remaining.last()).id
        }
    }
    persistNormalTabs()
}

