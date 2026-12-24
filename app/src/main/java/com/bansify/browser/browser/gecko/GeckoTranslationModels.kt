package com.bansify.browser.browser.gecko

import java.util.Locale
import org.mozilla.geckoview.TranslationsController

/**
 * Immutable language entry surfaced from GeckoView's on-device Translations engine.
 */
data class TranslationLanguageInfo(
    val code: String,
    val displayName: String
)

/**
 * Immutable status for an on-device translation language model pack.
 */
data class TranslationModelInfo(
    val language: TranslationLanguageInfo,
    val isDownloaded: Boolean,
    val sizeBytes: Long
)

/**
 * Per-tab translation status tracked across GeckoView `SessionTranslation.Delegate` callbacks.
 */
data class TabTranslationState(
    val tabId: String,
    val pageUrl: String = "",
    val detectedLanguageCode: String? = null,
    val isDetectedLanguageSupported: Boolean = false,
    val userPreferredLangTag: String? = null,
    val requestedFromLanguage: String? = null,
    val requestedToLanguage: String? = null,
    val isEngineReady: Boolean = false,
    val hasVisibleChange: Boolean = false,
    val isTranslating: Boolean = false,
    val errorCode: Int? = null,
    val errorMessage: String? = null,
    val offerPending: Boolean = false
) {
    val isTranslated: Boolean
        get() = hasVisibleChange &&
            !requestedToLanguage.isNullOrBlank() &&
            !isTranslating
}

/**
 * Runtime-wide state for GeckoView's built-in on-device translation engine.
 */
data class TranslationEngineState(
    val isSupported: Boolean? = null,
    val isCheckingSupport: Boolean = false,
    val isLoadingLanguages: Boolean = false,
    val isLoadingModels: Boolean = false,
    val fromLanguages: List<TranslationLanguageInfo> = emptyList(),
    val toLanguages: List<TranslationLanguageInfo> = emptyList(),
    val models: List<TranslationModelInfo> = emptyList(),
    val preferredLanguageCodes: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val downloadedModels: List<TranslationModelInfo>
        get() = models.filter { it.isDownloaded }.sortedBy { it.language.displayName.lowercase(Locale.ROOT) }

    val availableModels: List<TranslationModelInfo>
        get() = models.filter { !it.isDownloaded }.sortedBy { it.language.displayName.lowercase(Locale.ROOT) }

    val totalDownloadedBytes: Long
        get() = models.asSequence().filter { it.isDownloaded && it.sizeBytes > 0L }.sumOf { it.sizeBytes }
}

/**
 * Pure, JVM-unit-testable helpers for on-device translation planning, language selection,
 * byte formatting, and error mapping.
 */
object TranslationPlanner {

    private val POPULAR_TARGET_ORDER = listOf("en", "hi", "es", "fr", "de", "pt", "ru", "ja", "ko", "zh", "ar", "bn", "ta", "te", "mr")

    /** Only standard HTTP/HTTPS web documents are eligible for in-page translation. */
    fun isTranslatableUrl(url: String?): Boolean {
        val clean = url?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return clean.startsWith("https://") || clean.startsWith("http://")
    }

    /** Normalizes BCP-47 tags (e.g., `hi-IN`, `en_US`) to lowercase base language code when needed. */
    fun normalizeBaseCode(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return ""
        return clean.replace('_', '-')
            .substringBefore('-')
            .lowercase(Locale.ROOT)
    }

    /** Matches a raw tag against available engine language codes (exact first, then base tag). */
    fun matchLanguageCode(raw: String?, available: List<TranslationLanguageInfo>): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return null
        if (available.isEmpty()) return normalizeBaseCode(clean).ifBlank { null }
        available.firstOrNull { it.code.equals(clean, ignoreCase = true) }?.let { return it.code }
        val base = normalizeBaseCode(clean)
        return available.firstOrNull { normalizeBaseCode(it.code) == base }?.code
    }

    /**
     * Resolves the best default target language while avoiding translating a page into its own language.
     */
    fun resolveDefaultTargetLanguage(
        detectedFromCode: String?,
        requestedToCode: String?,
        preferredCodes: List<String>,
        availableTo: List<TranslationLanguageInfo>,
        deviceLanguageTag: String
    ): String? {
        val fromBase = normalizeBaseCode(detectedFromCode)
        matchLanguageCode(requestedToCode, availableTo)?.let { req ->
            if (fromBase.isBlank() || normalizeBaseCode(req) != fromBase) return req
        }
        val candidates = buildList {
            addAll(preferredCodes)
            add(deviceLanguageTag)
            add("en")
            add("hi")
            addAll(POPULAR_TARGET_ORDER)
        }
        for (candidate in candidates) {
            val matched = matchLanguageCode(candidate, availableTo) ?: continue
            if (fromBase.isBlank() || normalizeBaseCode(matched) != fromBase) {
                return matched
            }
        }
        return availableTo.firstOrNull { normalizeBaseCode(it.code) != fromBase }?.code
            ?: availableTo.firstOrNull()?.code
    }

    /**
     * Resolves a human-readable language label using engine metadata first, then JDK [Locale].
     */
    fun resolveDisplayName(
        code: String?,
        knownLanguages: List<TranslationLanguageInfo> = emptyList()
    ): String {
        val clean = code?.trim().orEmpty()
        if (clean.isBlank()) return "Auto-detect"
        knownLanguages.firstOrNull { it.code.equals(clean, ignoreCase = true) }
            ?.displayName
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        val base = normalizeBaseCode(clean)
        knownLanguages.firstOrNull { normalizeBaseCode(it.code) == base }
            ?.displayName
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        val localeName = Locale.forLanguageTag(clean.replace('_', '-'))
            .getDisplayLanguage(Locale.getDefault())
            .trim()
        return if (localeName.isNotBlank() && !localeName.equals(clean, ignoreCase = true)) {
            localeName.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
            }
        } else {
            clean.uppercase(Locale.ROOT)
        }
    }

    /**
     * Sorts supported languages for pickers: user preferred & popular codes first, then alphabetical.
     */
    fun sortLanguagesForPicker(
        languages: List<TranslationLanguageInfo>,
        preferredCodes: List<String> = emptyList()
    ): List<TranslationLanguageInfo> {
        val priority = buildList {
            preferredCodes.map { normalizeBaseCode(it) }.filter { it.isNotBlank() }.forEach(::add)
            addAll(POPULAR_TARGET_ORDER)
        }.distinct()
        val rankByBase = priority.withIndex().associate { (idx, code) -> code to idx }
        return languages.distinctBy { it.code.lowercase(Locale.ROOT) }
            .sortedWith(
                compareBy<TranslationLanguageInfo>(
                    { rankByBase[normalizeBaseCode(it.code)] ?: Int.MAX_VALUE },
                    { it.displayName.lowercase(Locale.ROOT) }
                )
            )
    }

    /**
     * Formats model byte sizes cleanly for compact UI labels.
     */
    fun formatSizeBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /**
     * Maps GeckoView [TranslationsController.TranslationsException] codes to clear user-facing copy.
     */
    fun mapExceptionCodeToMessage(code: Int): String = when (code) {
        TranslationsController.TranslationsException.ERROR_ENGINE_NOT_SUPPORTED ->
            "On-device translation isn't supported on this device."
        TranslationsController.TranslationsException.ERROR_ENGINE_DEACTIVATED ->
            "Translation engine is currently unavailable. Try again shortly."
        TranslationsController.TranslationsException.ERROR_LANGUAGE_NOT_SUPPORTED ->
            "This language pair isn't supported for on-device translation yet."
        TranslationsController.TranslationsException.ERROR_MODEL_DOWNLOAD_REQUIRED,
        TranslationsController.TranslationsException.ERROR_MODEL_COULD_NOT_DOWNLOAD ->
            "Couldn't download the offline language pack. Check your connection and try again."
        TranslationsController.TranslationsException.ERROR_MODEL_COULD_NOT_DELETE ->
            "Couldn't remove the offline language pack. Please try again."
        TranslationsController.TranslationsException.ERROR_MODEL_COULD_NOT_RETRIEVE,
        TranslationsController.TranslationsException.ERROR_COULD_NOT_LOAD_LANGUAGES ->
            "Couldn't load available translation languages right now."
        TranslationsController.TranslationsException.ERROR_MODEL_LANGUAGE_REQUIRED ->
            "Please select a language first."
        TranslationsController.TranslationsException.ERROR_COULD_NOT_RESTORE ->
            "Couldn't restore the original page. Reload the tab to see the original."
        TranslationsController.TranslationsException.ERROR_COULD_NOT_TRANSLATE ->
            "Couldn't translate this page. Please try again."
        else ->
            "Translation failed. Please try again."
    }

    /** Resolves a readable error message from any [Throwable] surfaced by GeckoView. */
    fun mapThrowableToMessage(throwable: Throwable?): String {
        val code = (throwable as? TranslationsController.TranslationsException)?.code
        return if (code != null) {
            mapExceptionCodeToMessage(code)
        } else {
            throwable?.message?.takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.contains("ERROR_")) mapExceptionCodeToMessage(TranslationsController.TranslationsException.ERROR_UNKNOWN)
                else raw
            } ?: mapExceptionCodeToMessage(TranslationsController.TranslationsException.ERROR_UNKNOWN)
        }
    }
}
