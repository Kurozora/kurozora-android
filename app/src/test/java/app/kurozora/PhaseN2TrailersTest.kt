package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.network.StaticConnectivityObserver
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.trailers.TrailersViewModel
import app.kurozora.ui.screens.trailers.buildYouTubeEmbedHtml
import app.kurozora.ui.screens.trailers.buildYouTubeThumbnailUrl
import app.kurozora.ui.screens.trailers.buildYouTubeWatchUrl
import app.kurozora.ui.screens.trailers.extractYouTubeVideoId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.video.Video
import kurozorakit.data.models.video.VideoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class PhaseN2TrailersTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun extractYouTubeVideoIdHandlesAllFormatsAndRejectsInvalidInputs() {
        val expectedId = "dQw4w9WgXcQ"

        // Standard watch URL with extra query params
        assertEquals(expectedId, extractYouTubeVideoId("https://www.youtube.com/watch?v=$expectedId&t=42s&feature=youtu.be"))
        // Mobile watch URL
        assertEquals(expectedId, extractYouTubeVideoId("https://m.youtube.com/watch?v=$expectedId"))
        // Short youtu.be URL with query params
        assertEquals(expectedId, extractYouTubeVideoId("https://youtu.be/$expectedId?si=abc123"))
        // Standard embed URL
        assertEquals(expectedId, extractYouTubeVideoId("https://www.youtube.com/embed/$expectedId?autoplay=1"))
        // Privacy-enhanced youtube-nocookie embed URL
        assertEquals(expectedId, extractYouTubeVideoId("https://www.youtube-nocookie.com/embed/$expectedId"))
        // Shorts URL
        assertEquals(expectedId, extractYouTubeVideoId("https://www.youtube.com/shorts/$expectedId"))
        // Raw 11-character ID (including hyphen & underscore)
        assertEquals("aB3_cD4-eF5", extractYouTubeVideoId("aB3_cD4-eF5"))
        assertEquals(expectedId, extractYouTubeVideoId("  $expectedId  "))
        // Protocol-less YouTube URL
        assertEquals(expectedId, extractYouTubeVideoId("youtu.be/$expectedId"))

        // Null, blank, non-YouTube, and malformed inputs return null safely
        assertNull(extractYouTubeVideoId(null))
        assertNull(extractYouTubeVideoId(""))
        assertNull(extractYouTubeVideoId("   "))
        assertNull(extractYouTubeVideoId("https://vimeo.com/12345678901"))
        assertNull(extractYouTubeVideoId("https://example.com/watch?v=$expectedId"))
        assertNull(extractYouTubeVideoId("https://www.youtube.com/watch?v=short"))
        assertNull(extractYouTubeVideoId("https://www.youtube.com/watch?v=toolong123456"))
        assertNull(extractYouTubeVideoId("not-valid!@#"))

        // Helper URL builders & embed HTML
        assertEquals("https://img.youtube.com/vi/$expectedId/hqdefault.jpg", buildYouTubeThumbnailUrl(expectedId))
        assertEquals("https://www.youtube.com/watch?v=$expectedId", buildYouTubeWatchUrl(expectedId))
        val embedHtml = buildYouTubeEmbedHtml(expectedId, autoPlay = true)
        assertTrue(embedHtml.contains("https://www.youtube-nocookie.com/embed/$expectedId?autoplay=1&playsinline=1"))
    }

    @Test
    fun trailersViewModelPreselectsPlayTrailerParamsAndBatchHydratesShows() = runBlocking {
        val batchCalls = AtomicInteger(0)
        val requestedBatches = mutableListOf<Set<String>>()

        val baseKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val seedShow = (baseKit.show().getShow("1") as kurozorakit.shared.Result.Success).data.data.first()

        fun makeShow(id: String, title: String, bannerUrl: String): Show = seedShow.copy(
            id = id,
            attributes = seedShow.attributes.copy(
                title = title,
                banner = Media(url = bannerUrl, width = 1920, height = 1080),
            )
        )

        val preselectedShow = makeShow("99", "One Piece", "https://cdn.kurozora.app/banner/one-piece.jpg")
        val show101 = makeShow("101", "Frieren", "https://cdn.kurozora.app/banner/frieren.jpg")
        val show102 = makeShow("102", "Dandadan", "https://cdn.kurozora.app/banner/dandadan.jpg")
        val allShows = mapOf(
            preselectedShow.id to preselectedShow,
            show101.id to show101,
            show102.id to show102,
        )

        val video1 = Video(
            id = "v-1",
            type = "videos",
            attributes = Video.Attributes(
                code = "AbCdEfGhIj1",
                url = "https://www.youtube.com/watch?v=AbCdEfGhIj1",
                isSub = true,
                isDub = false,
                type = "PV",
                viewCount = 12500,
            ),
            relationships = Video.Relationships(
                parent = Video.ParentIdentityResponse(
                    data = listOf(Video.ParentIdentity(id = "101", type = "shows"))
                )
            )
        )
        val video2 = Video(
            id = "v-2",
            type = "videos",
            attributes = Video.Attributes(
                code = "ZyXwVuTsRq2",
                url = "https://youtu.be/ZyXwVuTsRq2",
                isSub = true,
                isDub = true,
                type = "Official Trailer",
                viewCount = 8400,
            ),
            relationships = Video.Relationships(
                parent = Video.ParentIdentityResponse(
                    data = listOf(Video.ParentIdentity(id = "102", type = "shows"))
                )
            )
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("anime/trailers") { _, _ ->
                MockRouteResponse(200, json.encodeToString(VideoResponse(listOf(video1, video2), next = null)))
            }
            onRoute("anime") { ctx, _ ->
                batchCalls.incrementAndGet()
                val ids = ctx.queryParameters["ids"]?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
                synchronized(requestedBatches) { requestedBatches.add(ids) }
                val matched = ids.mapNotNull { allShows[it] }
                MockRouteResponse(200, json.encodeToString(ShowResponse(matched, next = null)))
            }
        }

        val connectivity = StaticConnectivityObserver(
            initialStatus = ConnectivityStatus.Online,
            initialMetered = true
        )
        val vm = mainDispatcherRule.track(TrailersViewModel(kit, ItemBatchFetcher(kit), connectivity))
        assertTrue(vm.isMetered.value)

        vm.loadInitial(
            initialShowId = "99",
            initialVideoUrl = "https://www.youtube.com/watch?v=OpTrAiLeR99&t=5s",
            initialTitle = "One Piece",
        )

        val settled = withTimeout(5_000L) {
            vm.state.first {
                !it.trailersPage.isLoading &&
                    it.trailersPage.items.size == 2 &&
                    it.hydratedShows.keys.containsAll(setOf("99", "101", "102"))
            }
        }

        // Preselected trailer from Play Trailer button is preserved (not overwritten by Page 1 item)
        val selected = settled.selectedTrailer
        assertNotNull(selected)
        assertEquals("OpTrAiLeR99", selected?.videoId)
        assertEquals("99", selected?.showId)
        assertEquals("One Piece", selected?.title)
        assertEquals("https://cdn.kurozora.app/banner/one-piece.jpg", selected?.thumbnailUrl)

        // Parent shows for Page 1 ("101", "102") were batch-hydrated in a SINGLE request (not N+1!)
        assertTrue(
            "Expected parent IDs 101 & 102 to be fetched together in one batch, got: $requestedBatches",
            requestedBatches.any { it.containsAll(setOf("101", "102")) }
        )
        assertEquals("Frieren", settled.hydratedShows["101"]?.attributes?.title)
        assertEquals("Dandadan", settled.hydratedShows["102"]?.attributes?.title)
    }

    @Test
    fun trailersViewModelPaginatesWithoutWipingPage1AndSwitchesActiveTrailer() = runBlocking {
        val page2Calls = AtomicInteger(0)
        val batchCalls = AtomicInteger(0)
        val page2Started = CompletableDeferred<Unit>()
        val releasePage2 = CompletableDeferred<Unit>()

        val baseKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val seedShow = (baseKit.show().getShow("1") as kurozorakit.shared.Result.Success).data.data.first()

        fun makeShow(id: String, title: String, bannerUrl: String): Show = seedShow.copy(
            id = id,
            attributes = seedShow.attributes.copy(
                title = title,
                banner = Media(url = bannerUrl, width = 1920, height = 1080),
            )
        )

        val showsById = mapOf(
            "201" to makeShow("201", "Solo Leveling", "https://cdn.kurozora.app/banner/solo.jpg"),
            "202" to makeShow("202", "Chainsaw Man", "https://cdn.kurozora.app/banner/csm.jpg"),
            "203" to makeShow("203", "Jujutsu Kaisen", "https://cdn.kurozora.app/banner/jjk.jpg"),
        )

        val v1 = Video(
            id = "vid-1",
            type = "videos",
            attributes = Video.Attributes(code = "11111111111", type = "Teaser", isSub = true, viewCount = 1000),
            relationships = Video.Relationships(Video.ParentIdentityResponse(listOf(Video.ParentIdentity("201", "shows"))))
        )
        val v2 = Video(
            id = "vid-2",
            type = "videos",
            attributes = Video.Attributes(code = "22222222222", type = "PV", isSub = true, viewCount = 2000),
            relationships = Video.Relationships(Video.ParentIdentityResponse(listOf(Video.ParentIdentity("202", "shows"))))
        )
        val v3 = Video(
            id = "vid-3",
            type = "videos",
            attributes = Video.Attributes(
                code = "33333333333",
                url = "https://www.youtube.com/watch?v=33333333333",
                type = "Official Trailer",
                isSub = true,
                isDub = true,
                viewCount = 99999
            ),
            relationships = Video.Relationships(Video.ParentIdentityResponse(listOf(Video.ParentIdentity("203", "shows"))))
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("anime/trailers") { ctx, _ ->
                if (ctx.queryParameters["page"] == "2") {
                    page2Calls.incrementAndGet()
                    page2Started.complete(Unit)
                    releasePage2.await()
                    // Intentionally includes duplicate v2 + new v3 to test deduplication
                    MockRouteResponse(200, json.encodeToString(VideoResponse(listOf(v2, v3), next = null)))
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(VideoResponse(listOf(v1, v2), next = "/v1/anime/trailers?page=2"))
                    )
                }
            }
            onRoute("anime") { ctx, _ ->
                batchCalls.incrementAndGet()
                val ids = ctx.queryParameters["ids"]?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
                val matched = ids.mapNotNull { showsById[it] }
                MockRouteResponse(200, json.encodeToString(ShowResponse(matched, next = null)))
            }
        }

        val vm = mainDispatcherRule.track(TrailersViewModel(kit, ItemBatchFetcher(kit), StaticConnectivityObserver()))
        vm.loadInitial()

        // Wait for Page 1 + Show hydration
        val afterPage1 = withTimeout(5_000L) {
            vm.state.first {
                !it.trailersPage.isLoading &&
                    it.trailersPage.items.size == 2 &&
                    it.hydratedShows.keys.containsAll(setOf("201", "202"))
            }
        }

        // Auto-selected first trailer and enriched with hydrated Show title + banner
        assertEquals("vid-1", afterPage1.selectedTrailer?.id)
        assertEquals("11111111111", afterPage1.selectedTrailer?.videoId)
        assertEquals("Solo Leveling", afterPage1.selectedTrailer?.title)
        assertEquals("https://cdn.kurozora.app/banner/solo.jpg", afterPage1.selectedTrailer?.thumbnailUrl)
        assertTrue(afterPage1.trailersPage.hasMore)
        assertEquals(1, batchCalls.get())

        // Trigger concurrent loadMore() calls — second call must be ignored by canLoadMore guard
        vm.loadMore()
        withTimeout(3_000L) { page2Started.await() }
        vm.loadMore()
        releasePage2.complete(Unit)

        val afterPage2 = withTimeout(5_000L) {
            vm.state.first {
                !it.trailersPage.isLoadingMore &&
                    it.trailersPage.items.size == 3 &&
                    it.hydratedShows.containsKey("203")
            }
        }

        // Page 1 preserved, duplicate v2 filtered out, Page 2 appended cleanly
        assertEquals(1, page2Calls.get())
        assertEquals(listOf("vid-1", "vid-2", "vid-3"), afterPage2.trailersPage.items.map { it.id })
        assertFalse(afterPage2.trailersPage.hasMore)
        assertEquals(2, batchCalls.get()) // Batch 1 (201, 202) + Batch 2 (203 only!)

        // Switching active trailer to Page 2's v3 updates selectedTrailer cleanly
        vm.selectTrailer(v3)
        val switched = vm.state.value.selectedTrailer
        assertNotNull(switched)
        assertEquals("vid-3", switched?.id)
        assertEquals("33333333333", switched?.videoId)
        assertEquals("Jujutsu Kaisen", switched?.title)
        assertEquals("203", switched?.showId)
        assertEquals("Official Trailer", switched?.trailerType)
        assertTrue(switched?.isSub == true)
        assertTrue(switched?.isDub == true)
        assertEquals(99999, switched?.viewCount)
        assertEquals("https://cdn.kurozora.app/banner/jjk.jpg", switched?.thumbnailUrl)
    }
}
