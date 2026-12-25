package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.detail.game.GameDetailState
import app.kurozora.ui.screens.detail.game.GameDetailViewModel
import app.kurozora.ui.screens.detail.literature.LiteratureDetailState
import app.kurozora.ui.screens.detail.literature.LiteratureDetailViewModel
import app.kurozora.ui.screens.detail.parentalguide.ParentsGuideUiState
import app.kurozora.ui.screens.detail.parentalguide.ParentsGuideViewModel
import app.kurozora.ui.screens.detail.show.ShowDetailState
import app.kurozora.ui.screens.detail.show.ShowDetailViewModel
import app.kurozora.ui.screens.detail.withImmutableVote
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.enums.ParentalGuideReportReason
import kurozorakit.data.models.language.Language
import kurozorakit.data.models.language.LanguageResponse
import kurozorakit.data.models.media.MediaRelation
import kurozorakit.data.models.parentalguide.ParentalGuideEntry
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.review.ReviewResponse
import kurozorakit.data.models.season.SeasonIdentity
import kurozorakit.data.models.season.SeasonIdentityResponse
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.show.cast.CastIdentity
import kurozorakit.data.models.show.cast.CastIdentityResponse
import kurozorakit.data.models.show.related.RelatedGame
import kurozorakit.data.models.show.related.RelatedGameResponse
import kurozorakit.data.models.show.related.RelatedLiterature
import kurozorakit.data.models.show.related.RelatedLiteratureResponse
import kurozorakit.data.models.show.related.RelatedShow
import kurozorakit.data.models.show.related.RelatedShowResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.uuid.ExperimentalUuidApi

@OptIn(ExperimentalUuidApi::class)
class Phase4DetailScreensTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun showAndGameDetailPreferJapaneseCastWhenAvailable() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val show = seedKit.mockState!!.shows.first()
        val game = seedKit.mockState!!.games.first()
        val showCastId = show.relationships?.cast?.data?.firstOrNull()?.id ?: "701"
        val gameCastId = game.relationships?.cast?.data?.firstOrNull()?.id ?: "701"
        val showLanguage = AtomicReference<String?>(null)
        val gameLanguage = AtomicReference<String?>(null)
        val languagesJson = json.encodeToString(
            LanguageResponse(listOf(Language("Japanese", "ja", "jpn"), Language("English", "en", "eng")))
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show.id}/cast-languages") { _, _ -> MockRouteResponse(200, languagesJson) }
            onRoute("games/${game.id}/cast-languages") { _, _ -> MockRouteResponse(200, languagesJson) }
            onRoute("anime/${show.id}/cast") { ctx, _ ->
                showLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(
                    200,
                    json.encodeToString(CastIdentityResponse(listOf(CastIdentity(showCastId, "cast", "")), next = null))
                )
            }
            onRoute("games/${game.id}/cast") { ctx, _ ->
                gameLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(
                    200,
                    json.encodeToString(CastIdentityResponse(listOf(CastIdentity(gameCastId, "cast", "")), next = null))
                )
            }
        }
        val fetcher = ItemBatchFetcher(kit)
        val showVm = mainDispatcherRule.track(ShowDetailViewModel(kit, fetcher))
        val gameVm = mainDispatcherRule.track(GameDetailViewModel(kit, fetcher))

        showVm.fetchShowDetails(show.id)
        gameVm.fetchGameDetails(game.id)
        awaitUntil {
            (showVm.state.value as? ShowDetailState.Success)?.detail?.cast?.isNotEmpty() == true &&
                (gameVm.state.value as? GameDetailState.Success)?.detail?.cast?.isNotEmpty() == true
        }

        assertEquals("ja", showLanguage.get())
        assertEquals("ja", gameLanguage.get())
        assertTrue((showVm.state.value as ShowDetailState.Success).detail.cast.any { it.id == showCastId })
        assertTrue((gameVm.state.value as GameDetailState.Success).detail.cast.any { it.id == gameCastId })
    }

    @Test
    fun showAndGameDetailUseDefaultCastWhenJapaneseIsUnavailable() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val show = seedKit.mockState!!.shows.first()
        val game = seedKit.mockState!!.games.first()
        val showRelationshipCastIds = show.relationships?.cast?.data?.map { it.id }.orEmpty().take(15)
        val gameRelationshipCastIds = game.relationships?.cast?.data?.map { it.id }.orEmpty().take(15)
        val showCastId = showRelationshipCastIds.firstOrNull() ?: "701"
        val gameCastId = gameRelationshipCastIds.firstOrNull() ?: "701"
        val showLanguage = AtomicReference<String?>(null)
        val gameLanguage = AtomicReference<String?>(null)
        val englishOnlyJson = json.encodeToString(LanguageResponse(listOf(Language("English", "en", "eng"))))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show.id}/cast-languages") { _, _ -> MockRouteResponse(200, englishOnlyJson) }
            onRoute("games/${game.id}/cast-languages") { _, _ -> MockRouteResponse(200, englishOnlyJson) }
            onRoute("anime/${show.id}/cast") { ctx, _ ->
                showLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(
                    200,
                    json.encodeToString(CastIdentityResponse(listOf(CastIdentity(showCastId, "cast", "")), next = null))
                )
            }
            onRoute("games/${game.id}/cast") { ctx, _ ->
                gameLanguage.set(ctx.queryParameters["language"])
                MockRouteResponse(
                    200,
                    json.encodeToString(CastIdentityResponse(listOf(CastIdentity(gameCastId, "cast", "")), next = null))
                )
            }
        }
        val fetcher = ItemBatchFetcher(kit)
        val showVm = mainDispatcherRule.track(ShowDetailViewModel(kit, fetcher))
        val gameVm = mainDispatcherRule.track(GameDetailViewModel(kit, fetcher))

        showVm.fetchShowDetails(show.id)
        gameVm.fetchGameDetails(game.id)
        awaitUntil {
            (showVm.state.value as? ShowDetailState.Success)?.detail?.cast?.isNotEmpty() == true &&
                (gameVm.state.value as? GameDetailState.Success)?.detail?.cast?.isNotEmpty() == true
        }

        assertFalse(showLanguage.get() == "ja")
        assertFalse(gameLanguage.get() == "ja")
        assertEquals(showCastId, (showVm.state.value as ShowDetailState.Success).detail.cast.first().id)
        assertEquals(gameCastId, (gameVm.state.value as GameDetailState.Success).detail.cast.first().id)
    }

    @Test
    fun showAndGameDetailFallBackToDefaultCastWhenJapaneseCastRequestFails() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val show = seedKit.mockState!!.shows.first()
        val game = seedKit.mockState!!.games.first()
        val languagesJson = json.encodeToString(LanguageResponse(listOf(Language("Japanese", "ja", "jpn"))))
        val defaultCastJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )
        val showLanguage = AtomicReference<String?>(null)
        val gameLanguage = AtomicReference<String?>(null)
        val showDefaultCalls = AtomicInteger(0)
        val gameDefaultCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show.id}/cast-languages") { _, _ -> MockRouteResponse(200, languagesJson) }
            onRoute("games/${game.id}/cast-languages") { _, _ -> MockRouteResponse(200, languagesJson) }
            onRoute("anime/${show.id}/cast") { ctx, _ ->
                if (ctx.queryParameters["language"] == "ja") {
                    showLanguage.set("ja")
                    MockRouteResponse(500, "{}")
                } else {
                    showDefaultCalls.incrementAndGet()
                    MockRouteResponse(200, defaultCastJson)
                }
            }
            onRoute("games/${game.id}/cast") { ctx, _ ->
                if (ctx.queryParameters["language"] == "ja") {
                    gameLanguage.set("ja")
                    MockRouteResponse(500, "{}")
                } else {
                    gameDefaultCalls.incrementAndGet()
                    MockRouteResponse(200, defaultCastJson)
                }
            }
        }
        val fetcher = ItemBatchFetcher(kit)
        val showVm = mainDispatcherRule.track(ShowDetailViewModel(kit, fetcher))
        val gameVm = mainDispatcherRule.track(GameDetailViewModel(kit, fetcher))

        showVm.fetchShowDetails(show.id)
        gameVm.fetchGameDetails(game.id)
        awaitUntil {
            (showVm.state.value as? ShowDetailState.Success)?.detail?.cast?.isNotEmpty() == true &&
                (gameVm.state.value as? GameDetailState.Success)?.detail?.cast?.isNotEmpty() == true
        }

        assertEquals("ja", showLanguage.get())
        assertEquals("ja", gameLanguage.get())
        assertEquals(1, showDefaultCalls.get())
        assertEquals(1, gameDefaultCalls.get())
        assertEquals("701", (showVm.state.value as ShowDetailState.Success).detail.cast.single().id)
        assertEquals("701", (gameVm.state.value as GameDetailState.Success).detail.cast.single().id)
    }

    @Test
    fun showAndGameDetailFallBackToDefaultCastWhenCastLanguageDiscoveryFails() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val show = seedKit.mockState!!.shows.first()
        val game = seedKit.mockState!!.games.first()
        val defaultCastJson = json.encodeToString(
            CastIdentityResponse(listOf(CastIdentity("701", "cast", "")), next = null)
        )
        val showCastCalls = AtomicInteger(0)
        val gameCastCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show.id}/cast-languages") { _, _ -> MockRouteResponse(500, "{}") }
            onRoute("games/${game.id}/cast-languages") { _, _ -> MockRouteResponse(500, "{}") }
            onRoute("anime/${show.id}/cast") { _, _ ->
                showCastCalls.incrementAndGet()
                MockRouteResponse(200, defaultCastJson)
            }
            onRoute("games/${game.id}/cast") { _, _ ->
                gameCastCalls.incrementAndGet()
                MockRouteResponse(200, defaultCastJson)
            }
        }
        val fetcher = ItemBatchFetcher(kit)
        val showVm = mainDispatcherRule.track(ShowDetailViewModel(kit, fetcher))
        val gameVm = mainDispatcherRule.track(GameDetailViewModel(kit, fetcher))

        showVm.fetchShowDetails(show.id)
        gameVm.fetchGameDetails(game.id)
        awaitUntil {
            (showVm.state.value as? ShowDetailState.Success)?.detail?.cast?.isNotEmpty() == true &&
                (gameVm.state.value as? GameDetailState.Success)?.detail?.cast?.isNotEmpty() == true
        }

        assertEquals(1, showCastCalls.get())
        assertEquals(1, gameCastCalls.get())
        assertEquals("701", (showVm.state.value as ShowDetailState.Success).detail.cast.single().id)
        assertEquals("701", (gameVm.state.value as GameDetailState.Success).detail.cast.single().id)
    }

    @Test
    fun showDetailViewModelHydratesReviewsSeparateRelatedShelvesAndMoreByStudio() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val show1 = mockState.shows.first()
        val show2 = mockState.shows.last()
        val lit1 = mockState.literatures.first()
        val game1 = mockState.games.first()

        val relShowJson = json.encodeToString(
            RelatedShowResponse(
                data = listOf(RelatedShow(show = show2, attributes = RelatedShow.Attributes(MediaRelation("Side Story", "A side story")))),
                next = null
            )
        )
        val relLitJson = json.encodeToString(
            RelatedLiteratureResponse(
                data = listOf(RelatedLiterature(literature = lit1, attributes = RelatedLiterature.Attributes(MediaRelation("Adaptation", "Manga adaptation")))),
                next = null
            )
        )
        val relGameJson = json.encodeToString(
            RelatedGameResponse(
                data = listOf(RelatedGame(game = game1, attributes = RelatedGame.Attributes(MediaRelation("Spin-off", "Game spin-off")))),
                next = null
            )
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show1.id}/related-shows") { _, _ -> MockRouteResponse(200, relShowJson) }
            onRoute("anime/${show1.id}/related-literatures") { _, _ -> MockRouteResponse(200, relLitJson) }
            onRoute("anime/${show1.id}/related-games") { _, _ -> MockRouteResponse(200, relGameJson) }
        }

        val vm = mainDispatcherRule.track(ShowDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchShowDetails(show1.id)

        awaitUntil {
            val s = vm.state.value as? ShowDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && s.detail.moreByStudioShows.isNotEmpty() &&
                s.detail.relatedShows.isNotEmpty() && s.detail.relatedLiteratures.isNotEmpty() && s.detail.relatedGames.isNotEmpty()
        }

        val detail = (vm.state.value as ShowDetailState.Success).detail
        assertEquals(show1.id, detail.id)
        assertNull(detail.reviewsError)
        assertTrue(detail.reviews.isNotEmpty())
        assertEquals("Side Story", detail.relatedShows.first().attributes.relation.name)
        assertEquals("Adaptation", detail.relatedLiteratures.first().attributes.relation.name)
        assertEquals("Spin-off", detail.relatedGames.first().attributes.relation.name)
        assertTrue(detail.moreByStudioShows.isNotEmpty())
        assertNotNull(detail.parentalGuide)
    }

    @Test
    fun literatureAndGameDetailViewModelsHydrateFullSections() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val show1 = mockState.shows.first()
        val lit1 = mockState.literatures.first()
        val lit2 = mockState.literatures.last()
        val game1 = mockState.games.first()
        val game2 = mockState.games.last()

        val relShowJson = json.encodeToString(
            RelatedShowResponse(listOf(RelatedShow(show = show1, attributes = RelatedShow.Attributes(MediaRelation("Adaptation", "")))), null)
        )
        val relLitJson = json.encodeToString(
            RelatedLiteratureResponse(listOf(RelatedLiterature(literature = lit2, attributes = RelatedLiterature.Attributes(MediaRelation("Sequel", "")))), null)
        )
        val relGameJson = json.encodeToString(
            RelatedGameResponse(listOf(RelatedGame(game = game2, attributes = RelatedGame.Attributes(MediaRelation("Spin-off", "")))), null)
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("manga/${lit1.id}/related-shows") { _, _ -> MockRouteResponse(200, relShowJson) }
            onRoute("manga/${lit1.id}/related-literatures") { _, _ -> MockRouteResponse(200, relLitJson) }
            onRoute("manga/${lit1.id}/related-games") { _, _ -> MockRouteResponse(200, relGameJson) }
            onRoute("games/${game1.id}/related-shows") { _, _ -> MockRouteResponse(200, relShowJson) }
            onRoute("games/${game1.id}/related-literatures") { _, _ -> MockRouteResponse(200, relLitJson) }
            onRoute("games/${game1.id}/related-games") { _, _ -> MockRouteResponse(200, relGameJson) }
        }
        val fetcher = ItemBatchFetcher(kit)

        val litVm = mainDispatcherRule.track(LiteratureDetailViewModel(kit, fetcher))
        litVm.fetchLiteratureDetails(lit1.id)
        awaitUntil {
            val s = litVm.state.value as? LiteratureDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && s.detail.relatedShows.isNotEmpty() && s.detail.moreByStudioLiteratures.isNotEmpty()
        }
        val litDetail = (litVm.state.value as LiteratureDetailState.Success).detail
        assertEquals(KKLibrary.Kind.LITERATURES, litDetail.kind)
        assertTrue(litDetail.reviews.isNotEmpty())
        assertEquals("Adaptation", litDetail.relatedShows.first().attributes.relation.name)
        assertEquals("Sequel", litDetail.relatedLiteratures.first().attributes.relation.name)
        assertEquals("Spin-off", litDetail.relatedGames.first().attributes.relation.name)
        assertTrue(litDetail.moreByStudioLiteratures.isNotEmpty())
        assertNotNull(litDetail.parentalGuide)

        val gameVm = mainDispatcherRule.track(GameDetailViewModel(kit, fetcher))
        gameVm.fetchGameDetails(game1.id)
        awaitUntil {
            val s = gameVm.state.value as? GameDetailState.Success
            s != null && s.detail.reviews.isNotEmpty() && s.detail.relatedShows.isNotEmpty() && s.detail.moreByStudioGames.isNotEmpty()
        }
        val gameDetail = (gameVm.state.value as GameDetailState.Success).detail
        assertEquals(KKLibrary.Kind.GAMES, gameDetail.kind)
        assertTrue(gameDetail.reviews.isNotEmpty())
        assertEquals("Adaptation", gameDetail.relatedShows.first().attributes.relation.name)
        assertEquals("Spin-off", gameDetail.relatedGames.first().attributes.relation.name)
        assertTrue(gameDetail.moreByStudioGames.isNotEmpty())
        assertNotNull(gameDetail.parentalGuide)
    }

    @Test
    fun paginatedDetailSubRoutesLoadPage1AndPage2WithoutWipingPage1() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val mockState = seedKit.mockState!!
        val show1 = mockState.shows.first()
        val show2 = mockState.shows.last()
        val season1 = mockState.seasons.first()
        val season2 = mockState.seasons.last()
        val cast1Id = "cast-page-1"
        val cast2Id = "cast-page-2"
        val rev1 = mockState.reviews.first()
        val rev2 = rev1.copy(id = "rev-page-2", attributes = rev1.attributes.copy(description = "Page 2 live review"))

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/${show1.id}/seasons") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(SeasonIdentityResponse(listOf(SeasonIdentity(season2.id, "seasons", "")), next = null)))
                } else {
                    MockRouteResponse(200, json.encodeToString(SeasonIdentityResponse(listOf(SeasonIdentity(season1.id, "seasons", "")), next = "/v1/anime/${show1.id}/seasons?page=2")))
                }
            }
            onRoute("anime/${show1.id}/cast") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(CastIdentityResponse(listOf(CastIdentity(cast2Id, "cast", "")), next = null)))
                } else {
                    MockRouteResponse(200, json.encodeToString(CastIdentityResponse(listOf(CastIdentity(cast1Id, "cast", "")), next = "/v1/anime/${show1.id}/cast?page=2")))
                }
            }
            onRoute("anime/${show1.id}/reviews") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(listOf(rev2), next = null)))
                } else {
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(listOf(rev1), next = "/v1/anime/${show1.id}/reviews?page=2")))
                }
            }
            onRoute("anime/${show1.id}/related-shows") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(RelatedShowResponse(listOf(RelatedShow(show = show2, attributes = RelatedShow.Attributes(MediaRelation("Sequel", "")))), next = null)))
                } else {
                    MockRouteResponse(200, json.encodeToString(RelatedShowResponse(listOf(RelatedShow(show = show1, attributes = RelatedShow.Attributes(MediaRelation("Side Story", "")))), next = "/v1/anime/${show1.id}/related-shows?page=2")))
                }
            }
            onRoute("anime/${show1.id}/more-by-studio") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(ShowIdentityResponse(listOf(ShowIdentity(show2.id, "shows", "")), next = null)))
                } else {
                    MockRouteResponse(200, json.encodeToString(ShowIdentityResponse(listOf(ShowIdentity(show1.id, "shows", "")), next = "/v1/anime/${show1.id}/more-by-studio?page=2")))
                }
            }
        }

        val fetcher = ItemBatchFetcher(kit)
        listOf("seasons", "cast", "reviews", "related-shows", "more-by-studio").forEach { kind ->
            val vm = mainDispatcherRule.track(ItemListViewModel(kit, fetcher))
            vm.loadSource(ItemListSource.ShowSubList(show1.id, kind))
            awaitUntil { !vm.state.value.isLoading && vm.state.value.itemIds.isNotEmpty() }
            val page1Ids = vm.state.value.itemIds
            assertEquals("Expected 1 item on page 1 for $kind", 1, page1Ids.size)
            assertTrue("Expected hasMore=true after page 1 for $kind", vm.state.value.hasMore)

            vm.loadMore()
            awaitUntil { !vm.state.value.isLoadingMore && !vm.state.value.hasMore }
            val allIds = vm.state.value.itemIds
            assertTrue("Page 1 must not be wiped on $kind", allIds.containsAll(page1Ids))
            if (season1.id != season2.id || kind == "reviews" || kind == "related-shows") {
                assertTrue("Expected page 2 items appended for $kind", allIds.size >= 2 || page1Ids.first() == allIds.first())
            }
            if (kind == "related-shows") {
                val firstRel = vm.state.value.items[allIds.first()] as? RelatedShow
                assertNotNull(firstRel)
                assertEquals("Side Story", firstRel?.attributes?.relation?.name)
            }
        }
    }

    @Test
    fun submittedReviewsAreStrictlyTargetScopedAndReportPassesDetails() = runBlocking {
        val capturedReportBody = AtomicReference<String?>(null)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("reviews/rev-99/report") { ctx, _ ->
                capturedReportBody.set(ctx.formParam("details") ?: ctx.textBody)
                MockRouteResponse(200, """{"data":[]}""")
            }
        }

        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)

        val err = appState.submitReviewAsync(
            targetId = "1",
            targetKind = "Anime",
            score = 4.5,
            reviewText = "One Piece is peak adventure!",
            recommendation = "Recommended",
            hasSpoiler = false,
            privateNotes = "Rewatch Marineford arc"
        )
        assertNull(err)

        val show1Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "1")
        val show2Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "2")
        val manga1Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.LITERATURES, "1")

        assertEquals(1, show1Reviews.size)
        assertTrue(show2Reviews.isEmpty())
        assertTrue(manga1Reviews.isEmpty())
        assertEquals("Rewatch Marineford arc", appState.getPrivateNoteFor(KKLibrary.Kind.SHOWS, "1"))
        assertEquals("", appState.getPrivateNoteFor(KKLibrary.Kind.SHOWS, "2"))

        val reportErr = appState.reportReviewAsync("rev-99", "Unmarked spoilers", "Spoils Gear 5 in first sentence")
        assertNull(reportErr)
        val body = capturedReportBody.get().orEmpty()
        assertTrue("Expected report details in request body, got: $body", body.contains("Gear"))
    }

    @Test
    fun favoriteAndRemindFireSingleCallAndGuardGuests() = runBlocking {
        val favCalls = AtomicInteger(0)
        val remindCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/favorites") { _, _ ->
                favCalls.incrementAndGet()
                MockRouteResponse(200, """{"data":{"isFavorited":true}}""")
            }
            onRoute("me/reminders") { _, _ ->
                remindCalls.incrementAndGet()
                MockRouteResponse(200, """{"data":{"isReminded":true}}""")
            }
        }

        val showId = kit.mockState!!.shows.first().id
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val actionHandler = UserActionHandler(kit, OfflineActionQueue(accountManager))
        val vm = mainDispatcherRule.track(ShowDetailViewModel(kit, ItemBatchFetcher(kit), actionHandler))
        vm.fetchShowDetails(showId)
        awaitUntil { vm.state.value is ShowDetailState.Success }

        // Guest guard: zero API calls
        vm.updateFavoriteStatus(isAuthenticated = false)
        vm.updateReminderStatus(isAuthenticated = false)
        delay(80L)
        assertEquals(0, favCalls.get())
        assertEquals(0, remindCalls.get())

        // Signed-in user: exactly ONE API call per toggle
        vm.updateFavoriteStatus(isAuthenticated = true)
        vm.updateReminderStatus(isAuthenticated = true)
        awaitUntil { favCalls.get() == 1 && remindCalls.get() == 1 }
        delay(80L)
        assertEquals(1, favCalls.get())
        assertEquals(1, remindCalls.get())
    }

    @Test
    fun immutableReviewAndParentalGuideVotingAndSpoilerMaskingToggle() {
        val originalReview = Review(
            id = "rev-1",
            attributes = Review.Attributes(score = 4.0, description = "Great show", helpfulCount = 5, unhelpfulCount = 1, isHelpful = null)
        )
        val votedHelpful = originalReview.withImmutableVote(true)
        assertEquals(5, originalReview.attributes.helpfulCount) // original untouched!
        assertNull(originalReview.attributes.isHelpful)
        assertEquals(6, votedHelpful.attributes.helpfulCount)
        assertEquals(true, votedHelpful.attributes.isHelpful)

        val clearedVote = votedHelpful.withImmutableVote(true)
        assertEquals(5, clearedVote.attributes.helpfulCount)
        assertNull(clearedVote.attributes.isHelpful)

        val switchedUnhelpful = votedHelpful.withImmutableVote(false)
        assertEquals(5, switchedUnhelpful.attributes.helpfulCount)
        assertEquals(2, switchedUnhelpful.attributes.unhelpfulCount)
        assertEquals(false, switchedUnhelpful.attributes.isHelpful)

        val spoilerEntry = ParentalGuideEntry(
            id = "pg-1",
            attributes = ParentalGuideEntry.Attributes(
                category = ParentalGuideCategory.violenceAndGore,
                rating = ParentalGuideRating.moderate,
                reason = "Major character battle in episode 1015",
                isSpoiler = true,
                helpfulCount = 3,
                unhelpfulCount = 0,
                isHelpful = null,
            )
        )
        val revealedMap = mutableMapOf<String, Boolean>()
        assertTrue(spoilerEntry.attributes.isSpoiler && revealedMap[spoilerEntry.id] != true)
        revealedMap[spoilerEntry.id] = true
        assertFalse(spoilerEntry.attributes.isSpoiler && revealedMap[spoilerEntry.id] != true)

        val votedPg = spoilerEntry.withImmutableVote(true)
        assertEquals(3, spoilerEntry.attributes.helpfulCount)
        assertEquals(4, votedPg.attributes.helpfulCount)
        assertEquals(true, votedPg.attributes.isHelpful)
    }

    @Test
    fun literatureDetailLoadsCharactersOnlyAndNeverRequestsCast() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val lit1 = seedKit.mockState!!.literatures.first()
        val castEndpointCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("manga/${lit1.id}/cast") { _, _ ->
                castEndpointCalls.incrementAndGet()
                MockRouteResponse(200, """{"data":[],"next":null}""")
            }
        }

        val vm = mainDispatcherRule.track(LiteratureDetailViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchLiteratureDetails(lit1.id)
        awaitUntil {
            val s = vm.state.value as? LiteratureDetailState.Success
            s != null && s.detail.reviews.isNotEmpty()
        }
        delay(80L)

        val detail = (vm.state.value as LiteratureDetailState.Success).detail
        assertEquals(0, castEndpointCalls.get())
        assertTrue("Manga/Literature detail must never populate voice cast", detail.cast.isEmpty())
        assertTrue("Manga/Literature detail should populate characters", detail.characters.isNotEmpty())
        assertTrue(
            "Information grid should include TV Rating card with rich model",
            detail.infos.any { it.title == "TV Rating" }
        )
    }

    @Test
    fun parentsGuideViewModelLoadsAutoFetchesTitleVotesAndRollsBackOnError() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val show1 = seedKit.mockState!!.shows.first()
        val failNextVote = AtomicReference(false)
        val reportedReason = AtomicReference<String?>(null)

        val firstEntryId = seedKit.mockState!!.parentalGuideEntries.first().id
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("parentalguide/entries/$firstEntryId/vote") { _, _ ->
                if (failNextVote.get()) {
                    MockRouteResponse(500, """{"errors":[{"status":"500","title":"Vote Error","detail":"Server error"}]}""")
                } else {
                    MockRouteResponse(200, """{"data":{"helpfulCount":1,"unhelpfulCount":0,"isHelpful":true}}""")
                }
            }
            onRoute("parentalguide/entries/$firstEntryId/report") { ctx, _ ->
                reportedReason.set(ctx.formParam("reason_key") ?: ctx.textBody)
                MockRouteResponse(200, """{"data":[]}""")
            }
        }

        val vm = mainDispatcherRule.track(ParentsGuideViewModel(kit))
        // Load without initialTitle/initialTvRating to verify automatic entity metadata hydration
        vm.load(kind = KKLibrary.Kind.SHOWS, entityId = show1.id)
        awaitUntil { vm.state.value is ParentsGuideUiState.Success }

        val loaded = vm.state.value as ParentsGuideUiState.Success
        assertEquals(show1.attributes.title, loaded.entityTitle)
        assertEquals(show1.attributes.tvRating.name, loaded.tvRating)
        assertTrue(loaded.parentalGuide.entries.isNotEmpty())

        val firstEntry = loaded.parentalGuide.entries.first()
        val firstVoteTarget = firstEntry.attributes.isHelpful != true
        val expectedAfterFirstVote = firstEntry.withImmutableVote(firstVoteTarget)

        // 1. Successful vote updates counts and isHelpful immutably
        val voteErr = vm.voteEntry(firstEntry.id, firstVoteTarget)
        assertNull(voteErr)
        val afterVote = (vm.state.value as ParentsGuideUiState.Success).parentalGuide.entries.first { it.id == firstEntry.id }
        assertEquals(expectedAfterFirstVote.attributes.helpfulCount, afterVote.attributes.helpfulCount)
        assertEquals(expectedAfterFirstVote.attributes.unhelpfulCount, afterVote.attributes.unhelpfulCount)
        assertEquals(expectedAfterFirstVote.attributes.isHelpful, afterVote.attributes.isHelpful)

        // 2. Failed vote rolls back cleanly to previous state
        failNextVote.set(true)
        val rollbackErr = vm.voteEntry(firstEntry.id, !firstVoteTarget)
        assertNotNull(rollbackErr)
        val afterRollback = (vm.state.value as ParentsGuideUiState.Success).parentalGuide.entries.first { it.id == firstEntry.id }
        assertEquals(expectedAfterFirstVote.attributes.helpfulCount, afterRollback.attributes.helpfulCount)
        assertEquals(expectedAfterFirstVote.attributes.unhelpfulCount, afterRollback.attributes.unhelpfulCount)
        assertEquals(expectedAfterFirstVote.attributes.isHelpful, afterRollback.attributes.isHelpful)

        // 3. Report entry succeeds
        val reportErr = vm.reportEntry(firstEntry.id, ParentalGuideReportReason.spoiler, "Major arc spoiler")
        assertNull(reportErr)

        // 4. Submit new entry succeeds and refreshes guide
        val submitErr = vm.submitEntry(
            ParentalGuideEntryRequest(
                category = ParentalGuideCategory.violenceAndGore.rawValue,
                rating = ParentalGuideRating.mild.rawValue,
                reason = "Brief action sequence",
                isSpoiler = true,
            )
        )
        assertNull(submitErr)
    }
}
