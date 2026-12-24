package com.bansify.browser.viewmodel

import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.browser.gecko.TabTranslationState
import com.bansify.browser.browser.gecko.TranslationPlanner
import com.bansify.browser.data.BrowserTab
import java.util.Locale
import kotlinx.coroutines.flow.update

/**
 * ViewModel actions for GeckoView 162's built-in on-device page translation and
 * offline language model pack management.
 */

fun BrowserViewModel.openTranslateSheet() {
    val tab = activeTab.value
    if (tab.isNewTab || !TranslationPlanner.isTranslatableUrl(tab.url)) {
        showSnackbar("Open a website to translate this page")
        return
    }
    _translateSheetVisible.value = true
    _pendingPairDownloadSizeBytes.value = 0L
    refreshTranslationData(includeModels = false)
}

fun BrowserViewModel.dismissTranslateSheet() {
    _translateSheetVisible.value = false
    _pendingPairDownloadSizeBytes.value = 0L
}

fun BrowserViewModel.onOfferTranslate(tabId: String) {
    val currentUrl = _tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
    _translationStates.update { map ->
        val existing = map[tabId] ?: TabTranslationState(tabId = tabId, pageUrl = currentUrl)
        map + (tabId to existing.copy(pageUrl = currentUrl.ifBlank { existing.pageUrl }, offerPending = true))
    }
}

fun BrowserViewModel.onTranslationStateChanged(tabId: String, incoming: TabTranslationState) {
    val currentUrl = _tabs.value.firstOrNull { it.id == tabId }?.url.orEmpty()
    _translationStates.update { map ->
        val existing = map[tabId]
        val merged = incoming.copy(
            pageUrl = incoming.pageUrl.ifBlank { currentUrl.ifBlank { existing?.pageUrl.orEmpty() } },
            detectedLanguageCode = incoming.detectedLanguageCode ?: existing?.detectedLanguageCode,
            isDetectedLanguageSupported = if (incoming.detectedLanguageCode != null) {
                incoming.isDetectedLanguageSupported
            } else {
                existing?.isDetectedLanguageSupported == true
            },
            userPreferredLangTag = incoming.userPreferredLangTag ?: existing?.userPreferredLangTag,
            offerPending = if (incoming.hasVisibleChange || incoming.isTranslating) false else (existing?.offerPending == true)
        )
        map + (tabId to merged)
    }
}

fun BrowserViewModel.refreshTranslationData(includeModels: Boolean = true) {
    if (!translationController.isRuntimeReady()) {
        _translationEngineState.update {
            it.copy(
                isCheckingSupport = false,
                isLoadingLanguages = false,
                isLoadingModels = false,
                errorMessage = "Open a webpage first to initialize on-device translation."
            )
        }
        return
    }
    _translationEngineState.update {
        it.copy(
            isCheckingSupport = true,
            isLoadingLanguages = true,
            isLoadingModels = includeModels,
            errorMessage = null
        )
    }
    translationController.checkEngineSupport(
        onResult = { supported ->
            _translationEngineState.update {
                it.copy(isSupported = supported, isCheckingSupport = false, errorMessage = null)
            }
            if (!supported) {
                _translationEngineState.update {
                    it.copy(isLoadingLanguages = false, isLoadingModels = false)
                }
                return@checkEngineSupport
            }
            translationController.loadPreferredLanguages { preferred ->
                _translationEngineState.update { it.copy(preferredLanguageCodes = preferred) }
            }
            translationController.loadSupportedLanguages(
                onResult = { fromList, toList ->
                    _translationEngineState.update {
                        it.copy(
                            isLoadingLanguages = false,
                            fromLanguages = fromList,
                            toLanguages = toList,
                            errorMessage = null
                        )
                    }
                    refreshSuggestedPairSizeForActiveTab()
                },
                onError = { msg ->
                    _translationEngineState.update {
                        it.copy(isLoadingLanguages = false, errorMessage = msg)
                    }
                }
            )
            if (includeModels) {
                refreshTranslationModelsOnly()
            }
        },
        onError = { msg ->
            _translationEngineState.update {
                it.copy(
                    isCheckingSupport = false,
                    isLoadingLanguages = false,
                    isLoadingModels = false,
                    errorMessage = msg
                )
            }
        }
    )
}

fun BrowserViewModel.refreshTranslationModelsOnly() {
    if (!translationController.isRuntimeReady()) return
    _translationEngineState.update { it.copy(isLoadingModels = true) }
    translationController.loadModelStates(
        onResult = { models ->
            _translationEngineState.update {
                it.copy(isLoadingModels = false, models = models, errorMessage = null)
            }
        },
        onError = { msg ->
            _translationEngineState.update {
                it.copy(isLoadingModels = false, errorMessage = msg)
            }
        }
    )
}

fun BrowserViewModel.checkTranslationPairSize(fromLanguage: String, toLanguage: String) {
    if (fromLanguage.isBlank() || toLanguage.isBlank() || fromLanguage.equals(toLanguage, ignoreCase = true)) {
        _pendingPairDownloadSizeBytes.value = 0L
        return
    }
    translationController.checkPairDownloadSize(fromLanguage, toLanguage) { size ->
        _pendingPairDownloadSizeBytes.value = size
    }
}

private fun BrowserViewModel.refreshSuggestedPairSizeForActiveTab() {
    val tab = activeTab.value
    val tabState = _translationStates.value[tab.id]
    val engine = _translationEngineState.value
    val fromCode = TranslationPlanner.matchLanguageCode(tabState?.detectedLanguageCode, engine.fromLanguages)
        ?: return
    val toCode = TranslationPlanner.resolveDefaultTargetLanguage(
        detectedFromCode = fromCode,
        requestedToCode = tabState?.requestedToLanguage,
        preferredCodes = engine.preferredLanguageCodes,
        availableTo = engine.toLanguages,
        deviceLanguageTag = Locale.getDefault().language
    ) ?: return
    checkTranslationPairSize(fromCode, toCode)
}

fun BrowserViewModel.translateActiveTab(fromLanguage: String, toLanguage: String) {
    val tab: BrowserTab = activeTab.value
    val session = GeckoSessionRegistry.getSession(tab.id)
    if (session == null || !session.isOpen) {
        showSnackbar("Wait for the page to finish loading, then try again")
        return
    }
    if (fromLanguage.isBlank() || toLanguage.isBlank()) {
        showSnackbar("Select both source and target languages")
        return
    }
    if (TranslationPlanner.normalizeBaseCode(fromLanguage) == TranslationPlanner.normalizeBaseCode(toLanguage)) {
        showSnackbar("Choose a different target language")
        return
    }
    _translationStates.update { map ->
        val existing = map[tab.id] ?: TabTranslationState(tabId = tab.id, pageUrl = tab.url)
        map + (
            tab.id to existing.copy(
                pageUrl = tab.url,
                requestedFromLanguage = fromLanguage,
                requestedToLanguage = toLanguage,
                isTranslating = true,
                errorMessage = null,
                offerPending = false
            )
        )
    }
    translationController.translateSession(
        session = session,
        fromLanguage = fromLanguage,
        toLanguage = toLanguage,
        downloadModel = true,
        onSuccess = {
            _pendingPairDownloadSizeBytes.value = 0L
            _translationStates.update { map ->
                val existing = map[tab.id] ?: TabTranslationState(tabId = tab.id, pageUrl = tab.url)
                map + (
                    tab.id to existing.copy(
                        isTranslating = false,
                        hasVisibleChange = true,
                        requestedFromLanguage = fromLanguage,
                        requestedToLanguage = toLanguage,
                        errorMessage = null
                    )
                )
            }
            val targetName = TranslationPlanner.resolveDisplayName(
                toLanguage,
                _translationEngineState.value.toLanguages
            )
            showSnackbar("Translated to $targetName (on-device)")
        },
        onError = { msg ->
            _translationStates.update { map ->
                val existing = map[tab.id] ?: TabTranslationState(tabId = tab.id, pageUrl = tab.url)
                map + (tab.id to existing.copy(isTranslating = false, errorMessage = msg))
            }
        }
    )
}

fun BrowserViewModel.restoreActiveTabOriginal() {
    val tab = activeTab.value
    val session = GeckoSessionRegistry.getSession(tab.id)
    if (session == null || !session.isOpen) {
        showSnackbar("Couldn't access this tab to restore the original page")
        return
    }
    _translationStates.update { map ->
        val existing = map[tab.id] ?: return@update map
        map + (tab.id to existing.copy(isTranslating = true, errorMessage = null))
    }
    translationController.restoreOriginalPage(
        session = session,
        onSuccess = {
            _translationStates.update { map ->
                val existing = map[tab.id] ?: return@update map
                map + (
                    tab.id to existing.copy(
                        requestedFromLanguage = null,
                        requestedToLanguage = null,
                        hasVisibleChange = false,
                        isTranslating = false,
                        errorMessage = null
                    )
                )
            }
            showSnackbar("Restored original page")
        },
        onError = { msg ->
            _translationStates.update { map ->
                val existing = map[tab.id] ?: return@update map
                map + (tab.id to existing.copy(isTranslating = false, errorMessage = msg))
            }
        }
    )
}

fun BrowserViewModel.downloadTranslationModel(languageCode: String) {
    if (languageCode.isBlank() || languageCode in _activeModelOperationLangs.value) return
    _activeModelOperationLangs.update { it + languageCode }
    translationController.manageLanguageModel(
        languageCode = languageCode,
        download = true,
        allLanguages = false,
        onSuccess = {
            _activeModelOperationLangs.update { it - languageCode }
            val name = TranslationPlanner.resolveDisplayName(
                languageCode,
                _translationEngineState.value.models.map { it.language }
            )
            showSnackbar("Downloaded $name language pack")
            refreshTranslationModelsOnly()
        },
        onError = { msg ->
            _activeModelOperationLangs.update { it - languageCode }
            showSnackbar(msg)
        }
    )
}

fun BrowserViewModel.deleteTranslationModel(languageCode: String) {
    if (languageCode.isBlank() || languageCode in _activeModelOperationLangs.value) return
    _activeModelOperationLangs.update { it + languageCode }
    translationController.manageLanguageModel(
        languageCode = languageCode,
        download = false,
        allLanguages = false,
        onSuccess = {
            _activeModelOperationLangs.update { it - languageCode }
            val name = TranslationPlanner.resolveDisplayName(
                languageCode,
                _translationEngineState.value.models.map { it.language }
            )
            showSnackbar("Removed $name language pack")
            refreshTranslationModelsOnly()
        },
        onError = { msg ->
            _activeModelOperationLangs.update { it - languageCode }
            showSnackbar(msg)
        }
    )
}

fun BrowserViewModel.deleteAllTranslationModels() {
    val allKey = "__all__"
    if (allKey in _activeModelOperationLangs.value) return
    _activeModelOperationLangs.update { it + allKey }
    translationController.manageLanguageModel(
        languageCode = null,
        download = false,
        allLanguages = true,
        onSuccess = {
            _activeModelOperationLangs.update { it - allKey }
            showSnackbar("Removed all offline language packs")
            refreshTranslationModelsOnly()
        },
        onError = { msg ->
            _activeModelOperationLangs.update { it - allKey }
            showSnackbar(msg)
        }
    )
}
