package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.network.StaticConnectivityObserver
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.explore.ExploreState
import app.kurozora.ui.screens.list.ItemListSource
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.screens.trailers.TrailersViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.video.Video
import kurozorakit.data.models.video.VideoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase X-1 unit tests verifying:
 * 1. Curated 5-item `ExploreState.moreToExploreLinks` (no redundant bottom-nav/shelf duplicates).
 * 2. Non-clearing Pull-to-Refresh (`isRefreshing`) in `ItemListViewModel` & `TrailersViewModel`.
 * 3. Mobile TopBar centered `Box` (`Alignment.Center`), removal of `ArrowBack`, and `28.dp` profile avatar -> `"/me"`.
 * 4. Removal of manual `Icons.Default.Refresh` header buttons & presence of `KurozoraPullToRefreshBox`
 *    across `ChartsScreen`, `FeedScreen`, `ItemListScreen`, and `TrailersScreen`.
 * 5. Edge-to-edge mobile full-screen `FeedRepliesThreadModal` (`screenWidthDp < 840`) with tablet/desktop
 *    `widthIn(max = 680.dp)` modal preserved, plus `onOpenThread` on reply cards and `ProfileScreen`.
 * 6. Localization parity of all 5 `explore_more_*` strings across all 7 locales.
 */
class PhaseX1TopBarRefreshExploreRepliesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun srcMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun javaRoot(): File = File(srcMainRoot(), "java")

    private fun resRoot(): File = File(srcMainRoot(), "res")

    private fun testShow(id: String, title: String): Show = Show(
        id = id,
        type = "shows",
        href = "/v1/anime/$id",
        attributes = Show.Attributes(
            slug = title.lowercase().replace(" ", "-"),
            title = title,
            seasonCount = 1,
            episodeCount = 12,
        ),
    )

    private fun testVideo(id: String, code: String, showId: String): Video = Video(
        id = id,
        type = "videos",
        attributes = Video.Attributes(
            code = code,
            url = "https://www.youtube.com/watch?v=$code",
            isSub = true,
            isDub = false,
            type = "Official Trailer",
            viewCount = 5000,
        ),
        relationships = Video.Relationships(
            parent = Video.ParentIdentityResponse(
                data = listOf(Video.ParentIdentity(id = showId, type = "shows"))
            )
        )
    )

    @Test
    fun exploreMoreToExploreHasExactFiveNonRedundantDestinations() {
        val links = ExploreState().moreToExploreLinks
        assertEquals(
            listOf(
                "Browse by Season" to "/anime/seasons",
                "Top Charts" to "/charts",
                "Trailers" to "/trailers",
                "Anime Museum" to "/museum/anime",
                "Surprise Me" to "/random/anime",
            ),
            links
        )
        val routes = links.map { it.second }.toSet()
        assertFalse("/schedule must not appear in More to Explore", "/schedule" in routes)
        assertFalse("/genres must not appear in More to Explore", "/genres" in routes)
        assertFalse("/themes must not appear in More to Explore", "/themes" in routes)
        assertFalse("/anime/upcoming must not appear in More to Explore", "/anime/upcoming" in routes)
    }

    @Test
    fun itemListAndTrailersRefreshPreserveExistingItemsWhileRefreshing() = runBlocking {
        val upcomingCalls = AtomicInteger(0)
        val upcomingGate = CompletableDeferred<Unit>()
        val trailersCalls = AtomicInteger(0)
        val trailersGate = CompletableDeferred<Unit>()

        val show1 = testShow("101", "Frieren")
        val show2 = testShow("102", "Dandadan")
        val video1 = testVideo("v-1", "AbCdEfGhIj1", "101")
        val video2 = testVideo("v-2", "ZyXwVuTsRq2", "102")

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("anime/upcoming") { _, _ ->
                if (upcomingCalls.incrementAndGet() >= 2) {
                    upcomingGate.await()
                }
                val resp = ShowIdentityResponse(
                    data = listOf(ShowIdentity(id = "101"), ShowIdentity(id = "102")),
                    next = null,
                )
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("anime/trailers") { _, _ ->
                if (trailersCalls.incrementAndGet() >= 2) {
                    trailersGate.await()
                }
                MockRouteResponse(200, json.encodeToString(VideoResponse(listOf(video1, video2), next = null)))
            }
            onRoute("anime") { _, _ ->
                MockRouteResponse(200, json.encodeToString(ShowResponse(listOf(show1, show2))))
            }
        }

        // 1. ItemListViewModel PTR keeps itemIds & hydrated items intact while isRefreshing == true
        val itemListVm = mainDispatcherRule.track(ItemListViewModel(kit, ItemBatchFetcher(kit)))
        itemListVm.loadSource(ItemListSource.UpcomingAnime)
        awaitUntil { itemListVm.state.value.itemIds.size == 2 && itemListVm.state.value.items.size == 2 }
        assertFalse(itemListVm.state.value.isRefreshing)

        itemListVm.refresh()
        awaitUntil { itemListVm.state.value.isRefreshing }
        assertEquals("ItemList PTR must not clear itemIds", 2, itemListVm.state.value.itemIds.size)
        assertEquals("ItemList PTR must not clear hydrated items", 2, itemListVm.state.value.items.size)
        upcomingGate.complete(Unit)
        awaitUntil { !itemListVm.state.value.isRefreshing }
        assertEquals(2, itemListVm.state.value.itemIds.size)

        // 2. TrailersViewModel PTR keeps trailers & selectedTrailer intact while isRefreshing == true
        val trailersVm = mainDispatcherRule.track(TrailersViewModel(kit, ItemBatchFetcher(kit), StaticConnectivityObserver()))
        trailersVm.loadInitial()
        awaitUntil { trailersVm.state.value.trailersPage.items.size == 2 && trailersVm.state.value.selectedTrailer != null }
        assertFalse(trailersVm.state.value.isRefreshing)

        trailersVm.refresh()
        awaitUntil { trailersVm.state.value.isRefreshing }
        assertEquals("Trailers PTR must not clear loaded trailers", 2, trailersVm.state.value.trailersPage.items.size)
        assertTrue("Trailers PTR must preserve selectedTrailer", trailersVm.state.value.selectedTrailer != null)
        trailersGate.complete(Unit)
        awaitUntil { !trailersVm.state.value.isRefreshing }
        assertEquals(2, trailersVm.state.value.trailersPage.items.size)
    }

    @Test
    fun mobileTopBarUsesCenteredBoxOmitsArrowBackAndRendersProfileAvatar() {
        val shellText = File(javaRoot(), "app/kurozora/ui/components/KurozoraShell.kt").readText()
        val topBarSection = shellText
            .substringAfter("fun MobileAndTabletTopBar(")
            .substringBefore("fun MobileHamburgerDrawer(")
        val mobileBranch = topBarSection
            .substringAfter("if (!isTabletMd) {")
            .substringBefore("// Tablet (768..1279dp):")

        assertTrue(
            "Mobile TopBar must align app icon dead-center with Alignment.Center",
            mobileBranch.contains(".align(Alignment.Center)")
        )
        assertTrue(
            "Mobile TopBar must align hamburger with Alignment.CenterStart",
            mobileBranch.contains(".align(Alignment.CenterStart)")
        )
        assertTrue(
            "Mobile TopBar must align right actions with Alignment.CenterEnd",
            mobileBranch.contains(".align(Alignment.CenterEnd)")
        )
        assertFalse(
            "MobileAndTabletTopBar must not contain ArrowBack",
            topBarSection.contains("ArrowBack")
        )
        assertTrue(
            "Mobile TopBar must render 28.dp circular profile avatar navigating to /me",
            mobileBranch.contains("size = 28.dp") &&
                mobileBranch.contains(".size(28.dp)") &&
                mobileBranch.contains("""appState.navigate("/me")""")
        )
    }

    @Test
    fun allFourScreensOmitManualRefreshButtonsAndUsePullToRefresh() {
        val screens = listOf(
            "app/kurozora/ui/screens/charts/ChartsScreen.kt",
            "app/kurozora/ui/screens/feed/FeedScreen.kt",
            "app/kurozora/ui/screens/list/ItemListScreen.kt",
            "app/kurozora/ui/screens/trailers/TrailersScreen.kt",
        )
        screens.forEach { relPath ->
            val content = File(javaRoot(), relPath).readText()
            assertFalse(
                "$relPath must not contain Icons.Default.Refresh header button",
                content.contains("Icons.Default.Refresh")
            )
            assertTrue(
                "$relPath must wrap scrollable content in KurozoraPullToRefreshBox",
                content.contains("KurozoraPullToRefreshBox(")
            )
        }
    }

    @Test
    fun feedRepliesModalIsFullScreenOnMobilePreservesTabletModalAndProfileCardsOpenThread() {
        val feedText = File(javaRoot(), "app/kurozora/ui/screens/feed/FeedScreen.kt").readText()
        val modalSection = feedText.substringAfter("private fun FeedRepliesThreadModal(")

        assertTrue(
            "FeedRepliesThreadModal must detect mobile compact width (< 840dp)",
            modalSection.contains("LocalConfiguration.current.screenWidthDp < 840")
        )
        assertTrue(
            "FeedRepliesThreadModal must use decorFitsSystemWindows = false on mobile",
            modalSection.contains("decorFitsSystemWindows = false")
        )
        assertTrue(
            "FeedRepliesThreadModal must use fillMaxSize(), statusBarsPadding(), navigationBarsPadding(), imePadding()",
            modalSection.contains(".fillMaxSize()") &&
                modalSection.contains(".statusBarsPadding()") &&
                modalSection.contains(".navigationBarsPadding()") &&
                modalSection.contains(".imePadding()")
        )
        assertTrue(
            "FeedRepliesThreadModal must preserve tablet/desktop widthIn(max = 680.dp) modal",
            modalSection.contains(".widthIn(max = 680.dp)")
        )
        // The thread body is shared by the dialog and the /feed/{id} screen, which pass how to open a reply's thread.
        assertTrue(
            "Reply cards in the thread must wire onOpenThread, opening the dialog by default",
            modalSection.contains("onOpenThread = { onOpenThread(reply) }") &&
                modalSection.contains("onOpenThread: (FeedMessage) -> Unit = viewModel::openRepliesSheet")
        )

        val profileText = File(javaRoot(), "app/kurozora/ui/screens/profile/ProfileScreen.kt").readText()
        val profileFeedSection = profileText
            .substringAfter("""key = "ov_feed_header"""")
            .substringBefore("""key = "global_footer"""")
        assertTrue(
            "ProfileScreen FeedMessageCard must wire onOpenThread to /feed/{id}",
            profileFeedSection.contains("""onOpenThread = { appState.navigate("/feed/${'$'}{msg.id}") }""")
        )
        assertTrue(
            "ProfileScreen FeedMessageCard must wire onReplyClick to /feed/{id}",
            profileFeedSection.contains("""onReplyClick = { appState.navigate("/feed/${'$'}{msg.id}") }""")
        )
    }

    @Test
    fun exploreMoreStringsExistAcrossAllSevenLocales() {
        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )
        val expectedKeys = listOf(
            "explore_more_seasons",
            "explore_more_charts",
            "explore_more_trailers",
            "explore_more_museum",
            "explore_more_surprise",
        )
        localeDirs.forEach { dir ->
            val xml = File(resRoot(), "$dir/strings.xml").readText()
            expectedKeys.forEach { key ->
                assertTrue(
                    "$dir/strings.xml must contain $key",
                    xml.contains("""name="$key"""")
                )
            }
        }
    }
}
