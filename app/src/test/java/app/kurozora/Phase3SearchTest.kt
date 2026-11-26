package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.util.TriState
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.search.SearchSortOption
import app.kurozora.ui.screens.search.SearchTab
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.screens.search.filters.cycleTriState
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKSearchFilter
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.enums.ShowStatus
import kurozorakit.data.enums.ShowType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Base64
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class Phase3SearchTest {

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
    fun cancellableDebounceOnlyExecutesFinalQuery() = runBlocking {
        val executedQueries = Collections.synchronizedList(mutableListOf<String>())
        val suggestionQueries = Collections.synchronizedList(mutableListOf<String>())
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("search") { ctx, _ ->
                val q = ctx.queryParameters["query"].orEmpty()
                if (ctx.path.contains("suggestions")) {
                    suggestionQueries.add(q)
                    MockRouteResponse(
                        statusCode = 200,
                        body = """{"data":["$q"]}"""
                    )
                } else {
                    executedQueries.add(q)
                    val showJson = if (q.equals("Frieren", ignoreCase = true)) {
                        """[{"id":"2","type":"shows","href":"/v1/anime/2"}]"""
                    } else {
                        """[{"id":"1","type":"shows","href":"/v1/anime/1"}]"""
                    }
                    MockRouteResponse(
                        statusCode = 200,
                        body = """{"data":{"shows":{"data":$showJson,"next":null}}}"""
                    )
                }
            }
        }

        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = InMemoryKeyValueStore(),
            debounceMillis = 350L,
            suggestionsDebounceMillis = 200L,
        )
        vm.configureCatalog("search", "Search", null)

        // Rapidly type intermediate queries faster than the 350ms debounce window
        val scheduler = mainDispatcherRule.dispatcher.scheduler
        vm.onQueryChanged("O")
        scheduler.advanceTimeBy(100L)
        vm.onQueryChanged("On")
        scheduler.advanceTimeBy(100L)
        vm.onQueryChanged("One")
        scheduler.advanceTimeBy(100L)
        vm.onQueryChanged("Frieren")
        // Advance past the 350ms debounce window
        scheduler.advanceTimeBy(400L)
        scheduler.runCurrent()

        awaitUntil {
            scheduler.advanceUntilIdle()
            !vm.state.value.isLoading && vm.state.value.shows.any { it.id == "2" }
        }

        assertEquals(listOf("Frieren"), executedQueries.toList())
        assertEquals(listOf("Frieren"), suggestionQueries.toList())
        assertEquals(listOf("2"), vm.state.value.pageFor(KKSearchType.shows).ids)
    }

    @Test
    fun allNineEntityTabsQuerySingleTypeAndClampIndicesSafely() = runBlocking {
        val capturedTypes = Collections.synchronizedList(mutableListOf<List<String>>())
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("search") { ctx, _ ->
                val types = ctx.queryParameters.getAll("types[]").orEmpty()
                capturedTypes.add(types)
                MockRouteResponse(
                    statusCode = 200,
                    body = """
                    {
                      "data": {
                        "shows": { "data": [{ "id": "1", "type": "shows", "href": "/v1/anime/1" }], "next": null },
                        "literatures": { "data": [{ "id": "101", "type": "literatures", "href": "/v1/manga/101" }], "next": null },
                        "games": { "data": [{ "id": "201", "type": "games", "href": "/v1/games/201" }], "next": null },
                        "episodes": { "data": [{ "id": "401", "type": "episodes", "href": "/v1/episodes/401" }], "next": null },
                        "songs": { "data": [{ "id": "501", "type": "songs", "href": "/v1/songs/501" }], "next": null },
                        "characters": { "data": [{ "id": "601", "type": "characters", "href": "/v1/characters/601" }], "next": null },
                        "people": { "data": [{ "id": "701", "type": "people", "href": "/v1/people/701" }], "next": null },
                        "studios": { "data": [{ "id": "801", "type": "studios", "href": "/v1/studios/801" }], "next": null },
                        "users": { "data": [{ "id": "901", "type": "users", "href": "/v1/users/901" }], "next": null }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = InMemoryKeyValueStore(),
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
        )
        vm.configureCatalog("search", "Search", null, initialQuery = "One Piece")

        // Verify ALL 9 entity types + ALL tab exist
        assertEquals(10, vm.state.value.availableTabs.size)
        assertEquals(SearchTab.allEntityTypes.toSet(), KKSearchType.entries.toSet())

        awaitUntil { capturedTypes.isNotEmpty() }
        // Initial ALL tab queries all 9 types
        assertEquals(9, capturedTypes.first().size)

        // Switching to each of the 9 entity tabs queries ONLY that single KKSearchType
        SearchTab.allEntityTypes.forEach { entityType ->
            val beforeCount = capturedTypes.size
            vm.selectTab(SearchTab.forSearchType(entityType))
            awaitUntil { capturedTypes.size > beforeCount }
            assertEquals(listOf(entityType.name), capturedTypes.last())
        }

        // Out-of-bounds tab selection clamps safely without throwing
        vm.selectTab(999)
        assertEquals(vm.state.value.availableTabs.lastIndex, vm.state.value.safeTabIndex)
        assertEquals(SearchTab.USERS, vm.state.value.selectedTab)

        vm.selectTab(-10)
        assertEquals(0, vm.state.value.safeTabIndex)
        assertEquals(SearchTab.ALL, vm.state.value.selectedTab)

        // Select Users (index 9), then switch to My Library (4 tabs) -> safely clamped!
        vm.selectTab(SearchTab.USERS)
        assertEquals(9, vm.state.value.safeTabIndex)
        vm.selectScope(KKSearchScope.library)
        assertEquals(SearchTab.libraryTabs, vm.state.value.availableTabs)
        assertTrue(vm.state.value.safeTabIndex in vm.state.value.availableTabs.indices)
    }

    @Test
    fun perTypePaginationAppendsPage2DeduplicatesAndGuardsConcurrentLoadMore() = runBlocking {
        val page2Calls = AtomicInteger(0)
        val page2Started = CompletableDeferred<Unit>()
        val releasePage2 = CompletableDeferred<Unit>()

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("search") { ctx, _ ->
                val page = ctx.queryParameters["page"] ?: "1"
                if (page == "2") {
                    page2Calls.incrementAndGet()
                    page2Started.complete(Unit)
                    releasePage2.await()
                    MockRouteResponse(
                        statusCode = 200,
                        body = """
                        {
                          "data": {
                            "shows": {
                              "data": [
                                { "id": "2", "type": "shows", "href": "/v1/anime/2" },
                                { "id": "3", "type": "shows", "href": "/v1/anime/3" }
                              ],
                              "next": null
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MockRouteResponse(
                        statusCode = 200,
                        body = """
                        {
                          "data": {
                            "shows": {
                              "data": [
                                { "id": "1", "type": "shows", "href": "/v1/anime/1" },
                                { "id": "2", "type": "shows", "href": "/v1/anime/2" }
                              ],
                              "next": "/v1/search?query=anime&page=2&types[]=shows"
                            }
                          }
                        }
                        """.trimIndent()
                    )
                }
            }
        }

        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = InMemoryKeyValueStore(),
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
        )
        vm.configureCatalog("search", "Search", null, initialQuery = "anime")
        vm.selectTab(SearchTab.SHOWS)

        awaitUntil { vm.state.value.pageFor(KKSearchType.shows).ids == listOf("1", "2") }
        assertTrue(vm.state.value.pageFor(KKSearchType.shows).hasMore)

        // Rapid concurrent loadMore calls must only trigger ONE page 2 network request
        vm.loadMore(KKSearchType.shows)
        vm.loadMore(KKSearchType.shows)
        vm.loadMore(KKSearchType.shows)

        withTimeout(2_000L) { page2Started.await() }
        assertTrue(vm.state.value.pageFor(KKSearchType.shows).isLoadingMore)
        assertEquals(1, page2Calls.get())

        releasePage2.complete(Unit)
        awaitUntil { !vm.state.value.pageFor(KKSearchType.shows).isLoadingMore && vm.state.value.pageFor(KKSearchType.shows).ids.size == 3 }

        // Page 1 preserved, duplicate "2" deduplicated, Page 2 "3" appended
        assertEquals(listOf("1", "2", "3"), vm.state.value.pageFor(KKSearchType.shows).ids)
        assertFalse(vm.state.value.pageFor(KKSearchType.shows).hasMore)
        awaitUntil { vm.state.value.shows.size == 3 }

        // Verify deterministic sorting works cleanly
        vm.applySort(SearchSortOption.TITLE_ASC)
        val sortedTitles = vm.state.value.shows.map { it.attributes.title }
        assertEquals(sortedTitles.sortedBy { it.lowercase() }, sortedTitles)
    }

    @Test
    fun synchronousServerFilterUpdatesApplyAndResetWithoutStaleRace() = runBlocking {
        val capturedFilterParams = Collections.synchronizedList(mutableListOf<String?>())
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("search") { ctx, _ ->
                capturedFilterParams.add(ctx.queryParameters["filter"])
                MockRouteResponse(
                    statusCode = 200,
                    body = """{"data":{"shows":{"data":[{"id":"1","type":"shows","href":"/v1/anime/1"}],"next":null}}}"""
                )
            }
        }

        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = InMemoryKeyValueStore(),
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
        )
        vm.configureCatalog("search", "Search", null, initialQuery = "One Piece")
        vm.selectTab(SearchTab.SHOWS)
        awaitUntil { capturedFilterParams.isNotEmpty() && !vm.state.value.isLoading }
        assertNull(capturedFilterParams.last())

        // Synchronous filter mutations (NO coroutine race!)
        vm.openFilterSheet()
        vm.updateDraftFilters { set ->
            set.copy(
                show = set.show.copy(
                    mediaType = set.show.mediaType.cycleTriState(ShowType.MOVIE),
                    status = set.show.status.cycleTriState(ShowStatus.FINISHED_AIRING),
                )
            )
        }

        // Immediately readable synchronously on the very next line!
        val draft = vm.state.value.draftFilters
        assertEquals(TriState.INCLUDE, draft.show.mediaType[ShowType.MOVIE])
        assertEquals(TriState.INCLUDE, draft.show.status[ShowStatus.FINISHED_AIRING])
        assertEquals(2, draft.activeCountFor(KKSearchType.shows))

        val sdkFilter = draft.toSdkFilter(KKSearchType.shows) as KKSearchFilter.Show
        assertEquals(ShowType.MOVIE.rawValue.toString(), sdkFilter.filter.mediaType?.include)
        assertEquals(ShowStatus.FINISHED_AIRING.rawValue.toString(), sdkFilter.filter.status?.include)

        // Apply filters -> sends base64-encoded filter JSON to SearchRepository
        val beforeApply = capturedFilterParams.size
        vm.applyFilters()
        assertEquals(2, vm.state.value.activeFilterCount)
        assertFalse(vm.state.value.isFilterSheetOpen)
        awaitUntil { capturedFilterParams.size > beforeApply }

        val encodedFilter = capturedFilterParams.last()
        assertNotNull(encodedFilter)
        val decodedJson = String(Base64.getUrlDecoder().decode(encodedFilter!!))
        assertTrue(decodedJson.contains("media_type_id"))
        assertTrue(decodedJson.contains("status_id"))

        // Reset filters -> clears filter state and re-queries with filter = null
        val beforeReset = capturedFilterParams.size
        vm.resetFiltersForActiveTab()
        assertEquals(0, vm.state.value.activeFilterCount)
        awaitUntil { capturedFilterParams.size > beforeReset }
        assertNull(capturedFilterParams.last())
    }

    @Test
    fun liveSuggestionsFetchTapAndGlobalOverlayNavigationWork() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val store = InMemoryKeyValueStore()
        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = store,
            debounceMillis = 100L,
            suggestionsDebounceMillis = 20L,
        )
        vm.configureCatalog("search", "Search", null)

        val scheduler = mainDispatcherRule.dispatcher.scheduler
        vm.onQueryChanged("One")
        scheduler.advanceTimeBy(250L)
        scheduler.runCurrent()
        awaitUntil {
            scheduler.advanceUntilIdle()
            vm.state.value.suggestions.isNotEmpty()
        }
        assertTrue(vm.state.value.showSuggestions)
        assertTrue(vm.state.value.suggestions.any { it.contains("One Piece", ignoreCase = true) })

        val chosen = vm.state.value.suggestions.first()
        vm.selectSuggestion(chosen)
        assertEquals(chosen, vm.state.value.query)
        assertFalse(vm.state.value.showSuggestions)
        assertTrue(chosen in vm.state.value.recentSearches)

        // Verify GlobalSearchOverlay helper on KurozoraAppState fetches live suggestions & encodes route
        val appState = KurozoraAppState(initialAuthenticated = false, kurozoraKit = kit)
        val overlaySuggestions = appState.fetchSearchSuggestions("Frieren")
        assertTrue(overlaySuggestions.any { it.contains("Frieren", ignoreCase = true) })

        appState.navigateToSearch("One Piece: Red & Gold")
        assertEquals("/search?q=One+Piece%3A+Red+%26+Gold", appState.currentRoute)
        assertFalse(appState.isSearchOverlayOpen)
    }

    @Test
    fun guestSelectingMyLibraryScopeShowsSignInPromptWithoutFiringNetworkCall() = runBlocking {
        val libraryRequests = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("search") { ctx, _ ->
                if (ctx.queryParameters["scope"] == "library") {
                    libraryRequests.incrementAndGet()
                }
                MockRouteResponse(statusCode = 200, body = """{"data":{}}""")
            }
        }

        val vm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = InMemoryKeyValueStore(),
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
        )
        vm.configureCatalog("search", "Search", null, initialQuery = "Frieren", isAuthenticated = false)
        vm.selectScope(KKSearchScope.library)

        assertTrue(vm.state.value.requiresAuthForLibraryScope)
        assertEquals(KKSearchScope.library, vm.state.value.scope)
        vm.onQueryChanged("Naruto")
        delay(50L)
        assertEquals(0, libraryRequests.get())

        // Switching back to Kurozora clears the prompt and searches normally
        vm.selectScope(KKSearchScope.kurozora)
        assertFalse(vm.state.value.requiresAuthForLibraryScope)
    }
}
