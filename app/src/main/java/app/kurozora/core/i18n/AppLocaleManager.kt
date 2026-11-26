package app.kurozora.core.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.settings.SharedPreferencesKeyValueStore
import java.util.Locale

data class SupportedAppLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String,
    val legacyDisplayLabel: String,
)

/**
 * Context wrapper that overrides ONLY [getResources] and [getAssets] while preserving
 * `baseContext == MainActivity` so `context.findActivity()` continues to work reliably
 * in [app.kurozora.ui.components.InAppTrailerPlayer] and [app.kurozora.ui.theme.KurozoraTheme].
 */
class LocalizedActivityContextWrapper(
    base: Context,
    private val localizedResources: Resources,
    private val localizedAssets: AssetManager,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedAssets
}

/**
 * Per-app localization manager supporting instant zero-flicker Compose locale switching,
 * cold-start `attachBaseContext` wrapping, legacy preference normalization, and Android 13+
 * [LocaleManager] synchronization.
 */
object AppLocaleManager {

    const val SYSTEM_CODE: String = "system"

    val supportedLanguages: List<SupportedAppLanguage> = listOf(
        SupportedAppLanguage(
            code = "en",
            nativeLabel = "English",
            englishLabel = "English",
            legacyDisplayLabel = "English (United States)",
        ),
        SupportedAppLanguage(
            code = "tr",
            nativeLabel = "Türkçe",
            englishLabel = "Turkish",
            legacyDisplayLabel = "Türkçe",
        ),
        SupportedAppLanguage(
            code = "ja",
            nativeLabel = "日本語",
            englishLabel = "Japanese",
            legacyDisplayLabel = "日本語",
        ),
        SupportedAppLanguage(
            code = "es",
            nativeLabel = "Español",
            englishLabel = "Spanish",
            legacyDisplayLabel = "Español",
        ),
        SupportedAppLanguage(
            code = "de",
            nativeLabel = "Deutsch",
            englishLabel = "German",
            legacyDisplayLabel = "Deutsch",
        ),
        SupportedAppLanguage(
            code = "fr",
            nativeLabel = "Français",
            englishLabel = "French",
            legacyDisplayLabel = "Français",
        ),
        SupportedAppLanguage(
            code = "ar",
            nativeLabel = "العربية",
            englishLabel = "Arabic",
            legacyDisplayLabel = "العربية",
        ),
    )

    val supportedResourceLanguageCodes: Set<String> = supportedLanguages.map { it.code }.toSet()

    private val rtlLanguageCodes: Set<String> = setOf("ar", "he", "iw", "fa", "ur", "yi", "ps", "sd", "ug", "ckb")

    /**
     * Returns `true` when [languageCode] (or BCP-47 tag such as `"ar-SA"`) uses a right-to-left script.
     * Pure JVM-safe (does not rely on stubbed `android.text.TextUtils`).
     */
    fun isRtlLanguage(languageCode: String?): Boolean {
        val primary = languageCode
            ?.trim()
            ?.split('-', '_', '(', ' ')
            ?.firstOrNull()
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return primary in rtlLanguageCodes
    }

    /**
     * Returns `true` when the resolved effective language for [settingCode] and [systemLocale] is RTL.
     */
    fun isRtlSetting(
        settingCode: String?,
        systemLocale: Locale = Locale.getDefault(),
    ): Boolean = isRtlLanguage(resolveEffectiveLanguageCode(settingCode, systemLocale))

    /**
     * Normalizes raw persisted language settings — supporting `"system"`, BCP-47 tags
     * (`"tr"`, `"en-US"`, `"ja-JP"`, `"tr_TR"`, `"fr-FR"`, `"ar-SA"`), or legacy stored display labels
     * (`"English (United States)"`, `"Türkçe"`, `"日本語"`, `"Deutsch"`, `"Español"`, `"Français"`, `"العربية"`) —
     * into either [SYSTEM_CODE] or one of the 7 canonical 2-letter BCP-47 UI codes (`en`, `tr`, `ja`, `es`, `de`, `fr`, `ar`).
     */
    fun normalizeLanguageSetting(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() ||
            trimmed.equals(SYSTEM_CODE, ignoreCase = true) ||
            trimmed.equals("system default", ignoreCase = true)
        ) {
            return SYSTEM_CODE
        }

        // Direct match against supported codes or labels
        supportedLanguages.firstOrNull { lang ->
            lang.code.equals(trimmed, ignoreCase = true) ||
                lang.nativeLabel.equals(trimmed, ignoreCase = true) ||
                lang.englishLabel.equals(trimmed, ignoreCase = true) ||
                lang.legacyDisplayLabel.equals(trimmed, ignoreCase = true)
        }?.let { return it.code }

        // Extract BCP-47 primary subtag (e.g., "en-US" -> "en", "tr_TR" -> "tr", "ja-JP" -> "ja", "fr-CA" -> "fr", "ar-EG" -> "ar")
        val primarySubtag = trimmed.split('-', '_', '(', ' ')
            .firstOrNull()
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()

        if (primarySubtag in supportedResourceLanguageCodes) {
            return primarySubtag
        }

        // Unsupported legacy display labels safely fall back to canonical "en"
        return "en"
    }

    /**
     * Resolves the effective 2-letter language code for Android `strings.xml` resource lookup.
     * When [settingCode] is [SYSTEM_CODE] or blank, resolves [systemLocale]'s language if
     * supported by bundled resources, otherwise falls back to `"en"`.
     */
    fun resolveEffectiveLanguageCode(
        settingCode: String?,
        systemLocale: Locale = Locale.getDefault(),
    ): String {
        val normalized = normalizeLanguageSetting(settingCode)
        if (normalized != SYSTEM_CODE) {
            return normalized
        }
        val sysLang = systemLocale.language.lowercase(Locale.ROOT)
        return if (sysLang in supportedResourceLanguageCodes) sysLang else "en"
    }

    /**
     * Resolves the effective ISO-639-1 target language code for on-device translation.
     * Preserves valid system locale codes even if not one of the 5 bundled UI `strings.xml` packs.
     */
    fun resolveTranslationTargetLanguageCode(
        settingCode: String?,
        systemLocale: Locale = Locale.getDefault(),
    ): String {
        val normalized = normalizeLanguageSetting(settingCode)
        if (normalized != SYSTEM_CODE) {
            return normalized
        }
        val sysLang = systemLocale.language.lowercase(Locale.ROOT)
        return if (sysLang.length in 2..3 && sysLang.all { it.isLetter() }) sysLang else "en"
    }

    /**
     * Maps a normalized app language setting to the 2-letter BCP-47 language code expected by
     * KurozoraKit's `UserUpdate(preferredLanguage = ...)`, returning `null` for [SYSTEM_CODE].
     */
    fun toLegacyProfileLanguageCode(settingCode: String): String? {
        val normalized = normalizeLanguageSetting(settingCode)
        return if (normalized == SYSTEM_CODE) null else normalized
    }

    /**
     * Returns the human-readable option label for the given language setting code.
     */
    fun displayLabelForCode(
        settingCode: String?,
        systemDefaultLabel: String = "System Default",
    ): String {
        val normalized = normalizeLanguageSetting(settingCode)
        if (normalized == SYSTEM_CODE) return systemDefaultLabel
        return supportedLanguages.firstOrNull { it.code == normalized }?.nativeLabel ?: "English"
    }

    /**
     * Maps a language code to its legacy `SettingsViewModel.LanguageOptions` display label.
     */
    fun legacyDisplayLabelForCode(settingCode: String?): String {
        val normalized = normalizeLanguageSetting(settingCode)
        return supportedLanguages.firstOrNull { it.code == normalized }?.legacyDisplayLabel
            ?: "English (United States)"
    }

    /**
     * Returns the true OS system locale (unaffected by in-process `Locale.setDefault()` updates).
     */
    fun getSystemLocale(): Locale {
        return runCatching {
            Resources.getSystem().configuration.locales[0]
        }.getOrNull() ?: Locale.getDefault()
    }

    /**
     * Reads the persisted language setting directly from the app's [android.content.SharedPreferences]
     * file used by [SharedPreferencesKeyValueStore] (safe to call from `MainActivity.attachBaseContext`).
     */
    fun readPersistedLanguageSetting(context: Context): String {
        val raw = runCatching {
            val prefs = context.getSharedPreferences(
                SharedPreferencesKeyValueStore.DEFAULT_PREFS_NAME,
                Context.MODE_PRIVATE,
            )
            val activeAccountId = prefs.getString(SettingsManager.ACTIVE_ACCOUNT_ID_KEY, null)
            val scope = SettingsManager.scopeForAccount(activeAccountId)
            val scopedLanguageKey = SettingsManager.scopedKey(scope, SettingsManager.PREFERRED_LANGUAGE_KEY)
            prefs.getString(scopedLanguageKey, null)
                ?: prefs.getString(SettingsManager.PREFERRED_LANGUAGE_KEY, null)
        }.getOrNull()
        return normalizeLanguageSetting(raw)
    }

    /**
     * Wraps [base] with a localized [Configuration] context for cold start in `MainActivity.attachBaseContext`.
     */
    fun applyLocaleToBaseContext(base: Context, settingCode: String?): Context {
        val systemLocale = runCatching {
            Resources.getSystem().configuration.locales[0]
        }.getOrNull()
            ?: base.resources.configuration.locales[0]
            ?: Locale.getDefault()

        val effectiveCode = resolveEffectiveLanguageCode(settingCode, systemLocale)
        val targetLocale = Locale.forLanguageTag(effectiveCode)
        Locale.setDefault(targetLocale)

        val config = Configuration(base.resources.configuration).apply {
            setLocale(targetLocale)
            setLayoutDirection(targetLocale)
        }
        return base.createConfigurationContext(config)
    }

    /**
     * Syncs Android 13+ per-app system [LocaleManager.applicationLocales] without triggering
     * Activity recreation (requires `locale|layoutDirection` in `android:configChanges`).
     */
    fun syncSystemAppLocales(context: Context, settingCode: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching {
            val localeManager = context.getSystemService(LocaleManager::class.java) ?: return
            val normalized = normalizeLanguageSetting(settingCode)
            localeManager.applicationLocales = if (normalized == SYSTEM_CODE) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
        }
    }
}
