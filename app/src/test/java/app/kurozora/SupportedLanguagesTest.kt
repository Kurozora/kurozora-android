package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.detail.game.GameDetailState
import app.kurozora.ui.screens.detail.game.GameDetailViewModel
import app.kurozora.ui.screens.detail.groupAndSortSupportedLanguages
import app.kurozora.ui.screens.detail.literature.LiteratureDetailState
import app.kurozora.ui.screens.detail.literature.LiteratureDetailViewModel
import app.kurozora.ui.screens.detail.show.ShowDetailState
import app.kurozora.ui.screens.detail.show.ShowDetailViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.LanguageSupportType
import kurozorakit.data.models.language.MediaLanguage
import kurozorakit.data.models.language.MediaLanguageResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SupportedLanguagesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. Pure Grouping & Sorting Logic
    // -------------------------------------------------------------------------

    @Test
    fun groupAndSortSupportedLanguages_handlesEmptyList() {
        assertEquals(emptyList<Any>(), groupAndSortSupportedLanguages(emptyList(), "en"))
    }

    @Test
    fun groupAndSortSupportedLanguages_prioritizesViewerThenOriginalThenAlphabeticalAndDeduplicatesTypes() {
        val raw = listOf(
            MediaLanguage(name = "Spanish", code = "es", iso6393 = "spa", type = LanguageSupportType.subtitles, isOriginal = false),
            MediaLanguage(name = "Japanese", code = "ja", iso6393 = "jpn", type = LanguageSupportType.text, isOriginal = true),
            MediaLanguage(name = "Japanese", code = "ja", iso6393 = "jpn", type = LanguageSupportType.audio, isOriginal = true),
            MediaLanguage(name = "Japanese", code = "ja", iso6393 = "jpn", type = LanguageSupportType.audio, isOriginal = false),
            MediaLanguage(name = "Turkish", code = "tr", iso6393 = "tur", type = LanguageSupportType.subtitles, isOriginal = false),
            MediaLanguage(name = "Turkish", code = "tr", iso6393 = "tur", type = LanguageSupportType.`interface`, isOriginal = false),
            MediaLanguage(name = "Arabic", code = "ar", iso6393 = "ara", type = LanguageSupportType.subtitles, isOriginal = false),
            MediaLanguage(name = "English", code = "en", iso6393 = "eng", type = LanguageSupportType.subtitles, isOriginal = false),
            MediaLanguage(name = "English", code = "en", iso6393 = "eng", type = LanguageSupportType.audio, isOriginal = false),
        )

        val result = groupAndSortSupportedLanguages(raw, viewerLanguageCode = "tr-TR")

        assertEquals(listOf("tr", "ja", "ar", "en", "es"), result.map { it.code })

        // Viewer language first
        val tr = result[0]
        assertTrue(tr.isViewerLanguage)
        assertFalse(tr.isOriginal)
        assertEquals(listOf(LanguageSupportType.subtitles, LanguageSupportType.`interface`), tr.types)

        // Original language second with deduplicated types sorted by rawValue
        val ja = result[1]
        assertFalse(ja.isViewerLanguage)
        assertTrue(ja.isOriginal)
        assertEquals(listOf(LanguageSupportType.audio, LanguageSupportType.text), ja.types)

        // Remaining alphabetically: Arabic, English, Spanish
        val en = result[3]
        assertEquals(listOf(LanguageSupportType.audio, LanguageSupportType.subtitles), en.types)
    }

    @Test
    fun groupAndSortSupportedLanguages_viewerEqualsOriginalSetsBothFlagsOnSingleEntry() {
        val raw = listOf(
            MediaLanguage(name = "Japanese", code = "ja", iso6393 = "jpn", type = LanguageSupportType.subtitles, isOriginal = false),
            MediaLanguage(name = "Japanese", code = "ja", iso6393 = "jpn", type = LanguageSupportType.audio, isOriginal = true),
            MediaLanguage(name = "French", code = "fr", iso6393 = "fra", type = LanguageSupportType.subtitles, isOriginal = false),
        )

        val result = groupAndSortSupportedLanguages(raw, viewerLanguageCode = "ja_JP")

        assertEquals(2, result.size)
        val first = result.first()
        assertEquals("ja", first.code)
        assertTrue(first.isViewerLanguage)
        assertTrue(first.isOriginal)
        assertEquals(listOf(LanguageSupportType.audio, LanguageSupportType.subtitles), first.types)
    }

    // -------------------------------------------------------------------------
    // 2. ViewModel Hydration, 404 Resilience & Lazy Retry
    // -------------------------------------------------------------------------

    @Test
    fun showLiteratureAndGameViewModels_hydrateSupportedLanguages() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val showId = mockState.shows.first().id
        val litId = mockState.literatures.first().id
        val gameId = mockState.games.first().id

        val showLanguagesJson = json.encodeToString(
            MediaLanguageResponse(
                data = listOf(
                    MediaLanguage("Japanese", "ja", "jpn", LanguageSupportType.audio, isOriginal = true),
                    MediaLanguage("English", "en", "eng", LanguageSupportType.subtitles, isOriginal = false),
                )
            )
        )
        val litLanguagesJson = json.encodeToString(
            MediaLanguageResponse(
                data = listOf(
                    MediaLanguage("Japanese", "ja", "jpn", LanguageSupportType.text, isOriginal = true),
                    MediaLanguage("English", "en", "eng", LanguageSupportType.text, isOriginal = false),
                )
            )
        )
        val gameLanguagesJson = json.encodeToString(
            MediaLanguageResponse(
                data = listOf(
                    MediaLanguage("Japanese", "ja", "jpn", LanguageSupportType.audio, isOriginal = true),
                    MediaLanguage("English", "en", "eng", LanguageSupportType.`interface`, isOriginal = false),
                )
            )
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/$showId/languages") { _, _ -> MockRouteResponse(200, showLanguagesJson) }
            onRoute("manga/$litId/languages") { _, _ -> MockRouteResponse(200, litLanguagesJson) }
            onRoute("games/$gameId/languages") { _, _ -> MockRouteResponse(200, gameLanguagesJson) }
        }
        val fetcher = ItemBatchFetcher(kit)

        val showVm = ShowDetailViewModel(kit, fetcher)
        showVm.fetchShowDetails(showId)
        awaitUntil {
            val s = showVm.state.value as? ShowDetailState.Success
            s != null && s.detail.languagesLoaded
        }
        val showDetail = (showVm.state.value as ShowDetailState.Success).detail
        assertEquals(2, showDetail.supportedLanguages.size)
        assertTrue(showDetail.languagesLoaded)
        assertFalse(showDetail.isLoadingLanguages)

        val litVm = LiteratureDetailViewModel(kit, fetcher)
        litVm.fetchLiteratureDetails(litId)
        awaitUntil {
            val s = litVm.state.value as? LiteratureDetailState.Success
            s != null && s.detail.languagesLoaded
        }
        val litDetail = (litVm.state.value as LiteratureDetailState.Success).detail
        assertEquals(2, litDetail.supportedLanguages.size)
        assertEquals(LanguageSupportType.text, litDetail.supportedLanguages.first().type)
        assertTrue(litDetail.languagesLoaded)

        val gameVm = GameDetailViewModel(kit, fetcher)
        gameVm.fetchGameDetails(gameId)
        awaitUntil {
            val s = gameVm.state.value as? GameDetailState.Success
            s != null && s.detail.languagesLoaded
        }
        val gameDetail = (gameVm.state.value as GameDetailState.Success).detail
        assertEquals(2, gameDetail.supportedLanguages.size)
        assertEquals(LanguageSupportType.`interface`, gameDetail.supportedLanguages.last().type)
        assertTrue(gameDetail.languagesLoaded)
    }

    @Test
    fun detailViewModels_swallow404GracefullyAndRetryCleanlyOnLoadSupportedLanguages() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val showId = mockState.shows.first().id
        val litId = mockState.literatures.first().id
        val gameId = mockState.games.first().id

        val showCalls = AtomicInteger(0)
        val litCalls = AtomicInteger(0)
        val gameCalls = AtomicInteger(0)

        val recoveredJson = json.encodeToString(
            MediaLanguageResponse(
                data = listOf(
                    MediaLanguage("Japanese", "ja", "jpn", LanguageSupportType.audio, isOriginal = true),
                    MediaLanguage("Turkish", "tr", "tur", LanguageSupportType.subtitles, isOriginal = false),
                )
            )
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/$showId/languages") { _, _ ->
                if (showCalls.incrementAndGet() == 1) MockRouteResponse(404, """{"errors":[{"status":"404","title":"Not Found"}]}""")
                else MockRouteResponse(200, recoveredJson)
            }
            onRoute("manga/$litId/languages") { _, _ ->
                if (litCalls.incrementAndGet() == 1) MockRouteResponse(404, """{"errors":[{"status":"404","title":"Not Found"}]}""")
                else MockRouteResponse(200, recoveredJson)
            }
            onRoute("games/$gameId/languages") { _, _ ->
                if (gameCalls.incrementAndGet() == 1) MockRouteResponse(404, """{"errors":[{"status":"404","title":"Not Found"}]}""")
                else MockRouteResponse(200, recoveredJson)
            }
        }
        val fetcher = ItemBatchFetcher(kit)

        // Show: initial 404 swallowed -> screen succeeds -> loadSupportedLanguages() retries and succeeds
        val showVm = ShowDetailViewModel(kit, fetcher)
        showVm.fetchShowDetails(showId)
        awaitUntil {
            val s = showVm.state.value as? ShowDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && showCalls.get() == 1
        }
        val initialShow = (showVm.state.value as ShowDetailState.Success).detail
        assertTrue(initialShow.supportedLanguages.isEmpty())
        assertFalse(initialShow.languagesLoaded)

        showVm.loadSupportedLanguages()
        awaitUntil {
            val s = showVm.state.value as? ShowDetailState.Success
            s != null && s.detail.languagesLoaded && !s.detail.isLoadingLanguages
        }
        val retriedShow = (showVm.state.value as ShowDetailState.Success).detail
        assertEquals(2, retriedShow.supportedLanguages.size)
        assertEquals(2, showCalls.get())
        // Idempotent second call should not trigger another network fetch
        showVm.loadSupportedLanguages()
        delay(50L)
        assertEquals(2, showCalls.get())

        // Literature: initial 404 swallowed -> loadSupportedLanguages() retries and succeeds
        val litVm = LiteratureDetailViewModel(kit, fetcher)
        litVm.fetchLiteratureDetails(litId)
        awaitUntil {
            val s = litVm.state.value as? LiteratureDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && litCalls.get() == 1
        }
        assertFalse((litVm.state.value as LiteratureDetailState.Success).detail.languagesLoaded)
        litVm.loadSupportedLanguages()
        awaitUntil {
            val s = litVm.state.value as? LiteratureDetailState.Success
            s != null && s.detail.languagesLoaded && !s.detail.isLoadingLanguages
        }
        assertEquals(2, (litVm.state.value as LiteratureDetailState.Success).detail.supportedLanguages.size)
        assertEquals(2, litCalls.get())

        // Game: initial 404 swallowed -> loadSupportedLanguages() retries and succeeds
        val gameVm = GameDetailViewModel(kit, fetcher)
        gameVm.fetchGameDetails(gameId)
        awaitUntil {
            val s = gameVm.state.value as? GameDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && gameCalls.get() == 1
        }
        assertFalse((gameVm.state.value as GameDetailState.Success).detail.languagesLoaded)
        gameVm.loadSupportedLanguages()
        awaitUntil {
            val s = gameVm.state.value as? GameDetailState.Success
            s != null && s.detail.languagesLoaded && !s.detail.isLoadingLanguages
        }
        assertEquals(2, (gameVm.state.value as GameDetailState.Success).detail.supportedLanguages.size)
        assertEquals(2, gameCalls.get())
    }
}
