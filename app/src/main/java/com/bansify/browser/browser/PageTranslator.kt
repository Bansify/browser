package com.bansify.browser.browser

import android.content.Context
import android.webkit.WebView
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Target languages supported by the on-device ML Kit translator.
 * Includes the 11 required Indian + English languages plus common international languages.
 */
enum class SupportedTranslationLanguage(
    val bcp47Code: String,
    val mlKitCode: String,
    val englishName: String,
    val nativeName: String
) {
    ENGLISH("en", TranslateLanguage.ENGLISH, "English", "English"),
    HINDI("hi", TranslateLanguage.HINDI, "Hindi", "हिन्दी"),
    MARATHI("mr", TranslateLanguage.MARATHI, "Marathi", "मराठी"),
    BENGALI("bn", TranslateLanguage.BENGALI, "Bengali", "বাংলা"),
    TAMIL("ta", TranslateLanguage.TAMIL, "Tamil", "தமிழ்"),
    TELUGU("te", TranslateLanguage.TELUGU, "Telugu", "తెలుగు"),
    GUJARATI("gu", TranslateLanguage.GUJARATI, "Gujarati", "ગુજરાતી"),
    KANNADA("kn", TranslateLanguage.KANNADA, "Kannada", "ಕನ್ನಡ"),
    MALAYALAM("ml", "ml", "Malayalam", "മലയാളം"),
    PUNJABI("pa", "pa", "Punjabi", "ਪੰਜਾਬੀ"),
    URDU("ur", TranslateLanguage.URDU, "Urdu", "اردو"),
    SPANISH("es", TranslateLanguage.SPANISH, "Spanish", "Español"),
    FRENCH("fr", TranslateLanguage.FRENCH, "French", "Français"),
    GERMAN("de", TranslateLanguage.GERMAN, "German", "Deutsch"),
    ARABIC("ar", TranslateLanguage.ARABIC, "Arabic", "العربية"),
    JAPANESE("ja", TranslateLanguage.JAPANESE, "Japanese", "日本語");

    val isOnDeviceModelSupported: Boolean
        get() = TranslateLanguage.getAllLanguages().contains(mlKitCode)

    companion object {
        fun fromCode(code: String): SupportedTranslationLanguage? {
            val normalized = code.lowercase().substringBefore('-').substringBefore('_')
            return entries.firstOrNull {
                it.bcp47Code.equals(normalized, ignoreCase = true) ||
                    it.mlKitCode.equals(normalized, ignoreCase = true)
            }
        }

        fun displayNameForBcp47(code: String): String {
            if (code.isBlank() || code == "und") return ""
            return fromCode(code)?.let { "${it.englishName} (${it.nativeName})" }
                ?: java.util.Locale.forLanguageTag(code).displayLanguage.ifBlank { code }
        }
    }
}

data class PageTranslationState(
    val tabId: String = "",
    val detectedLanguageCode: String = "en",
    val targetLanguageCode: String = "hi",
    val isDetecting: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val isTranslating: Boolean = false,
    val translatedCount: Int = 0,
    val totalCount: Int = 0,
    val isTranslated: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure helper and coordinator for in-page DOM text-node translation using ML Kit on-device
 * language identification (`com.google.mlkit:language-id`) and translation (`com.google.mlkit:translate`).
 *
 * - Walks text nodes in the live DOM while skipping `<script>`, `<style>`, `<code>`, `<pre>`,
 *   `<noscript>`, `<textarea>`, `<svg>`, and `<math>`, and never touches input values.
 * - Stores original node values in a weak/indexed in-page array so "Show original" restores
 *   every text node byte-for-byte without reloading or losing scroll/state.
 */
object PageTranslator {

    /**
     * JavaScript snippet that collects translatable text nodes, stores their original `nodeValue`
     * in `window.__bansifyOriginalNodes`, and returns a JSON object with a sample text and the
     * array of node texts.
     */
    val COLLECT_TEXT_NODES_JS: String = """
        (function() {
            var SKIP_TAGS = {
                'SCRIPT': true, 'STYLE': true, 'CODE': true, 'PRE': true,
                'NOSCRIPT': true, 'TEXTAREA': true, 'INPUT': true, 'SELECT': true,
                'OPTION': true, 'SVG': true, 'MATH': true, 'KBD': true, 'SAMP': true, 'VAR': true
            };
            function shouldSkip(node) {
                var p = node.parentElement;
                while (p) {
                    if (SKIP_TAGS[p.tagName]) return true;
                    if (p.isContentEditable) return true;
                    if (p.getAttribute && p.getAttribute('translate') === 'no') return true;
                    if (p.classList && p.classList.contains('notranslate')) return true;
                    p = p.parentElement;
                }
                return false;
            }
            if (!window.__bansifyTranslationRecords) {
                var records = [];
                var root = document.body;
                if (root) {
                    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
                    var n;
                    while ((n = walker.nextNode()) && records.length < 400) {
                        var raw = n.nodeValue || '';
                        var trimmed = raw.trim();
                        if (trimmed.length >= 2 && !/^[0-9\s\p{P}]+$/u.test(trimmed) && !shouldSkip(n)) {
                            var leadMatch = raw.match(/^\s*/);
                            var trailMatch = raw.match(/\s*$/);
                            records.push({
                                node: n,
                                original: raw,
                                leading: leadMatch ? leadMatch[0] : '',
                                trailing: trailMatch ? trailMatch[0] : '',
                                text: trimmed
                            });
                        }
                    }
                }
                window.__bansifyTranslationRecords = records;
            }
            var recs = window.__bansifyTranslationRecords || [];
            var texts = [];
            var sampleParts = [];
            for (var i = 0; i < recs.length; i++) {
                texts.push(recs[i].text);
                if (sampleParts.length < 18) sampleParts.push(recs[i].text);
            }
            return JSON.stringify({
                langAttr: (document.documentElement && document.documentElement.lang) || '',
                sample: sampleParts.join(' '),
                texts: texts
            });
        })();
    """.trimIndent()

    /**
     * Builds the JavaScript snippet that applies a batch of translated strings starting at [startIndex].
     */
    fun buildApplyTranslationsBatchJs(startIndex: Int, translatedBatch: List<String>): String {
        val jsonArray = JSONArray()
        translatedBatch.forEach { jsonArray.put(it) }
        return """
            (function() {
                var recs = window.__bansifyTranslationRecords;
                if (!recs) return 0;
                var batch = ${jsonArray};
                var start = $startIndex;
                var applied = 0;
                for (var i = 0; i < batch.length; i++) {
                    var rec = recs[start + i];
                    if (rec && rec.node) {
                        rec.node.nodeValue = rec.leading + batch[i] + rec.trailing;
                        applied++;
                    }
                }
                return applied;
            })();
        """.trimIndent()
    }

    /**
     * JavaScript snippet that restores every modified text node byte-for-byte to its original value.
     */
    val RESTORE_ORIGINAL_JS: String = """
        (function() {
            var recs = window.__bansifyTranslationRecords;
            if (!recs) return 0;
            var restored = 0;
            for (var i = 0; i < recs.length; i++) {
                var rec = recs[i];
                if (rec && rec.node) {
                    rec.node.nodeValue = rec.original;
                    restored++;
                }
            }
            delete window.__bansifyTranslationRecords;
            return restored;
        })();
    """.trimIndent()

    data class ExtractedPageTexts(
        val langAttr: String,
        val sample: String,
        val texts: List<String>
    )

    fun parseExtractedPayload(rawJsEvalResult: String?): ExtractedPageTexts {
        if (rawJsEvalResult.isNullOrBlank() || rawJsEvalResult == "null") {
            return ExtractedPageTexts("", "", emptyList())
        }
        return try {
            val unquoted = (JSONTokener(rawJsEvalResult).nextValue() as? String) ?: rawJsEvalResult
            val obj = JSONObject(unquoted)
            val langAttr = obj.optString("langAttr", "")
            val sample = obj.optString("sample", "")
            val arr = obj.optJSONArray("texts")
            val list = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    list.add(arr.optString(i, ""))
                }
            }
            ExtractedPageTexts(langAttr = langAttr, sample = sample, texts = list)
        } catch (_: Exception) {
            ExtractedPageTexts("", "", emptyList())
        }
    }

    suspend fun evaluateJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                webView.evaluateJavascript(script) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        }

    suspend fun detectLanguageCode(sampleText: String, fallbackLangAttr: String): String {
        val cleaned = sampleText.trim()
        if (cleaned.length >= 6) {
            val detected = runCatching {
                val client = LanguageIdentification.getClient(
                    LanguageIdentificationOptions.Builder()
                        .setConfidenceThreshold(0.35f)
                        .build()
                )
                try {
                    suspendCancellableCoroutine<String> { cont ->
                        client.identifyLanguage(cleaned.take(800))
                            .addOnSuccessListener { code ->
                                if (cont.isActive) cont.resume(code ?: "und")
                            }
                            .addOnFailureListener {
                                if (cont.isActive) cont.resume("und")
                            }
                    }
                } finally {
                    client.close()
                }
            }.getOrDefault("und")

            if (detected != "und" && detected.isNotBlank()) {
                return detected.substringBefore('-').lowercase()
            }
        }
        val fromAttr = fallbackLangAttr.trim().substringBefore('-').substringBefore('_').lowercase()
        return fromAttr.ifBlank { "en" }
    }

    suspend fun downloadModelIfNeeded(translator: Translator) {
        val conditions = DownloadConditions.Builder().build()
        suspendCancellableCoroutine<Unit> { cont ->
            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener {
                    if (cont.isActive) cont.resume(Unit)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }
    }

    suspend fun translateText(translator: Translator, text: String): String =
        suspendCancellableCoroutine { cont ->
            translator.translate(text)
                .addOnSuccessListener { translated ->
                    if (cont.isActive) cont.resume(translated ?: text)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }

    fun createTranslator(sourceLangCode: String, targetLangCode: String): Translator? {
        val srcMl = TranslateLanguage.fromLanguageTag(sourceLangCode)
            ?: SupportedTranslationLanguage.fromCode(sourceLangCode)?.mlKitCode
            ?: TranslateLanguage.ENGLISH
        val tgtMl = TranslateLanguage.fromLanguageTag(targetLangCode)
            ?: SupportedTranslationLanguage.fromCode(targetLangCode)?.mlKitCode
            ?: return null
        if (!TranslateLanguage.getAllLanguages().contains(srcMl) ||
            !TranslateLanguage.getAllLanguages().contains(tgtMl)
        ) {
            return null
        }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(srcMl)
            .setTargetLanguage(tgtMl)
            .build()
        return Translation.getClient(options)
    }
}
