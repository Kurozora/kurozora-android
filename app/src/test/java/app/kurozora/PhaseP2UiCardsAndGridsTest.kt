package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.episodeGridColumns
import app.kurozora.ui.components.portraitGridColumns
import app.kurozora.ui.components.trailerGridColumns
import app.kurozora.ui.screens.detail.game.GameDetailState
import app.kurozora.ui.screens.detail.game.GameDetailViewModel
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
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.game.GameResponse
import kurozorakit.data.models.library.LibraryAttributes
import kurozorakit.data.models.literature.LiteratureResponse
import kurozorakit.data.models.show.ShowResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * Phase P-2 unit tests covering:
 * 1. Responsive grid column calculators (`episodeGridColumns`, `trailerGridColumns`, `portraitGridColumns`).
 * 2. `ShowDetailViewModel`, `LiteratureDetailViewModel`, and `GameDetailViewModel` hydrating
 *    `DetailData.givenRating` & `givenReview` from `attrs.library` and updating them on edit/delete.
 */
class PhaseP2UiCardsAndGridsTest {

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

    @Test
    fun episodeGridColumnsScalesAcrossPhoneTabletAndWideScreens() {
        assertEquals(1, episodeGridColumns(360f))
        assertEquals(1, episodeGridColumns(412f))
        assertEquals(1, episodeGridColumns(599.9f))
        assertEquals(2, episodeGridColumns(600f))
        assertEquals(2, episodeGridColumns(839.9f))
        assertEquals(3, episodeGridColumns(840f))
        assertEquals(3, episodeGridColumns(1200f))
    }

    @Test
    fun trailerGridColumnsScalesAcrossPhoneTabletAndDesktopScreens() {
        assertEquals(1, trailerGridColumns(360f))
        assertEquals(1, trailerGridColumns(599.9f))
        assertEquals(2, trailerGridColumns(600f))
        assertEquals(2, trailerGridColumns(840f))
        assertEquals(2, trailerGridColumns(999.9f))
        assertEquals(3, trailerGridColumns(1000f))
        assertEquals(3, trailerGridColumns(1280f))
    }

    @Test
    fun portraitGridColumnsUsesThreeColumnsOnPhonesAndScalesUp() {
        assertEquals(3, portraitGridColumns(320f))
        assertEquals(3, portraitGridColumns(360f))
        assertEquals(3, portraitGridColumns(393f))
        assertEquals(3, portraitGridColumns(412f))
        assertEquals(3, portraitGridColumns(599.9f))
        assertEquals(4, portraitGridColumns(600f))
        assertEquals(4, portraitGridColumns(839.9f))
        assertEquals(6, portraitGridColumns(840f))
        assertEquals(6, portraitGridColumns(1200f))
    }

    @Test
    fun showDetailViewModelPopulatesAndUpdatesGivenRatingAndReviewFromLibrary() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseShow = seedKit.mockState!!.shows.first()
        val ratedShow = baseShow.copy(
            attributes = baseShow.attributes.copy(
                library = LibraryAttributes(
                    rating = 4.5,
                    review = "Peak adventure arc!",
                    status = KKLibrary.Status.INPROGRESS,
                )
            )
        )
        val showJson = json.encodeToString(ShowResponse(data = listOf(ratedShow), next = null))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${ratedShow.id}") { _, _ -> MockRouteResponse(200, showJson) }
        }

        val vm = ShowDetailViewModel(kit, ItemBatchFetcher(kit))
        vm.fetchShowDetails(ratedShow.id)

        awaitUntil { vm.state.value is ShowDetailState.Success }

        val initialDetail = (vm.state.value as ShowDetailState.Success).detail
        assertEquals(4.5, initialDetail.givenRating!!, 0.001)
        assertEquals("Peak adventure arc!", initialDetail.givenReview)

        vm.updateOwnRatingAndReview(5.0, "Masterpiece!")
        val updatedDetail = (vm.state.value as ShowDetailState.Success).detail
        assertEquals(5.0, updatedDetail.givenRating!!, 0.001)
        assertEquals("Masterpiece!", updatedDetail.givenReview)

        vm.updateOwnRatingAndReview(null, null)
        val clearedDetail = (vm.state.value as ShowDetailState.Success).detail
        assertNull(clearedDetail.givenRating)
        assertNull(clearedDetail.givenReview)
    }

    @Test
    fun literatureDetailViewModelPopulatesAndUpdatesGivenRatingAndReviewFromLibrary() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseLit = seedKit.mockState!!.literatures.first()
        val ratedLit = baseLit.copy(
            attributes = baseLit.attributes.copy(
                library = LibraryAttributes(
                    rating = 4.0,
                    review = "Incredible paneling.",
                    status = KKLibrary.Status.COMPLETED,
                )
            )
        )
        val litJson = json.encodeToString(LiteratureResponse(data = listOf(ratedLit), next = null))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("literature/${ratedLit.id}") { _, _ -> MockRouteResponse(200, litJson) }
            onRoute("manga/${ratedLit.id}") { _, _ -> MockRouteResponse(200, litJson) }
        }

        val vm = LiteratureDetailViewModel(kit, ItemBatchFetcher(kit))
        vm.fetchLiteratureDetails(ratedLit.id)

        awaitUntil { vm.state.value is LiteratureDetailState.Success }

        val detail = (vm.state.value as LiteratureDetailState.Success).detail
        assertEquals(4.0, detail.givenRating!!, 0.001)
        assertEquals("Incredible paneling.", detail.givenReview)

        vm.updateOwnRatingAndReview(3.5, "")
        val ratingOnly = (vm.state.value as LiteratureDetailState.Success).detail
        assertEquals(3.5, ratingOnly.givenRating!!, 0.001)
        assertNull(ratingOnly.givenReview)
    }

    @Test
    fun gameDetailViewModelPopulatesAndUpdatesGivenRatingAndReviewFromLibrary() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseGame = seedKit.mockState!!.games.first()
        val ratedGame = baseGame.copy(
            attributes = baseGame.attributes.copy(
                library = LibraryAttributes(
                    rating = 5.0,
                    review = null,
                    status = KKLibrary.Status.COMPLETED,
                )
            )
        )
        val gameJson = json.encodeToString(GameResponse(data = listOf(ratedGame), next = null))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("games/${ratedGame.id}") { _, _ -> MockRouteResponse(200, gameJson) }
        }

        val vm = GameDetailViewModel(kit, ItemBatchFetcher(kit))
        vm.fetchGameDetails(ratedGame.id)

        awaitUntil { vm.state.value is GameDetailState.Success }

        val detail = (vm.state.value as GameDetailState.Success).detail
        assertEquals(5.0, detail.givenRating!!, 0.001)
        assertNull(detail.givenReview)

        vm.updateOwnRatingAndReview(4.5, "Great combat system.")
        val updated = (vm.state.value as GameDetailState.Success).detail
        assertEquals(4.5, updated.givenRating!!, 0.001)
        assertEquals("Great combat system.", updated.givenReview)
    }
}
