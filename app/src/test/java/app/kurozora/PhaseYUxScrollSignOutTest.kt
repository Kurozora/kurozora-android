package app.kurozora

import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.detail.game.GameDetailState
import app.kurozora.ui.screens.detail.game.GameDetailViewModel
import app.kurozora.ui.screens.detail.literature.LiteratureDetailState
import app.kurozora.ui.screens.detail.literature.LiteratureDetailViewModel
import app.kurozora.ui.screens.detail.show.ShowDetailState
import app.kurozora.ui.screens.detail.show.ShowDetailViewModel
import app.kurozora.ui.screens.favorite.FavoriteViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.notification.NotificationViewModel
import app.kurozora.ui.screens.profile.ProfileViewModel
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileAchievementsViewModel
import app.kurozora.ui.screens.reminder.ReminderViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.models.favorite.library.FavoriteLibrary
import kurozorakit.data.models.favorite.library.FavoriteLibraryResponse
import kurozorakit.data.models.game.GameResponse
import kurozorakit.data.models.library.Library
import kurozorakit.data.models.library.LibraryResponse
import kurozorakit.data.models.literature.LiteratureResponse
import kurozorakit.data.models.user.reminder.library.ReminderLibrary
import kurozorakit.data.models.user.reminder.library.ReminderLibraryResponse
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.achievement.Achievement
import kurozorakit.data.models.user.achievement.AchievementResponse
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.data.models.user.notification.UserNotificationResponse
import kurozorakit.data.models.user.session.Session
import kurozorakit.data.models.user.session.SessionIdentity
import kurozorakit.data.models.user.session.SessionIdentityResponse
import kurozorakit.data.models.user.session.SessionResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class PhaseYUxScrollSignOutTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. Phase Y-1: Episode Detail Header & DetailContent Section Ordering
    // -------------------------------------------------------------------------

    @Test
    fun phaseY1_episodeMoreEpisodesHeaderHasNoTopEpisodesChartLinkAndDetailOrderIsExact() {
        val mainDir = findMainDir()

        val episodeScreen = File(
            mainDir,
            "java/app/kurozora/ui/screens/detail/episode/EpisodeDetailScreen.kt",
        ).readText()
        val moreEpisodesStart = episodeScreen.indexOf("detail_more_episodes")
        assertTrue("Expected detail_more_episodes header in EpisodeDetailScreen.kt", moreEpisodesStart > 0)
        val moreEpisodesSection = episodeScreen.substring(moreEpisodesStart, (moreEpisodesStart + 450).coerceAtMost(episodeScreen.length))
        assertFalse(
            "More Episodes header must not reference episode_top_episodes",
            moreEpisodesSection.contains("episode_top_episodes"),
        )
        assertFalse(
            "More Episodes header must not navigate to /charts/episodes",
            moreEpisodesSection.contains("/charts/episodes"),
        )

        val detailContent = File(
            mainDir,
            "java/app/kurozora/ui/screens/detail/DetailContent.kt",
        ).readText()
        val studiosIdx = detailContent.indexOf("detail_studios")
        val moreByStudioIdx = detailContent.indexOf("detail_more_by_studio")
        val relatedAnimeIdx = detailContent.indexOf("detail_related_anime")
        val relatedMangaIdx = detailContent.indexOf("detail_related_manga")
        val relatedGamesIdx = detailContent.indexOf("detail_related_games")

        assertTrue(
            "Expected all 5 detail shelf sections to exist",
            listOf(studiosIdx, moreByStudioIdx, relatedAnimeIdx, relatedMangaIdx, relatedGamesIdx).all { it > 0 },
        )
        assertTrue("detail_studios must precede detail_more_by_studio", studiosIdx < moreByStudioIdx)
        assertTrue("detail_more_by_studio must precede detail_related_anime", moreByStudioIdx < relatedAnimeIdx)
        assertTrue("detail_related_anime must precede detail_related_manga", relatedAnimeIdx < relatedMangaIdx)
        assertTrue("detail_related_manga must precede detail_related_games", relatedMangaIdx < relatedGamesIdx)
    }

    // -------------------------------------------------------------------------
    // 2. Phase Y-2: Multi-Account Sign-Out Auto-Switch & Last Account to Guest
    // -------------------------------------------------------------------------

    @Test
    fun phaseY2_signOutSwitchesToRemainingAccountThenFallsBackToGuestOnLastAccount() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)

        val userA = User(
            id = "acct-a",
            type = "users",
            href = "/v1/users/acct-a",
            attributes = User.Attributes(slug = "alice", username = "Alice"),
        )
        val userB = User(
            id = "acct-b",
            type = "users",
            href = "/v1/users/acct-b",
            attributes = User.Attributes(slug = "bob", username = "Bob"),
        )
        accountManager.addAccount(
            AccountUser(id = "acct-a", username = "Alice", token = "tokA|secretA", userJson = json.encodeToString(userA))
        )
        accountManager.addAccount(
            AccountUser(id = "acct-b", username = "Bob", token = "tokB|secretB", userJson = json.encodeToString(userB))
        )
        accountManager.switchAccount("acct-a")

        val appState = KurozoraAppState(
            initialAuthenticated = true,
            accountManager = accountManager,
            settingsManager = settingsManager,
        )
        appState.applyAuthenticatedUser(userA, "tokA|secretA")
        appState.navigate("/anime/21")
        val epochBeforeFirstSignOut = appState.currentEntry.id
        assertTrue(epochBeforeFirstSignOut.startsWith("entry:0:"))

        // Sign out Account A -> auto-switches seamlessly to Account B
        appState.signOut()
        assertTrue("Should remain authenticated on Account B", appState.isAuthenticated)
        assertEquals("acct-b", appState.currentUserId)
        assertEquals("Bob", appState.currentUserDisplayName)
        assertEquals("/", appState.currentRoute)
        assertEquals("tab:1:explore", appState.currentEntry.id)
        assertFalse("Old epoch entry ID must no longer be preserved", epochBeforeFirstSignOut in appState.preservedEntryIds)

        // Sign out last remaining Account B -> cleanly transitions to Guest
        appState.signOut()
        assertFalse("Should be Guest after signing out last account", appState.isAuthenticated)
        assertEquals("", appState.currentUserId)
        assertNull(appState.currentUser)
        assertEquals("Guest", appState.currentUserDisplayName)
        assertEquals("/", appState.currentRoute)
        assertEquals("tab:2:explore", appState.currentEntry.id)
        assertFalse("Previous account tab ID must no longer be preserved", "tab:1:explore" in appState.preservedEntryIds)
    }

    // -------------------------------------------------------------------------
    // 3. Phase Y-3 Layer 1: NavBackStackEntry & Preserved IDs in KurozoraAppState
    // -------------------------------------------------------------------------

    @Test
    fun phaseY3_navigationEntriesPreserveStackedDuplicatesInPlaceTabsAndSessionEpochs() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)
        val appState = KurozoraAppState(
            initialAuthenticated = false,
            accountManager = accountManager,
            settingsManager = settingsManager,
        )

        // Initial root entry uses deterministic tab:0:explore ID
        assertEquals("tab:0:explore", appState.currentEntry.id)
        assertEquals("/", appState.currentEntry.route)

        // Stacked duplicate routes (/anime/1 -> /anime/2 -> /anime/1) get distinct IDs
        appState.navigate("/anime/1")
        val firstAnime1 = appState.currentEntry
        appState.navigate("/anime/2")
        val anime2 = appState.currentEntry
        appState.navigate("/anime/1")
        val secondAnime1 = appState.currentEntry

        assertNotEquals("Stacked /anime/1 entries must have distinct IDs", firstAnime1.id, secondAnime1.id)
        assertTrue(firstAnime1.id in appState.preservedEntryIds)
        assertTrue(anime2.id in appState.preservedEntryIds)
        assertTrue(secondAnime1.id in appState.preservedEntryIds)

        // Popping top /anime/1 removes its ID from preservedEntryIds while keeping bottom /anime/1 intact
        assertTrue(appState.navigateBack())
        assertEquals(anime2.id, appState.currentEntry.id)
        assertFalse("Popped top /anime/1 ID should be eligible for pruning", secondAnime1.id in appState.preservedEntryIds)
        assertTrue("Bottom /anime/1 ID must stay preserved", firstAnime1.id in appState.preservedEntryIds)

        assertTrue(appState.navigateBack())
        assertEquals(firstAnime1.id, appState.currentEntry.id)
        assertEquals("/anime/1", appState.currentRoute)

        // In-place route transition (/charts/anime -> /charts/manga) keeps the exact same entry ID
        appState.navigate("/charts/anime")
        val chartsEntry = appState.currentEntry
        appState.navigate("/charts/manga")
        assertEquals("Charts tab switch must keep the same entry ID", chartsEntry.id, appState.currentEntry.id)
        assertEquals("/charts/manga", appState.currentEntry.route)

        // Top-level tab switching uses deterministic tab IDs and preserves all 5 tab IDs
        appState.navigateTopLevel("/library")
        assertEquals("tab:0:library", appState.currentEntry.id)
        appState.navigateTopLevel("/search")
        assertEquals("tab:0:search", appState.currentEntry.id)
        appState.navigateTopLevel("/feed")
        assertEquals("tab:0:feed", appState.currentEntry.id)
        appState.navigateTopLevel("/schedule")
        assertEquals("tab:0:schedule", appState.currentEntry.id)
        appState.navigateTopLevel("/")
        assertEquals("tab:0:explore", appState.currentEntry.id)

        val expectedEpoch0Tabs = setOf(
            "tab:0:explore", "tab:0:library", "tab:0:search", "tab:0:feed", "tab:0:schedule"
        )
        assertTrue(appState.preservedEntryIds.containsAll(expectedEpoch0Tabs))

        // Switching between authenticated accounts bumps sessionEpoch so old tab IDs are pruned
        val user1 = User(id = "u-1", type = "users", href = "/v1/users/u-1", attributes = User.Attributes(slug = "u1", username = "UserOne"))
        val user2 = User(id = "u-2", type = "users", href = "/v1/users/u-2", attributes = User.Attributes(slug = "u2", username = "UserTwo"))
        appState.applyAuthenticatedUser(user1, "tok1|a")
        // Initial Guest -> User1 does NOT wipe navigation (preserves cold-start restored route)
        assertEquals("tab:0:explore", appState.currentEntry.id)
        appState.navigate("/anime/99")

        // Switching User1 -> User2 DOES bump sessionEpoch and prune epoch 0 tab IDs
        appState.applyAuthenticatedUser(user2, "tok2|b")
        assertEquals("tab:1:explore", appState.currentEntry.id)
        expectedEpoch0Tabs.forEach { oldTabId ->
            assertFalse("Old epoch tab $oldTabId should not be preserved after user switch", oldTabId in appState.preservedEntryIds)
        }
    }

    // -------------------------------------------------------------------------
    // 4. Phase Y-3 Layer 2: Primary Detail ViewModels Re-Entry Guards
    // -------------------------------------------------------------------------

    @Test
    fun phaseY3_detailViewModelsStayInSuccessOnReEntryAndRefreshOnForceRefresh() = runBlocking {
        val seedState = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }.mockState!!
        val show1 = seedState.shows.first()
        val lit1 = seedState.literatures.first()
        val game1 = seedState.games.first()

        val showCalls = AtomicInteger(0)
        val litCalls = AtomicInteger(0)
        val gameCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("anime/${show1.id}") { req, _ ->
                if (req.path == "anime/${show1.id}") {
                    showCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(ShowResponse(listOf(show1), next = null)))
                } else {
                    MockRouteResponse(200, """{"data":[],"next":null}""")
                }
            }
            onRoute("manga/${lit1.id}") { req, _ ->
                if (req.path == "manga/${lit1.id}") {
                    litCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(LiteratureResponse(listOf(lit1), next = null)))
                } else {
                    MockRouteResponse(200, """{"data":[],"next":null}""")
                }
            }
            onRoute("games/${game1.id}") { req, _ ->
                if (req.path == "games/${game1.id}") {
                    gameCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(GameResponse(listOf(game1), next = null)))
                } else {
                    MockRouteResponse(200, """{"data":[],"next":null}""")
                }
            }
        }
        val fetcher = ItemBatchFetcher(kit)

        // ShowDetailViewModel
        val showVm = ShowDetailViewModel(kit, fetcher)
        showVm.fetchShowDetails(show1.id)
        awaitUntil { showVm.state.value is ShowDetailState.Success && showCalls.get() >= 1 }
        val showCallsAfterFirst = showCalls.get()
        val observedShowStates = mutableListOf<ShowDetailState>()
        val showCollector = launch { showVm.state.collect { observedShowStates.add(it) } }
        delay(20L)
        observedShowStates.clear()

        showVm.fetchShowDetails(show1.id)
        delay(80L)
        assertEquals("Repeat fetchShowDetails must not re-fetch", showCallsAfterFirst, showCalls.get())
        assertTrue("Repeat fetchShowDetails must never emit Loading", observedShowStates.none { it is ShowDetailState.Loading })

        showVm.fetchShowDetails(show1.id, forceRefresh = true)
        awaitUntil { showCalls.get() > showCallsAfterFirst && showVm.state.value is ShowDetailState.Success }
        showCollector.cancel()
        showVm.viewModelScope.cancel()

        // LiteratureDetailViewModel
        val litVm = LiteratureDetailViewModel(kit, fetcher)
        litVm.fetchLiteratureDetails(lit1.id)
        awaitUntil { litVm.state.value is LiteratureDetailState.Success && litCalls.get() >= 1 }
        val litCallsAfterFirst = litCalls.get()
        val observedLitStates = mutableListOf<LiteratureDetailState>()
        val litCollector = launch { litVm.state.collect { observedLitStates.add(it) } }
        delay(20L)
        observedLitStates.clear()

        litVm.fetchLiteratureDetails(lit1.id)
        delay(80L)
        assertEquals("Repeat fetchLiteratureDetails must not re-fetch", litCallsAfterFirst, litCalls.get())
        assertTrue("Repeat fetchLiteratureDetails must never emit Loading", observedLitStates.none { it is LiteratureDetailState.Loading })

        litVm.fetchLiteratureDetails(lit1.id, forceRefresh = true)
        awaitUntil { litCalls.get() > litCallsAfterFirst && litVm.state.value is LiteratureDetailState.Success }
        litCollector.cancel()
        litVm.viewModelScope.cancel()

        // GameDetailViewModel
        val gameVm = GameDetailViewModel(kit, fetcher)
        gameVm.fetchGameDetails(game1.id)
        awaitUntil { gameVm.state.value is GameDetailState.Success && gameCalls.get() >= 1 }
        val gameCallsAfterFirst = gameCalls.get()
        val observedGameStates = mutableListOf<GameDetailState>()
        val gameCollector = launch { gameVm.state.collect { observedGameStates.add(it) } }
        delay(20L)
        observedGameStates.clear()

        gameVm.fetchGameDetails(game1.id)
        delay(80L)
        assertEquals("Repeat fetchGameDetails must not re-fetch", gameCallsAfterFirst, gameCalls.get())
        assertTrue("Repeat fetchGameDetails must never emit Loading", observedGameStates.none { it is GameDetailState.Loading })

        gameVm.fetchGameDetails(game1.id, forceRefresh = true)
        awaitUntil { gameCalls.get() > gameCallsAfterFirst && gameVm.state.value is GameDetailState.Success }
        gameCollector.cancel()
        gameVm.viewModelScope.cancel()
    }

    // -------------------------------------------------------------------------
    // 5. Phase Y-3 Layer 2: Collection & Profile ViewModels Re-Entry Guards
    // -------------------------------------------------------------------------

    @Test
    fun phaseY3_collectionAndProfileViewModelsSkipReEntryWipeAndHonorForceRefresh() = runBlocking {
        val seedState = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }.mockState!!
        val show1 = seedState.shows[0]
        val show2 = seedState.shows[1]
        val meUser = seedState.currentUser()
        val sampleNotif = UserNotification(
            id = "n-y3-1",
            attributes = UserNotification.Attributes(
                type = UserNotificationType.NewFollower,
                isRead = false,
                description = "Test notification",
            ),
        )
        val sampleSession = Session(
            id = "sess-y3-1",
            type = "sessions",
            href = "/v1/me/sessions/sess-y3-1",
            attributes = Session.Attributes(ipAddress = "198.51.100.1"),
            relationships = Session.Relationships(),
        )
        val sampleAchievement = Achievement(
            id = "ach-y3-1",
            attributes = Achievement.Attributes(
                name = "First Watch",
                description = "Watched your first anime",
            ),
        )

        val libraryCalls = AtomicInteger(0)
        val favoriteCalls = AtomicInteger(0)
        val reminderCalls = AtomicInteger(0)
        val profileCalls = AtomicInteger(0)
        val notifCalls = AtomicInteger(0)
        val sessionCalls = AtomicInteger(0)
        val achievementCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/library") { req, _ ->
                if (req.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(shows = listOf(show2)), next = null)))
                } else {
                    libraryCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(shows = listOf(show1)), next = "/v1/me/library?page=2")))
                }
            }
            onRoute("me/favorites") { req, _ ->
                if (req.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(show2)), next = null)))
                } else {
                    favoriteCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(show1)), next = "/v1/me/favorites?page=2")))
                }
            }
            onRoute("me/reminders") { req, _ ->
                if (req.queryParameters["page"] == "2") {
                    MockRouteResponse(200, json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show2)), next = null)))
                } else {
                    reminderCalls.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show1)), next = "/v1/me/reminders?page=2")))
                }
            }
            onRoute("me") { req, _ ->
                when (req.path) {
                    "me", "me/profile" -> {
                        profileCalls.incrementAndGet()
                        MockRouteResponse(200, json.encodeToString(UserResponse(listOf(meUser), next = null)))
                    }
                    "me/notifications" -> {
                        notifCalls.incrementAndGet()
                        MockRouteResponse(200, json.encodeToString(UserNotificationResponse(listOf(sampleNotif), next = null)))
                    }
                    "me/access-tokens" -> {
                        MockRouteResponse(200, """{"data":[],"next":null}""")
                    }
                    "me/sessions" -> {
                        sessionCalls.incrementAndGet()
                        MockRouteResponse(
                            200,
                            json.encodeToString(
                                SessionIdentityResponse(
                                    listOf(SessionIdentity(sampleSession.id, "sessions", "/v1/me/sessions/${sampleSession.id}")),
                                    next = null,
                                )
                            )
                        )
                    }
                    "me/achievements" -> {
                        achievementCalls.incrementAndGet()
                        MockRouteResponse(200, json.encodeToString(AchievementResponse(listOf(sampleAchievement), next = null)))
                    }
                    else -> {
                        if (req.path.startsWith("me/sessions/")) {
                            MockRouteResponse(200, json.encodeToString(SessionResponse(listOf(sampleSession), next = null)))
                        } else {
                            MockRouteResponse(200, """{"data":[],"next":null}""")
                        }
                    }
                }
            }
        }
        val fetcher = ItemBatchFetcher(kit)

        // LibraryViewModel (verifies Page 2 is NOT truncated on re-entry!)
        val libraryVm = LibraryViewModel(kit, itemBatchFetcher = fetcher)
        libraryVm.loadLibrary(KKLibrary.Kind.SHOWS)
        awaitUntil { libraryVm.state.value.shows.size == 1 && !libraryVm.state.value.isLoading }
        libraryVm.loadMore()
        awaitUntil { libraryVm.state.value.shows.size == 2 && !libraryVm.state.value.isLoadingMore }
        val libCount1 = libraryCalls.get()

        libraryVm.loadLibrary(KKLibrary.Kind.SHOWS)
        delay(80L)
        assertEquals("LibraryViewModel must not wipe/reload on re-entry", libCount1, libraryCalls.get())
        assertEquals("LibraryViewModel must preserve Page 2 items on re-entry", 2, libraryVm.state.value.shows.size)

        libraryVm.loadLibrary(KKLibrary.Kind.SHOWS, forceRefresh = true)
        awaitUntil { libraryCalls.get() > libCount1 }
        libraryVm.viewModelScope.cancel()

        // FavoriteViewModel (verifies Page 2 is NOT truncated on re-entry!)
        val favVm = FavoriteViewModel(kit)
        favVm.loadFavorites(KKLibrary.Kind.SHOWS)
        awaitUntil { favVm.state.value.shows.size == 1 && !favVm.state.value.isLoading }
        favVm.loadMore()
        awaitUntil { favVm.state.value.shows.size == 2 && !favVm.state.value.isLoadingMore }
        val favCount1 = favoriteCalls.get()

        favVm.loadFavorites(KKLibrary.Kind.SHOWS)
        delay(80L)
        assertEquals("FavoriteViewModel must not wipe/reload on re-entry", favCount1, favoriteCalls.get())
        assertEquals("FavoriteViewModel must preserve Page 2 items on re-entry", 2, favVm.state.value.shows.size)

        favVm.loadFavorites(KKLibrary.Kind.SHOWS, forceRefresh = true)
        awaitUntil { favoriteCalls.get() > favCount1 }
        favVm.viewModelScope.cancel()

        // ReminderViewModel (verifies Page 2 is NOT truncated on re-entry!)
        val remVm = ReminderViewModel(kit)
        remVm.loadReminders()
        awaitUntil { remVm.state.value.shows.size == 1 && !remVm.state.value.isLoading }
        remVm.loadMore()
        awaitUntil { remVm.state.value.shows.size == 2 && !remVm.state.value.isLoadingMore }
        val remCount1 = reminderCalls.get()

        remVm.loadReminders()
        delay(80L)
        assertEquals("ReminderViewModel must not wipe/reload on re-entry", remCount1, reminderCalls.get())
        assertEquals("ReminderViewModel must preserve Page 2 items on re-entry", 2, remVm.state.value.shows.size)

        remVm.loadReminders(forceRefresh = true)
        awaitUntil { reminderCalls.get() > remCount1 }
        remVm.viewModelScope.cancel()

        // ProfileViewModel
        val profileVm = ProfileViewModel(kit, fetcher)
        profileVm.fetchUserDetails("me")
        awaitUntil { profileVm.state.value.user != null && !profileVm.state.value.isLoading }
        val profCount1 = profileCalls.get()
        profileVm.fetchUserDetails("me")
        delay(80L)
        assertEquals("ProfileViewModel must not reload on re-entry for 'me'", profCount1, profileCalls.get())
        assertNotNull(profileVm.state.value.user)
        profileVm.fetchUserDetails("me", forceRefresh = true)
        awaitUntil { profileCalls.get() > profCount1 }
        profileVm.viewModelScope.cancel()

        // NotificationViewModel
        val notifVm = NotificationViewModel(kit)
        notifVm.fetchNotifications()
        awaitUntil { notifVm.state.value.paged.items.isNotEmpty() && !notifVm.state.value.isLoading }
        val notifCount1 = notifCalls.get()
        notifVm.fetchNotifications()
        delay(80L)
        assertEquals("NotificationViewModel must not reload on re-entry", notifCount1, notifCalls.get())
        notifVm.fetchNotifications(forceRefresh = true)
        awaitUntil { notifCalls.get() > notifCount1 }
        notifVm.viewModelScope.cancel()

        // ActiveSessionsViewModel
        val sessVm = ActiveSessionsViewModel(kit)
        sessVm.fetchSessions()
        awaitUntil { sessVm.state.value.paged.items.isNotEmpty() && !sessVm.state.value.isLoading }
        val sessCount1 = sessionCalls.get()
        sessVm.fetchSessions()
        delay(80L)
        assertEquals("ActiveSessionsViewModel must not reload on re-entry", sessCount1, sessionCalls.get())
        sessVm.fetchSessions(forceRefresh = true)
        awaitUntil { sessionCalls.get() > sessCount1 }
        sessVm.viewModelScope.cancel()

        // ProfileAchievementsViewModel ("me" route resolved to numeric user.id)
        val achVm = ProfileAchievementsViewModel(kit)
        achVm.load("me")
        awaitUntil { achVm.state.value.achievements.isNotEmpty() && !achVm.state.value.achievementsPage.isLoading }
        val achCount1 = achievementCalls.get()
        achVm.load("me")
        delay(80L)
        assertEquals("ProfileAchievementsViewModel must match lastRequestedUserId 'me' on re-entry", achCount1, achievementCalls.get())
        achVm.load("me", forceRefresh = true)
        awaitUntil { achievementCalls.get() > achCount1 }
        achVm.viewModelScope.cancel()
    }

    // -------------------------------------------------------------------------
    // 6. Phase Y-3 Layer 1, 2 & 3 Static Source Audit
    // -------------------------------------------------------------------------

    @Test
    fun phaseY3_staticSourceAuditVerifiesRouterSaveableStateHolderChartsGuardAndStackedVmKeys() {
        val mainDir = findMainDir()

        // KurozoraRouter.kt checks
        val routerSrc = File(mainDir, "java/app/kurozora/ui/navigation/KurozoraRouter.kt").readText()
        val holderIdx = routerSrc.indexOf("rememberSaveableStateHolder()")
        val shellIdx = routerSrc.indexOf("KurozoraAdaptiveShell(")
        assertTrue("KurozoraRouter must call rememberSaveableStateHolder()", holderIdx > 0)
        assertTrue("rememberSaveableStateHolder() must be hoisted above KurozoraAdaptiveShell", holderIdx < shellIdx)
        assertTrue("KurozoraRouter must wrap routes in SaveableStateProvider(key = entry.id)", routerSrc.contains("SaveableStateProvider(key = entry.id)"))
        assertTrue("KurozoraRouter must prune dropped entries via removeState", routerSrc.contains("removeState("))
        assertTrue("KurozoraRouter must dispatch on entry.route", routerSrc.contains("entry.route"))

        // ChartsScreen.kt scrollToItem(0) guard check
        val chartsSrc = File(mainDir, "java/app/kurozora/ui/screens/charts/ChartsScreen.kt").readText()
        assertTrue("ChartsScreen must guard scrollToItem(0) with rememberSaveable", chartsSrc.contains("rememberSaveable"))
        val scrollIdx = chartsSrc.indexOf("listState.scrollToItem(0)")
        val guardWindow = chartsSrc.substring((scrollIdx - 240).coerceAtLeast(0), scrollIdx)
        assertTrue("ChartsScreen scrollToItem(0) must be inside a previous-tab change guard", guardWindow.contains("if ("))

        // Stacked route ViewModel keys
        val searchSrc = File(mainDir, "java/app/kurozora/ui/screens/search/SearchScreen.kt").readText()
        assertTrue(
            "SearchScreen must use parameterized key including initialQuery",
            searchSrc.contains("kurozoraViewModel(key = \"search:\$catalogType:\${initialQuery.trim()}\")"),
        )
        val airSeasonSrc = File(mainDir, "java/app/kurozora/ui/screens/airseason/AirSeasonScreen.kt").readText()
        assertTrue(
            "AirSeasonScreen must use parameterized key including mediaType, year, season",
            airSeasonSrc.contains("kurozoraViewModel(key = \"airseason:\$mediaType:\${initialYear ?: \"\"}:\${initialSeason.orEmpty()}\")"),
        )
        val trailersSrc = File(mainDir, "java/app/kurozora/ui/screens/trailers/TrailersScreen.kt").readText()
        assertTrue(
            "TrailersScreen must use parameterized kurozoraViewModel key",
            trailersSrc.contains("kurozoraViewModel(key = \"trailers:\${initialShowId.orEmpty()}:\${initialVideoUrl.orEmpty()}\")"),
        )
        val recapSrc = File(mainDir, "java/app/kurozora/ui/screens/recap/RecapItemScreen.kt").readText()
        assertTrue(
            "RecapItemScreen must use parameterized kurozoraViewModel key",
            recapSrc.contains("kurozoraViewModel(key = \"recap:\$isExploreArchive:\${initialYear ?: \"\"}:\${initialMonth ?: \"\"}\")"),
        )
    }
}
