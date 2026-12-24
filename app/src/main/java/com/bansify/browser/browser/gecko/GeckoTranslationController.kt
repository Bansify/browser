package com.bansify.browser.browser.gecko

import android.util.Log
import kotlinx.coroutines.CancellationException
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.TranslationsController

/**
 * Thin, plain-class wrapper around Mozilla GeckoView 162's built-in on-device
 * [TranslationsController] API (`RuntimeTranslation` + `SessionTranslation`).
 *
 * - Zero cloud uploads: all translation runs on-device after lazily fetching language packs.
 * - Zero APK bloat: uses the engine already bundled in GeckoView 162.
 * - All `RuntimeTranslation` calls check [GeckoRuntimeProvider.isInitialized] so callers
 *   never crash when the Gecko runtime is not yet started.
 */
class GeckoTranslationController(
    private val runtimeReadyProvider: () -> Boolean = { GeckoRuntimeProvider.isInitialized }
) {
    private val tag = "GeckoTranslationCtrl"

    fun isRuntimeReady(): Boolean = runtimeReadyProvider()

    fun checkEngineSupport(
        onResult: (Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isRuntimeReady()) {
            onError("Open a webpage first to initialize the on-device translation engine.")
            return
        }
        try {
            TranslationsController.RuntimeTranslation.isTranslationsEngineSupported().accept(
                { supported -> onResult(supported == true) },
                { err ->
                    Log.w(tag, "isTranslationsEngineSupported failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "isTranslationsEngineSupported threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    fun loadPreferredLanguages(onResult: (List<String>) -> Unit) {
        if (!isRuntimeReady()) {
            onResult(emptyList())
            return
        }
        try {
            TranslationsController.RuntimeTranslation.preferredLanguages().accept(
                { list -> onResult(list?.filter { it.isNotBlank() }.orEmpty()) },
                { err ->
                    Log.w(tag, "preferredLanguages failed", err)
                    onResult(emptyList())
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "preferredLanguages threw", t)
            onResult(emptyList())
        }
    }

    fun loadSupportedLanguages(
        onResult: (fromLanguages: List<TranslationLanguageInfo>, toLanguages: List<TranslationLanguageInfo>) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isRuntimeReady()) {
            onError("Open a webpage first to load supported languages.")
            return
        }
        try {
            TranslationsController.RuntimeTranslation.listSupportedLanguages().accept(
                { support ->
                    val from = support?.fromLanguages
                        ?.mapNotNull { lang ->
                            val code = lang.code?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            TranslationLanguageInfo(code, lang.localizedDisplayName?.takeIf { it.isNotBlank() } ?: code)
                        }
                        .orEmpty()
                    val to = support?.toLanguages
                        ?.mapNotNull { lang ->
                            val code = lang.code?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            TranslationLanguageInfo(code, lang.localizedDisplayName?.takeIf { it.isNotBlank() } ?: code)
                        }
                        .orEmpty()
                    onResult(from, to)
                },
                { err ->
                    Log.w(tag, "listSupportedLanguages failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "listSupportedLanguages threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    fun loadModelStates(
        onResult: (List<TranslationModelInfo>) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isRuntimeReady()) {
            onError("Open a webpage first to manage offline language packs.")
            return
        }
        try {
            TranslationsController.RuntimeTranslation.listModelDownloadStates().accept(
                { models ->
                    val mapped = models?.mapNotNull { model ->
                        val lang = model.language ?: return@mapNotNull null
                        val code = lang.code?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        TranslationModelInfo(
                            language = TranslationLanguageInfo(code, lang.localizedDisplayName?.takeIf { it.isNotBlank() } ?: code),
                            isDownloaded = model.isDownloaded == true,
                            sizeBytes = model.size.coerceAtLeast(0L)
                        )
                    }.orEmpty()
                    onResult(mapped)
                },
                { err ->
                    Log.w(tag, "listModelDownloadStates failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "listModelDownloadStates threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    fun checkPairDownloadSize(
        fromLanguage: String,
        toLanguage: String,
        onResult: (Long) -> Unit
    ) {
        if (!isRuntimeReady() || fromLanguage.isBlank() || toLanguage.isBlank() || fromLanguage.equals(toLanguage, ignoreCase = true)) {
            onResult(0L)
            return
        }
        try {
            TranslationsController.RuntimeTranslation.checkPairDownloadSize(fromLanguage, toLanguage).accept(
                { size -> onResult((size ?: 0L).coerceAtLeast(0L)) },
                { err ->
                    Log.w(tag, "checkPairDownloadSize($fromLanguage -> $toLanguage) failed", err)
                    onResult(0L)
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "checkPairDownloadSize threw", t)
            onResult(0L)
        }
    }

    fun manageLanguageModel(
        languageCode: String?,
        download: Boolean,
        allLanguages: Boolean = false,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isRuntimeReady()) {
            onError("Open a webpage first to manage offline language packs.")
            return
        }
        try {
            val builder = TranslationsController.RuntimeTranslation.ModelManagementOptions.Builder()
                .operation(
                    if (download) {
                        TranslationsController.RuntimeTranslation.DOWNLOAD
                    } else {
                        TranslationsController.RuntimeTranslation.DELETE
                    }
                )
                .operationLevel(
                    if (allLanguages) {
                        TranslationsController.RuntimeTranslation.ALL
                    } else {
                        TranslationsController.RuntimeTranslation.LANGUAGE
                    }
                )
            if (!allLanguages && !languageCode.isNullOrBlank()) {
                builder.languageToManage(languageCode)
            }
            TranslationsController.RuntimeTranslation.manageLanguageModel(builder.build()).accept(
                { _ -> onSuccess() },
                { err ->
                    Log.w(tag, "manageLanguageModel(download=$download, lang=$languageCode, all=$allLanguages) failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "manageLanguageModel threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    fun translateSession(
        session: GeckoSession,
        fromLanguage: String,
        toLanguage: String,
        downloadModel: Boolean = true,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val options = TranslationsController.SessionTranslation.TranslationOptions.Builder()
                .downloadModel(downloadModel)
                .build()
            val sessionTranslation = session.sessionTranslation
            if (sessionTranslation == null) {
                onError(TranslationPlanner.mapExceptionCodeToMessage(TranslationsController.TranslationsException.ERROR_ENGINE_NOT_SUPPORTED))
                return
            }
            sessionTranslation.translate(fromLanguage, toLanguage, options).accept(
                { _ -> onSuccess() },
                { err ->
                    Log.w(tag, "sessionTranslation.translate($fromLanguage -> $toLanguage) failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "sessionTranslation.translate threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    fun restoreOriginalPage(
        session: GeckoSession,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val sessionTranslation = session.sessionTranslation
            if (sessionTranslation == null) {
                onError(TranslationPlanner.mapExceptionCodeToMessage(TranslationsController.TranslationsException.ERROR_COULD_NOT_RESTORE))
                return
            }
            sessionTranslation.restoreOriginalPage().accept(
                { _ -> onSuccess() },
                { err ->
                    Log.w(tag, "sessionTranslation.restoreOriginalPage failed", err)
                    onError(TranslationPlanner.mapThrowableToMessage(err))
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException || t is VirtualMachineError) throw t
            Log.w(tag, "sessionTranslation.restoreOriginalPage threw", t)
            onError(TranslationPlanner.mapThrowableToMessage(t))
        }
    }

    companion object {
        /** Maps a GeckoView [TranslationsController.SessionTranslation.TranslationState] into an immutable UI model. */
        fun mapSessionState(
            tabId: String,
            pageUrl: String,
            raw: TranslationsController.SessionTranslation.TranslationState
        ): TabTranslationState {
            val detected = raw.detectedLanguages
            val pair = raw.requestedTranslationPair
            val errorText = raw.error?.takeIf { it.isNotBlank() }
            return TabTranslationState(
                tabId = tabId,
                pageUrl = pageUrl,
                detectedLanguageCode = detected?.docLangTag?.takeIf { it.isNotBlank() },
                isDetectedLanguageSupported = detected?.isDocLangTagSupported == true,
                userPreferredLangTag = detected?.userLangTag?.takeIf { it.isNotBlank() },
                requestedFromLanguage = pair?.fromLanguage?.takeIf { it.isNotBlank() },
                requestedToLanguage = pair?.toLanguage?.takeIf { it.isNotBlank() },
                isEngineReady = raw.isEngineReady == true,
                hasVisibleChange = raw.hasVisibleChange == true,
                isTranslating = pair != null &&
                    !pair.toLanguage.isNullOrBlank() &&
                    raw.hasVisibleChange != true &&
                    errorText == null,
                errorMessage = errorText
            )
        }
    }
}
