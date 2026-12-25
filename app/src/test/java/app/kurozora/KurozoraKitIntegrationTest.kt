package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.airseason.AirSeasonViewModel
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.detail.show.ShowDetailState
import app.kurozora.ui.screens.detail.show.ShowDetailViewModel
import app.kurozora.ui.screens.explore.ExploreViewModel
import app.kurozora.ui.screens.feed.FeedUIState
import app.kurozora.ui.screens.feed.FeedViewModel
import app.kurozora.ui.screens.notification.NotificationViewModel
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Instant
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * End-to-end integration tests verifying our direct-SDK ViewModels, offline action queue,
 * token persistence, log sanitization, and `KurozoraAppState` against `kurozorakit-android`'s
 * built-in stateful offline mock engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KurozoraKitIntegrationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createMockKit(requireTwoFactor: Boolean = false): KurozoraKit =
        KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            requireTwoFactorOnSignIn = requireTwoFactor
        }

    @Test
    fun exploreViewModelHydratesCategoriesDirectlyFromSdk() = runBlocking {
        val kit = createMockKit()
        val vm = mainDispatcherRule.track(ExploreViewModel(kit, ItemBatchFetcher(kit)))

        val state = withTimeout(5_000L) {
            vm.uiState.first { !it.isLoading && it.categories.isNotEmpty() }
        }
        assertNull(state.error)
        assertTrue(state.categories.isNotEmpty())
        awaitUntil { vm.uiState.value.featuredShows.isNotEmpty() || vm.uiState.value.categoryItems.values.any { it.isNotEmpty() } }
        assertTrue(vm.uiState.value.featuredShows.any { it.id == "1" || it.id == "2" } || vm.uiState.value.categoryItems.isNotEmpty())
    }

    @Test
    fun showDetailViewModelHydratesAndMutatesMockStateByRealId() = runBlocking {
        val kit = createMockKit()
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val handler = UserActionHandler(kit, OfflineActionQueue(accountManager))
        val vm = mainDispatcherRule.track(ShowDetailViewModel(kit, ItemBatchFetcher(kit), handler))

        vm.fetchShowDetails("2")
        val success = withTimeout(5_000L) {
            vm.state.first { it is ShowDetailState.Success } as ShowDetailState.Success
        }
        assertEquals("2", success.detail.id)
        assertEquals("Frieren: Beyond Journey's End", success.detail.title)
        assertFalse(success.detail.isFavorited)

        vm.updateFavoriteStatus()
        val afterFav = vm.state.value as ShowDetailState.Success
        assertTrue(afterFav.detail.isFavorited)
        awaitUntil { (KKLibrary.Kind.SHOWS.value to "2") in kit.mockState!!.favorites }
        assertTrue((KKLibrary.Kind.SHOWS.value to "2") in kit.mockState!!.favorites)
    }

    @Test
    fun searchScheduleAndAirSeasonViewModelsHydrateSdkModels() = runBlocking {
        val kit = createMockKit()
        val fetcher = ItemBatchFetcher(kit)

        val searchVm = mainDispatcherRule.track(SearchViewModel(kit, fetcher))
        searchVm.configureCatalog("search", "Search", null, initialQuery = "Frieren")
        val searchState = withTimeout(5_000L) {
            searchVm.state.first { !it.isLoading && it.shows.isNotEmpty() }
        }
        assertTrue(searchState.shows.any { it.attributes.slug == "frieren" })

        val scheduleVm = mainDispatcherRule.track(ScheduleViewModel(kit))
        val schedState = withTimeout(5_000L) {
            scheduleVm.state.first { !it.isLoading && it.shows.isNotEmpty() }
        }
        assertTrue(schedState.shows.isNotEmpty())

        val seasonVm = mainDispatcherRule.track(AirSeasonViewModel(kit))
        seasonVm.fetchAirSeason("anime", "2026", "Fall")
        val seasonState = withTimeout(5_000L) {
            seasonVm.state.first { !it.isLoading && it.shows.isNotEmpty() }
        }
        assertTrue(seasonState.shows.any { it.attributes.slug == "one-piece" })
    }

    @Test
    fun authViewModelSupportsStandardSignInAndTwoFactorChallenge() = runBlocking {
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))

        val standardKit = createMockKit(requireTwoFactor = false)
        val authVm = mainDispatcherRule.track(AuthViewModel(standardKit, accountManager))
        authVm.updateEmail("mock@kurozora.app")
        authVm.updatePassword("password123")
        var signedInUser: String? = null
        authVm.signIn { user, _ -> signedInUser = user.attributes.slug }
        awaitUntil { signedInUser != null }
        assertEquals("kurozora_mock", signedInUser)
        assertNotNull(accountManager.activeAccount.value)

        val twoFactorKit = createMockKit(requireTwoFactor = true)
        val twoFaVm = mainDispatcherRule.track(AuthViewModel(twoFactorKit, accountManager))
        twoFaVm.updateEmail("mock@kurozora.app")
        twoFaVm.updatePassword("password123")
        var twoFaCompleted = false
        twoFaVm.signIn { _, _ -> twoFaCompleted = true }
        val challengeState = withTimeout(5_000L) {
            twoFaVm.state.first { it.twoFactorChallengeToken != null }
        }
        assertFalse(twoFaCompleted)
        assertNotNull(challengeState.twoFactorChallengeToken)

        twoFaVm.updateOtpCode("123456")
        twoFaVm.submitTwoFactor { _, _ -> twoFaCompleted = true }
        awaitUntil { twoFaCompleted }
        assertTrue(twoFaCompleted)
        assertNull(twoFaVm.state.value.twoFactorChallengeToken)
    }

    @Test
    fun appStateSyncsAndPersistsDirectSdkMutationsInMockState() = runBlocking {
        val kit = createMockKit()
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val queue = OfflineActionQueue(accountManager)
        val handler = UserActionHandler(kit, queue)
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val appState = KurozoraAppState(
            initialAuthenticated = true,
            kurozoraKit = kit,
            userActionHandler = handler,
            accountManager = accountManager,
            scope = ioScope,
        )

        appState.syncAuthenticatedUserFromKit()
        assertEquals("kurozora_mock", appState.currentUserHandle)

        appState.setLibraryStatus(KKLibrary.Kind.SHOWS, "2", KKLibrary.Status.PLANNING)
        awaitUntil {
            kit.mockState!!.library[KKLibrary.Kind.SHOWS.value to "2"]?.status == KKLibrary.Status.PLANNING
        }
        assertEquals(
            KKLibrary.Status.PLANNING,
            kit.mockState!!.library[KKLibrary.Kind.SHOWS.value to "2"]?.status
        )

        val feedVm = mainDispatcherRule.track(FeedViewModel(kit))
        feedVm.loadExploreFeed()
        awaitUntil {
            val ui = feedVm.state.value.uiState
            ui is FeedUIState.Success && ui.feedMessages.any { it.id == "2001" }
        }

        feedVm.updateComposerContent("Testing KurozoraKit Direct SDK!")
        feedVm.postMessage()
        awaitUntil {
            kit.mockState!!.feedMessages.any { it.attributes.content == "Testing KurozoraKit Direct SDK!" }
        }
        assertTrue(kit.mockState!!.feedMessages.any { it.attributes.content == "Testing KurozoraKit Direct SDK!" })

        val notifVm = mainDispatcherRule.track(NotificationViewModel(kit, accountManager))
        notifVm.fetchNotifications()
        awaitUntil { notifVm.state.value.notifications.any { it.id == "4001" } }
        assertTrue(notifVm.state.value.notifications.any { it.id == "4001" })

        val sessionsVm = mainDispatcherRule.track(ActiveSessionsViewModel(kit, accountManager))
        sessionsVm.fetchSessions()
        awaitUntil { sessionsVm.state.value.sessions.any { it.id == "sess-1001" } }
        assertTrue(sessionsVm.state.value.sessions.any { it.id == "sess-1001" })
    }

    @Test
    fun sanitizingLoggerRedactsSecretsAndOfflineQueueDeduplicates() = runBlocking {
        val sink = SanitizingMemoryBufferSink(capacity = 10)
        sink.log(
            LogPacket(
                timestamp = Instant.fromEpochMilliseconds(0L),
                level = LogLevel.INFO,
                tag = "HTTP",
                message = """Authorization: Bearer super_secret_token_1234567890 api_key="api_secret_987654" token="abcdef12345678901234"""",
            )
        )
        val entry = sink.snapshot().single().message
        assertFalse(entry.contains("super_secret_token_1234567890"))
        assertFalse(entry.contains("api_secret_987654"))
        assertFalse(entry.contains("abcdef12345678901234"))
        assertTrue(entry.contains("..."))

        val kit = createMockKit()
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        accountManager.updateCurrentUser(kit.mockState!!.currentUser(), "mock-token")
        val queue = OfflineActionQueue(accountManager)
        val action = QueuedAction.FavoriteToggle(KKLibrary.Kind.SHOWS.name, "2")
        queue.enqueue(action)
        queue.enqueue(action)
        assertEquals(1, queue.load().size)

        assertTrue(ErrorMessageProvider.getMessage(KurozoraError.OfflineError("Device offline")).contains("offline", ignoreCase = true))
    }
}
