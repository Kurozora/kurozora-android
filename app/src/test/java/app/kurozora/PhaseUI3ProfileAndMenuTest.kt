package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.PersonalNavItems
import app.kurozora.ui.components.isRouteActive
import app.kurozora.ui.screens.profile.subscreens.ProfileAchievementsViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileFollowListViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileFollowMode
import app.kurozora.ui.screens.profile.subscreens.ProfileReviewsViewModel
import app.kurozora.ui.screens.profile.subscreens.ReviewEntityFilter
import app.kurozora.ui.screens.reminder.ReminderViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.game.GameIdentity
import kurozorakit.data.models.game.GameIdentityResponse
import kurozorakit.data.models.game.GameResponse
import kurozorakit.data.models.literature.LiteratureIdentity
import kurozorakit.data.models.literature.LiteratureIdentityResponse
import kurozorakit.data.models.literature.LiteratureResponse
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.review.ReviewResponse
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.studio.StudioIdentity
import kurozorakit.data.models.studio.StudioIdentityResponse
import kurozorakit.data.models.studio.StudioResponse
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

class PhaseUI3ProfileAndMenuTest {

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

    @Test
    fun profileReviewsViewModel_paginatesBatchHydratesZeroNPlusOneAndFiltersByEntity() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val show2 = seedKit.mockState!!.shows[1]
        val show3 = seedKit.mockState!!.shows[2]
        val lit1 = seedKit.mockState!!.literatures[0]
        val game1 = seedKit.mockState!!.games[0]
        val studio1 = seedKit.mockState!!.studios[0]

        val targetUser = User(
            id = "5001",
            attributes = User.Attributes(slug = "reviewer", username = "ReviewerOne", ratingsCount = 6)
        )

        val revShow1 = Review(
            id = "rev-show-1",
            attributes = Review.Attributes(score = 5.0, description = "Show 1 masterpiece"),
            relationships = Review.Relationships(shows = ShowIdentityResponse(listOf(ShowIdentity(show1.id))))
        )
        val revShow2 = Review(
            id = "rev-show-2",
            attributes = Review.Attributes(score = 4.0, description = "Show 2 solid"),
            relationships = Review.Relationships(shows = ShowIdentityResponse(listOf(ShowIdentity(show2.id))))
        )
        val revLit1 = Review(
            id = "rev-lit-1",
            attributes = Review.Attributes(score = 4.5, description = "Manga 1 great"),
            relationships = Review.Relationships(literatures = LiteratureIdentityResponse(listOf(LiteratureIdentity(lit1.id))))
        )
        val revGame1 = Review(
            id = "rev-game-1",
            attributes = Review.Attributes(score = 3.5, description = "Game 1 fun"),
            relationships = Review.Relationships(games = GameIdentityResponse(listOf(GameIdentity(game1.id))))
        )
        val revStudio1 = Review(
            id = "rev-studio-1",
            attributes = Review.Attributes(score = 5.0, description = "Studio 1 legendary"),
            relationships = Review.Relationships(studios = StudioIdentityResponse(listOf(StudioIdentity(studio1.id))))
        )
        val revShow3Page2 = Review(
            id = "rev-show-3",
            attributes = Review.Attributes(score = 4.5, description = "Show 3 page 2"),
            relationships = Review.Relationships(shows = ShowIdentityResponse(listOf(ShowIdentity(show3.id))))
        )

        val showBatchHits = AtomicInteger(0)
        val litBatchHits = AtomicInteger(0)
        val gameBatchHits = AtomicInteger(0)
        val studioBatchHits = AtomicInteger(0)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("users/5001/profile") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(targetUser), next = null)))
                }
                onRoute("users/5001/reviews") { req, _ ->
                    if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(ReviewResponse(listOf(revShow3Page2), next = null)))
                    } else {
                        MockRouteResponse(
                            200,
                            json.encodeToString(
                                ReviewResponse(
                                    data = listOf(revShow1, revShow2, revLit1, revGame1, revStudio1),
                                    next = "/v1/users/5001/reviews?page=2"
                                )
                            )
                        )
                    }
                }
                onRoute("anime") { req, _ ->
                    showBatchHits.incrementAndGet()
                    val requestedIds = req.queryParameters["ids"]?.split(",")?.toSet().orEmpty()
                    val matching = listOf(show1, show2, show3).filter { it.id in requestedIds }
                    MockRouteResponse(200, json.encodeToString(ShowResponse(matching, next = null)))
                }
                onRoute("manga") { _, _ ->
                    litBatchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(LiteratureResponse(listOf(lit1), next = null)))
                }
                onRoute("games") { _, _ ->
                    gameBatchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(GameResponse(listOf(game1), next = null)))
                }
                onRoute("studios") { _, _ ->
                    studioBatchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(StudioResponse(listOf(studio1), next = null)))
                }
            }
            .build()

        val vm = ProfileReviewsViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            accountManager = null,
        )

        vm.loadReviews("5001")
        awaitUntil {
            val s = vm.state.value
            s.reviews.size == 5 &&
                !s.isHydratingEntities &&
                s.shows.containsKey(show1.id) &&
                s.shows.containsKey(show2.id) &&
                s.literatures.containsKey(lit1.id) &&
                s.games.containsKey(game1.id) &&
                s.studios.containsKey(studio1.id)
        }

        // Batch hydration invariant: 2 Show reviews MUST trigger ONLY 1 batch fetch (ZERO N+1!)
        assertEquals("2 Show reviews on Page 1 must batch into 1 shows request", 1, showBatchHits.get())
        assertEquals(1, litBatchHits.get())
        assertEquals(1, gameBatchHits.get())
        assertEquals(1, studioBatchHits.get())
        assertEquals("ReviewerOne", vm.state.value.ownerDisplayName)
        assertEquals(6, vm.state.value.resolvedTotalCount)

        // Entity-type filter chips
        vm.selectFilter(ReviewEntityFilter.SHOW)
        assertEquals(listOf("rev-show-1", "rev-show-2"), vm.state.value.filteredReviews.map { it.id })
        vm.selectFilter(ReviewEntityFilter.LITERATURE)
        assertEquals(listOf("rev-lit-1"), vm.state.value.filteredReviews.map { it.id })
        vm.selectFilter(ReviewEntityFilter.GAME)
        assertEquals(listOf("rev-game-1"), vm.state.value.filteredReviews.map { it.id })
        vm.selectFilter(ReviewEntityFilter.STUDIO)
        assertEquals(listOf("rev-studio-1"), vm.state.value.filteredReviews.map { it.id })
        vm.selectFilter(ReviewEntityFilter.ALL)
        assertEquals(5, vm.state.value.filteredReviews.size)

        // Page 2 appends without wiping Page 1 and hydrates newly discovered Show
        assertTrue(vm.state.value.reviewsPage.hasMore)
        vm.loadMore()
        awaitUntil {
            val s = vm.state.value
            s.reviews.size == 6 && s.shows.containsKey(show3.id) && !s.reviewsPage.isLoadingMore
        }
        assertEquals(6, vm.state.value.reviews.size)
        assertFalse(vm.state.value.reviewsPage.hasMore)
        assertEquals(2, showBatchHits.get())
    }

    @Test
    fun profileReviewsViewModel_voteOptimisticUpdateRollbackAndDeleteWorkCleanly() = runBlocking {
        val review1 = Review(
            id = "rev-vote-1",
            attributes = Review.Attributes(score = 4.5, description = "Great arc!", helpfulCount = 2, unhelpfulCount = 0)
        )
        val failVote = AtomicBoolean(true)
        val failDelete = AtomicBoolean(true)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/reviews") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(ReviewResponse(listOf(review1), next = null)))
                }
                onRoute("reviews/rev-vote-1/vote") { _, _ ->
                    if (failVote.get()) MockRouteResponse(500, """{"errors":[]}""")
                    else MockRouteResponse(200, """{"data":{"helpfulCount":3,"unhelpfulCount":0,"isHelpful":true}}""")
                }
                onRoute("reviews/rev-vote-1/delete") { _, _ ->
                    if (failDelete.get()) MockRouteResponse(500, """{"errors":[]}""")
                    else MockRouteResponse(200, """{}""")
                }
                onRoute("me") { _, _ ->
                    val me = User(id = "7001", attributes = User.Attributes(slug = "me_user", username = "MeUser", ratingsCount = 1))
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(me), next = null)))
                }
            }
            .build()

        val vm = ProfileReviewsViewModel(kit, ItemBatchFetcher(kit), accountManager = null)
        vm.loadReviews("me")
        awaitUntil { vm.state.value.reviews.size == 1 && !vm.state.value.reviewsPage.isLoading }

        val revBefore = vm.state.value.revision

        // Vote fails -> must roll back immutably and increment revision
        val voteErr = vm.voteReview("rev-vote-1", true)
        assertNotNull(voteErr)
        assertEquals(2, vm.state.value.reviews.first().attributes.helpfulCount)
        assertNull(vm.state.value.reviews.first().attributes.isHelpful)
        assertTrue(vm.state.value.revision > revBefore)

        // Vote succeeds -> helpfulCount incremented to 3
        failVote.set(false)
        val voteOk = vm.voteReview("rev-vote-1", true)
        assertNull(voteOk)
        assertEquals(3, vm.state.value.reviews.first().attributes.helpfulCount)
        assertEquals(true, vm.state.value.reviews.first().attributes.isHelpful)

        // Delete fails -> must restore review and totalReviewsCount
        val delErr = vm.deleteReview("rev-vote-1")
        assertNotNull(delErr)
        assertEquals(1, vm.state.value.reviews.size)
        assertEquals(1, vm.state.value.totalReviewsCount)

        // Delete succeeds -> review removed and totalReviewsCount decremented
        failDelete.set(false)
        val delOk = vm.deleteReview("rev-vote-1")
        assertNull(delOk)
        assertTrue(vm.state.value.reviews.isEmpty())
        assertEquals(0, vm.state.value.totalReviewsCount)
    }

    @Test
    fun reminderViewModel_animeOnlyLoadPaginateAndUnremindRollback() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val show2 = seedKit.mockState!!.shows[1]
        val failUnremind = AtomicBoolean(true)
        val observedLibraries = mutableListOf<String>()

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/reminders") { req, _ ->
                    req.queryParameters["library"]?.let { observedLibraries.add(it) }
                    if (req.method.equals("POST", ignoreCase = true)) {
                        if (failUnremind.get()) MockRouteResponse(500, """{"errors":[]}""")
                        else MockRouteResponse(200, """{"data":{"isReminded":false}}""")
                    } else if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show2)), next = null)))
                    } else {
                        MockRouteResponse(
                            200,
                            json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show1)), next = "/v1/me/reminders?page=2"))
                        )
                    }
                }
            }
            .build()

        val testAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val vm = ReminderViewModel(kit, UserActionHandler(kit, OfflineActionQueue(testAccountManager)), null)

        vm.loadReminders()
        awaitUntil { vm.state.value.shows.size == 1 && !vm.state.value.isLoading }
        assertTrue(vm.state.value.hasMore)

        vm.loadMore()
        awaitUntil { vm.state.value.shows.size == 2 && !vm.state.value.isLoadingMore }
        assertEquals(listOf(show1.id, show2.id), vm.state.value.shows.map { it.id })
        // Only Anime (SHOWS = 0) should ever be queried
        assertTrue(observedLibraries.all { it == KKLibrary.Kind.SHOWS.value.toString() })

        // Unremind rollback on error
        val syncHistory = mutableListOf<Boolean>()
        vm.removeReminder(show1.id) { syncHistory.add(it) }
        awaitUntil { vm.state.value.actionError != null }
        assertEquals(listOf(show1.id, show2.id), vm.state.value.shows.map { it.id })
        assertEquals(listOf(false, true), syncHistory)

        // Unremind success
        failUnremind.set(false)
        vm.removeReminder(show1.id)
        awaitUntil { vm.state.value.shows.map { it.id } == listOf(show2.id) }
        delay(50L)
        assertEquals(listOf(show2.id), vm.state.value.shows.map { it.id })
    }

    @Test
    fun profileSubScreenViewModels_achievementsAndFollowListsPaginateWithBatchHydration() = runBlocking {
        val targetUser = User(
            id = "8001",
            attributes = User.Attributes(slug = "target", username = "TargetUser", followerCount = 2, followingCount = 1, achievementsCount = 2)
        )
        val u1 = User(id = "9001", attributes = User.Attributes(slug = "u1", username = "UserOne"))
        val u2 = User(id = "9002", attributes = User.Attributes(slug = "u2", username = "UserTwo"))
        val ach1 = Achievement(id = "a1", attributes = Achievement.Attributes(name = "Starter", description = "First step"))
        val ach2 = Achievement(id = "a2", attributes = Achievement.Attributes(name = "Master", description = "100 steps"))

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("users/8001/profile") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(targetUser), next = null)))
                }
                onRoute("users/8001/achievements") { req, _ ->
                    if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(AchievementResponse(listOf(ach2), next = null)))
                    } else {
                        MockRouteResponse(200, json.encodeToString(AchievementResponse(listOf(ach1), next = "/v1/users/8001/achievements?page=2")))
                    }
                }
                onRoute("users/8001/followers") { req, _ ->
                    if (req.queryParameters["page"] == "2") {
                        MockRouteResponse(200, json.encodeToString(UserIdentityResponse(listOf(UserIdentity("9002")), next = null)))
                    } else {
                        MockRouteResponse(200, json.encodeToString(UserIdentityResponse(listOf(UserIdentity("9001")), next = "/v1/users/8001/followers?page=2")))
                    }
                }
                onRoute("users/8001/following") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserIdentityResponse(listOf(UserIdentity("9002")), next = null)))
                }
                onRoute("users") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(u1, u2), next = null)))
                }
            }
            .build()

        // Achievements sub-screen VM
        val achVm = ProfileAchievementsViewModel(kit, accountManager = null)
        achVm.load("8001")
        awaitUntil { achVm.state.value.achievements.size == 1 && !achVm.state.value.achievementsPage.isLoading }
        assertEquals(2, achVm.state.value.resolvedTotalCount)
        achVm.loadMore()
        awaitUntil { achVm.state.value.achievements.size == 2 && !achVm.state.value.achievementsPage.isLoadingMore }
        assertEquals(listOf("a1", "a2"), achVm.state.value.achievements.map { it.id })
        achVm.toggleSelectedAchievement(ach1)
        assertEquals("a1", achVm.state.value.selectedAchievement?.id)
        achVm.toggleSelectedAchievement(ach1)
        assertNull(achVm.state.value.selectedAchievement)

        // Followers sub-screen VM
        val followersVm = ProfileFollowListViewModel(kit, ItemBatchFetcher(kit), accountManager = null)
        followersVm.load("8001", ProfileFollowMode.FOLLOWERS)
        awaitUntil { followersVm.state.value.users.size == 1 && !followersVm.state.value.usersPage.isLoading }
        followersVm.loadMore()
        awaitUntil { followersVm.state.value.users.size == 2 && !followersVm.state.value.usersPage.isLoadingMore }
        assertEquals(listOf("9001", "9002"), followersVm.state.value.users.map { it.id })

        // Following sub-screen VM
        val followingVm = ProfileFollowListViewModel(kit, ItemBatchFetcher(kit), accountManager = null)
        followingVm.load("8001", ProfileFollowMode.FOLLOWING)
        awaitUntil { followingVm.state.value.users.size == 1 && !followingVm.state.value.usersPage.isLoading }
        assertEquals(listOf("9002"), followingVm.state.value.users.map { it.id })
    }

    @Test
    fun kurozoraShell_menuConsolidationAndTablessProfileInvariantsHold() {
        // Consolidated personal nav items: Library, Up Next, Favorites, Reminders, Re:CAP
        assertEquals(
            listOf("Library" to "/library", "Up Next" to "/up-next", "Favorites" to "/favorites", "Reminders" to "/reminders", "Re:CAP" to "/recap"),
            PersonalNavItems.map { it.label to it.route }
        )

        // Active route matching for Library
        assertTrue(isRouteActive("/library", "/library", "42"))
        assertTrue(isRouteActive("/animelist", "/library", "42"))
        assertTrue(isRouteActive("/mangalist", "/library", "42"))
        assertTrue(isRouteActive("/gamelist", "/library", "42"))
        assertTrue(isRouteActive("/profile/42/anime", "/library", "42"))
        assertTrue(isRouteActive("/profile/42/manga", "/library", "42"))
        assertTrue(isRouteActive("/profile/42/games", "/library", "42"))
        assertFalse(isRouteActive("/profile/999/anime", "/library", "42"))

        // Active route matching for Favorites
        assertTrue(isRouteActive("/favorites", "/favorites", "42"))
        assertTrue(isRouteActive("/favorites/manga", "/favorites", "42"))
        assertTrue(isRouteActive("/profile/42/anime/favorites", "/favorites", "42"))
        assertTrue(isRouteActive("/profile/42/games/favorites", "/favorites", "42"))
        assertFalse(isRouteActive("/profile/999/anime/favorites", "/favorites", "42"))

        // Active route matching for Reminders
        assertTrue(isRouteActive("/reminders", "/reminders", "42"))
        assertTrue(isRouteActive("/profile/42/anime/reminders", "/reminders", "42"))
        assertFalse(isRouteActive("/profile/999/anime/reminders", "/reminders", "42"))

        // Static structural checks ensuring removed accordions & profile tab bar stay gone
        val candidateRoots = listOf(File("src/main/java"), File("app/src/main/java"))
        val srcRoot = candidateRoots.first { it.exists() }
        val shellText = File(srcRoot, "app/kurozora/ui/components/KurozoraShell.kt").readText()
        val profileText = File(srcRoot, "app/kurozora/ui/screens/profile/ProfileScreen.kt").readText()
        val reminderText = File(srcRoot, "app/kurozora/ui/screens/reminder/ReminderScreen.kt").readText()

        assertFalse("KurozoraShell must not contain legacy SidebarCollapsibleGroup", shellText.contains("SidebarCollapsibleGroup"))
        assertFalse("ProfileScreen must not contain top ProfileHeaderAndTabs", profileText.contains("ProfileHeaderAndTabs"))
        assertFalse("ProfileScreen must not render inline Recent Reviews section", profileText.contains("Recent Reviews"))
        assertFalse("ReminderScreen must not render Manga/Games reminder tabs", reminderText.contains("KKLibrary.Kind.LITERATURES"))
        assertFalse("ReminderScreen must not render Games reminder tabs", reminderText.contains("KKLibrary.Kind.GAMES"))
    }
}
