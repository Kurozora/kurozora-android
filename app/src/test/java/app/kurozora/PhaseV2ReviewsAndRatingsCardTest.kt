package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.character.CharacterResponse
import kurozorakit.data.models.episode.EpisodeResponse
import kurozorakit.data.models.library.LibraryAttributes
import kurozorakit.data.models.media.MediaStat
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.review.ReviewResponse
import kurozorakit.data.models.show.ShowResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PhaseV2ReviewsAndRatingsCardTest {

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
    // 1. Show Reviews See-All hydrates ReviewTargetSummary & paginates cleanly
    // -------------------------------------------------------------------------

    @Test
    fun showReviewsSubList_hydratesReviewSummaryAndPaginatesReviewsCleanly() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseShow = seedKit.mockState!!.shows.first()
        val enrichedShow = baseShow.copy(
            attributes = baseShow.attributes.copy(
                title = "One Piece",
                stats = (baseShow.attributes.stats ?: MediaStat()).copy(
                    ratingAverage = 4.6,
                    ratingCount = 1234,
                ),
                library = (baseShow.attributes.library ?: LibraryAttributes()).copy(
                    rating = 4.5,
                    review = "Peak adventure!",
                ),
            )
        )
        val rev1 = Review(id = "rev-show-1", attributes = Review.Attributes(score = 5.0, description = "Page 1 review"))
        val rev2 = Review(id = "rev-show-2", attributes = Review.Attributes(score = 4.0, description = "Page 2 review"))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${enrichedShow.id}/reviews") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(data = listOf(rev2), next = null)))
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            ReviewResponse(
                                data = listOf(rev1),
                                next = "/v1/anime/${enrichedShow.id}/reviews?page=2"
                            )
                        )
                    )
                }
            }
            onRoute("anime/${enrichedShow.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ShowResponse(data = listOf(enrichedShow))))
            }
        }

        val vm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        vm.loadSource(ItemListSource.ShowSubList(enrichedShow.id, "reviews"))

        awaitUntil {
            !vm.state.value.isLoading &&
                vm.state.value.itemIds.isNotEmpty() &&
                vm.state.value.reviewSummary != null
        }

        val summary = vm.state.value.reviewSummary
        assertNotNull("Expected reviewSummary to be hydrated", summary)
        assertEquals(enrichedShow.id, summary?.targetId)
        assertEquals("show", summary?.targetKind)
        assertEquals("One Piece", summary?.targetTitle)
        assertEquals(4.6, summary?.score ?: 0.0, 0.001)
        assertEquals(1234, summary?.ratingsCount)
        assertEquals(92, summary?.positivePercent)
        assertEquals(4.5, summary?.givenRating ?: 0.0, 0.001)
        assertEquals("Peak adventure!", summary?.givenReview)

        assertEquals(listOf("rev-show-1"), vm.state.value.itemIds)
        assertTrue(vm.state.value.hasMore)

        vm.loadMore()
        awaitUntil { !vm.state.value.isLoadingMore && !vm.state.value.hasMore }
        assertEquals(listOf("rev-show-1", "rev-show-2"), vm.state.value.itemIds)
    }

    // -------------------------------------------------------------------------
    // 2. Secondary Review Routes (EpisodeReviews & CharacterReviews)
    // -------------------------------------------------------------------------

    @Test
    fun secondaryReviewRoutes_hydrateEpisodeAndCharacterReviewSummaries() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseEpisode = seedKit.mockState!!.episodes.first()
        val enrichedEpisode = baseEpisode.copy(
            attributes = baseEpisode.attributes.copy(
                title = "I'm Luffy! The Man Who's Gonna Be King of the Pirates!",
                stats = (baseEpisode.attributes.stats ?: MediaStat()).copy(
                    ratingAverage = 4.8,
                    ratingCount = 420,
                ),
                givenRating = 5.0,
                givenReview = "Unforgettable pilot episode.",
            )
        )
        val baseCharacter = seedKit.mockState!!.characters.first()
        val enrichedCharacter = baseCharacter.copy(
            attributes = baseCharacter.attributes.copy(
                name = "Monkey D. Luffy",
                stats = (baseCharacter.attributes.stats ?: MediaStat()).copy(
                    ratingAverage = 4.9,
                    ratingCount = 980,
                ),
                givenRating = 4.5,
                givenReview = "Best captain ever.",
            )
        )
        val epReview = Review(id = "rev-ep-1", attributes = Review.Attributes(score = 5.0, description = "Great ep"))
        val chReview = Review(id = "rev-ch-1", attributes = Review.Attributes(score = 4.5, description = "Iconic"))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("episodes/${enrichedEpisode.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = listOf(epReview), next = null)))
            }
            onRoute("episodes/${enrichedEpisode.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(EpisodeResponse(data = listOf(enrichedEpisode))))
            }
            onRoute("characters/${enrichedCharacter.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = listOf(chReview), next = null)))
            }
            onRoute("characters/${enrichedCharacter.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(CharacterResponse(data = listOf(enrichedCharacter))))
            }
        }

        val epVm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        epVm.loadSource(ItemListSource.EpisodeReviews(enrichedEpisode.id))
        awaitUntil { !epVm.state.value.isLoading && epVm.state.value.reviewSummary != null }

        val epSummary = epVm.state.value.reviewSummary
        assertEquals(enrichedEpisode.id, epSummary?.targetId)
        assertEquals("episode", epSummary?.targetKind)
        assertEquals(4.8, epSummary?.score ?: 0.0, 0.001)
        assertEquals(420, epSummary?.ratingsCount)
        assertEquals(96, epSummary?.positivePercent)
        assertEquals(5.0, epSummary?.givenRating ?: 0.0, 0.001)
        assertEquals("Unforgettable pilot episode.", epSummary?.givenReview)
        assertEquals(listOf("rev-ep-1"), epVm.state.value.itemIds)

        val chVm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        chVm.loadSource(ItemListSource.CharacterReviews(enrichedCharacter.id))
        awaitUntil { !chVm.state.value.isLoading && chVm.state.value.reviewSummary != null }

        val chSummary = chVm.state.value.reviewSummary
        assertEquals(enrichedCharacter.id, chSummary?.targetId)
        assertEquals("character", chSummary?.targetKind)
        assertEquals("Monkey D. Luffy", chSummary?.targetTitle)
        assertEquals(4.9, chSummary?.score ?: 0.0, 0.001)
        assertEquals(980, chSummary?.ratingsCount)
        assertEquals(98, chSummary?.positivePercent)
        assertEquals(4.5, chSummary?.givenRating ?: 0.0, 0.001)
        assertEquals("Best captain ever.", chSummary?.givenReview)
        assertEquals(listOf("rev-ch-1"), chVm.state.value.itemIds)
    }

    // -------------------------------------------------------------------------
    // 3. updateLocalReviewSummary updates user rating & review immediately
    // -------------------------------------------------------------------------

    @Test
    fun updateLocalReviewSummary_updatesRatingAndReviewImmediately() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val baseShow = seedKit.mockState!!.shows.first()
        val enrichedShow = baseShow.copy(
            attributes = baseShow.attributes.copy(
                title = "Cowboy Bebop",
                stats = (baseShow.attributes.stats ?: MediaStat()).copy(
                    ratingAverage = 4.7,
                    ratingCount = 800,
                ),
                library = null,
            )
        )
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${enrichedShow.id}/reviews") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ReviewResponse(data = emptyList(), next = null)))
            }
            onRoute("anime/${enrichedShow.id}") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ShowResponse(data = listOf(enrichedShow))))
            }
        }

        val vm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        vm.loadSource(ItemListSource.ShowSubList(enrichedShow.id, "reviews"))
        awaitUntil { !vm.state.value.isLoading && vm.state.value.reviewSummary != null }

        assertNull(vm.state.value.reviewSummary?.givenRating)
        assertNull(vm.state.value.reviewSummary?.givenReview)

        vm.updateLocalReviewSummary(5.0, "  See you space cowboy.  ")
        assertEquals(5.0, vm.state.value.reviewSummary?.givenRating ?: 0.0, 0.001)
        assertEquals("See you space cowboy.", vm.state.value.reviewSummary?.givenReview)

        vm.updateLocalReviewSummary(4.0, "   ")
        assertEquals(4.0, vm.state.value.reviewSummary?.givenRating ?: 0.0, 0.001)
        assertNull(vm.state.value.reviewSummary?.givenReview)
    }

    // -------------------------------------------------------------------------
    // 4. Parent summary fetch error must NOT break review list or pagination
    // -------------------------------------------------------------------------

    @Test
    fun parentSummaryFetchError_doesNotBreakReviewListLoadingOrPagination() = runBlocking {
        val showId = "show-broken-parent"
        val rev1 = Review(id = "rev-err-1", attributes = Review.Attributes(score = 4.0, description = "Still loads p1"))
        val rev2 = Review(id = "rev-err-2", attributes = Review.Attributes(score = 3.5, description = "Still loads p2"))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/$showId/reviews") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(data = listOf(rev2), next = null)))
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            ReviewResponse(
                                data = listOf(rev1),
                                next = "/v1/anime/$showId/reviews?page=2"
                            )
                        )
                    )
                }
            }
            onRoute("anime/$showId") { _, _ ->
                MockRouteResponse(500, """{"errors":[{"status":500,"title":"Internal Server Error"}]}""")
            }
        }

        val vm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        vm.loadSource(ItemListSource.ShowSubList(showId, "reviews"))

        awaitUntil { !vm.state.value.isLoading && vm.state.value.itemIds.isNotEmpty() }
        // Give the parallel summary coroutine a brief window to settle after 500 error
        delay(80L)

        assertNull("Expected reviewSummary to stay null when parent endpoint fails", vm.state.value.reviewSummary)
        assertNull("Reviews list error must remain null", vm.state.value.error)
        assertEquals(listOf("rev-err-1"), vm.state.value.itemIds)
        assertTrue(vm.state.value.hasMore)

        vm.loadMore()
        awaitUntil { !vm.state.value.isLoadingMore && !vm.state.value.hasMore }
        assertEquals(listOf("rev-err-1", "rev-err-2"), vm.state.value.itemIds)
    }

    // -------------------------------------------------------------------------
    // 5. Static Source Verification for ReviewCard & ItemListScreen
    // -------------------------------------------------------------------------

    @Test
    fun reviewCardAndItemListScreen_enforcePhaseV2SourceContracts() {
        val javaRoot = listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.exists() }
        assertTrue("Expected src/main/java directory to exist", javaRoot != null && javaRoot.exists())

        val reviewCardSrc = File(javaRoot!!, "app/kurozora/ui/components/cards/ReviewCard.kt").readText()
        assertTrue("ReviewCard must use Icons.Filled.ThumbUp", reviewCardSrc.contains("Icons.Filled.ThumbUp"))
        assertTrue("ReviewCard must use Icons.Outlined.ThumbUp", reviewCardSrc.contains("Icons.Outlined.ThumbUp"))
        assertTrue("ReviewCard must use Icons.Filled.ThumbDown", reviewCardSrc.contains("Icons.Filled.ThumbDown"))
        assertTrue("ReviewCard must use Icons.Outlined.ThumbDown", reviewCardSrc.contains("Icons.Outlined.ThumbDown"))
        assertTrue("ReviewCard must use Icons.Rounded.MoreHoriz", reviewCardSrc.contains("Icons.Rounded.MoreHoriz"))
        assertTrue("ReviewCard must host a DropdownMenu", reviewCardSrc.contains("DropdownMenu("))
        assertTrue("ReviewCard must use LocalClipboardManager", reviewCardSrc.contains("LocalClipboardManager"))
        assertTrue("ReviewCard must use LocalTopBannerState", reviewCardSrc.contains("LocalTopBannerState"))
        assertTrue("ReviewCard must reference R.string.review_copied", reviewCardSrc.contains("R.string.review_copied"))
        assertTrue("ReviewCard menu must include Copy icon", reviewCardSrc.contains("Icons.Outlined.ContentCopy"))
        assertTrue("ReviewCard menu must include Edit icon", reviewCardSrc.contains("Icons.Outlined.Edit"))
        assertTrue("ReviewCard menu must include Delete icon", reviewCardSrc.contains("Icons.Outlined.Delete"))
        assertTrue("ReviewCard menu must include Flag icon", reviewCardSrc.contains("Icons.Outlined.Flag"))

        val itemListSrc = File(javaRoot, "app/kurozora/ui/screens/list/ItemListScreen.kt").readText()
        assertTrue("ItemListScreen must render RatingsAndReviewsCard", itemListSrc.contains("RatingsAndReviewsCard("))
        assertTrue(
            "ItemListScreen must guard RatingsAndReviewsCard with ItemType.Review",
            itemListSrc.contains("state.itemType == ItemType.Review && reviewSummary != null")
        )
        assertTrue("ItemListScreen must host WriteReviewModal", itemListSrc.contains("WriteReviewModal("))
        assertTrue(
            "ItemListScreen must call updateLocalReviewSummary on submit",
            itemListSrc.contains("viewModel.updateLocalReviewSummary(")
        )
        assertTrue(
            "ItemListScreen must forward onEditClick into ReviewCard",
            itemListSrc.contains("onEditClick = { onEditReview(item) }")
        )
    }

    // -------------------------------------------------------------------------
    // 6. 7-Locale Localization Verification for review_copied
    // -------------------------------------------------------------------------

    @Test
    fun reviewCopiedString_existsAndIsLocalizedAcrossAllSevenLocales() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res")).firstOrNull { it.exists() }
        assertTrue("Expected Android res directory to exist", resRoot != null && resRoot.exists())

        val localeDirs = listOf("values", "values-tr", "values-ja", "values-es", "values-de", "values-fr", "values-ar")
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val parsedByLocale = linkedMapOf<String, Map<String, String>>()

        localeDirs.forEach { dir ->
            val xmlFile = File(resRoot!!, "$dir/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())
            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()
            val nodes = document.getElementsByTagName("string")
            val map = linkedMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                map[el.getAttribute("name")] = el.textContent.trim()
            }
            parsedByLocale[dir] = map
        }

        val english = parsedByLocale.getValue("values")
        assertEquals("Review copied", english["review_copied"])

        localeDirs.filter { it != "values" }.forEach { dir ->
            val localeMap = parsedByLocale.getValue(dir)
            assertEquals("Key parity mismatch in $dir", english.keys, localeMap.keys)
            val value = localeMap["review_copied"].orEmpty()
            assertTrue("$dir missing non-blank value for review_copied", value.isNotBlank())
            assertNotEquals("$dir should localize review_copied instead of leaving English text", english["review_copied"], value)
        }
    }
}
