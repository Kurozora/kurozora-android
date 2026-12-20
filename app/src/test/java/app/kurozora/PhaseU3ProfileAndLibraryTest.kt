package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.withLibraryStatus
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.ProfileViewModel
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
import kurozorakit.data.models.game.GameResponse
import kurozorakit.data.models.library.Library
import kurozorakit.data.models.library.LibraryResponse
import kurozorakit.data.models.literature.LiteratureResponse
import kurozorakit.data.models.show.ShowResponse
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class PhaseU3ProfileAndLibraryTest {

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
    fun syncLocalLibraryStatusRecordsExplicitNoneTombstonePreventingStaleFallback() {
        val state = KurozoraAppState()

        // Track item then remove via syncLocalLibraryStatus
        state.syncLocalLibraryStatus(KKLibrary.Kind.SHOWS, "42", KKLibrary.Status.INPROGRESS)
        assertEquals(
            KKLibrary.Status.INPROGRESS,
            state.getLibraryStatus(KKLibrary.Kind.SHOWS, "42", fallback = KKLibrary.Status.INPROGRESS),
        )

        state.syncLocalLibraryStatus(KKLibrary.Kind.SHOWS, "42", KKLibrary.Status.NONE)
        assertEquals(
            "NONE tombstone must be explicitly stored in localLibrary",
            KKLibrary.Status.NONE,
            state.localLibrary["${KKLibrary.Kind.SHOWS.value}:42"],
        )
        assertEquals(
            "getLibraryStatus must return NONE after removal even when stale API payload says INPROGRESS",
            KKLibrary.Status.NONE,
            state.getLibraryStatus(KKLibrary.Kind.SHOWS, "42", fallback = KKLibrary.Status.INPROGRESS),
        )

        // seedLibraryStatus must not overwrite an explicit NONE tombstone
        state.seedLibraryStatus(KKLibrary.Kind.SHOWS, "42", KKLibrary.Status.COMPLETED)
        assertEquals(
            KKLibrary.Status.NONE,
            state.getLibraryStatus(KKLibrary.Kind.SHOWS, "42", fallback = KKLibrary.Status.COMPLETED),
        )

        // Direct setLibraryStatus(..., NONE) also records explicit tombstone
        state.setLibraryStatus(KKLibrary.Kind.GAMES, "99", KKLibrary.Status.PLANNING)
        state.setLibraryStatus(KKLibrary.Kind.GAMES, "99", KKLibrary.Status.NONE)
        assertEquals(
            KKLibrary.Status.NONE,
            state.getLibraryStatus(KKLibrary.Kind.GAMES, "99", fallback = KKLibrary.Status.COMPLETED),
        )
    }

    @Test
    fun profileViewModelHydratesViewerLibraryStatusesSeparatelyFromOwnerOnOtherUserProfile() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val baseShow1 = seedKit.mockState!!.shows[0]
        val baseShow2 = seedKit.mockState!!.shows[1]
        val baseShow3 = seedKit.mockState!!.shows[2]
        val baseLit1 = seedKit.mockState!!.literatures[0]
        val baseGame1 = seedKit.mockState!!.games[0]

        // Profile owner's statuses (returned by /users/2001/library & /favorites)
        val ownerShow1 = baseShow1.withLibraryStatus(KKLibrary.Status.INPROGRESS)
        val ownerShow2 = baseShow2.withLibraryStatus(KKLibrary.Status.INPROGRESS)
        val ownerFavShow3 = baseShow3.withLibraryStatus(KKLibrary.Status.COMPLETED)
        val ownerLit1 = baseLit1.withLibraryStatus(KKLibrary.Status.INPROGRESS)
        val ownerGame1 = baseGame1.withLibraryStatus(KKLibrary.Status.PLANNING)

        // Authenticated viewer's statuses (returned by batch /anime, /manga, /games)
        val viewerShow1 = baseShow1.withLibraryStatus(KKLibrary.Status.COMPLETED)
        val viewerShow2Untracked = baseShow2.copy(attributes = baseShow2.attributes.copy(library = null))
        val viewerShow3 = baseShow3.withLibraryStatus(KKLibrary.Status.PLANNING)
        val viewerLit1 = baseLit1.withLibraryStatus(KKLibrary.Status.ONHOLD)
        val viewerGame1 = baseGame1.withLibraryStatus(KKLibrary.Status.DROPPED)

        val otherUser = User(
            id = "2001",
            attributes = User.Attributes(slug = "other_user", username = "OtherUser"),
        )

        val animeBatchHits = AtomicInteger(0)
        val mangaBatchHits = AtomicInteger(0)
        val gameBatchHits = AtomicInteger(0)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("users/2001/profile") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(otherUser), next = null)))
                }
                onRoute("users/2001/library") { req, _ ->
                    val kind = req.queryParameters["kind"] ?: req.queryParameters["library"]
                    val page = req.queryParameters["page"]
                    val body = when (kind) {
                        KKLibrary.Kind.LITERATURES.value.toString() ->
                            LibraryResponse(Library(literatures = listOf(ownerLit1)), next = null)
                        KKLibrary.Kind.GAMES.value.toString() ->
                            LibraryResponse(Library(games = listOf(ownerGame1)), next = null)
                        else -> if (page == "2") {
                            LibraryResponse(Library(shows = listOf(ownerShow2)), next = null)
                        } else {
                            LibraryResponse(Library(shows = listOf(ownerShow1)), next = "/v1/users/2001/library?kind=0&page=2")
                        }
                    }
                    MockRouteResponse(200, json.encodeToString(body))
                }
                onRoute("users/2001/favorites") { req, _ ->
                    val kind = req.queryParameters["kind"]
                    val body = when (kind) {
                        KKLibrary.Kind.SHOWS.value.toString() ->
                            FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(ownerFavShow3)), next = null)
                        else -> FavoriteLibraryResponse(FavoriteLibrary(), next = null)
                    }
                    MockRouteResponse(200, json.encodeToString(body))
                }
                onRoute("anime") { req, _ ->
                    animeBatchHits.incrementAndGet()
                    val ids = req.queryParameters["ids"]?.split(",")?.toSet().orEmpty()
                    val matched = listOf(viewerShow1, viewerShow2Untracked, viewerShow3).filter { it.id in ids }
                    MockRouteResponse(200, json.encodeToString(ShowResponse(matched, next = null)))
                }
                onRoute("manga") { req, _ ->
                    mangaBatchHits.incrementAndGet()
                    val ids = req.queryParameters["ids"]?.split(",")?.toSet().orEmpty()
                    val matched = listOf(viewerLit1).filter { it.id in ids }
                    MockRouteResponse(200, json.encodeToString(LiteratureResponse(matched, next = null)))
                }
                onRoute("games") { req, _ ->
                    gameBatchHits.incrementAndGet()
                    val ids = req.queryParameters["ids"]?.split(",")?.toSet().orEmpty()
                    val matched = listOf(viewerGame1).filter { it.id in ids }
                    MockRouteResponse(200, json.encodeToString(GameResponse(matched, next = null)))
                }
            }
            .build()

        val vm = ProfileViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            accountManager = null,
        )

        vm.fetchUserDetails("2001")
        val show1Key = "${KKLibrary.Kind.SHOWS.value}:${baseShow1.id}"
        val show2Key = "${KKLibrary.Kind.SHOWS.value}:${baseShow2.id}"
        val show3Key = "${KKLibrary.Kind.SHOWS.value}:${baseShow3.id}"
        val lit1Key = "${KKLibrary.Kind.LITERATURES.value}:${baseLit1.id}"
        val game1Key = "${KKLibrary.Kind.GAMES.value}:${baseGame1.id}"

        awaitUntil {
            val map = vm.state.value.viewerLibraryStatuses
            map.containsKey(show1Key) &&
                map.containsKey(show3Key) &&
                map.containsKey(lit1Key) &&
                map.containsKey(game1Key)
        }

        val stateAfterInitial = vm.state.value
        assertFalse(stateAfterInitial.isSelf)
        // Profile owner payload retains owner status
        assertEquals(KKLibrary.Status.INPROGRESS, stateAfterInitial.showsLibrary.first().attributes.library?.status)
        // Viewer hydration map holds viewer-scoped statuses
        assertEquals(KKLibrary.Status.COMPLETED, stateAfterInitial.viewerLibraryStatuses[show1Key])
        assertEquals(KKLibrary.Status.PLANNING, stateAfterInitial.viewerLibraryStatuses[show3Key])
        assertEquals(KKLibrary.Status.ONHOLD, stateAfterInitial.viewerLibraryStatuses[lit1Key])
        assertEquals(KKLibrary.Status.DROPPED, stateAfterInitial.viewerLibraryStatuses[game1Key])
        assertEquals(1, animeBatchHits.get())
        assertEquals(1, mangaBatchHits.get())
        assertEquals(1, gameBatchHits.get())

        // Page 2 loadMoreLibrary hydrates newly loaded show2 as NONE (viewer does not track it)
        vm.loadMoreLibrary(KKLibrary.Kind.SHOWS)
        awaitUntil { vm.state.value.viewerLibraryStatuses.containsKey(show2Key) }
        assertEquals(KKLibrary.Status.NONE, vm.state.value.viewerLibraryStatuses[show2Key])
        assertEquals(2, animeBatchHits.get())

        // Immediate viewer mutation updates viewerLibraryStatuses cleanly
        vm.recordViewerLibraryStatus(KKLibrary.Kind.SHOWS, baseShow2.id, KKLibrary.Status.INPROGRESS)
        assertEquals(KKLibrary.Status.INPROGRESS, vm.state.value.viewerLibraryStatuses[show2Key])
        vm.recordViewerLibraryStatus(KKLibrary.Kind.SHOWS, baseShow1.id, KKLibrary.Status.NONE)
        assertEquals(KKLibrary.Status.NONE, vm.state.value.viewerLibraryStatuses[show1Key])
    }

    @Test
    fun profileViewModelOnOwnProfileSkipsViewerLibraryHydrationBatchCalls() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0].withLibraryStatus(KKLibrary.Status.INPROGRESS)
        val selfUser = User(
            id = "1001",
            attributes = User.Attributes(slug = "self_user", username = "SelfUser"),
        )

        val batchHits = AtomicInteger(0)

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/library") { req, _ ->
                    val kind = req.queryParameters["kind"] ?: req.queryParameters["library"]
                    val body = if (kind == KKLibrary.Kind.SHOWS.value.toString()) {
                        LibraryResponse(Library(shows = listOf(show1)), next = null)
                    } else {
                        LibraryResponse(Library(), next = null)
                    }
                    MockRouteResponse(200, json.encodeToString(body))
                }
                onRoute("me/favorites") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(), next = null)))
                }
                onRoute("me") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(UserResponse(listOf(selfUser), next = null)))
                }
                onRoute("anime") { _, _ ->
                    batchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(ShowResponse(listOf(show1), next = null)))
                }
                onRoute("manga") { _, _ ->
                    batchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(LiteratureResponse(emptyList(), next = null)))
                }
                onRoute("games") { _, _ ->
                    batchHits.incrementAndGet()
                    MockRouteResponse(200, json.encodeToString(GameResponse(emptyList(), next = null)))
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        accountManager.updateCurrentUser(user = selfUser, token = "mock-token")

        val vm = ProfileViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            accountManager = accountManager,
        )

        vm.fetchUserDetails("me")
        awaitUntil {
            vm.state.value.isSelf &&
                vm.state.value.user?.id == "1001" &&
                vm.state.value.showsLibrary.isNotEmpty()
        }
        delay(80L)

        assertTrue(vm.state.value.isSelf)
        assertEquals("Own profile must NOT trigger redundant viewer batch hydration", 0, batchHits.get())
        assertTrue(vm.state.value.viewerLibraryStatuses.isEmpty())
    }

    @Test
    fun libraryKindTabsMatchScheduleTabStyleAndKeepKindSelection() {
        val candidateRoots = listOf(File("src/main/java"), File("app/src/main/java"))
        val srcRoot = candidateRoots.first { it.exists() }
        val libraryScreenText = File(srcRoot, "app/kurozora/ui/screens/library/LibraryScreen.kt").readText()
        val scheduleScreenText = File(srcRoot, "app/kurozora/ui/screens/schedule/ScheduleScreen.kt").readText()
        val libraryTabs = libraryScreenText
            .substringAfter("// Media Kind Switcher (Anime / Manga / Games)")
            .substringBefore("if (isSignedIn)")
        val scheduleTabs = scheduleScreenText
            .substringAfter("// 1. Anime / Manga / Games Tabs (KKScheduleType)")
            .substringBefore("// 2. Weekday Selector Pills")

        listOf(
            ".fillMaxWidth()",
            ".weight(1f)",
            ".clip(KurozoraDimens.ShapeLg)",
            ".background(if (active) colors.tint else colors.bgSecondary)",
            ".border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)",
            ".padding(vertical = 9.dp)",
            "color = if (active) colors.btnTintedText else colors.textSecondary",
            "fontSize = 13.sp",
            "fontWeight = FontWeight.Bold",
        ).forEach { style ->
            assertTrue("Library kind tabs must match Schedule style: $style", libraryTabs.contains(style))
            assertTrue("Schedule kind tabs must retain the shared style: $style", scheduleTabs.contains(style))
        }

        assertTrue("Library kind tabs must continue selecting the chosen kind", libraryTabs.contains("viewModel.selectKind(kind)"))
        assertTrue("Library kind tabs must include Anime, Manga, and Games", libraryTabs.contains("KKLibrary.Kind.SHOWS") && libraryTabs.contains("KKLibrary.Kind.LITERATURES") && libraryTabs.contains("KKLibrary.Kind.GAMES"))
    }

    @Test
    fun favoriteKindTabsMatchScheduleTabStyleAndKeepKindSelection() {
        val candidateRoots = listOf(File("src/main/java"), File("app/src/main/java"))
        val srcRoot = candidateRoots.first { it.exists() }
        val favoriteScreenText = File(srcRoot, "app/kurozora/ui/screens/favorite/FavoriteScreen.kt").readText()
        val scheduleScreenText = File(srcRoot, "app/kurozora/ui/screens/schedule/ScheduleScreen.kt").readText()
        val favoriteTabs = favoriteScreenText
            .substringAfter("Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {")
            .substringBefore("state.actionError?.let")
        val scheduleTabs = scheduleScreenText
            .substringAfter("// 1. Anime / Manga / Games Tabs (KKScheduleType)")
            .substringBefore("// 2. Weekday Selector Pills")

        listOf(
            ".fillMaxWidth()",
            ".weight(1f)",
            ".clip(KurozoraDimens.ShapeLg)",
            ".background(if (active) colors.tint else colors.bgSecondary)",
            ".border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)",
            ".padding(vertical = 9.dp)",
            "contentAlignment = Alignment.Center",
            "color = if (active) colors.btnTintedText else colors.textSecondary",
            "fontSize = 13.sp",
            "fontWeight = FontWeight.Bold",
        ).forEach { style ->
            assertTrue("Favorite kind tabs must match Schedule style: $style", favoriteTabs.contains(style))
            assertTrue("Schedule kind tabs must retain the shared style: $style", scheduleTabs.contains(style))
        }

        assertTrue("Favorite kind tabs must continue selecting the chosen kind", favoriteTabs.contains("viewModel.selectKind(kind)"))
        assertTrue("Favorite kind tabs must include Anime, Manga, and Games", favoriteTabs.contains("KKLibrary.Kind.SHOWS") && favoriteTabs.contains("KKLibrary.Kind.LITERATURES") && favoriteTabs.contains("KKLibrary.Kind.GAMES"))
    }

    @Test
    fun staticVerificationEditProfileModalRemovedAndSharedLibraryStatusTabStripUsed() {
        val candidateRoots = listOf(File("src/main/java"), File("app/src/main/java"))
        val srcRoot = candidateRoots.first { it.exists() }

        val editModalFile = File(srcRoot, "app/kurozora/ui/screens/profile/EditProfileModal.kt")
        assertFalse("EditProfileModal.kt must be deleted", editModalFile.exists())

        val profileScreenText = File(srcRoot, "app/kurozora/ui/screens/profile/ProfileScreen.kt").readText()
        val profileStateText = File(srcRoot, "app/kurozora/ui/screens/profile/ProfileState.kt").readText()
        val profileVmText = File(srcRoot, "app/kurozora/ui/screens/profile/ProfileViewModel.kt").readText()
        val libraryScreenText = File(srcRoot, "app/kurozora/ui/screens/library/LibraryScreen.kt").readText()
        val componentsText = File(srcRoot, "app/kurozora/ui/components/KurozoraComponents.kt").readText()
        val mediaCardText = File(srcRoot, "app/kurozora/ui/components/cards/MediaCard.kt").readText()
        val gameCardText = File(srcRoot, "app/kurozora/ui/components/cards/GameCard.kt").readText()

        assertFalse("ProfileScreen must not reference EditProfileModal", profileScreenText.contains("EditProfileModal"))
        assertFalse("ProfileScreen must not reference setEditProfileModalOpen", profileScreenText.contains("setEditProfileModalOpen"))
        assertFalse("ProfileScreen must not render own-profile action_edit button", profileScreenText.contains("R.string.action_edit"))
        assertTrue("ProfileScreen must retain Account Settings menu entry", profileScreenText.contains("R.string.profile_account_settings"))
        assertFalse("ProfileState must not contain isEditProfileModalOpen", profileStateText.contains("isEditProfileModalOpen"))
        assertFalse("ProfileViewModel must not contain setEditProfileModalOpen", profileVmText.contains("setEditProfileModalOpen"))

        assertTrue("KurozoraComponents must define shared LibraryStatusTabStrip", componentsText.contains("fun LibraryStatusTabStrip("))
        assertTrue("LibraryScreen must use shared LibraryStatusTabStrip", libraryScreenText.contains("LibraryStatusTabStrip("))
        assertTrue("ProfileScreen must use shared LibraryStatusTabStrip", profileScreenText.contains("LibraryStatusTabStrip("))

        assertTrue("MediaCard must support ownerStatusLabel", mediaCardText.contains("ownerStatusLabel: String? = null"))
        assertTrue("GameCard must support ownerStatusLabel", gameCardText.contains("ownerStatusLabel: String? = null"))
        assertTrue("ProfileScreen must pass ownerStatusLabel to other-user cards", profileScreenText.contains("ownerStatusLabel ="))
    }
}
