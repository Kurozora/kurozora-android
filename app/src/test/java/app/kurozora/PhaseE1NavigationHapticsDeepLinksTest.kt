package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.DeepLinkEntityKind
import app.kurozora.core.navigation.DeepLinkRequest
import app.kurozora.core.navigation.DeepLinkResolver
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.BottomBarNavItems
import app.kurozora.ui.components.shouldShowPrimaryNav
import app.kurozora.ui.navigation.canonicalTransitionKey
import app.kurozora.ui.screens.charts.ChartTab
import app.kurozora.ui.screens.charts.ChartsViewModel
import app.kurozora.ui.screens.favorite.FavoriteViewModel
import app.kurozora.ui.screens.feed.FeedViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.reminder.ReminderViewModel
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.state.NavigationDirection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageResponse
import kurozorakit.data.models.library.Library
import kurozorakit.data.models.library.LibraryResponse
import kurozorakit.data.models.search.Search
import kurozorakit.data.models.search.SearchResponse
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserIdentity
import kurozorakit.data.models.user.UserIdentityResponse
import kurozorakit.data.models.user.UserResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PhaseE1NavigationHapticsDeepLinksTest {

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

    private fun testShow(id: String, title: String, slug: String = title.lowercase().replace(" ", "-")): Show = Show(
        id = id,
        type = "shows",
        href = "/v1/anime/$id",
        attributes = Show.Attributes(
            slug = slug,
            title = title,
            seasonCount = 1,
            episodeCount = 12,
        ),
    )

    private fun testUser(id: String, username: String, slug: String = username.lowercase()): User = User(
        id = id,
        type = "users",
        href = "/v1/users/$id",
        attributes = User.Attributes(
            slug = slug,
            username = username,
            reputationCount = 120,
            followerCount = 50,
            ratingsCount = 10,
            achievementsCount = 3,
        ),
    )

    private fun testFeedMessage(id: String, content: String): FeedMessage = FeedMessage(
        id = id,
        type = "feed-messages",
        href = "/v1/feed/messages/$id",
        attributes = FeedMessage.Attributes(
            content = content,
            contentHTML = "<p>$content</p>",
            contentMarkdown = content,
            metrics = FeedMessage.Attributes.Metrics(heartCount = 4, replyCount = 1, reShareCount = 0),
            createdAtTimestamp = 1_710_000_000L,
            isHearted = false,
            isNSFW = false,
            isPinned = false,
            isReply = false,
            isReShare = false,
            isReShared = false,
            isSpoiler = false,
        ),
        relationships = FeedMessage.Relationships(
            users = UserResponse(listOf(testUser("101", "Luffy"))),
        ),
    )

    // -------------------------------------------------------------------------
    // 1. Adaptive Navigation: BottomBarNavItems, shouldShowPrimaryNav, navigateTopLevel, NavigationDirection
    // -------------------------------------------------------------------------

    @Test
    fun bottomBarNavItemsContainFiveGuestSafeTopLevelDestinations() {
        assertEquals(
            listOf(
                "Explore" to "/",
                "Library" to "/library",
                "Search" to "/search",
                "Feed" to "/feed",
                "Schedule" to "/schedule",
            ),
            BottomBarNavItems.map { it.label to it.route }
        )
    }

    @Test
    fun shouldShowPrimaryNavMatchesOnlyTopLevelRootsAndOwnLibrary() {
        // Visible on top-level roots
        assertTrue(shouldShowPrimaryNav("/"))
        assertTrue(shouldShowPrimaryNav("/explore"))
        assertTrue(shouldShowPrimaryNav("/explore/"))
        assertTrue(shouldShowPrimaryNav("/schedule"))
        assertTrue(shouldShowPrimaryNav("/feed"))
        assertTrue(shouldShowPrimaryNav("/search"))
        assertTrue(shouldShowPrimaryNav("/search?q=one+piece"))
        assertTrue(shouldShowPrimaryNav("/library"))
        assertTrue(shouldShowPrimaryNav("/animelist"))
        assertTrue(shouldShowPrimaryNav("/mangalist"))
        assertTrue(shouldShowPrimaryNav("/gamelist"))
        assertTrue(shouldShowPrimaryNav("/profile/me/anime", "42"))
        assertTrue(shouldShowPrimaryNav("/profile/42/anime", "42"))
        assertTrue(shouldShowPrimaryNav("/profile/42/manga", "42"))
        assertTrue(shouldShowPrimaryNav("/profile/42/games", "42"))

        // Hidden on deep detail pages, sub-routes, auth, settings, overlays, legal, other profiles
        assertFalse(shouldShowPrimaryNav("/explore/123"))
        assertFalse(shouldShowPrimaryNav("/explore/recap"))
        assertFalse(shouldShowPrimaryNav("/feed/999"))
        assertFalse(shouldShowPrimaryNav("/anime/21"))
        assertFalse(shouldShowPrimaryNav("/manga/1"))
        assertFalse(shouldShowPrimaryNav("/games/9"))
        assertFalse(shouldShowPrimaryNav("/episodes/100"))
        assertFalse(shouldShowPrimaryNav("/seasons/5"))
        assertFalse(shouldShowPrimaryNav("/profile/42", "42"))
        assertFalse(shouldShowPrimaryNav("/profile/42/anime/favorites", "42"))
        assertFalse(shouldShowPrimaryNav("/profile/999/anime", "42"))
        assertFalse(shouldShowPrimaryNav("/settings"))
        assertFalse(shouldShowPrimaryNav("/settings/appearance"))
        assertFalse(shouldShowPrimaryNav("/profile/settings"))
        assertFalse(shouldShowPrimaryNav("/theme-store"))
        assertFalse(shouldShowPrimaryNav("/sign-in"))
        assertFalse(shouldShowPrimaryNav("/sign-up"))
        assertFalse(shouldShowPrimaryNav("/charts"))
        assertFalse(shouldShowPrimaryNav("/leaderboard"))
        assertFalse(shouldShowPrimaryNav("/legal/privacy-policy"))
    }

    @Test
    fun navigateTopLevelAnchorsRootStackNoOpsActiveTabAndUpdatesNavigationDirection() {
        val state = KurozoraAppState(initialAuthenticated = false)
        assertEquals("/", state.currentRoute)
        assertEquals(NavigationDirection.FORWARD, state.lastNavigationDirection)
        assertFalse(state.canNavigateBack())

        // Tapping already active Explore is a no-op
        state.navigateTopLevel("/")
        assertEquals("/", state.currentRoute)
        assertEquals(NavigationDirection.FORWARD, state.lastNavigationDirection)
        assertFalse(state.canNavigateBack())

        // Switch to Schedule -> TAB_SWITCH, root "/" stays anchored underneath
        state.navigateTopLevel("/schedule")
        assertEquals("/schedule", state.currentRoute)
        assertEquals(NavigationDirection.TAB_SWITCH, state.lastNavigationDirection)
        assertTrue(state.canNavigateBack())

        // Forward push to a detail page -> FORWARD
        state.navigate("/anime/21")
        assertEquals("/anime/21", state.currentRoute)
        assertEquals(NavigationDirection.FORWARD, state.lastNavigationDirection)

        // Switch tab to Feed -> TAB_SWITCH, stack reset to ["/", "/feed"]
        state.navigateTopLevel("/feed")
        assertEquals("/feed", state.currentRoute)
        assertEquals(NavigationDirection.TAB_SWITCH, state.lastNavigationDirection)
        assertTrue(state.canNavigateBack())

        // Back from Feed returns directly to Explore "/" with BACK direction
        assertTrue(state.navigateBack())
        assertEquals("/", state.currentRoute)
        assertEquals(NavigationDirection.BACK, state.lastNavigationDirection)
        assertFalse(state.canNavigateBack())

        // Switch to Library (guest -> /animelist), then tap Library again -> no-op
        state.navigateTopLevel("/library")
        assertEquals("/animelist", state.currentRoute)
        assertEquals(NavigationDirection.TAB_SWITCH, state.lastNavigationDirection)
        state.navigate("/anime/99")
        assertEquals(NavigationDirection.FORWARD, state.lastNavigationDirection)

        // Tap Explore -> clears history back to root "/"
        state.navigateTopLevel("/")
        assertEquals("/", state.currentRoute)
        assertEquals(NavigationDirection.TAB_SWITCH, state.lastNavigationDirection)
        assertFalse(state.canNavigateBack())
    }

    // -------------------------------------------------------------------------
    // 2. Directional Route Transition Canonical Keys
    // -------------------------------------------------------------------------

    @Test
    fun canonicalTransitionKeyUnifiesChartsSubTabsAndPreservesSearchQueries() {
        assertEquals("/", canonicalTransitionKey("/"))
        assertEquals("/", canonicalTransitionKey(""))
        assertEquals("/charts", canonicalTransitionKey("/charts"))
        assertEquals("/charts", canonicalTransitionKey("/charts/anime"))
        assertEquals("/charts", canonicalTransitionKey("/charts/manga/"))
        assertEquals("/charts", canonicalTransitionKey("/charts/games?foo=bar"))
        assertEquals("/search", canonicalTransitionKey("/search"))
        assertEquals("/search?q=naruto", canonicalTransitionKey("/search?q=naruto"))
        assertEquals("/search?q=one piece", canonicalTransitionKey("/search?q=one+piece"))
        assertEquals("/anime/21", canonicalTransitionKey("/anime/21/"))
        assertEquals("/explore/12", canonicalTransitionKey("/explore/12?title=Popular"))
    }

    // -------------------------------------------------------------------------
    // 3. Deep Link Parser, Resolver & Bus
    // -------------------------------------------------------------------------

    @Test
    fun deepLinkParserHandlesHttpsWwwCustomSchemeQueriesAndRejectsWebOnlyPortals() {
        // Numeric HTTPS entity URL
        val numericAnime = KurozoraDeepLinkParser.parse("https://kurozora.app/anime/21")
        assertNotNull(numericAnime)
        assertEquals("/anime/21", numericAnime!!.route)
        assertEquals(DeepLinkEntityKind.ANIME, numericAnime.entityKind)
        assertFalse(numericAnime.needsSlugResolution)

        // UUID HTTPS entity URL
        val uuid = "550e8400-e29b-41d4-a716-446655440000"
        val uuidShow = KurozoraDeepLinkParser.parse("https://www.kurozora.app/anime/$uuid/")
        assertNotNull(uuidShow)
        assertEquals("/anime/$uuid", uuidShow!!.route)
        assertFalse(uuidShow.needsSlugResolution)

        // Slug HTTPS entity URL + sub-route + fragment stripped
        val slugAnime = KurozoraDeepLinkParser.parse("https://kurozora.app/anime/one-piece/reviews#top")
        assertNotNull(slugAnime)
        assertEquals("/anime/one-piece/reviews", slugAnime!!.route)
        assertEquals(DeepLinkEntityKind.ANIME, slugAnime.entityKind)
        assertEquals("one-piece", slugAnime.rawIdentifier)
        assertEquals("/reviews", slugAnime.remainingPath)
        assertTrue(slugAnime.needsSlugResolution)

        // Custom scheme kurozora:// combines host + path cleanly
        val customScheme = KurozoraDeepLinkParser.parse("kurozora://anime/one-piece")
        assertNotNull(customScheme)
        assertEquals("/anime/one-piece", customScheme!!.route)
        assertEquals(DeepLinkEntityKind.ANIME, customScheme.entityKind)
        assertTrue(customScheme.needsSlugResolution)

        val customSchedule = KurozoraDeepLinkParser.parse("kurozora://schedule")
        assertNotNull(customSchedule)
        assertEquals("/schedule", customSchedule!!.route)
        assertFalse(customSchedule.needsSlugResolution)

        val customTripleSlash = KurozoraDeepLinkParser.parse("kurozora:///feed/456")
        assertNotNull(customTripleSlash)
        assertEquals("/feed/456", customTripleSlash!!.route)
        assertFalse(customTripleSlash.needsSlugResolution)

        // Preserves query params (?q=, ?type=, ?year=, ?season=)
        val searchUrl = KurozoraDeepLinkParser.parse("http://kurozora.app/search?q=bleach&type=anime")
        assertNotNull(searchUrl)
        assertEquals("/search?q=bleach&type=anime", searchUrl!!.route)
        assertEquals("q=bleach&type=anime", searchUrl.query)

        val airSeasonUrl = KurozoraDeepLinkParser.parse("https://kurozora.app/air-season?type=anime&year=2026&season=spring")
        assertNotNull(airSeasonUrl)
        assertEquals("/air-season?type=anime&year=2026&season=spring", airSeasonUrl!!.route)

        // Reserved anime sub-indexes do NOT trigger slug resolution
        val reservedSeasons = KurozoraDeepLinkParser.parse("https://kurozora.app/anime/seasons/2026/fall")
        assertNotNull(reservedSeasons)
        assertFalse(reservedSeasons!!.needsSlugResolution)

        // Profile username slug vs numeric ID vs me
        val profileSlug = KurozoraDeepLinkParser.parse("https://kurozora.app/profile/kirito")
        assertNotNull(profileSlug)
        assertEquals(DeepLinkEntityKind.PROFILE, profileSlug!!.entityKind)
        assertTrue(profileSlug.needsSlugResolution)

        val profileNumeric = KurozoraDeepLinkParser.parse("https://kurozora.app/profile/42")
        assertNotNull(profileNumeric)
        assertFalse(profileNumeric!!.needsSlugResolution)

        // Explore non-numeric vs recap vs numeric
        val exploreSlug = KurozoraDeepLinkParser.parse("https://kurozora.app/explore/trending-anime")
        assertNotNull(exploreSlug)
        assertEquals(DeepLinkEntityKind.EXPLORE, exploreSlug!!.entityKind)
        assertTrue(exploreSlug.needsSlugResolution)

        val exploreRecap = KurozoraDeepLinkParser.parse("https://kurozora.app/explore/recap")
        assertNotNull(exploreRecap)
        assertFalse(exploreRecap!!.needsSlugResolution)

        // Rejects web-only portal routes & external hosts
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/kurozora-plus"))
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/tip-jar"))
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/sign-up/child"))
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/legal/privacy-policy"))
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/profile/settings"))
        assertNull(KurozoraDeepLinkParser.parse("https://kurozora.app/profile/settings/sessions"))
        assertNull(KurozoraDeepLinkParser.parse("https://google.com/anime/21"))
        assertNull(KurozoraDeepLinkParser.parse("mailto:support@kurozora.app"))
    }

    @Test
    fun deepLinkResolverHandlesNumericDirectWithZeroNetworkAndResolvesSlugsWithFallback() = runBlocking {
        val networkCalls = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("anime/one-piece") { _, _ ->
                networkCalls.incrementAndGet()
                MockRouteResponse(404, """{"errors":[{"status":"404","title":"Not Found"}]}""")
            }
            onRoute("anime/unknown-show-xyz") { _, _ ->
                networkCalls.incrementAndGet()
                MockRouteResponse(404, """{"errors":[{"status":"404","title":"Not Found"}]}""")
            }
            onRoute("search") { req, _ ->
                networkCalls.incrementAndGet()
                val query = req.queryParameters["query"].orEmpty().lowercase()
                val resp = when {
                    query.contains("kirito") -> SearchResponse(
                        data = Search(users = UserIdentityResponse(listOf(UserIdentity(id = "777"))))
                    )
                    query.contains("one piece") -> SearchResponse(
                        data = Search(shows = ShowIdentityResponse(listOf(ShowIdentity(id = "21"))))
                    )
                    else -> SearchResponse(data = Search())
                }
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("users") { req, _ ->
                networkCalls.incrementAndGet()
                val resp = UserResponse(listOf(testUser("777", "Kirito", "kirito")))
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("anime") { _, _ ->
                networkCalls.incrementAndGet()
                val resp = ShowResponse(listOf(testShow("21", "One Piece", "one-piece")))
                MockRouteResponse(200, json.encodeToString(resp))
            }
        }

        val resolver = DeepLinkResolver(kit)

        // 1. Numeric ID -> direct route with ZERO network calls
        val directRoute = resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/anime/21"))
        assertEquals("/anime/21", directRoute)
        assertEquals(0, networkCalls.get())

        // 2. Internal route -> direct with ZERO network calls
        val internal = resolver.resolve(DeepLinkRequest.InternalRoute("/schedule"))
        assertEquals("/schedule", internal)
        assertEquals(0, networkCalls.get())

        // 3. Non-numeric /explore/{slug} -> "/" with ZERO network calls
        val exploreHome = resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/explore/featured-picks"))
        assertEquals("/", exploreHome)
        assertEquals(0, networkCalls.get())

        // 4. Web-only URL -> null
        assertNull(resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/kurozora-plus")))

        // 5. Profile username slug -> resolves to numeric /profile/777
        val resolvedProfile = resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/profile/kirito"))
        assertEquals("/profile/777", resolvedProfile)

        // 6. Show web slug -> direct 404 then search + exact slug match -> /anime/21
        val resolvedAnime = resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/anime/one-piece/reviews"))
        assertEquals("/anime/21/reviews", resolvedAnime)

        // 7. Unresolvable slug -> falls back to /search?q=...
        val fallbackAnime = resolver.resolve(DeepLinkRequest.ExternalUrl("https://kurozora.app/anime/unknown-show-xyz"))
        assertEquals("/search?q=unknown%20show%20xyz", fallbackAnime)
    }

    @Test
    fun deepLinkBusConsumeAndSequenceSemantics() {
        val bus = DeepLinkBus()
        assertNull(bus.pending.value)

        bus.emitUrl("https://kurozora.app/anime/21")
        val first = bus.pending.value as? DeepLinkRequest.ExternalUrl
        assertNotNull(first)
        assertEquals("https://kurozora.app/anime/21", first!!.url)

        // Emitting same URL again produces a new distinct requestId
        bus.emitUrl("https://kurozora.app/anime/21")
        val second = bus.pending.value as? DeepLinkRequest.ExternalUrl
        assertNotNull(second)
        assertNotEquals(first.requestId, second!!.requestId)

        // Consuming stale request does NOT wipe newer request
        bus.consume(first)
        assertEquals(second.requestId, bus.pending.value?.requestId)

        // Consuming current request clears pending
        bus.consume(second)
        assertNull(bus.pending.value)

        // Internal route emission & parameterless consume
        bus.emitRoute("schedule")
        val routeReq = bus.pending.value as? DeepLinkRequest.InternalRoute
        assertNotNull(routeReq)
        assertEquals("/schedule", routeReq!!.route)
        bus.consume()
        assertNull(bus.pending.value)
    }

    // -------------------------------------------------------------------------
    // 4. Pull-to-Refresh Non-Clearing State & /feed/{id} Thread Opening
    // -------------------------------------------------------------------------

    @Test
    fun pullToRefreshPreservesExistingItemsWithoutEmptyFlashAcrossViewModels() = runBlocking {
        val libraryGate = CompletableDeferred<Unit>()
        val libraryCalls = AtomicInteger(0)
        val favoriteGate = CompletableDeferred<Unit>()
        val favoriteCalls = AtomicInteger(0)
        val reminderGate = CompletableDeferred<Unit>()
        val reminderCalls = AtomicInteger(0)
        val chartsGate = CompletableDeferred<Unit>()
        val chartsCalls = AtomicInteger(0)

        val show1 = testShow("1", "Cowboy Bebop")
        val show2 = testShow("2", "Fullmetal Alchemist")

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/library") { _, _ ->
                if (libraryCalls.incrementAndGet() >= 2) {
                    libraryGate.await()
                }
                val resp = LibraryResponse(data = Library(shows = listOf(show1, show2)), next = null)
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("me/favorites") { _, _ ->
                if (favoriteCalls.incrementAndGet() >= 2) {
                    favoriteGate.await()
                }
                val resp = LibraryResponse(data = Library(shows = listOf(show1)), next = null)
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("me/reminders") { _, _ ->
                if (reminderCalls.incrementAndGet() >= 2) {
                    reminderGate.await()
                }
                val resp = LibraryResponse(data = Library(shows = listOf(show2)), next = null)
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("charts/anime") { _, _ ->
                if (chartsCalls.incrementAndGet() >= 2) {
                    chartsGate.await()
                }
                val resp = ShowIdentityResponse(data = listOf(ShowIdentity(id = "1")), next = null)
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("anime") { _, _ ->
                val resp = ShowResponse(data = listOf(show1))
                MockRouteResponse(200, json.encodeToString(resp))
            }
        }

        // 1. LibraryViewModel PTR preserves existing items while isRefreshing == true
        val libVm = LibraryViewModel(kit)
        libVm.loadLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.INPROGRESS)
        awaitUntil { libVm.state.value.shows.size == 2 && !libVm.state.value.isLoading }

        libVm.refresh()
        awaitUntil { libVm.state.value.isRefreshing }
        assertEquals("Library PTR must NOT clear existing items!", 2, libVm.state.value.shows.size)
        libraryGate.complete(Unit)
        awaitUntil { !libVm.state.value.isRefreshing }
        assertEquals(2, libVm.state.value.shows.size)

        // 2. FavoriteViewModel PTR preserves existing items while isRefreshing == true
        val favVm = FavoriteViewModel(kit)
        favVm.loadFavorites(KKLibrary.Kind.SHOWS)
        awaitUntil { favVm.state.value.shows.size == 1 && !favVm.state.value.isLoading }

        favVm.refresh()
        awaitUntil { favVm.state.value.isRefreshing }
        assertEquals("Favorite PTR must NOT clear existing items!", 1, favVm.state.value.shows.size)
        favoriteGate.complete(Unit)
        awaitUntil { !favVm.state.value.isRefreshing }
        assertEquals(1, favVm.state.value.shows.size)

        // 3. ReminderViewModel PTR preserves existing items while isRefreshing == true
        val remVm = ReminderViewModel(kit)
        remVm.loadReminders()
        awaitUntil { remVm.state.value.shows.size == 1 && !remVm.state.value.isLoading }

        remVm.refresh()
        awaitUntil { remVm.state.value.isRefreshing }
        assertEquals("Reminder PTR must NOT clear existing items!", 1, remVm.state.value.shows.size)
        reminderGate.complete(Unit)
        awaitUntil { !remVm.state.value.isRefreshing }
        assertEquals(1, remVm.state.value.shows.size)

        // 4. ChartsViewModel PTR preserves existing IDs & hydrated items while isRefreshing == true
        val chartsVm = ChartsViewModel(kit, ItemBatchFetcher(kit))
        chartsVm.selectTab(ChartTab.ANIME)
        awaitUntil { chartsVm.state.value.activeIds.size == 1 && chartsVm.state.value.activeHydrated.containsKey("1") }

        chartsVm.refreshActiveTab()
        awaitUntil { chartsVm.state.value.isRefreshing }
        assertEquals("Charts PTR must NOT clear existing IDs!", 1, chartsVm.state.value.activeIds.size)
        assertTrue("Charts PTR must NOT wipe hydrated cache!", chartsVm.state.value.activeHydrated.containsKey("1"))
        chartsGate.complete(Unit)
        awaitUntil { !chartsVm.state.value.isRefreshing }
        assertEquals(1, chartsVm.state.value.activeIds.size)
    }

    @Test
    fun feedViewModelOpenMessageByIdFetchesAndOpensThreadForDeepLink() = runBlocking {
        val targetMsg = testFeedMessage("msg-888", "Deep linked feed post!")
        val replyMsg = testFeedMessage("msg-889", "First reply!")

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("feed/messages/msg-888/replies") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(replyMsg))))
            }
            onRoute("feed/messages/msg-888") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(targetMsg))))
            }
        }

        val feedVm = FeedViewModel(kit)
        feedVm.openMessageById("msg-888")

        awaitUntil {
            feedVm.state.value.activeThreadMessage?.id == "msg-888" &&
                feedVm.state.value.repliesPaged.items.size == 1
        }
        assertEquals("Deep linked feed post!", feedVm.state.value.activeThreadMessage?.attributes?.content)
        assertEquals("msg-889", feedVm.state.value.repliesPaged.items.first().id)
    }
}
