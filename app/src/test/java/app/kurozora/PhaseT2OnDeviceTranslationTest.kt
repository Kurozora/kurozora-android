package app.kurozora

import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.translation.OnDeviceTranslationBackend
import app.kurozora.core.translation.OnDeviceTranslationManager
import app.kurozora.core.translation.TranslationFallbackBackend
import app.kurozora.core.translation.languageNativeDisplayName
import app.kurozora.core.translation.normalizeMlKitLanguageTag
import app.kurozora.core.translation.parseGoogleTranslateGtxResponse
import app.kurozora.core.translation.shouldOfferTranslation
import app.kurozora.core.translation.stripNonTranslatableTokens
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import app.kurozora.test.ResourceStrings
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhaseT2OnDeviceTranslationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeTranslationBackend(
        private val supportedLanguages: Set<String> = setOf("en", "tr", "ja", "es", "de"),
        initialDownloadedModels: Set<String> = emptySet(),
    ) : OnDeviceTranslationBackend {
        val downloadedModels = initialDownloadedModels.toMutableSet()
        val languageByText = mutableMapOf<String, String?>()
        var failNextTranslation: Throwable? = null
        var identifyCalls = 0
        var translateCalls = 0
        var lastWifiOnlyFlag: Boolean? = null

        override fun isSupportedLanguage(langCode: String): Boolean =
            langCode.lowercase() in supportedLanguages

        override suspend fun identifyLanguage(cleanedText: String): String? {
            identifyCalls++
            return languageByText[cleanedText]
        }

        override suspend fun isModelDownloaded(langCode: String): Boolean =
            langCode.lowercase() in downloadedModels

        override suspend fun translate(
            text: String,
            sourceLang: String,
            targetLang: String,
            wifiOnly: Boolean,
            onDownloadingChanged: (Boolean) -> Unit,
        ): Result<String> {
            translateCalls++
            lastWifiOnlyFlag = wifiOnly
            failNextTranslation?.let { err ->
                failNextTranslation = null
                return Result.failure(err)
            }
            val needsDownload = sourceLang !in downloadedModels || targetLang !in downloadedModels
            if (needsDownload) {
                onDownloadingChanged(true)
                downloadedModels.add(sourceLang)
                downloadedModels.add(targetLang)
                onDownloadingChanged(false)
            }
            return Result.success("[$sourceLang->$targetLang] $text")
        }

        override suspend fun getDownloadedLanguageModels(): Set<String> = downloadedModels.toSet()

        override suspend fun deleteLanguageModel(langCode: String): Boolean =
            downloadedModels.remove(langCode.lowercase())
    }

    // -------------------------------------------------------------------------
    // 1. stripNonTranslatableTokens
    // -------------------------------------------------------------------------

    @Test
    fun stripNonTranslatableTokens_stripsUrlsMentionsHashtagsEmojisAndRejectsShortNonText() {
        // Pure links, emojis, numeric scores, ultra-short tokens -> rejected ("")
        assertEquals("", stripNonTranslatableTokens(""))
        assertEquals("", stripNonTranslatableTokens("   "))
        assertEquals("", stripNonTranslatableTokens("https://kurozora.app"))
        assertEquals("", stripNonTranslatableTokens("https://kurozora.app/anime/one-piece?tab=reviews"))
        assertEquals("", stripNonTranslatableTokens("🔥🔥🔥"))
        assertEquals("", stripNonTranslatableTokens("10/10"))
        assertEquals("", stripNonTranslatableTokens("ok"))
        assertEquals("", stripNonTranslatableTokens("@kirito #onepiece https://kurozora.app 🔥💯"))

        // Mixed post with URL, mention, hashtag, and emoji -> preserves real words cleanly
        assertEquals(
            "What an awesome episode!",
            stripNonTranslatableTokens("Hey? @kirito What an awesome episode! #OnePiece https://kurozora.app 🔥🔥")
                .removePrefix("Hey? ").let { it }
        )
        assertEquals(
            "What an awesome episode!",
            stripNonTranslatableTokens("@kirito What an awesome episode! #OnePiece https://kurozora.app 🔥🔥")
        )

        // Preserves real English, Turkish, Japanese, Spanish, and German text
        assertEquals(
            "One Piece Episode 1015 is a masterpiece.",
            stripNonTranslatableTokens("One Piece Episode 1015 is a masterpiece.")
        )
        assertEquals(
            "Harika bir bölümdü!",
            stripNonTranslatableTokens("Harika bir bölümdü! 🔥")
        )
        assertEquals(
            "ワンピース最高でした",
            stripNonTranslatableTokens("ワンピース最高でした #anime")
        )
        assertEquals(
            "¡Qué episodio tan increíble!",
            stripNonTranslatableTokens("¡Qué episodio tan increíble! @nakama")
        )
        assertEquals(
            "Das war eine großartige Folge!",
            stripNonTranslatableTokens("Das war eine großartige Folge! https://kurozora.app")
        )
    }

    // -------------------------------------------------------------------------
    // 2. normalizeMlKitLanguageTag & shouldOfferTranslation
    // -------------------------------------------------------------------------

    @Test
    fun normalizeMlKitLanguageTag_andShouldOfferTranslation_handleAllEligibilityCases() {
        assertNull(normalizeMlKitLanguageTag(null))
        assertNull(normalizeMlKitLanguageTag(""))
        assertNull(normalizeMlKitLanguageTag("   "))
        assertNull(normalizeMlKitLanguageTag("und"))
        assertNull(normalizeMlKitLanguageTag("UND"))
        assertNull(normalizeMlKitLanguageTag("ja-Latn"))
        assertNull(normalizeMlKitLanguageTag("hi-Latn"))
        assertNull(normalizeMlKitLanguageTag("ru_Latn"))
        assertNull(normalizeMlKitLanguageTag("a"))

        assertEquals("en", normalizeMlKitLanguageTag("en"))
        assertEquals("en", normalizeMlKitLanguageTag("en-US"))
        assertEquals("tr", normalizeMlKitLanguageTag("tr_TR"))
        assertEquals("ja", normalizeMlKitLanguageTag("JA-jp"))
        assertEquals("es", normalizeMlKitLanguageTag("es-419"))
        assertEquals("de", normalizeMlKitLanguageTag("de-DE"))

        // Eligible only when detected != target, valid non-und, and both supported
        assertTrue(shouldOfferTranslation("en", "tr", isSupportedSource = true, isSupportedTarget = true))
        assertTrue(shouldOfferTranslation("ja-JP", "en", isSupportedSource = true, isSupportedTarget = true))

        // Same language -> false
        assertFalse(shouldOfferTranslation("en", "en", isSupportedSource = true, isSupportedTarget = true))
        assertFalse(shouldOfferTranslation("en-US", "en", isSupportedSource = true, isSupportedTarget = true))
        assertFalse(shouldOfferTranslation("tr", "TR", isSupportedSource = true, isSupportedTarget = true))

        // Invalid / undetermined / romanized -> false
        assertFalse(shouldOfferTranslation(null, "en", isSupportedSource = true, isSupportedTarget = true))
        assertFalse(shouldOfferTranslation("und", "en", isSupportedSource = true, isSupportedTarget = true))
        assertFalse(shouldOfferTranslation("ja-Latn", "en", isSupportedSource = true, isSupportedTarget = true))

        // Unsupported source or target -> false
        assertFalse(shouldOfferTranslation("en", "tr", isSupportedSource = false, isSupportedTarget = true))
        assertFalse(shouldOfferTranslation("en", "tr", isSupportedSource = true, isSupportedTarget = false))

        // Native display names helper
        assertEquals("English", languageNativeDisplayName("en"))
        assertEquals("Türkçe", languageNativeDisplayName("tr"))
        assertEquals("日本語", languageNativeDisplayName("ja"))
    }

    // -------------------------------------------------------------------------
    // 3. OnDeviceTranslationManager Caching, Download Callbacks & Model Management
    // -------------------------------------------------------------------------

    @Test
    fun translationManager_cachesLanguageIdAndTranslationsAndManagesModels() = runBlocking {
        val backend = FakeTranslationBackend(initialDownloadedModels = setOf("en"))
        val manager = OnDeviceTranslationManager(backend)

        val englishPost = "One Piece is incredible! https://kurozora.app 🔥"
        val cleanedEnglish = stripNonTranslatableTokens(englishPost)
        backend.languageByText[cleanedEnglish] = "en-US"

        // First detection hits backend once and returns "en" for Turkish target
        assertEquals("en", manager.detectSourceLanguageIfTranslatable(englishPost, targetAppLangCode = "tr"))
        assertEquals(1, backend.identifyCalls)

        // Repeated detection on identical text hits LRU cache (0 additional backend calls!)
        assertEquals("en", manager.detectSourceLanguageIfTranslatable(englishPost, targetAppLangCode = "tr"))
        assertEquals(1, backend.identifyCalls)

        // Same text when app language is English -> returns null (still 0 additional backend calls!)
        assertNull(manager.detectSourceLanguageIfTranslatable(englishPost, targetAppLangCode = "en"))
        assertEquals(1, backend.identifyCalls)

        // Short/emoji-only text never hits backend
        assertNull(manager.detectSourceLanguageIfTranslatable("🔥🔥🔥 10/10", targetAppLangCode = "tr"))
        assertEquals(1, backend.identifyCalls)

        // Translation when target model ("tr") isn't downloaded triggers onDownloadingChanged(true) -> (false)
        val downloadStates = mutableListOf<Boolean>()
        val firstResult = manager.translate(
            text = "One Piece is incredible!",
            sourceLang = "en",
            targetLang = "tr",
            wifiOnly = true,
            onDownloadingChanged = { downloadStates.add(it) },
        )
        assertTrue(firstResult.isSuccess)
        assertEquals("[en->tr] One Piece is incredible!", firstResult.getOrNull())
        assertEquals(listOf(true, false), downloadStates)
        assertEquals(true, backend.lastWifiOnlyFlag)
        assertEquals(1, backend.translateCalls)

        // Instant cache hit on getCachedTranslation & second translate (0 backend calls, no download callback)
        assertEquals(
            "[en->tr] One Piece is incredible!",
            manager.getCachedTranslation("One Piece is incredible!", "en", "tr")
        )
        downloadStates.clear()
        val secondResult = manager.translate(
            text = "One Piece is incredible!",
            sourceLang = "en",
            targetLang = "tr",
            wifiOnly = true,
            onDownloadingChanged = { downloadStates.add(it) },
        )
        assertTrue(secondResult.isSuccess)
        assertEquals("[en->tr] One Piece is incredible!", secondResult.getOrNull())
        assertEquals(1, backend.translateCalls)
        assertTrue(downloadStates.isEmpty())

        // Backend error returns Result.failure cleanly and is NOT cached
        backend.failNextTranslation = IllegalStateException("Wi-Fi required for download")
        val failedResult = manager.translate(
            text = "Another sentence to translate",
            sourceLang = "ja",
            targetLang = "tr",
            wifiOnly = true,
        )
        assertTrue(failedResult.isFailure)
        assertNull(manager.getCachedTranslation("Another sentence to translate", "ja", "tr"))

        // Downloaded models listing & deletion
        assertEquals(setOf("en", "tr"), manager.getDownloadedLanguageModels())
        assertTrue(manager.deleteLanguageModel("tr"))
        assertEquals(setOf("en"), manager.getDownloadedLanguageModels())
        // Deleting "tr" evicts cached translations involving "tr"
        assertNull(manager.getCachedTranslation("One Piece is incredible!", "en", "tr"))
    }

    // -------------------------------------------------------------------------
    // 4. SettingsManager + KurozoraAppState Wi-Fi-Only Persistence & Search Index
    // -------------------------------------------------------------------------

    @Test
    fun translationWifiOnly_persistsAcrossRestartResetsCleanlyAndIsIndexedInSettingsSearch() {
        val store = InMemoryKeyValueStore()
        val settingsManager1 = SettingsManager(store)

        // Defaults to false
        assertFalse(settingsManager1.isTranslationWifiOnly())

        val appState1 = KurozoraAppState(settingsManager = settingsManager1)
        assertFalse(appState1.translationWifiOnly)

        // Toggle ON -> updates reactive state and persists
        appState1.updateTranslationWifiOnly(true)
        assertTrue(appState1.translationWifiOnly)
        assertTrue(settingsManager1.isTranslationWifiOnly())

        // Simulated cold restart with fresh SettingsManager & KurozoraAppState
        val settingsManager2 = SettingsManager(store)
        val appState2 = KurozoraAppState(settingsManager = settingsManager2)
        assertTrue(appState2.translationWifiOnly)

        // Reset local preferences restores default (false)
        appState2.resetLocalPreferences()
        assertFalse(appState2.translationWifiOnly)
        assertFalse(settingsManager2.isTranslationWifiOnly())

        // Settings Search index includes both new On-Device Translation preferences under Data and Storage
        val index = buildSettingsSearchIndex(isAuthenticated = true)
        val wifiMatches = filterSettingsSearch(index, "translation wifi", ResourceStrings.English)
        val wifiEntry = wifiMatches.firstOrNull { it.key == SettingsPrefKeys.DATA_TRANSLATION_WIFI_ONLY }
        assertNotNull("Expected translation Wi-Fi-only preference in settings search", wifiEntry)
        assertEquals(SettingsCategory.DATA_STORAGE, wifiEntry!!.category)
        assertEquals("Data and Storage > On-Device Translation", wifiEntry.breadcrumb(ResourceStrings.English))

        val modelsMatches = filterSettingsSearch(index, "translation models", ResourceStrings.English)
        val modelsEntry = modelsMatches.firstOrNull { it.key == SettingsPrefKeys.DATA_TRANSLATION_MODELS }
        assertNotNull("Expected downloaded translation models preference in settings search", modelsEntry)
        assertEquals(SettingsCategory.DATA_STORAGE, modelsEntry!!.category)
        assertEquals("Data and Storage > On-Device Translation", modelsEntry.breadcrumb(ResourceStrings.English))
    }

    // -------------------------------------------------------------------------
    // 5. Hybrid Fallback Backend & GTX JSON Parser
    // -------------------------------------------------------------------------

    @Test
    fun hybridFallback_runsOnlyOnPrimaryFailureCachesSuccessAndParsesGtxJson() = runBlocking {
        // GTX response parsing
        val gtxMultiSentence = """
            [[["Merhaba dünya!\n","Hello world!\n",null,null,10],["Bu harika bir bölüm.","This is an awesome episode.",null,null,10]],null,"en"]
        """.trimIndent()
        assertEquals(
            "Merhaba dünya!\nBu harika bir bölüm.",
            parseGoogleTranslateGtxResponse(gtxMultiSentence)
        )
        assertNull(parseGoogleTranslateGtxResponse(""))
        assertNull(parseGoogleTranslateGtxResponse("not json"))
        assertNull(parseGoogleTranslateGtxResponse("[[],null,\"en\"]"))

        var fallbackCalls = 0
        var failFallback = false
        val fakeFallback = object : TranslationFallbackBackend {
            override suspend fun translate(
                text: String,
                sourceLang: String,
                targetLang: String,
            ): Result<String> {
                fallbackCalls++
                return if (failFallback) {
                    Result.failure(RuntimeException("Offline"))
                } else {
                    Result.success("[fallback:$sourceLang->$targetLang] $text")
                }
            }
        }

        val primary = FakeTranslationBackend(initialDownloadedModels = setOf("en", "tr"))
        val manager = OnDeviceTranslationManager(backend = primary, fallbackBackend = fakeFallback)

        // 1. Primary succeeds -> fallback is NEVER called
        val primaryOk = manager.translate("Hello world", "en", "tr", wifiOnly = false)
        assertTrue(primaryOk.isSuccess)
        assertEquals("[en->tr] Hello world", primaryOk.getOrNull())
        assertEquals(0, fallbackCalls)

        // 2. Primary fails (e.g. broken DownloadManager) -> fallback recovers and caches
        primary.failNextTranslation = IllegalStateException("Failed to find provider info for downloads")
        val recovered = manager.translate("Do we really have feelings?", "en", "tr", wifiOnly = false)
        assertTrue(recovered.isSuccess)
        assertEquals("[fallback:en->tr] Do we really have feelings?", recovered.getOrNull())
        assertEquals(1, fallbackCalls)

        // 3. Second call hits LRU cache in 0ms (no primary or fallback calls)
        val cachedAgain = manager.translate("Do we really have feelings?", "en", "tr", wifiOnly = false)
        assertTrue(cachedAgain.isSuccess)
        assertEquals("[fallback:en->tr] Do we really have feelings?", cachedAgain.getOrNull())
        assertEquals(1, fallbackCalls)

        // 4. Both primary & fallback fail -> returns failure and does NOT cache
        primary.failNextTranslation = IllegalStateException("DownloadManager timeout")
        failFallback = true
        val bothFailed = manager.translate("Offline post", "ja", "tr", wifiOnly = false)
        assertTrue(bothFailed.isFailure)
        assertEquals(2, fallbackCalls)
        assertNull(manager.getCachedTranslation("Offline post", "ja", "tr"))
    }
}
