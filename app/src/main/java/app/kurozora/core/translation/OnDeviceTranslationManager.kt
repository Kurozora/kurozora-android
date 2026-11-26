package app.kurozora.core.translation

import app.kurozora.core.i18n.AppLocaleManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
private val MENTION_REGEX = Regex("""(^|\s)@[A-Za-z0-9._-]+""")
private val HASHTAG_REGEX = Regex("""(^|\s)#[A-Za-z0-9_]+""")
private val WHITESPACE_REGEX = Regex("""\s+""")

private const val MIN_TRANSLATABLE_LETTERS = 4
private const val MAX_LANGUAGE_ID_CACHE_ENTRIES = 500
private const val MAX_TRANSLATION_CACHE_ENTRIES = 300
private const val MLKIT_MODEL_DOWNLOAD_TIMEOUT_MS = 45_000L
private const val FALLBACK_CONNECT_TIMEOUT_MS = 6_000
private const val FALLBACK_READ_TIMEOUT_MS = 8_000
private const val FALLBACK_MAX_TEXT_CHARS = 4_000

/**
 * Strips URLs, `@mentions`, `#hashtags`, and emoji/symbol glyphs from [raw], collapses whitespace,
 * and returns `""` if fewer than 4 Unicode letters remain.
 *
 * Pure JVM-testable helper used before on-device language identification so pure links,
 * pure emoji reactions (`"🔥🔥🔥"`), ratings (`"10/10"`), or ultra-short tokens (`"ok"`)
 * never falsely trigger a Translate control.
 */
fun stripNonTranslatableTokens(raw: String): String {
    if (raw.isBlank()) return ""

    val withoutLinksAndTags = raw
        .replace(URL_REGEX, " ")
        .replace(MENTION_REGEX, "$1")
        .replace(HASHTAG_REGEX, "$1")

    val strippedSymbols = buildString(withoutLinksAndTags.length) {
        var idx = 0
        while (idx < withoutLinksAndTags.length) {
            val cp = withoutLinksAndTags.codePointAt(idx)
            val charCount = Character.charCount(cp)
            val isEmojiOrSymbol = Character.getType(cp) == Character.OTHER_SYMBOL.toInt() ||
                cp == 0xFE0F || // Variation Selector-16
                cp == 0x200D || // Zero Width Joiner
                cp == 0x20E3 || // Combining Enclosing Keycap
                cp in 0x1F000..0x1FAFF ||
                cp in 0x1F1E6..0x1F1FF
            if (isEmojiOrSymbol) {
                append(' ')
            } else {
                appendCodePoint(cp)
            }
            idx += charCount
        }
    }

    val collapsed = strippedSymbols.replace(WHITESPACE_REGEX, " ").trim()
    if (collapsed.isEmpty()) return ""

    var letterCount = 0
    var idx = 0
    while (idx < collapsed.length) {
        val cp = collapsed.codePointAt(idx)
        if (Character.isLetter(cp)) {
            letterCount++
            if (letterCount >= MIN_TRANSLATABLE_LETTERS) return collapsed
        }
        idx += Character.charCount(cp)
    }
    return ""
}

/**
 * Normalizes an ML Kit BCP-47 language tag (e.g. `"en-US"`, `"tr"`, `"ja-JP"`) to its lowercase
 * primary language subtag, returning `null` for blank values, `"und"` (undetermined), or
 * romanized script tags (e.g. `"ja-Latn"`, `"hi-Latn"`).
 */
fun normalizeMlKitLanguageTag(bcp47: String?): String? {
    val trimmed = bcp47?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    if (trimmed.equals("und", ignoreCase = true)) return null
    if (trimmed.contains("-Latn", ignoreCase = true) || trimmed.contains("_Latn", ignoreCase = true)) {
        return null
    }
    val primary = trimmed
        .lowercase(Locale.ROOT)
        .substringBefore('-')
        .substringBefore('_')
    if (primary.length < 2 || primary == "und" || !primary.all { it in 'a'..'z' }) {
        return null
    }
    return primary
}

/**
 * Determines whether an inline Translate button should be offered for a piece of user-generated text.
 * Returns `true` ONLY when [detectedLangCode] is a valid, non-`"und"`, ML Kit–supported language
 * that differs from [targetAppLangCode] (also ML Kit–supported).
 */
fun shouldOfferTranslation(
    detectedLangCode: String?,
    targetAppLangCode: String,
    isSupportedSource: Boolean,
    isSupportedTarget: Boolean,
): Boolean {
    val normalizedSource = normalizeMlKitLanguageTag(detectedLangCode) ?: return false
    val normalizedTarget = normalizeMlKitLanguageTag(targetAppLangCode) ?: return false
    if (normalizedSource.equals(normalizedTarget, ignoreCase = true)) return false
    return isSupportedSource && isSupportedTarget
}

/**
 * Returns a human-readable localized display name for an ISO language code in [displayLocale]
 * (e.g. `"en"` -> `"English"` in English, `"İngilizce"` in Turkish).
 */
fun languageDisplayName(
    langCode: String,
    displayLocale: Locale = Locale.getDefault(),
): String {
    val normalized = normalizeMlKitLanguageTag(langCode) ?: return langCode.uppercase(Locale.ROOT)
    val rawName = Locale.forLanguageTag(normalized).getDisplayLanguage(displayLocale).trim()
    if (rawName.isNotEmpty() && !rawName.equals(normalized, ignoreCase = true)) {
        return rawName.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(displayLocale) else ch.toString()
        }
    }
    return AppLocaleManager.supportedLanguages
        .firstOrNull { it.code == normalized }
        ?.nativeLabel
        ?: normalized.uppercase(Locale.ROOT)
}

/**
 * Returns the native display name for an ISO language code (e.g. `"en"` -> `"English"`,
 * `"tr"` -> `"Türkçe"`, `"ja"` -> `"日本語"`).
 */
fun languageNativeDisplayName(langCode: String): String {
    val normalized = normalizeMlKitLanguageTag(langCode) ?: return langCode.uppercase(Locale.ROOT)
    AppLocaleManager.supportedLanguages
        .firstOrNull { it.code == normalized }
        ?.let { return it.nativeLabel }
    val targetLocale = Locale.forLanguageTag(normalized)
    val rawName = targetLocale.getDisplayLanguage(targetLocale).trim()
    return if (rawName.isNotEmpty() && !rawName.equals(normalized, ignoreCase = true)) {
        rawName.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(targetLocale) else ch.toString()
        }
    } else {
        normalized.uppercase(Locale.ROOT)
    }
}

/**
 * Abstraction over Google ML Kit on-device language identification & translation so all
 * caching, eligibility, and model-management logic can be thoroughly unit-tested on pure JVM.
 */
interface OnDeviceTranslationBackend {
    fun isSupportedLanguage(langCode: String): Boolean
    suspend fun identifyLanguage(cleanedText: String): String?
    suspend fun isModelDownloaded(langCode: String): Boolean
    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        wifiOnly: Boolean,
        onDownloadingChanged: (Boolean) -> Unit = {},
    ): Result<String>

    suspend fun getDownloadedLanguageModels(): Set<String>
    suspend fun deleteLanguageModel(langCode: String): Boolean
}

/**
 * Production [OnDeviceTranslationBackend] backed by Google ML Kit Language Identification (`17.0.6`)
 * and On-Device Translation (`17.0.3`).
 */
class MlKitOnDeviceTranslationBackend : OnDeviceTranslationBackend {

    private val languageIdentifier by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.5f)
                .build()
        )
    }

    private val modelManager: RemoteModelManager by lazy {
        RemoteModelManager.getInstance()
    }

    override fun isSupportedLanguage(langCode: String): Boolean {
        val normalized = normalizeMlKitLanguageTag(langCode) ?: return false
        return runCatching { TranslateLanguage.fromLanguageTag(normalized) != null }
            .getOrDefault(false)
    }

    override suspend fun identifyLanguage(cleanedText: String): String? = withContext(Dispatchers.Default) {
        if (cleanedText.isBlank()) return@withContext null
        runCatching {
            val rawTag = languageIdentifier.identifyLanguage(cleanedText).await()
            normalizeMlKitLanguageTag(rawTag)
        }.getOrNull()
    }

    override suspend fun isModelDownloaded(langCode: String): Boolean = withContext(Dispatchers.IO) {
        val normalized = normalizeMlKitLanguageTag(langCode) ?: return@withContext false
        val mlLang = TranslateLanguage.fromLanguageTag(normalized) ?: return@withContext false
        runCatching {
            val model = TranslateRemoteModel.Builder(mlLang).build()
            modelManager.isModelDownloaded(model).await()
        }.getOrDefault(false)
    }

    override suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        wifiOnly: Boolean,
        onDownloadingChanged: (Boolean) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalizedSrc = normalizeMlKitLanguageTag(sourceLang)
        val normalizedDst = normalizeMlKitLanguageTag(targetLang)
        val mlSrc = normalizedSrc?.let { runCatching { TranslateLanguage.fromLanguageTag(it) }.getOrNull() }
        val mlDst = normalizedDst?.let { runCatching { TranslateLanguage.fromLanguageTag(it) }.getOrNull() }
        if (mlSrc == null || mlDst == null) {
            return@withContext Result.failure(
                IllegalArgumentException("Unsupported translation language pair: $sourceLang -> $targetLang")
            )
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(mlSrc)
            .setTargetLanguage(mlDst)
            .build()
        val translator = Translation.getClient(options)
        var notifiedDownloading = false

        try {
            val srcReady = isModelDownloaded(normalizedSrc)
            val dstReady = isModelDownloaded(normalizedDst)
            if (!srcReady || !dstReady) {
                notifiedDownloading = true
                onDownloadingChanged(true)
            }

            val conditions = DownloadConditions.Builder().apply {
                if (wifiOnly) requireWifi()
            }.build()

            withTimeout(MLKIT_MODEL_DOWNLOAD_TIMEOUT_MS) {
                translator.downloadModelIfNeeded(conditions).await()
            }
            if (notifiedDownloading) {
                notifiedDownloading = false
                onDownloadingChanged(false)
            }

            val translated = translator.translate(text).await()
            Result.success(translated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (notifiedDownloading) {
                runCatching { onDownloadingChanged(false) }
            }
            runCatching { translator.close() }
        }
    }

    override suspend fun getDownloadedLanguageModels(): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            modelManager.getDownloadedModels(TranslateRemoteModel::class.java)
                .await()
                .mapNotNull { model -> normalizeMlKitLanguageTag(model.language) }
                .toSet()
        }.getOrDefault(emptySet())
    }

    override suspend fun deleteLanguageModel(langCode: String): Boolean = withContext(Dispatchers.IO) {
        val normalized = normalizeMlKitLanguageTag(langCode) ?: return@withContext false
        val mlLang = TranslateLanguage.fromLanguageTag(normalized) ?: return@withContext false
        runCatching {
            val model = TranslateRemoteModel.Builder(mlLang).build()
            modelManager.deleteDownloadedModel(model).await()
            true
        }.getOrDefault(false)
    }
}

/**
 * Lightweight fallback translation backend invoked ONLY if primary on-device ML Kit translation
 * fails (for example on devices with a broken OS `DownloadManager` or missing Google Play Services).
 */
interface TranslationFallbackBackend {
    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
    ): Result<String>
}

/**
 * Pure JVM-testable parser for the public Google Translate `gtx` JSON response array:
 * `[[["translated segment 1","original 1",...], ["translated segment 2","original 2",...]], ...]`.
 */
fun parseGoogleTranslateGtxResponse(rawJson: String): String? {
    if (rawJson.isBlank()) return null
    val root = runCatching { Json.parseToJsonElement(rawJson) }.getOrNull() as? JsonArray ?: return null
    val sentences = root.getOrNull(0) as? JsonArray ?: return null
    val joined = buildString {
        for (entry in sentences) {
            val tuple = entry as? JsonArray ?: continue
            val segment = (tuple.getOrNull(0) as? JsonPrimitive)?.contentOrNull ?: continue
            append(segment)
        }
    }
    return joined.takeIf { it.isNotBlank() }
}

/**
 * Resilient HTTPS fallback backend used ONLY when on-device ML Kit cannot download or execute a
 * language model on the user's device. Never called when ML Kit succeeds.
 */
class HttpTranslationFallbackBackend : TranslationFallbackBackend {
    override suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalizedSrc = normalizeMlKitLanguageTag(sourceLang)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid source language: $sourceLang"))
        val normalizedDst = normalizeMlKitLanguageTag(targetLang)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid target language: $targetLang"))
        val boundedText = text.take(FALLBACK_MAX_TEXT_CHARS)
        if (boundedText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Text is blank"))
        }

        val encodedQuery = URLEncoder.encode(boundedText, Charsets.UTF_8.name())
        val endpoint = "https://translate.googleapis.com/translate_a/single" +
            "?client=gtx&sl=$normalizedSrc&tl=$normalizedDst&dt=t&q=$encodedQuery"

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = FALLBACK_CONNECT_TIMEOUT_MS
                readTimeout = FALLBACK_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Kurozora-Android")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IOException("Fallback translation HTTP $code"))
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val translated = parseGoogleTranslateGtxResponse(body)
                ?: return@withContext Result.failure(IOException("Unexpected fallback translation payload"))
            Result.success(translated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}

/**
 * Thread-safe, LRU-cached coordinator for on-device language detection, translation, and
 * downloaded ML Kit model management.
 *
 * Uses [backend] (Google ML Kit on-device) first for offline privacy and speed. If the primary
 * on-device backend fails (e.g. broken OS `DownloadManager`), automatically falls back to
 * [fallbackBackend] when provided.
 */
class OnDeviceTranslationManager(
    private val backend: OnDeviceTranslationBackend = MlKitOnDeviceTranslationBackend(),
    private val fallbackBackend: TranslationFallbackBackend? = null,
) {
    private val languageIdMutex = Mutex()
    private val languageIdCache = object : LinkedHashMap<String, String?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
            size > MAX_LANGUAGE_ID_CACHE_ENTRIES
    }

    private val translationMutex = Mutex()
    private val translationCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_TRANSLATION_CACHE_ENTRIES
    }

    private fun translationCacheKey(text: String, sourceLang: String, targetLang: String): String {
        val src = normalizeMlKitLanguageTag(sourceLang) ?: sourceLang.trim().lowercase(Locale.ROOT)
        val dst = normalizeMlKitLanguageTag(targetLang) ?: targetLang.trim().lowercase(Locale.ROOT)
        return "$src->$dst:$text"
    }

    /**
     * Identifies the language of [rawText] (cached up to 500 cleaned entries) and returns the
     * normalized ISO source language code ONLY when translation into [targetAppLangCode] should
     * be offered (different, non-`"und"`, both languages supported by ML Kit). Returns `null`
     * otherwise so cards stay visually clutter-free.
     */
    suspend fun detectSourceLanguageIfTranslatable(
        rawText: String,
        targetAppLangCode: String,
    ): String? {
        val normalizedTarget = normalizeMlKitLanguageTag(targetAppLangCode) ?: return null
        if (!backend.isSupportedLanguage(normalizedTarget)) return null

        val cleaned = stripNonTranslatableTokens(rawText)
        if (cleaned.isEmpty()) return null

        val cached: Pair<Boolean, String?> = languageIdMutex.withLock {
            if (languageIdCache.containsKey(cleaned)) true to languageIdCache[cleaned]
            else false to null
        }

        val detected = if (cached.first) {
            cached.second
        } else {
            val rawDetected = runCatching { backend.identifyLanguage(cleaned) }.getOrNull()
            val normalizedDetected = normalizeMlKitLanguageTag(rawDetected)
            languageIdMutex.withLock {
                languageIdCache[cleaned] = normalizedDetected
            }
            normalizedDetected
        }

        val isSupportedSource = detected != null && backend.isSupportedLanguage(detected)
        return if (
            shouldOfferTranslation(
                detectedLangCode = detected,
                targetAppLangCode = normalizedTarget,
                isSupportedSource = isSupportedSource,
                isSupportedTarget = true,
            )
        ) {
            detected
        } else {
            null
        }
    }

    /**
     * Returns an already-cached translation for ([text], [sourceLang] -> [targetLang]), or `null`
     * if not yet translated in this session.
     */
    suspend fun getCachedTranslation(
        text: String,
        sourceLang: String,
        targetLang: String,
    ): String? {
        val key = translationCacheKey(text, sourceLang, targetLang)
        return translationMutex.withLock { translationCache[key] }
    }

    /**
     * Translates [text] from [sourceLang] to [targetLang] on-device.
     * - Returns cached result in 0ms without hitting the backend when already translated.
     * - On cache miss, downloads required ML Kit language packs (respecting [wifiOnly]) and
     *   caches successful translations (up to 300 LRU entries).
     */
    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        wifiOnly: Boolean,
        onDownloadingChanged: (Boolean) -> Unit = {},
    ): Result<String> {
        val normalizedSrc = normalizeMlKitLanguageTag(sourceLang)
            ?: return Result.failure(IllegalArgumentException("Invalid source language: $sourceLang"))
        val normalizedDst = normalizeMlKitLanguageTag(targetLang)
            ?: return Result.failure(IllegalArgumentException("Invalid target language: $targetLang"))

        val key = translationCacheKey(text, normalizedSrc, normalizedDst)
        translationMutex.withLock { translationCache[key] }?.let { cached ->
            return Result.success(cached)
        }

        val primaryResult = try {
            backend.translate(
                text = text,
                sourceLang = normalizedSrc,
                targetLang = normalizedDst,
                wifiOnly = wifiOnly,
                onDownloadingChanged = onDownloadingChanged,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

        val finalResult = if (primaryResult.isSuccess || fallbackBackend == null) {
            primaryResult
        } else {
            try {
                fallbackBackend.translate(
                    text = text,
                    sourceLang = normalizedSrc,
                    targetLang = normalizedDst,
                ).let { fallbackResult ->
                    if (fallbackResult.isSuccess) fallbackResult else primaryResult
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                primaryResult
            }
        }

        finalResult.onSuccess { translated ->
            translationMutex.withLock {
                translationCache[key] = translated
            }
        }
        return finalResult
    }

    suspend fun isModelDownloaded(langCode: String): Boolean {
        val normalized = normalizeMlKitLanguageTag(langCode) ?: return false
        return runCatching { backend.isModelDownloaded(normalized) }.getOrDefault(false)
    }

    suspend fun getDownloadedLanguageModels(): Set<String> =
        runCatching { backend.getDownloadedLanguageModels() }.getOrDefault(emptySet())

    suspend fun deleteLanguageModel(langCode: String): Boolean {
        val normalized = normalizeMlKitLanguageTag(langCode) ?: return false
        val deleted = runCatching { backend.deleteLanguageModel(normalized) }.getOrDefault(false)
        if (deleted) {
            translationMutex.withLock {
                val iter = translationCache.entries.iterator()
                while (iter.hasNext()) {
                    val key = iter.next().key
                    if (key.startsWith("$normalized->") || key.contains("->$normalized:")) {
                        iter.remove()
                    }
                }
            }
        }
        return deleted
    }
}
