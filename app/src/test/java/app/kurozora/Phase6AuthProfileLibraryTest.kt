package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.config.AppConfig
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.KeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.withLibraryStatus
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.favorite.FavoriteViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.profile.ProfileViewModel
import app.kurozora.ui.screens.reminder.ReminderViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.favorite.library.FavoriteLibrary
import kurozorakit.data.models.favorite.library.FavoriteLibraryResponse
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.library.Library
import kurozorakit.data.models.library.LibraryResponse
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.review.ReviewResponse
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserIdentity
import kurozorakit.data.models.user.UserIdentityResponse
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.achievement.Achievement
import kurozorakit.data.models.user.achievement.AchievementResponse
import kurozorakit.data.models.user.reminder.library.ReminderLibrary
import kurozorakit.data.models.user.reminder.library.ReminderLibraryResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class Phase6AuthProfileLibraryTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class InMemoryKeyValueStore : KeyValueStore {
        private val map = mutableMapOf<String, String>()
        override fun getStringOrNull(key: String): String? = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun clear() { map.clear() }
        override fun keys(): Set<String> = map.keys.toSet()
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    @Test
    fun authSignInPersistsSessionAcrossColdRestartAndHandles401VsTransientErrors() = runBlocking {
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(store)
        val accountManager = AccountManager(settings)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }

        val authVm = AuthViewModel(kit, accountManager)
        authVm.updateEmail("tester@kurozora.app")
        authVm.updatePassword("unit-test-secret")

        var callbackUser: User? = null
        var callbackToken: String? = null
        authVm.signIn { u, t ->
            callbackUser = u
            callbackToken = t
        }
        awaitUntil { callbackUser != null }

        assertNotNull(callbackUser)
        assertFalse(callbackToken.isNullOrBlank())
        assertTrue(accountManager.hasActiveSession())

        // Simulate cold restart: brand-new AccountManager & SettingsManager backed by the same KeyValueStore
        val restartedAccountManager = AccountManager(SettingsManager(store))
        assertTrue("Session must restore on cold start", restartedAccountManager.hasActiveSession())
        assertEquals(callbackUser!!.id, restartedAccountManager.activeAccount.value?.id)
        assertEquals(callbackToken, restartedAccountManager.activeAccount.value?.token)
        assertEquals(callbackUser!!.attributes.username, restartedAccountManager.currentUser.value?.attributes?.username)

        // Transient 500 error on /me MUST NOT wipe the persisted session
        val transientKit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                overrideStatus("me", 500)
            }
            .build()
        val liveConfig = AppConfig(apiKey = "test-key", useMockKit = false)
        val appStateTransient = KurozoraAppState(
            initialAuthenticated = restartedAccountManager.hasActiveSession(),
            kurozoraKit = transientKit,
            accountManager = restartedAccountManager,
            appConfig = liveConfig,
        )
        appStateTransient.syncAuthenticatedUserFromKit()
        assertTrue("Transient 500 must NOT wipe session", appStateTransient.isAuthenticated)
        assertTrue("AccountManager must still hold token on transient 500", restartedAccountManager.hasActiveSession())

        // Confirmed 401 Unauthorized MUST clear the persisted session
        val expiredKit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                overrideStatus("me", 401)
            }
            .build()
        val appStateExpired = KurozoraAppState(
            initialAuthenticated = restartedAccountManager.hasActiveSession(),
            kurozoraKit = expiredKit,
            accountManager = restartedAccountManager,
            appConfig = liveConfig,
        )
        appStateExpired.syncAuthenticatedUserFromKit()
        assertFalse("401 Unauthorized must clear authenticated state", appStateExpired.isAuthenticated)
        assertFalse("401 Unauthorized must clear AccountManager session", restartedAccountManager.hasActiveSession())
    }

    @Test
    fun guestAuthGuardsRedirectToSignInWithoutFiringNetworkMutations() {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val liveConfig = AppConfig(apiKey = "test-key", useMockKit = false)
        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore())),
            appConfig = liveConfig,
        )
        kit.mockState?.recordedRequests?.clear()

        appState.setLibraryStatus(KKLibrary.Kind.SHOWS, "1", KKLibrary.Status.PLANNING)
        assertEquals("/sign-in", appState.currentRoute)
        assertTrue(appState.localLibrary.isEmpty())
        assertTrue(kit.mockState!!.recordedRequests.isEmpty())

        appState.navigate("/")
        assertFalse(appState.toggleFavorite("1", KKLibrary.Kind.SHOWS))
        assertEquals("/sign-in", appState.currentRoute)
        assertTrue(appState.favoritedIds.isEmpty())

        appState.navigate("/")
        assertFalse(appState.toggleReminder("1", KKLibrary.Kind.SHOWS))
        assertEquals("/sign-in", appState.currentRoute)
        assertTrue(appState.remindedIds.isEmpty())
    }

    @Test
    fun profileViewModelLoadsAchievementsDistinctFollowersFollowingFavoritesReviewsAndRollsBackFollowBlock() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val shows = seedKit.mockState!!.shows
        val lits = seedKit.mockState!!.literatures
        val games = seedKit.mockState!!.games

        val targetUser = User(
            id = "2001",
            attributes = User.Attributes(
                slug = "kirito_test",
                username = "KiritoTest",
                biography = "Original bio",
                followerCount = 10,
                followingCount = 5,
            )
        )
        val followerUser = User(id = "3001", attributes = User.Attributes(slug = "follower_one", username = "FollowerOne"))
        val followingUser = User(id = "3002", attributes = User.Attributes(slug = "following_one", username = "FollowingOne"))
        val ach1 = Achievement(id = "ach-1", attributes = Achievement.Attributes(name = "First Watch", description = "Watched 1 anime"))
        val ach2 = Achievement(id = "ach-2", attributes = Achievement.Attributes(name = "Veteran", description = "Watched 100 anime"))
        val otherReview = Review(
            id = "rev-2001",
            attributes = Review.Attributes(score = 4.5, description = "Great show!")
        )

        val failFollow = AtomicBoolean(false)
        val failBlock = AtomicBoolean(false)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("users/2001/profile") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(targetUser), next = null)))
                }
                onRoute("users/2001/achievements") { req, _ ->
                    if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(AchievementResponse(listOf(ach2), next = null)))
                    } else {
                        MockRouteResponse(200, json.encodeToString(AchievementResponse(listOf(ach1), next = "/v1/users/2001/achievements?page=2")))
                    }
                }
                onRoute("users/2001/followers") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserIdentityResponse(listOf(UserIdentity("3001")), next = null)))
                }
                onRoute("users/2001/following") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserIdentityResponse(listOf(UserIdentity("3002")), next = null)))
                }
                onRoute("users/2001/reviews") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(listOf(otherReview), next = null)))
                }
                onRoute("users/2001/favorites") { req, _ ->
                    val kind = req.queryParameters["kind"]
                    val body = when (kind) {
                        KKLibrary.Kind.LITERATURES.value.toString() -> FavoriteLibraryResponse(FavoriteLibrary(literatures = listOf(lits.first())), next = null)
                        KKLibrary.Kind.GAMES.value.toString() -> FavoriteLibraryResponse(FavoriteLibrary(games = listOf(games.first())), next = null)
                        else -> FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(shows.first())), next = null)
                    }
                    MockRouteResponse(200, json.encodeToString(body))
                }
                onRoute("users/2001/follow") { _, _ ->
                    if (failFollow.get()) MockRouteResponse(500, """{"errors":[]}""")
                    else MockRouteResponse(200, """{"data":{"isFollowed":true}}""")
                }
                onRoute("users/2001/block") { _, _ ->
                    if (failBlock.get()) MockRouteResponse(500, """{"errors":[]}""")
                    else MockRouteResponse(200, """{"data":{"isBlocked":true}}""")
                }
                onRoute("users") { req, _ ->
                    if (req.queryParameters["ids"] != null || req.queryParameters["ids[]"] != null) {
                        MockRouteResponse(200, json.encodeToString(UserResponse(listOf(followerUser, followingUser), next = null)))
                    } else {
                        MockRouteResponse(200, json.encodeToString(UserResponse(listOf(targetUser), next = null)))
                    }
                }
            }
            .build()

        val testAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vm = ProfileViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            userActionHandler = UserActionHandler(kit, OfflineActionQueue(testAccountManager)),
            accountManager = null,
        )

        vm.fetchUserDetails("2001")
        awaitUntil {
            val s = vm.state.value
            s.user?.id == "2001" &&
                s.achievements.isNotEmpty() &&
                s.followers.isNotEmpty() &&
                s.following.isNotEmpty() &&
                s.reviews.isNotEmpty() &&
                s.favoriteShows.isNotEmpty() &&
                s.favoriteLiteratures.isNotEmpty() &&
                s.favoriteGames.isNotEmpty()
        }

        val loaded = vm.state.value
        assertEquals(listOf("3001"), loaded.followers.map { it.id })
        assertEquals(listOf("3002"), loaded.following.map { it.id })
        assertEquals(listOf(shows.first().id), loaded.favoriteShows.map { it.id })
        assertEquals(listOf(lits.first().id), loaded.favoriteLiteratures.map { it.id })
        assertEquals(listOf(games.first().id), loaded.favoriteGames.map { it.id })
        assertEquals(listOf("rev-2001"), loaded.reviews.map { it.id })

        // Paginate Achievements Page 2 without wiping Page 1
        assertTrue(loaded.achievementsPage.hasMore)
        vm.loadMoreAchievements()
        awaitUntil { vm.state.value.achievements.size == 2 }
        assertEquals(listOf("ach-1", "ach-2"), vm.state.value.achievements.map { it.id })

        // Follow rollback on error
        failFollow.set(true)
        vm.toggleFollow()
        awaitUntil { !vm.state.value.isFollowUpdating }
        assertFalse("Follow must roll back on HTTP 500", vm.state.value.isFollowing)
        assertEquals(10, vm.state.value.user?.attributes?.followerCount)
        assertNotNull(vm.state.value.actionError)

        // Follow success
        failFollow.set(false)
        vm.toggleFollow()
        awaitUntil { !vm.state.value.isFollowUpdating && vm.state.value.isFollowing }
        assertTrue(vm.state.value.isFollowing)
        assertEquals(11, vm.state.value.user?.attributes?.followerCount)

        // Block rollback on error
        failBlock.set(true)
        vm.toggleBlock()
        awaitUntil { !vm.state.value.isBlockUpdating }
        assertFalse("Block must roll back on HTTP 500", vm.state.value.isBlocked)

        // Block success
        failBlock.set(false)
        vm.toggleBlock()
        awaitUntil { !vm.state.value.isBlockUpdating && vm.state.value.isBlocked }
        assertTrue(vm.state.value.isBlocked)
    }

    @Test
    fun libraryViewModelPaginatesSortsFiresSingleMutationAndHandlesNullLibraryAttributes() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val show2 = seedKit.mockState!!.shows[1]
        val untrackedShow = show1.copy(attributes = show1.attributes.copy(library = null))

        // Verify library == null immutable addition does NOT return null!
        val tracked = untrackedShow.withLibraryStatus(KKLibrary.Status.PLANNING)
        assertNotNull("LibraryAttributes must be created when previously null", tracked.attributes.library)
        assertEquals(KKLibrary.Status.PLANNING, tracked.attributes.library?.status)

        val lastSortParam = AtomicReference<String?>(null)
        val mutationCount = AtomicInteger(0)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/library") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        mutationCount.incrementAndGet()
                        MockRouteResponse(200, """{"data":{"status":3}}""")
                    } else {
                        lastSortParam.set(req.queryParameters["sort"])
                        if (req.queryParameters["page"] == "2") {
                            MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(shows = listOf(show2)), next = null)))
                        } else {
                            MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(shows = listOf(show1)), next = "/v1/me/library?page=2")))
                        }
                    }
                }
            }
            .build()

        val testAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vm = LibraryViewModel(
            kurozoraKit = kit,
            userActionHandler = UserActionHandler(kit, OfflineActionQueue(testAccountManager)),
            accountManager = null,
            itemBatchFetcher = ItemBatchFetcher(kit),
        )

        vm.loadLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.INPROGRESS)
        awaitUntil { vm.state.value.shows.size == 1 && !vm.state.value.isLoading }
        assertTrue(vm.state.value.hasMore)

        // Page 2 appends without wiping Page 1
        vm.loadMore()
        awaitUntil { vm.state.value.shows.size == 2 && !vm.state.value.isLoadingMore }
        assertEquals(listOf(show1.id, show2.id), vm.state.value.shows.map { it.id })

        // Server Sort re-queries cleanly
        vm.selectSort(KKLibrary.SortType.ALPHABETICALLY, KKLibrary.Option.DESCENDING)
        awaitUntil { lastSortParam.get() == "title(desc)" && !vm.state.value.isLoading }
        assertEquals("title(desc)", lastSortParam.get())

        // Single-call mutation guard + immediate tab removal
        var syncedStatus: KKLibrary.Status? = null
        vm.updateStatus(show1.id, KKLibrary.Kind.SHOWS, KKLibrary.Status.COMPLETED) { syncedStatus = it }
        assertFalse("Changed item must be immediately removed from old status tab", vm.state.value.shows.any { it.id == show1.id })
        assertEquals(KKLibrary.Status.COMPLETED, syncedStatus)
        awaitUntil { mutationCount.get() == 1 }
        delay(100L)
        assertEquals("Library status change must fire EXACTLY ONE API call", 1, mutationCount.get())
    }

    @Test
    fun favoriteAndReminderViewModelsSupportAllThreeKindsPaginationAndRemoval() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val show2 = seedKit.mockState!!.shows[1]
        val lit1 = seedKit.mockState!!.literatures[0]
        val game1 = seedKit.mockState!!.games[0]

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/favorites") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        MockRouteResponse(200, """{"data":{"isFavorited":false}}""")
                    } else if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(show2)), next = null)))
                    } else {
                        val body = when (req.queryParameters["kind"]) {
                            KKLibrary.Kind.LITERATURES.value.toString() -> FavoriteLibraryResponse(FavoriteLibrary(literatures = listOf(lit1)), next = null)
                            KKLibrary.Kind.GAMES.value.toString() -> FavoriteLibraryResponse(FavoriteLibrary(games = listOf(game1)), next = null)
                            else -> FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(show1)), next = "/v1/me/favorites?page=2")
                        }
                        MockRouteResponse(200, json.encodeToString(body))
                    }
                }
                onRoute("me/reminders") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        MockRouteResponse(200, """{"data":{"isReminded":false}}""")
                    } else if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show2)), next = null)))
                    } else {
                        val body = when (req.queryParameters["library"]) {
                            KKLibrary.Kind.LITERATURES.value.toString() -> ReminderLibraryResponse(ReminderLibrary(literatures = listOf(lit1)), next = null)
                            KKLibrary.Kind.GAMES.value.toString() -> ReminderLibraryResponse(ReminderLibrary(games = listOf(game1)), next = null)
                            else -> ReminderLibraryResponse(ReminderLibrary(shows = listOf(show1)), next = "/v1/me/reminders?page=2")
                        }
                        MockRouteResponse(200, json.encodeToString(body))
                    }
                }
            }
            .build()

        val testAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val handler = UserActionHandler(kit, OfflineActionQueue(testAccountManager))

        // Favorites
        val favVm = FavoriteViewModel(kit, handler, null)
        favVm.loadFavorites(KKLibrary.Kind.SHOWS)
        awaitUntil { favVm.state.value.shows.size == 1 && !favVm.state.value.isLoading }
        favVm.loadMore()
        awaitUntil { favVm.state.value.shows.size == 2 && !favVm.state.value.isLoadingMore }
        favVm.removeFavorite(show1.id, KKLibrary.Kind.SHOWS)
        assertEquals(listOf(show2.id), favVm.state.value.shows.map { it.id })

        favVm.selectKind(KKLibrary.Kind.LITERATURES)
        awaitUntil { favVm.state.value.literatures.map { it.id } == listOf(lit1.id) }
        favVm.selectKind(KKLibrary.Kind.GAMES)
        awaitUntil { favVm.state.value.games.map { it.id } == listOf(game1.id) }

        // Reminders (Anime-only)
        val remVm = ReminderViewModel(kit, handler, null)
        remVm.loadReminders()
        awaitUntil { remVm.state.value.shows.size == 1 && !remVm.state.value.isLoading }
        remVm.loadMore()
        awaitUntil { remVm.state.value.shows.size == 2 && !remVm.state.value.isLoadingMore }
        remVm.removeReminder(show1.id)
        assertEquals(listOf(show2.id), remVm.state.value.shows.map { it.id })
    }

    @Test
    fun noBrokenProfileHandleSlugRoutesRemainInShellOrWelcome() {
        val srcRoot = File("src/main/java")
        val shellFile = File(srcRoot, "app/kurozora/ui/components/KurozoraShell.kt")
        val welcomeFile = File(srcRoot, "app/kurozora/ui/screens/welcome/WelcomeScreen.kt")
        assertTrue(shellFile.exists())
        assertTrue(welcomeFile.exists())

        val shellText = shellFile.readText()
        val welcomeText = welcomeFile.readText()
        assertFalse("KurozoraShell must not use /profile/\$handle", shellText.contains("/profile/\$handle"))
        assertFalse("KurozoraShell must not use /profile/\${appState.currentUserHandle}", shellText.contains("currentUserHandle"))
        assertFalse("WelcomeScreen must not navigate to /profile/\${handle", welcomeText.contains("/profile/\${handle"))
    }
}
