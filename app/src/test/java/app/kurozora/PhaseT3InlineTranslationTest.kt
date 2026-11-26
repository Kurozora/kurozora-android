package app.kurozora

import app.kurozora.core.translation.OnDeviceTranslationBackend
import app.kurozora.core.translation.OnDeviceTranslationManager
import app.kurozora.core.translation.stripNonTranslatableTokens
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.AppStatusBarKind
import app.kurozora.ui.components.InlineTranslationPhase
import app.kurozora.ui.components.InlineTranslationStateHolder
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.components.applyTranslationModelDownloadBanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhaseT3InlineTranslationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeInlineTranslationBackend(
        private val supportedLanguages: Set<String> = setOf("en", "tr", "ja", "es", "de"),
        initialDownloadedModels: Set<String> = emptySet(),
    ) : OnDeviceTranslationBackend {
        val downloadedModels = initialDownloadedModels.toMutableSet()
        val languageByText = mutableMapOf<String, String?>()
        var failNextTranslation: Throwable? = null
        var failAfterStartingDownload: Throwable? = null
        var translateCalls = 0
        var onDownloadCallbackObserved: ((Boolean) -> Unit)? = null

        override fun isSupportedLanguage(langCode: String): Boolean =
            langCode.lowercase() in supportedLanguages

        override suspend fun identifyLanguage(cleanedText: String): String? =
            languageByText[cleanedText]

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

            failAfterStartingDownload?.let { err ->
                failAfterStartingDownload = null
                onDownloadingChanged(true)
                onDownloadCallbackObserved?.invoke(true)
                // Intentionally fail without emitting onDownloadingChanged(false) to verify finally cleanup
                return Result.failure(err)
            }

            failNextTranslation?.let { err ->
                failNextTranslation = null
                return Result.failure(err)
            }

            val needsDownload = sourceLang !in downloadedModels || targetLang !in downloadedModels
            if (needsDownload) {
                onDownloadingChanged(true)
                onDownloadCallbackObserved?.invoke(true)
                downloadedModels.add(sourceLang)
                downloadedModels.add(targetLang)
                onDownloadingChanged(false)
                onDownloadCallbackObserved?.invoke(false)
            }
            return Result.success("[$sourceLang->$targetLang] $text")
        }

        override suspend fun getDownloadedLanguageModels(): Set<String> = downloadedModels.toSet()

        override suspend fun deleteLanguageModel(langCode: String): Boolean =
            downloadedModels.remove(langCode.lowercase())
    }

    @Test
    fun sameLanguageOrNonTranslatableText_hidesControlCompletely() = runBlocking {
        val backend = FakeInlineTranslationBackend(initialDownloadedModels = setOf("en", "tr"))
        val manager = OnDeviceTranslationManager(backend)
        val holder = InlineTranslationStateHolder(manager)

        val englishPost = "One Piece Episode 1015 is pure cinema!"
        backend.languageByText[stripNonTranslatableTokens(englishPost)] = "en"

        holder.detect(originalText = englishPost, targetLanguageCode = "en")
        assertFalse(holder.shouldShowControl)
        assertNull(holder.sourceLanguageCode)
        assertEquals(InlineTranslationPhase.Idle, holder.phase)
        assertEquals(englishPost, holder.displayedText(englishPost))

        // Null manager (e.g., Compose previews / isolated tests) stays safely hidden
        val previewHolder = InlineTranslationStateHolder(translationManager = null)
        previewHolder.detect(originalText = englishPost, targetLanguageCode = "tr")
        assertFalse(previewHolder.shouldShowControl)
        assertEquals(englishPost, previewHolder.displayedText(englishPost))
    }

    @Test
    fun foreignLanguage_downloadsTranslatesTogglesOriginalAndHitsCacheOnSecondTranslate() = runBlocking {
        val backend = FakeInlineTranslationBackend(initialDownloadedModels = setOf("en"))
        val manager = OnDeviceTranslationManager(backend)
        val holder = InlineTranslationStateHolder(manager)

        val englishPost = "One Piece is an unforgettable adventure."
        backend.languageByText[stripNonTranslatableTokens(englishPost)] = "en-US"

        // 1. Detect foreign language ("en" vs target "tr") -> Idle with shouldShowControl == true
        holder.detect(originalText = englishPost, targetLanguageCode = "tr")
        assertTrue(holder.shouldShowControl)
        assertEquals("en", holder.sourceLanguageCode)
        assertEquals(InlineTranslationPhase.Idle, holder.phase)
        assertEquals(englishPost, holder.displayedText(englishPost))

        // 2. First translate downloads missing "tr" model, observes DownloadingModel -> Translated
        val observedPhases = mutableListOf<InlineTranslationPhase>()
        val downloadStatuses = mutableListOf<Boolean>()
        backend.onDownloadCallbackObserved = {
            observedPhases.add(holder.phase)
        }

        holder.translate(
            originalText = englishPost,
            targetLanguageCode = "tr",
            wifiOnly = false,
            onModelDownloadStatus = { downloadStatuses.add(it) },
        )

        assertEquals(listOf(true, false), downloadStatuses)
        assertEquals(
            listOf(InlineTranslationPhase.DownloadingModel, InlineTranslationPhase.Translating),
            observedPhases,
        )
        assertEquals(
            InlineTranslationPhase.Translated("[en->tr] $englishPost"),
            holder.phase,
        )
        assertEquals("[en->tr] $englishPost", holder.displayedText(englishPost))
        assertEquals(1, backend.translateCalls)

        // 3. Show original returns immediately to Idle while keeping cached translation
        holder.showOriginal()
        assertEquals(InlineTranslationPhase.Idle, holder.phase)
        assertEquals(englishPost, holder.displayedText(englishPost))
        assertTrue(holder.shouldShowControl)

        // 4. Second translate hits 0ms session cache with 0 backend calls & 0 download callbacks
        downloadStatuses.clear()
        holder.translate(
            originalText = englishPost,
            targetLanguageCode = "tr",
            wifiOnly = false,
            onModelDownloadStatus = { downloadStatuses.add(it) },
        )

        assertEquals(
            InlineTranslationPhase.Translated("[en->tr] $englishPost"),
            holder.phase,
        )
        assertEquals(1, backend.translateCalls)
        assertTrue(downloadStatuses.isEmpty())
    }

    @Test
    fun backendError_transitionsToErrorCleansDownloadStatusAndRecoversOnRetry() = runBlocking {
        val backend = FakeInlineTranslationBackend(initialDownloadedModels = setOf("en"))
        val manager = OnDeviceTranslationManager(backend)
        val holder = InlineTranslationStateHolder(manager)

        val japaneseBio = "ワンピースとアニメが大好きです！"
        backend.languageByText[stripNonTranslatableTokens(japaneseBio)] = "ja-JP"

        holder.detect(originalText = japaneseBio, targetLanguageCode = "en")
        assertTrue(holder.shouldShowControl)
        assertEquals("ja", holder.sourceLanguageCode)

        // Case A: Fails mid-download without backend emitting false -> finally still calls onModelDownloadStatus(false)
        backend.failAfterStartingDownload = IllegalStateException("Network interrupted during model download")
        val downloadStatusesA = mutableListOf<Boolean>()
        holder.translate(
            originalText = japaneseBio,
            targetLanguageCode = "en",
            wifiOnly = true,
            onModelDownloadStatus = { downloadStatusesA.add(it) },
        )
        assertEquals(InlineTranslationPhase.Error, holder.phase)
        assertEquals(japaneseBio, holder.displayedText(japaneseBio))
        assertEquals(listOf(true, false), downloadStatusesA)

        // Case B: Immediate backend failure before download -> Error + clean onModelDownloadStatus(false)
        backend.failNextTranslation = IllegalStateException("Wi-Fi required")
        val downloadStatusesB = mutableListOf<Boolean>()
        holder.translate(
            originalText = japaneseBio,
            targetLanguageCode = "en",
            wifiOnly = true,
            onModelDownloadStatus = { downloadStatusesB.add(it) },
        )
        assertEquals(InlineTranslationPhase.Error, holder.phase)
        assertEquals(listOf(false), downloadStatusesB)

        // Case C: Retry succeeds cleanly and transitions to Translated
        val downloadStatusesC = mutableListOf<Boolean>()
        holder.translate(
            originalText = japaneseBio,
            targetLanguageCode = "en",
            wifiOnly = false,
            onModelDownloadStatus = { downloadStatusesC.add(it) },
        )
        assertEquals(listOf(true, false), downloadStatusesC)
        assertEquals(
            InlineTranslationPhase.Translated("[ja->en] $japaneseBio"),
            holder.phase,
        )
        assertEquals("[ja->en] $japaneseBio", holder.displayedText(japaneseBio))
    }

    @Test
    fun downloadBannerHelper_showsDownloadingDismissesCleanlyAndNeverClobbersOfflineBanner() {
        val bannerState = TopBannerState()

        // 1. Shows DOWNLOADING banner and dismisses when finished
        var ownsBanner = applyTranslationModelDownloadBanner(
            topBannerState = bannerState,
            downloading = true,
            bannerMessage = "Downloading English language model…",
            ownedDownloadBanner = false,
        )
        assertTrue(ownsBanner)
        assertEquals(AppStatusBarKind.DOWNLOADING, bannerState.activeItem.value?.kind)
        assertEquals("Downloading English language model…", bannerState.activeItem.value?.message)

        ownsBanner = applyTranslationModelDownloadBanner(
            topBannerState = bannerState,
            downloading = false,
            bannerMessage = "",
            ownedDownloadBanner = ownsBanner,
        )
        assertFalse(ownsBanner)
        assertNull(bannerState.activeItem.value)

        // 2. Active OFFLINE banner is never overwritten by DOWNLOADING or dismissed by download completion
        bannerState.showOffline()
        assertEquals(AppStatusBarKind.OFFLINE, bannerState.activeItem.value?.kind)

        ownsBanner = applyTranslationModelDownloadBanner(
            topBannerState = bannerState,
            downloading = true,
            bannerMessage = "Downloading Japanese language model…",
            ownedDownloadBanner = false,
        )
        assertFalse(ownsBanner)
        assertEquals(AppStatusBarKind.OFFLINE, bannerState.activeItem.value?.kind)

        ownsBanner = applyTranslationModelDownloadBanner(
            topBannerState = bannerState,
            downloading = false,
            bannerMessage = "",
            ownedDownloadBanner = true,
        )
        assertFalse(ownsBanner)
        assertEquals(AppStatusBarKind.OFFLINE, bannerState.activeItem.value?.kind)
    }
}
