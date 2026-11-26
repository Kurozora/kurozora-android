package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.airseason.AirSeasonViewModel
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.screens.explore.resolveExploreCategorySeeAllRoute
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.SeasonOfYear
import kurozorakit.data.models.explore.ExploreCategory
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.genre.GenreIdentity
import kurozorakit.data.models.genre.GenreIdentityResponse
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.theme.ThemeIdentity
import kurozorakit.data.models.theme.ThemeIdentityResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class PhaseN1ExploreAndFooterTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    @Test
    fun resolveExploreCategorySeeAllRouteHandlesSeasonsGenresThemesAndGenericShelves() {
        // 1. Anime Season: Fall 2026
        val fall2026 = ExploreCategory(
            id = "10",
            attributes = ExploreCategory.Attributes(
                slug = "anime-season",
                title = "Fall 2026",
                description = "A season packed with hits",
                type = "anime-season",
            )
        )
        assertEquals("/anime/seasons/2026/fall", resolveExploreCategorySeeAllRoute(fall2026))

        // 2. Future Anime Season: Winter 2027
        val winter2027 = ExploreCategory(
            id = "11",
            attributes = ExploreCategory.Attributes(
                slug = "winter-2027",
                title = "Winter 2027",
                description = "Upcoming winter lineup",
                type = "anime-season",
            )
        )
        assertEquals("/anime/seasons/2027/winter", resolveExploreCategorySeeAllRoute(winter2027))

        // 3. Title / description fallback: Spring 2027 with generic type
        val spring2027Fallback = ExploreCategory(
            id = "12",
            attributes = ExploreCategory.Attributes(
                slug = "featured-lineup",
                title = "Spring 2027",
                description = "A season packed with brand new anime",
                type = "shows",
            )
        )
        assertEquals("/anime/seasons/2027/spring", resolveExploreCategorySeeAllRoute(spring2027Fallback))

        // 4. Autumn -> fall normalization
        val autumn2026 = ExploreCategory(
            id = "13",
            attributes = ExploreCategory.Attributes(
                slug = "autumn-2026",
                title = "Autumn 2026",
                type = "shows",
            )
        )
        assertEquals("/anime/seasons/2026/fall", resolveExploreCategorySeeAllRoute(autumn2026))

        // 5. Manga Season (literatures-season)
        val mangaFall2026 = ExploreCategory(
            id = "14",
            attributes = ExploreCategory.Attributes(
                slug = "literatures-season",
                title = "Fall 2026",
                type = "literatures-season",
            )
        )
        assertEquals("/manga/seasons/2026/fall", resolveExploreCategorySeeAllRoute(mangaFall2026))

        // 6. Game Season (games-season)
        val gameFall2026 = ExploreCategory(
            id = "15",
            attributes = ExploreCategory.Attributes(
                slug = "games-season",
                title = "Fall 2026",
                type = "games-season",
            )
        )
        assertEquals("/games/seasons/2026/fall", resolveExploreCategorySeeAllRoute(gameFall2026))

        // 7. Genres shelf -> /genres (by type and by relationship)
        val genresCat = ExploreCategory(
            id = "20",
            attributes = ExploreCategory.Attributes(slug = "genres", title = "Genres", type = "genres"),
            relationships = ExploreCategory.Relationships(
                genres = GenreIdentityResponse(data = listOf(GenreIdentity(id = "1")))
            )
        )
        assertEquals("/genres", resolveExploreCategorySeeAllRoute(genresCat))

        // 8. Themes shelf -> /themes (by type and by relationship)
        val themesCat = ExploreCategory(
            id = "21",
            attributes = ExploreCategory.Attributes(slug = "themes", title = "Themes", type = "themes"),
            relationships = ExploreCategory.Relationships(
                themes = ThemeIdentityResponse(data = listOf(ThemeIdentity(id = "1")))
            )
        )
        assertEquals("/themes", resolveExploreCategorySeeAllRoute(themesCat))

        // 9. Generic shelf -> /explore/{id}?title=...
        val newGamesCat = ExploreCategory(
            id = "42",
            attributes = ExploreCategory.Attributes(
                slug = "new-games",
                title = "New Game Additions",
                type = "new-games",
            )
        )
        assertEquals(
            "/explore/42?title=New%20Game%20Additions",
            resolveExploreCategorySeeAllRoute(newGamesCat)
        )
    }

    @Test
    fun itemListViewModelFetchesAllGenresAndThemesForExploreCategory() = runBlocking {
        val genreEndpointCalls = AtomicInteger(0)
        val themeEndpointCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore/genres-cat") { _, _ ->
                MockRouteResponse(
                    body = """
                    {
                      "data": [{
                        "id": "genres-cat",
                        "type": "explore",
                        "href": "/v1/explore/genres-cat",
                        "attributes": {
                          "slug": "genres",
                          "title": "Genres",
                          "description": "Browse all genres",
                          "position": 5,
                          "type": "genres",
                          "size": "small"
                        },
                        "relationships": {
                          "genres": {
                            "data": [{ "id": "1", "type": "genres", "href": "/v1/genres/1" }],
                            "next": null
                          }
                        }
                      }]
                    }
                    """.trimIndent()
                )
            }
            onRoute("genres") { _, _ ->
                genreEndpointCalls.incrementAndGet()
                MockRouteResponse(
                    body = """
                    {
                      "data": [
                        { "id": "1", "type": "genres", "href": "/v1/genres/1", "attributes": { "slug": "action", "name": "Action", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } },
                        { "id": "2", "type": "genres", "href": "/v1/genres/2", "attributes": { "slug": "adventure", "name": "Adventure", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } },
                        { "id": "3", "type": "genres", "href": "/v1/genres/3", "attributes": { "slug": "fantasy", "name": "Fantasy", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } }
                      ]
                    }
                    """.trimIndent()
                )
            }
            onRoute("explore/themes-cat") { _, _ ->
                MockRouteResponse(
                    body = """
                    {
                      "data": [{
                        "id": "themes-cat",
                        "type": "explore",
                        "href": "/v1/explore/themes-cat",
                        "attributes": {
                          "slug": "themes",
                          "title": "Themes",
                          "description": "Browse all themes",
                          "position": 6,
                          "type": "themes",
                          "size": "small"
                        },
                        "relationships": {
                          "themes": {
                            "data": [{ "id": "10", "type": "themes", "href": "/v1/themes/10" }],
                            "next": null
                          }
                        }
                      }]
                    }
                    """.trimIndent()
                )
            }
            onRoute("themes") { _, _ ->
                themeEndpointCalls.incrementAndGet()
                MockRouteResponse(
                    body = """
                    {
                      "data": [
                        { "id": "10", "type": "themes", "href": "/v1/themes/10", "attributes": { "slug": "cyberpunk", "name": "Cyberpunk", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } },
                        { "id": "11", "type": "themes", "href": "/v1/themes/11", "attributes": { "slug": "mythology", "name": "Mythology", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } },
                        { "id": "12", "type": "themes", "href": "/v1/themes/12", "attributes": { "slug": "mecha", "name": "Mecha", "backgroundColor1": "#111111", "backgroundColor2": "#222222", "textColor1": "#FFFFFF", "textColor2": "#EEEEEE", "isNSFW": false } }
                      ]
                    }
                    """.trimIndent()
                )
            }
        }

        val genresVm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        genresVm.loadSource(ItemListSource.ExploreCategory("genres-cat"))
        awaitUntil { !genresVm.state.value.isLoading && genresVm.state.value.itemIds.size == 3 }
        assertEquals(1, genreEndpointCalls.get())
        assertEquals(ItemType.Genre, genresVm.state.value.itemType)
        assertEquals(listOf("1", "2", "3"), genresVm.state.value.itemIds)
        assertTrue(genresVm.state.value.items["3"] is Genre)

        val themesVm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        themesVm.loadSource(ItemListSource.ExploreCategory("themes-cat"))
        awaitUntil { !themesVm.state.value.isLoading && themesVm.state.value.itemIds.size == 3 }
        assertEquals(1, themeEndpointCalls.get())
        assertEquals(ItemType.Theme, themesVm.state.value.itemType)
        assertEquals(listOf("10", "11", "12"), themesVm.state.value.itemIds)
        assertTrue(themesVm.state.value.items["11"] is Theme)
    }

    @Test
    fun emptyShowsRelationshipNeverShadowsPopulatedGamesInExploreCategory() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore/new-games") { _, state ->
                val firstGameId = state.games.firstOrNull()?.id ?: "1"
                MockRouteResponse(
                    body = """
                    {
                      "data": [{
                        "id": "new-games",
                        "type": "explore",
                        "href": "/v1/explore/new-games",
                        "attributes": {
                          "slug": "new-games",
                          "title": "New Game Additions",
                          "description": "Recently added games",
                          "position": 8,
                          "type": "new-games",
                          "size": "small"
                        },
                        "relationships": {
                          "shows": { "data": [], "next": null },
                          "literatures": { "data": [], "next": null },
                          "games": {
                            "data": [{ "id": "$firstGameId", "type": "games", "href": "/v1/games/$firstGameId" }],
                            "next": null
                          }
                        }
                      }]
                    }
                    """.trimIndent()
                )
            }
        }

        val vm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        vm.loadSource(ItemListSource.ExploreCategory("new-games"))
        awaitUntil { !vm.state.value.isLoading && vm.state.value.itemIds.isNotEmpty() }

        assertEquals(ItemType.Game, vm.state.value.itemType)
        assertEquals("New Game Additions", vm.state.value.title)
        awaitUntil { vm.state.value.items.values.any { it is Game } }
        assertTrue(vm.state.value.items.values.any { it is Game })
    }

    @Test
    fun airSeasonViewModelSupportsFutureYears2027And2028AndIncludesThemInAvailableYears() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }

        val vm = AirSeasonViewModel(kit)
        vm.ensureLoaded(mediaType = "anime", year = 2027, season = SeasonOfYear.WINTER)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.year == 2027 }

        assertEquals(2027, vm.state.value.year)
        assertEquals(SeasonOfYear.WINTER, vm.state.value.season)
        assertTrue("availableYears should contain 2027", vm.availableYears.contains(2027))
        assertNull(vm.state.value.error)

        // Selecting an even further future year (2028) must NOT clamp or reject it
        vm.selectYear(2028)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.year == 2028 }
        assertEquals(2028, vm.state.value.year)
        assertTrue("availableYears should dynamically include 2028", vm.availableYears.contains(2028))
        assertEquals(2028, vm.availableYears.first())
    }
}
