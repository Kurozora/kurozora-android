package app.kurozora

import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.RatingStyleSupport
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.EmojiScore
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.enums.ReviewKind
import kurozorakit.data.enums.ReviewRecommendation
import kurozorakit.data.models.review.RatingCategory
import kurozorakit.data.models.review.RatingCategoryScoreInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Covers the 3-tier rating system (Quick Reaction / Standard / Detailed Review) that mirrors
 * `RatingInput`/`ReviewBox` on kurozora.app and `TapToRateCollectionViewCell` on iOS.
 */
class RatingTiersIntegrationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun storedRatingStylesParseIncludingLegacyLabels() {
        RatingStyle.entries.forEach { style ->
            assertEquals(style, RatingStyleSupport.fromStorage(RatingStyleSupport.storageKey(style)))
            assertEquals(style, RatingStyleSupport.fromStorage(style.rawValue.toString()))
        }
        assertEquals(RatingStyle.detailed, RatingStyleSupport.fromStorage("Detailed"))
        assertEquals(RatingStyle.quickReaction, RatingStyleSupport.fromStorage("quickReaction"))
        assertNull(RatingStyleSupport.fromStorage(""))
        assertNull(RatingStyleSupport.fromStorage("Unknown"))
    }

    @Test
    fun detailedStyleOnlyAppliesToKindsWithCategories() {
        listOf("Shows", "Anime", "Literatures", "manga", "Games").forEach {
            assertEquals(it, RatingStyle.detailed, RatingStyleSupport.effectiveStyle(RatingStyle.detailed, it))
        }
        listOf("episode", "song", "character", "person", "studio").forEach {
            assertEquals(it, RatingStyle.standard, RatingStyleSupport.effectiveStyle(RatingStyle.detailed, it))
            assertEquals(it, RatingStyle.quickReaction, RatingStyleSupport.effectiveStyle(RatingStyle.quickReaction, it))
        }
        assertEquals(ReviewKind.manga, RatingStyleSupport.reviewKindFor("Literatures"))
        assertEquals(ReviewKind.anime, RatingStyleSupport.reviewKindFor("show"))
    }

    @Test
    fun categoryScoresSeedFromSavedScoresThenRatingThenMidpoint() {
        val saved = category("1", score = 7.0)
        val unsaved = category("2")
        assertEquals(mapOf("1" to 7.0, "2" to 8.0), RatingStyleSupport.seedCategoryScores(listOf(saved, unsaved), currentRating = 4.0))
        assertEquals(mapOf("1" to 7.0, "2" to 5.0), RatingStyleSupport.seedCategoryScores(listOf(saved, unsaved), currentRating = null))
    }

    @Test
    fun categoryInputsRoundToHalfStepsAndDropBlankNotes() {
        val inputs = RatingStyleSupport.buildCategoryInputs(
            categories = listOf(category("2", order = 2), category("1", order = 1)),
            scores = mapOf("1" to 7.26, "2" to 11.0),
            reviews = mapOf("1" to "  Great arc  ", "2" to "   "),
        )
        assertEquals(
            listOf(RatingCategoryScoreInput("1", 7.5, "Great arc"), RatingCategoryScoreInput("2", 10.0, null)),
            inputs,
        )
    }

    @Test
    fun ratingStyleFollowsTheScopedPreference() {
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        settings.setRatingStyle("Quick Reaction")

        val appState = KurozoraAppState(settingsManager = settings)
        assertEquals(RatingStyle.quickReaction, appState.ratingStyle)

        appState.updateRatingStyle(RatingStyle.detailed)
        assertEquals("Detailed Review", settings.getRatingStyle())
        assertEquals(RatingStyle.detailed, appState.ratingStyleFor("Games"))
        assertEquals(RatingStyle.standard, appState.ratingStyleFor("episode"))
    }

    @Test
    fun quickReactionSendsAScoreOnlyRating() = runBlocking {
        val bodies = CopyOnWriteArrayList<Map<String, List<String>>>()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("anime/1/rate") { ctx, _ ->
                bodies.add(ctx.formParameters)
                MockRouteResponse(200, """{"data":[]}""")
            }
        }
        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)

        assertNull(appState.quickRateAsync("Shows", "1", EmojiScore.neutral))

        val body = bodies.single()
        assertEquals(listOf("2.5"), body["rating"])
        assertFalse("A quick reaction states no opinion", body.containsKey("recommendation"))
        assertFalse(body.containsKey("description"))
        assertFalse(body.containsKey("isSpoiler"))
    }

    @Test
    fun detailedReviewSendsCategoryScoresWithoutARating() = runBlocking {
        val bodies = ConcurrentHashMap<String, Map<String, List<String>>>()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("games/7/rate") { ctx, _ ->
                bodies["games"] = ctx.formParameters
                MockRouteResponse(200, """{"data":[]}""")
            }
        }
        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)

        val (categories, error) = appState.loadRatingCategoriesAsync("Games", "7")
        assertNull(error)
        assertEquals(8, categories.size)
        assertEquals((1..8).toList(), categories.map { it.attributes.displayOrder })

        val scores = RatingStyleSupport.buildCategoryInputs(
            categories,
            categories.associate { it.id to 8.0 },
            mapOf(categories.first().id to "Tight story"),
        )
        val err = appState.submitReviewAsync(
            targetId = "7",
            targetKind = "Games",
            score = RatingCategory.weightedStarRating(categories, categories.associate { it.id to 8.0 }),
            reviewText = "",
            recommendation = "Recommended",
            hasSpoiler = false,
            categoryScores = scores,
        )
        assertNull(err)

        val body = bodies.getValue("games")
        assertFalse("The API derives the rating from the categories", body.containsKey("rating"))
        assertEquals(listOf("8.0"), body["categoryScores[${categories.first().id}]"])
        assertEquals(listOf("Tight story"), body["categoryReviews[${categories.first().id}]"])
        assertEquals(listOf(ReviewRecommendation.recommended.rawValue.toString()), body["recommendation"])
        assertEquals(4.0, appState.getSubmittedReviewsFor(KKLibrary.Kind.GAMES, "7").single().attributes.score, 0.0)
    }

    @Test
    fun categoryScoresAreIgnoredForKindsWithoutCategories() = runBlocking {
        val bodies = CopyOnWriteArrayList<Map<String, List<String>>>()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("songs/3/rate") { ctx, _ ->
                bodies.add(ctx.formParameters)
                MockRouteResponse(200, """{"data":[]}""")
            }
        }
        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)

        val (categories, _) = appState.loadRatingCategoriesAsync("song", "3")
        assertTrue(categories.isEmpty())
        assertNull(
            appState.submitReviewAsync(
                targetId = "3",
                targetKind = "song",
                score = 3.5,
                reviewText = "",
                recommendation = "Recommended",
                hasSpoiler = false,
                categoryScores = listOf(RatingCategoryScoreInput("1", 7.0)),
            )
        )
        assertEquals(listOf("3.5"), bodies.single()["rating"])
        assertFalse(bodies.single().keys.any { it.startsWith("categoryScores") })
    }

    @Test
    fun removingTheRatingClearsTheLocalReview() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }
        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)
        assertNull(appState.submitReviewAsync("1", "Shows", 4.0, "Great", "Recommended", false))
        assertEquals(1, appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "1").size)

        assertNull(appState.quickRateAsync("Shows", "1", EmojiScore.liked))
        assertEquals(4.5, appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "1").single().attributes.score, 0.0)

        assertNull(appState.deleteOwnRatingAsync("Shows", "1"))
        assertTrue(appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "1").isEmpty())
    }

    private fun category(id: String, score: Double? = null, order: Int = id.toInt()) = RatingCategory(
        id = id,
        type = "rating-categories",
        attributes = RatingCategory.Attributes(
            slug = "c$id",
            name = "C$id",
            weight = 1.0,
            displayOrder = order,
            score = score,
        ),
    )
}
