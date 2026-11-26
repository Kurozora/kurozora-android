package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.items.LazyItemLoader
import app.kurozora.core.util.PagedState
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.airseason.AirSeasonViewModel
import app.kurozora.ui.screens.charts.ChartTab
import app.kurozora.ui.screens.charts.ChartsViewModel
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.data.enums.SeasonOfYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class Phase2PaginationAndScreensTest {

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
    fun lazyItemLoaderDoesNotDropInFlightBatchWhenNewRequestsArrive() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val firstBatchStarted = CompletableDeferred<Unit>()
            val releaseFirstBatch = CompletableDeferred<Unit>()
            val fetchedBatches = mutableListOf<List<String>>()

            val loader = LazyItemLoader<Pair<String, String>>(
                scope = scope,
                fetchByIds = { ids ->
                    synchronized(fetchedBatches) { fetchedBatches.add(ids) }
                    if (ids.contains("1")) {
                        firstBatchStarted.complete(Unit)
                        releaseFirstBatch.await()
                    }
                    ids.associateWith { it to "Item-$it" }
                },
                itemId = { it.first },
                debounceMillis = 30L,
                chunkSize = 25,
            )

            // Batch 1 starts and suspends mid-flight
            loader.requestMany(listOf("1", "2"))
            withTimeout(2_000L) { firstBatchStarted.await() }

            // While Batch 1 is still in-flight, request Batch 2 — must NOT cancel Batch 1!
            loader.requestMany(listOf("3", "4"))
            awaitUntil { loader.items.value.containsKey("3") && loader.items.value.containsKey("4") }

            // Now release Batch 1 and verify all 4 items are hydrated
            releaseFirstBatch.complete(Unit)
            awaitUntil { loader.items.value.size == 4 }

            assertEquals("Item-1", loader.items.value["1"]?.second)
            assertEquals("Item-2", loader.items.value["2"]?.second)
            assertEquals("Item-3", loader.items.value["3"]?.second)
            assertEquals("Item-4", loader.items.value["4"]?.second)
            assertTrue(loader.loadingIds.value.isEmpty())

            // Verify upsert and upsertAll update cache immediately without wiping existing entries
            loader.upsert("1", "1" to "Mutated-1")
            loader.upsertAll(listOf("5" to "Preloaded-5", "6" to "Preloaded-6"))
            assertEquals("Mutated-1", loader.items.value["1"]?.second)
            assertEquals("Item-2", loader.items.value["2"]?.second)
            assertEquals("Preloaded-5", loader.items.value["5"]?.second)
            assertEquals("Preloaded-6", loader.items.value["6"]?.second)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pagedStateAppendsWithoutWipingPage1AndDeduplicatesKeys() {
        val page1 = PagedState<String>()
            .startInitialLoad(clearExisting = true)
            .replaceItems(listOf("a", "b", "a"), newNext = "/v1/items?page=2") { it }

        assertEquals(listOf("a", "b"), page1.items)
        assertTrue(page1.hasMore)
        assertTrue(page1.canLoadMore)

        val loadingMore = page1.startLoadMore()
        assertFalse(loadingMore.canLoadMore)

        val page2 = loadingMore.appendItems(listOf("b", "c", "d"), newNext = null) { it }
        assertEquals(listOf("a", "b", "c", "d"), page2.items)
        assertFalse(page2.hasMore)
        assertFalse(page2.isLoadingMore)

        // Identity ID pagination deduplication
        val idPage1 = PagedState<Any>().replaceIds(listOf("10", "20", "10"), "/v1/charts/anime?page=2")
        val idPage2 = idPage1.appendIds(listOf("20", "30", "40"), null)
        assertEquals(listOf("10", "20", "30", "40"), idPage2.ids)
        assertFalse(idPage2.hasMore)
    }

    @Test
    fun itemListViewModelPaginatesExploreCategoryAndGuardsConcurrentLoadMore() = runBlocking {
        val page2Calls = AtomicInteger(0)
        val releasePage2 = CompletableDeferred<Unit>()
        val page2Started = CompletableDeferred<Unit>()

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("explore/1") { ctx, _ ->
                val page = ctx.queryParameters["page"] ?: "1"
                if (page == "2") {
                    page2Calls.incrementAndGet()
                    page2Started.complete(Unit)
                    releasePage2.await()
                    MockRouteResponse(
                        statusCode = 200,
                        body = """
                        {
                          "data": [{
                            "id": "1",
                            "type": "explore",
                            "href": "/v1/explore/1",
                            "attributes": { "slug": "featured", "title": "Featured Anime", "description": "Top picks", "position": 1, "type": "shows", "size": "large" },
                            "relationships": {
                              "shows": {
                                "data": [
                                  { "id": "2", "type": "shows", "href": "/v1/anime/2" }
                                ],
                                "next": null
                              }
                            }
                          }]
                        }
                        """.trimIndent()
                    )
                } else {
                    MockRouteResponse(
                        statusCode = 200,
                        body = """
                        {
                          "data": [{
                            "id": "1",
                            "type": "explore",
                            "href": "/v1/explore/1",
                            "attributes": { "slug": "featured", "title": "Featured Anime", "description": "Top picks", "position": 1, "type": "shows", "size": "large" },
                            "relationships": {
                              "shows": {
                                "data": [
                                  { "id": "1", "type": "shows", "href": "/v1/anime/1" }
                                ],
                                "next": "/v1/explore/1?page=2"
                              }
                            }
                          }]
                        }
                        """.trimIndent()
                    )
                }
            }
        }

        val vm = ItemListViewModel(kit, ItemBatchFetcher(kit))
        vm.loadSource(ItemListSource.ExploreCategory("1"))

        val afterPage1 = withTimeout(5_000L) {
            vm.state.first { !it.isLoading && it.itemIds.isNotEmpty() }
        }
        assertEquals("Featured Anime", afterPage1.title)
        assertEquals(listOf("1"), afterPage1.itemIds)
        assertTrue(afterPage1.hasMore)

        // Fire loadMore twice concurrently — guard must allow only 1 network request!
        vm.loadMore()
        vm.loadMore()
        withTimeout(2_000L) { page2Started.await() }
        assertEquals(1, page2Calls.get())

        releasePage2.complete(Unit)
        awaitUntil { !vm.state.value.isLoadingMore && vm.state.value.itemIds.size == 2 }
        assertEquals(listOf("1", "2"), vm.state.value.itemIds)
        assertFalse(vm.state.value.hasMore)
        awaitUntil { vm.state.value.items.containsKey("1") && vm.state.value.items.containsKey("2") }
    }

    @Test
    fun chartsViewModelLoadsAll8TabsAndPaginatesContinuously() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("charts/anime") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    MockRouteResponse(
                        body = """
                        {
                          "data": [{ "id": "2", "type": "shows", "href": "/v1/anime/2" }],
                          "next": null
                        }
                        """.trimIndent()
                    )
                } else {
                    MockRouteResponse(
                        body = """
                        {
                          "data": [{ "id": "1", "type": "shows", "href": "/v1/anime/1" }],
                          "next": "/v1/charts/anime?page=2"
                        }
                        """.trimIndent()
                    )
                }
            }
        }

        val vm = ChartsViewModel(kit, ItemBatchFetcher(kit))
        vm.selectTab(ChartTab.ANIME)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.activeIds == listOf("1") }
        assertTrue(vm.state.value.hasMore)

        vm.loadMore(ChartTab.ANIME)
        awaitUntil { !vm.state.value.isLoadingMore && vm.state.value.activeIds == listOf("1", "2") }
        assertFalse(vm.state.value.hasMore)
        awaitUntil { vm.state.value.activeHydrated.size == 2 }

        // Verify remaining 7 chart tabs load cleanly with zero errors
        ChartTab.entries.filter { it != ChartTab.ANIME }.forEach { tab ->
            vm.selectTab(tab)
            awaitUntil {
                val p = vm.state.value.pages[tab]
                p != null && !p.isLoading
            }
            assertNull("Tab $tab should not error", vm.state.value.pages[tab]?.error)
        }
    }

    @Test
    fun airSeasonViewModelSupportsMediaKindSeasonYearAndStepNavigation() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val vm = AirSeasonViewModel(kit)
        vm.fetchAirSeason("anime", 2026, SeasonOfYear.FALL, forceRefresh = true)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.shows.isNotEmpty() }
        assertEquals("anime", vm.state.value.mediaType)
        assertEquals(2026, vm.state.value.year)
        assertEquals(SeasonOfYear.FALL, vm.state.value.season)

        vm.stepSeason(1)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.year == 2027 && vm.state.value.season == SeasonOfYear.WINTER }
        assertEquals(2027, vm.state.value.year)
        assertEquals(SeasonOfYear.WINTER, vm.state.value.season)

        vm.selectMediaType("manga")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.mediaType == "manga" }
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.activeItemCount > 0)

        vm.selectMediaType("games")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.mediaType == "games" }
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.activeItemCount > 0)
    }

    @Test
    fun scheduleViewModelComputesRealDatesAndSwitchesTypesAndDays() = runBlocking {
        val seenQueries = mutableListOf<Pair<String?, String?>>()
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("schedule") { ctx, state ->
                synchronized(seenQueries) {
                    seenQueries.add(ctx.queryParameters["type"] to ctx.queryParameters["date"])
                }
                val showsJson = state.shows.firstOrNull()?.let { s ->
                    """{"id":"${s.id}","type":"shows","href":"${s.href}","attributes":{"slug":"${s.attributes.slug}","title":"${s.attributes.title}"}}"""
                }.orEmpty()
                MockRouteResponse(
                    body = """
                    {
                      "data": [{
                        "type": "schedules",
                        "attributes": { "date": "${ctx.queryParameters["date"] ?: "2026-11-22"}" },
                        "relationships": {
                          "shows": { "data": [$showsJson] },
                          "literatures": { "data": [] },
                          "games": { "data": [] }
                        }
                      }]
                    }
                    """.trimIndent()
                )
            }
        }

        val week = ScheduleViewModel.buildWeekOptions(LocalDate(2026, 11, 22)) // Sunday
        assertEquals(7, week.size)
        val sunday = week.first { it.dayOfWeek == DayOfWeek.SUNDAY }
        assertTrue(sunday.isToday)
        assertEquals("2026-11-22", sunday.dateString)
        val monday = week.first { it.dayOfWeek == DayOfWeek.MONDAY }
        assertEquals("2026-11-23", monday.dateString)

        val vm = ScheduleViewModel(kit)
        awaitUntil { !vm.state.value.isLoading && seenQueries.isNotEmpty() }
        assertNotNull(vm.state.value.selectedDate)
        assertTrue(Regex("""\d{4}-\d{2}-\d{2}""").matches(vm.state.value.selectedDate))

        vm.selectType(KKScheduleType.literatures)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.selectedType == KKScheduleType.literatures }
        assertTrue(seenQueries.any { it.first == KKScheduleType.literatures.value.toString() })

        vm.selectType(KKScheduleType.games)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.selectedType == KKScheduleType.games }
        assertTrue(seenQueries.any { it.first == KKScheduleType.games.value.toString() })

        val nextDay = if (vm.state.value.selectedDay == DayOfWeek.MONDAY) DayOfWeek.TUESDAY else DayOfWeek.MONDAY
        vm.selectDay(nextDay)
        awaitUntil { !vm.state.value.isLoading && vm.state.value.selectedDay == nextDay }
        assertEquals(nextDay, vm.state.value.selectedDay)
    }
}
