package app.kurozora

import androidx.lifecycle.viewModelScope
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.cancel
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class PhaseT1LocalizationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // -------------------------------------------------------------------------
    // 1. AppLocaleManager.normalizeLanguageSetting
    // -------------------------------------------------------------------------

    @Test
    fun normalizeLanguageSetting_handlesSystemBcp47AndLegacyLabels() {
        assertEquals(AppLocaleManager.SYSTEM_CODE, AppLocaleManager.normalizeLanguageSetting(null))
        assertEquals(AppLocaleManager.SYSTEM_CODE, AppLocaleManager.normalizeLanguageSetting(""))
        assertEquals(AppLocaleManager.SYSTEM_CODE, AppLocaleManager.normalizeLanguageSetting("   "))
        assertEquals(AppLocaleManager.SYSTEM_CODE, AppLocaleManager.normalizeLanguageSetting("system"))
        assertEquals(AppLocaleManager.SYSTEM_CODE, AppLocaleManager.normalizeLanguageSetting("System Default"))

        // Canonical 2-letter codes & BCP-47 tags
        assertEquals("en", AppLocaleManager.normalizeLanguageSetting("en"))
        assertEquals("en", AppLocaleManager.normalizeLanguageSetting("en-US"))
        assertEquals("tr", AppLocaleManager.normalizeLanguageSetting("tr"))
        assertEquals("tr", AppLocaleManager.normalizeLanguageSetting("tr-TR"))
        assertEquals("tr", AppLocaleManager.normalizeLanguageSetting("tr_TR"))
        assertEquals("ja", AppLocaleManager.normalizeLanguageSetting("ja"))
        assertEquals("ja", AppLocaleManager.normalizeLanguageSetting("ja-JP"))
        assertEquals("es", AppLocaleManager.normalizeLanguageSetting("es"))
        assertEquals("es", AppLocaleManager.normalizeLanguageSetting("es-MX"))
        assertEquals("de", AppLocaleManager.normalizeLanguageSetting("de"))
        assertEquals("de", AppLocaleManager.normalizeLanguageSetting("de-DE"))

        // Legacy display labels stored by previous app versions
        assertEquals("en", AppLocaleManager.normalizeLanguageSetting("English (United States)"))
        assertEquals("en", AppLocaleManager.normalizeLanguageSetting("English"))
        assertEquals("tr", AppLocaleManager.normalizeLanguageSetting("Türkçe"))
        assertEquals("tr", AppLocaleManager.normalizeLanguageSetting("Turkish"))
        assertEquals("ja", AppLocaleManager.normalizeLanguageSetting("日本語"))
        assertEquals("ja", AppLocaleManager.normalizeLanguageSetting("Japanese"))
        assertEquals("de", AppLocaleManager.normalizeLanguageSetting("Deutsch"))
        assertEquals("de", AppLocaleManager.normalizeLanguageSetting("German"))
        assertEquals("es", AppLocaleManager.normalizeLanguageSetting("Español"))
        assertEquals("es", AppLocaleManager.normalizeLanguageSetting("Spanish"))

        // Newly bundled French & Arabic languages
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("Français"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("French"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("العربية"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("Arabic"))

        // Unsupported legacy label safely falls back to canonical "en"
        assertEquals("en", AppLocaleManager.normalizeLanguageSetting("Italiano"))
    }

    // -------------------------------------------------------------------------
    // 2. AppLocaleManager.resolveEffectiveLanguageCode & Profile Mapping
    // -------------------------------------------------------------------------

    @Test
    fun resolveEffectiveLanguageCode_resolvesSystemLocaleAndExplicitOverrides() {
        // Explicit overrides ignore system locale
        assertEquals("tr", AppLocaleManager.resolveEffectiveLanguageCode("tr", Locale.US))
        assertEquals("ja", AppLocaleManager.resolveEffectiveLanguageCode("ja", Locale.forLanguageTag("tr-TR")))
        assertEquals("es", AppLocaleManager.resolveEffectiveLanguageCode("Español", Locale.GERMANY))
        assertEquals("de", AppLocaleManager.resolveEffectiveLanguageCode("de-DE", Locale.JAPAN))
        assertEquals("fr", AppLocaleManager.resolveEffectiveLanguageCode("Français", Locale.US))
        assertEquals("ar", AppLocaleManager.resolveEffectiveLanguageCode("ar-SA", Locale.US))

        // "system" follows supported device locales
        assertEquals("tr", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.forLanguageTag("tr-TR")))
        assertEquals("ja", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.JAPAN))
        assertEquals("es", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.forLanguageTag("es-ES")))
        assertEquals("de", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.GERMANY))
        assertEquals("fr", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.FRANCE))
        assertEquals("ar", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.forLanguageTag("ar-SA")))
        assertEquals("en", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.UK))

        // Unsupported system locale falls back to "en" for strings.xml, while preserving ISO-639-1 for translation target
        assertEquals("en", AppLocaleManager.resolveEffectiveLanguageCode("system", Locale.ITALY))
        assertEquals("it", AppLocaleManager.resolveTranslationTargetLanguageCode("system", Locale.ITALY))
        assertEquals("tr", AppLocaleManager.resolveTranslationTargetLanguageCode("tr", Locale.ITALY))

        // Legacy profile sync code mapping
        assertNull(AppLocaleManager.toLegacyProfileLanguageCode("system"))
        assertEquals("tr", AppLocaleManager.toLegacyProfileLanguageCode("tr"))
        assertEquals("ja", AppLocaleManager.toLegacyProfileLanguageCode("日本語"))
    }

    // -------------------------------------------------------------------------
    // 3. SettingsManager + KurozoraAppState.updateAppLanguage & Reset
    // -------------------------------------------------------------------------

    @Test
    fun appLanguage_persistsAcrossColdRestartAndResetsCleanly() {
        val store = InMemoryKeyValueStore()
        val settingsManager1 = SettingsManager(store)

        // Default is "system"
        assertEquals(AppLocaleManager.SYSTEM_CODE, settingsManager1.getAppLanguageCode())

        val appState1 = KurozoraAppState(settingsManager = settingsManager1)
        assertEquals(AppLocaleManager.SYSTEM_CODE, appState1.appLanguageCode)

        // Switch to Turkish -> immediately updates reactive state and persists canonical "tr"
        appState1.updateAppLanguage("tr")
        assertEquals("tr", appState1.appLanguageCode)
        assertEquals("tr", appState1.effectiveLanguageCode(Locale.US))
        assertEquals("tr", settingsManager1.getAppLanguageCode())

        // Simulated cold restart with fresh SettingsManager & KurozoraAppState
        val settingsManager2 = SettingsManager(store)
        val appState2 = KurozoraAppState(settingsManager = settingsManager2)
        assertEquals("tr", appState2.appLanguageCode)
        assertEquals("tr", appState2.effectiveLanguageCode(Locale.US))

        // Legacy stored label migrates seamlessly on read
        settingsManager2.setPreferredLanguage("日本語")
        assertEquals("ja", settingsManager2.getAppLanguageCode())

        // SettingsViewModel.saveLanguageViaKit normalizes and persists cleanly
        val vm = SettingsViewModel(KurozoraKit.mock { latencyMs = 0L }, settingsManager = settingsManager2)
        try {
            vm.saveLanguageViaKit("de")
            assertEquals("de", settingsManager2.getAppLanguageCode())
        } finally {
            vm.viewModelScope.cancel()
        }

        // Reset local preferences returns app language to "system"
        appState2.resetLocalPreferences()
        assertEquals(AppLocaleManager.SYSTEM_CODE, appState2.appLanguageCode)
        assertEquals(AppLocaleManager.SYSTEM_CODE, settingsManager2.getAppLanguageCode())
    }

    // -------------------------------------------------------------------------
    // 4. 5-Locale XML Resource Parity Test (en, tr, ja, es, de)
    // -------------------------------------------------------------------------

    @Test
    fun allFiveLocaleStringsXmlFiles_areValidAndHaveExactKeyParity() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res")).firstOrNull { it.exists() }
        assertTrue("Expected Android res directory to exist", resRoot != null && resRoot.exists())

        val localeDirs = listOf("values", "values-tr", "values-ja", "values-es", "values-de")
        val parsedByLocale = linkedMapOf<String, Map<String, String>>()

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

        localeDirs.forEach { dirName ->
            val xmlFile = File(resRoot!!, "$dirName/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())

            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()
            val nodes = document.getElementsByTagName("string")
            val entries = linkedMapOf<String, String>()

            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as Element
                val key = element.getAttribute("name").trim()
                val value = element.textContent.orEmpty().trim()
                assertTrue("Blank key in $dirName/strings.xml", key.isNotEmpty())
                assertTrue("Blank value for '$key' in $dirName/strings.xml", value.isNotEmpty())
                assertTrue("Duplicate key '$key' in $dirName/strings.xml", !entries.containsKey(key))
                entries[key] = value
            }
            parsedByLocale[dirName] = entries
        }

        val englishMap = parsedByLocale["values"]!!
        assertTrue("Expected at least 200 localized string keys, found ${englishMap.size}", englishMap.size >= 200)

        val englishKeys = englishMap.keys
        listOf("values-tr", "values-ja", "values-es", "values-de").forEach { dirName ->
            val localeKeys = parsedByLocale[dirName]!!.keys
            val missing = englishKeys - localeKeys
            val extra = localeKeys - englishKeys
            assertEquals("Missing keys in $dirName/strings.xml: $missing", emptySet<String>(), missing)
            assertEquals("Extra keys in $dirName/strings.xml: $extra", emptySet<String>(), extra)
        }

        // Verify natural idiomatic translations in all 5 packs
        assertEquals("Keşfet", parsedByLocale["values-tr"]!!["nav_explore"])
        assertEquals("Akış", parsedByLocale["values-tr"]!!["nav_feed"])
        assertEquals("Çevir", parsedByLocale["values-tr"]!!["translate_post"])
        assertEquals("Orijinalini göster", parsedByLocale["values-tr"]!!["translate_show_original"])
        assertEquals("探索", parsedByLocale["values-ja"]!!["nav_explore"])
        assertEquals("翻訳", parsedByLocale["values-ja"]!!["translate_post"])
        assertEquals("Explorar", parsedByLocale["values-es"]!!["nav_explore"])
        assertEquals("Traducir", parsedByLocale["values-es"]!!["translate_post"])
        assertEquals("Entdecken", parsedByLocale["values-de"]!!["nav_explore"])
        assertEquals("Übersetzen", parsedByLocale["values-de"]!!["translate_post"])
    }
}
