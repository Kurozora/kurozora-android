package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.config.AppConfig
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.offline.ExploreSnapshot
import app.kurozora.core.offline.FileSnapshotStorage
import app.kurozora.core.offline.InMemorySnapshotStorage
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.ProfileSnapshot
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.offline.ScheduleSnapshot
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.AppStatusBarKind
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.screens.detail.episode.EpisodeDetailViewModel
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.explore.ExploreViewModel
import app.kurozora.ui.screens.favorite.FavoriteViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.main.MainViewModel
import app.kurozora.ui.screens.profile.ProfileViewModel
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.reminder.ReminderViewModel
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.explore.ExploreCategoryResponse
import kurozorakit.data.models.favorite.library.FavoriteLibrary
import kurozorakit.data.models.favorite.library.FavoriteLibraryResponse
import kurozorakit.data.models.library.Library
import kurozorakit.data.models.library.LibraryResponse
import kurozorakit.data.models.user.reminder.library.ReminderLibrary
import kurozorakit.data.models.user.reminder.library.ReminderLibraryResponse
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase E-4 unit test suite verifying:
 * 1. Atomic file-backed & in-memory [LocalSnapshotCache] round-trips (Library, Favorites, Reminders,
 *    Schedule + 7-day auto-pruning, SelfProfile, ExploreRoot), scope isolation, clear-on-logout,
 *    and corrupted JSON resilience.
 * 2. Hardened [OfflineActionQueue] smart last-write-wins coalescing (`PLANNING` -> `WATCHING`),
 *    `FavoriteToggle`/`ReminderToggle`/`EpisodeWatchToggle` deduplication, reactive `pendingCount`,
 *    backward-compatible JSON decoding, and `withAttempts` cap at 3.
 * 3. [MainViewModel] cold-start drain, reconnect drain (`Offline` -> `Online`), `AppStatusBar`
 *    `SYNCING` -> `SUCCESS` transition, multi-ID `LibraryUpdate` replay, `EpisodeWatchToggle` replay,
 *    retry attempt persistence & drop after 3 failures (no infinite loop!), `syncCompletedEvents`,
 *    and Settings "Sync Now" integration.
 * 4. Offline-first resilience across `LibraryViewModel`, `ScheduleViewModel`, `ProfileViewModel`,
 *    `ExploreViewModel`, `FavoriteViewModel`, `ReminderViewModel`, `EpisodeDetailViewModel`, and
 *    `SeasonDetailViewModel` (cached rendering offline + optimistic mutation preservation & snapshot
 *    patching when queued offline + rollback on real 500/401 server errors).
 */
class PhaseE4OfflineFirstAndSyncTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class FakeConnectivityObserver(
        initial: ConnectivityStatus = ConnectivityStatus.Online,
    ) : ConnectivityObserver {
        private val _status = MutableStateFlow(initial)
        override val status: StateFlow<ConnectivityStatus> = _status.asStateFlow()
        private val _isMetered = MutableStateFlow(false)
        override val isMetered: StateFlow<Boolean> = _isMetered.asStateFlow()
        fun setStatus(next: ConnectivityStatus) {
            _status.value = next
        }
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: suspend () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    private fun cancelAll(vararg viewModels: ViewModel) {
        viewModels.forEach { it.viewModelScope.cancel() }
    }

    // -------------------------------------------------------------------------
    // 1. LocalSnapshotCache: Round-Trips, File Atomic Writes, Scope Isolation,
    //    Logout Cleanup, 7-Day Schedule Pruning & Corrupted JSON Resilience
    // -------------------------------------------------------------------------

    @Test
    fun localSnapshotCache_roundTripsAllSixDomainsAndIsolatesAndClearsScopesOnLogout() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val mockState = seedKit.mockState!!
        val show1 = mockState.shows[0]
        val lit1 = mockState.literatures[0]
        val game1 = mockState.games[0]
        val user1 = mockState.currentUser()
        val categories = (seedKit.explore().getExplore() as Result.Success).data.data

        val tempDir = Files.createTempDirectory("kurozora_e4_snapshots").toFile()
        try {
            val fileStorage = FileSnapshotStorage(tempDir)
            val cache = LocalSnapshotCache(
                storage = fileStorage,
                ioDispatcher = Dispatchers.Unconfined,
                clockMs = { 1_700_000_000_000L },
                todayProvider = { LocalDate(2026, 11, 24) },
            )

            // 1. Library (Shows, Literatures, Games)
            cache.writeLibraryShows("acct-1", KKLibrary.Status.INPROGRESS, listOf(show1), nextUrl = "/page/2")
            cache.writeLibraryLiteratures("acct-1", KKLibrary.Status.PLANNING, listOf(lit1), nextUrl = null)
            cache.writeLibraryGames("acct-1", KKLibrary.Status.COMPLETED, listOf(game1), nextUrl = null)

            val libShows = cache.readLibraryShows("acct-1", KKLibrary.Status.INPROGRESS)
            assertNotNull(libShows)
            assertEquals(1_700_000_000_000L, libShows!!.savedAtEpochMs)
            assertEquals("/page/2", libShows.nextUrl)
            assertEquals(listOf(show1.id), libShows.data.map { it.id })
            assertEquals(listOf(lit1.id), cache.readLibraryLiteratures("acct-1", KKLibrary.Status.PLANNING)?.data?.map { it.id })
            assertEquals(listOf(game1.id), cache.readLibraryGames("acct-1", KKLibrary.Status.COMPLETED)?.data?.map { it.id })

            // 2. Favorites
            cache.writeFavoriteShows("acct-1", listOf(show1))
            cache.writeFavoriteLiteratures("acct-1", listOf(lit1))
            cache.writeFavoriteGames("acct-1", listOf(game1))
            assertEquals(listOf(show1.id), cache.readFavoriteShows("acct-1")?.data?.map { it.id })
            assertEquals(listOf(lit1.id), cache.readFavoriteLiteratures("acct-1")?.data?.map { it.id })
            assertEquals(listOf(game1.id), cache.readFavoriteGames("acct-1")?.data?.map { it.id })

            // 3. Reminders
            cache.writeReminders("acct-1", listOf(show1))
            assertEquals(listOf(show1.id), cache.readReminders("acct-1")?.data?.map { it.id })

            // 4. Schedule
            val schedSnap = ScheduleSnapshot(
                dateIso = "2026-11-24",
                type = KKScheduleType.shows.name,
                shows = listOf(show1),
            )
            cache.writeSchedule("acct-1", KKScheduleType.shows, "2026-11-24", schedSnap)
            assertEquals(listOf(show1.id), cache.readSchedule("acct-1", KKScheduleType.shows, "2026-11-24")?.data?.shows?.map { it.id })

            // 5. Self Profile
            val profileSnap = ProfileSnapshot(
                user = user1,
                favoriteShows = listOf(show1),
                showsLibrary = listOf(show1),
                remindedShows = listOf(show1),
            )
            cache.writeSelfProfile("acct-1", profileSnap)
            val restoredProfile = cache.readSelfProfile("acct-1")?.data
            assertEquals(user1.id, restoredProfile?.user?.id)
            assertEquals(listOf(show1.id), restoredProfile?.favoriteShows?.map { it.id })

            // 6. Explore Root
            cache.writeExploreRoot("guest", ExploreSnapshot(categories = categories, featuredShows = listOf(show1)))
            val restoredExplore = cache.readExploreRoot("guest")?.data
            assertEquals(categories.map { it.id }, restoredExplore?.categories?.map { it.id })
            assertEquals(listOf(show1.id), restoredExplore?.featuredShows?.map { it.id })

            // Scope isolation: acct-2 cannot see acct-1 data
            assertNull(cache.readLibraryShows("acct-2", KKLibrary.Status.INPROGRESS))
            assertNull(cache.readSelfProfile("acct-2"))

            // Verify AccountManager.logout() automatically clears the active account's snapshots!
            val settingsManager = SettingsManager(InMemoryKeyValueStore())
            val accountManager = AccountManager(settingsManager, localSnapshotCache = cache)
            accountManager.addAccount(AccountUser(id = "acct-1", token = "tok-1", username = "Luffy", userJson = ""))
            assertNotNull(cache.readLibraryShows("acct-1", KKLibrary.Status.INPROGRESS))

            accountManager.logout()
            assertNull("Logout must clear acct-1 library snapshot", cache.readLibraryShows("acct-1", KKLibrary.Status.INPROGRESS))
            assertNull("Logout must clear acct-1 profile snapshot", cache.readSelfProfile("acct-1"))
            assertNotNull("Guest explore snapshot must remain untouched", cache.readExploreRoot("guest"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localSnapshotCache_prunesSchedulesOlderThan7DaysAndRecoversFromCorruptedJson() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]

        val storage = InMemorySnapshotStorage()
        val cache = LocalSnapshotCache(
            storage = storage,
            ioDispatcher = Dispatchers.Unconfined,
            todayProvider = { LocalDate(2026, 11, 24) },
        )

        // Write an old schedule (10 days old) and a recent schedule (2 days old)
        cache.writeSchedule(
            scope = "guest",
            type = KKScheduleType.shows,
            dateIso = "2026-11-10",
            snapshot = ScheduleSnapshot(dateIso = "2026-11-10", type = "shows", shows = listOf(show1)),
        )
        // Old date was already pruned by writeSchedule itself! Write directly to storage to verify explicit prune too.
        storage.writeText("guest", "schedule_shows_2026-11-14", """{"savedAtEpochMs":1,"data":{"dateIso":"2026-11-14","type":"shows"}}""")
        cache.writeSchedule(
            scope = "guest",
            type = KKScheduleType.shows,
            dateIso = "2026-11-22",
            snapshot = ScheduleSnapshot(dateIso = "2026-11-22", type = "shows", shows = listOf(show1)),
        )

        assertNull("10-day-old schedule must be auto-pruned", cache.readSchedule("guest", KKScheduleType.shows, "2026-11-14"))
        assertNotNull("Recent 2-day-old schedule must be preserved", cache.readSchedule("guest", KKScheduleType.shows, "2026-11-22"))

        // Corrupted JSON resilience
        storage.writeText("guest", "library_shows_inprogress", "{not-valid-json!!")
        assertNull("Corrupted JSON must return null without crashing", cache.readLibraryShows("guest", KKLibrary.Status.INPROGRESS))
        assertNull("Corrupted key must be purged from storage", storage.readText("guest", "library_shows_inprogress"))
    }

    // -------------------------------------------------------------------------
    // 2. OfflineActionQueue: Last-Write-Wins Coalescing, Reactive pendingCount,
    //    EpisodeWatchToggle, Backward JSON Compatibility & Attempt Cap at 3
    // -------------------------------------------------------------------------

    @Test
    fun offlineActionQueue_coalescesLastWriteWinsUpdatesPendingCountAndCapsAttemptsAt3() {
        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val accountManager = AccountManager(settingsManager)
        accountManager.addAccount(AccountUser(id = "u-1", token = "tok-1", username = "Nami", userJson = ""))

        val queue = OfflineActionQueue(accountManager)
        assertEquals(0, queue.pendingCount.value)

        // LibraryUpdate: PLANNING -> WATCHING for same (kind, itemIds) collapses to single WATCHING entry!
        queue.enqueue(QueuedAction.LibraryUpdate(KKLibrary.Kind.SHOWS.name, KKLibrary.Status.PLANNING.name, listOf("101")))
        assertEquals(1, queue.pendingCount.value)

        queue.enqueue(QueuedAction.LibraryUpdate(KKLibrary.Kind.SHOWS.name, KKLibrary.Status.INPROGRESS.name, listOf("101")))
        assertEquals("Coalesced LibraryUpdate must remain 1 entry", 1, queue.pendingCount.value)
        val libEntry = queue.load().single() as QueuedAction.LibraryUpdate
        assertEquals(KKLibrary.Status.INPROGRESS.name, libEntry.status)

        // FavoriteToggle / ReminderToggle / EpisodeWatchToggle last-write-wins coalescing
        queue.enqueue(QueuedAction.FavoriteToggle(KKLibrary.Kind.SHOWS.name, "101", isFavorited = true))
        queue.enqueue(QueuedAction.FavoriteToggle(KKLibrary.Kind.SHOWS.name, "101", isFavorited = false))
        queue.enqueue(QueuedAction.ReminderToggle(KKLibrary.Kind.SHOWS.name, "101", isReminded = true))
        queue.enqueue(QueuedAction.ReminderToggle(KKLibrary.Kind.SHOWS.name, "101", isReminded = false))
        queue.enqueue(QueuedAction.EpisodeWatchToggle(episodeId = "ep-1", watched = true))
        queue.enqueue(QueuedAction.EpisodeWatchToggle(episodeId = "ep-1", watched = false))

        assertEquals(4, queue.pendingCount.value)
        val loaded = queue.load()
        assertEquals(false, (loaded.filterIsInstance<QueuedAction.FavoriteToggle>().single()).isFavorited)
        assertEquals(false, (loaded.filterIsInstance<QueuedAction.ReminderToggle>().single()).isReminded)
        assertEquals(false, (loaded.filterIsInstance<QueuedAction.EpisodeWatchToggle>().single()).watched)

        // Backward JSON compatibility for legacy FavoriteToggle without isFavorited field
        val legacyJson = """[{"type":"favorite","kind":"SHOWS","itemId":"999","attempts":1}]"""
        accountManager.getScopedSettings()!![OfflineActionQueue.QUEUE_KEY] = legacyJson
        val legacyLoaded = queue.load()
        assertEquals(1, legacyLoaded.size)
        val favLegacy = legacyLoaded.single() as QueuedAction.FavoriteToggle
        assertNull(favLegacy.isFavorited)
        assertEquals(1, favLegacy.attempts)

        // markFailed increments 1 -> 2 -> dropped at 3
        assertTrue(queue.markFailed(favLegacy))
        assertEquals(2, queue.load().single().attempts)
        assertFalse("3rd failure must drop action from queue", queue.markFailed(queue.load().single()))
        assertEquals(0, queue.pendingCount.value)
        assertTrue(queue.load().isEmpty())
    }

    @Test
    fun userActionHandler_enqueuesOnOfflineAndTransportDropButNotOnHttp500() = runBlocking {
        val errorMode = MutableStateFlow("offline")
        val isOnlineFlag = AtomicBoolean(false)

        val kit = KurozoraKit.Builder()
            .isOnline { isOnlineFlag.get() }
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/library") { _, _ ->
                    when (errorMode.value) {
                        "transport" -> throw IOException("Socket reset mid-flight")
                        "server500" -> MockRouteResponse(500, """{"errors":[{"status":500,"title":"Server Error"}]}""")
                        else -> MockRouteResponse(200, """{"data":{"status":0}}""")
                    }
                }
                onRoute("episodes/") { _, _ ->
                    throw IOException("Network dropped")
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        accountManager.addAccount(AccountUser(id = "u-2", token = "tok-2", username = "Sanji", userJson = ""))
        val queue = OfflineActionQueue(accountManager)
        val handler = UserActionHandler(kit, queue)

        // Verify helper classification directly for NetworkError(code <= 0) vs HTTP 500
        assertTrue(KurozoraError.OfflineError("offline").isOfflineOrTransportError())
        assertTrue(KurozoraError.NetworkError(0, "Socket closed").isOfflineOrTransportError())
        assertTrue(KurozoraError.NetworkError(-1, "Timeout").isOfflineOrTransportError())
        assertFalse(KurozoraError.NetworkError(500, "Server Error").isOfflineOrTransportError())
        assertFalse(KurozoraError.AuthenticationError("Unauthorized").isOfflineOrTransportError())

        // 1. OfflineError -> enqueues
        isOnlineFlag.set(false)
        val offlineRes = handler.updateLibraryStatus("1", KKLibrary.Status.PLANNING, KKLibrary.Kind.SHOWS)
        assertTrue(offlineRes.isQueuedOffline())
        assertEquals(1, queue.pendingCount.value)

        // 2. Mid-flight transport drop (NetworkError code <= 0) -> enqueues EpisodeWatchToggle
        isOnlineFlag.set(true)
        errorMode.value = "transport"
        val transportRes = handler.toggleEpisodeWatched("ep-42", desiredWatched = true)
        assertTrue(transportRes.isQueuedOffline())
        assertTrue((transportRes as Result.Error).error.isOfflineOrTransportError())
        assertEquals(2, queue.pendingCount.value)

        // 3. HTTP 500 -> does NOT enqueue and isQueuedOffline() == false
        errorMode.value = "server500"
        val serverErrRes = handler.updateLibraryStatus("99", KKLibrary.Status.COMPLETED, KKLibrary.Kind.SHOWS)
        assertFalse(serverErrRes.isQueuedOffline())
        assertEquals("HTTP 500 must NOT enqueue offline action", 2, queue.pendingCount.value)

        // 4. enqueueOnFailure = false -> does NOT enqueue even when offline
        isOnlineFlag.set(false)
        val replayRes = handler.updateLibraryStatus("77", KKLibrary.Status.DROPPED, KKLibrary.Kind.SHOWS, enqueueOnFailure = false)
        assertTrue(replayRes is Result.Error)
        assertEquals("Replay failure must NEVER double-enqueue", 2, queue.pendingCount.value)
    }

    // -------------------------------------------------------------------------
    // 3. MainViewModel: Cold-Start Drain, Reconnect Drain, Multi-ID LibraryUpdate,
    //    EpisodeWatchToggle Replay, 3-Strike Attempt Drop, AppStatusBar & Sync Now
    // -------------------------------------------------------------------------

    @Test
    fun mainViewModel_drainsOnColdStartReplaysAllLibraryIdsAndEpisodesAndEmitsSyncEvent() = runBlocking {
        val replayedLibraryModelIds = CopyOnWriteArrayList<String>()
        val replayedEpisodePaths = CopyOnWriteArrayList<String>()

        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/library") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        req.formParameters["model_ids"]?.forEach { raw ->
                            raw.split(",").filter { it.isNotBlank() }.forEach { replayedLibraryModelIds.add(it) }
                        }
                        MockRouteResponse(200, """{"data":{"status":3}}""")
                    } else {
                        MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(), next = null)))
                    }
                }
                onRoute("episodes/") { req, _ ->
                    if (req.path.endsWith("/watched")) {
                        replayedEpisodePaths.add(req.path)
                        MockRouteResponse(200, """{"data":{"isWatched":true}}""")
                    } else {
                        MockRouteResponse(404, """{"errors":[{"status":404,"title":"Not Found"}]}""")
                    }
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val mockUser = kit.mockState!!.currentUser()
        accountManager.updateCurrentUser(mockUser, token = "tok-cold")
        val queue = OfflineActionQueue(accountManager)
        // Pre-seed queue BEFORE MainViewModel starts (simulating cold start while Online!)
        queue.enqueue(QueuedAction.LibraryUpdate(KKLibrary.Kind.SHOWS.name, KKLibrary.Status.COMPLETED.name, listOf("10", "20", "30")))
        queue.enqueue(QueuedAction.EpisodeWatchToggle(episodeId = "ep-77", watched = true))
        assertEquals(2, queue.pendingCount.value)

        val connectivity = FakeConnectivityObserver(ConnectivityStatus.Online)
        val bannerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val topBanner = TopBannerState(scope = bannerScope)
        val coordinator = OfflineSyncCoordinator()
        val syncEvents = CopyOnWriteArrayList<Int>()
        val collectJob = bannerScope.launch {
            coordinator.syncCompletedEvents.collect { syncEvents.add(it) }
        }

        val mainVm = MainViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            connectivityObserver = connectivity,
            offlineActionQueue = queue,
            userActionHandler = UserActionHandler(kit, queue),
            topBannerState = topBanner,
            appConfig = AppConfig(useMockKit = true),
            offlineSyncCoordinator = coordinator,
        )

        try {
            awaitUntil { queue.pendingCount.value == 0 && syncEvents.isNotEmpty() }
            assertEquals(listOf("10", "20", "30"), replayedLibraryModelIds)
            assertTrue(replayedEpisodePaths.any { it.contains("ep-77") })
            assertEquals(listOf(2), syncEvents)
            assertEquals(AppStatusBarKind.SUCCESS, topBanner.activeItem.value?.kind)

            // Now verify Offline -> Online transition triggers automatic drain again
            connectivity.setStatus(ConnectivityStatus.Offline)
            awaitUntil { topBanner.activeItem.value?.kind == AppStatusBarKind.OFFLINE }
            queue.enqueue(QueuedAction.EpisodeWatchToggle(episodeId = "ep-88", watched = true))
            assertEquals(1, queue.pendingCount.value)

            connectivity.setStatus(ConnectivityStatus.Online)
            awaitUntil { queue.pendingCount.value == 0 && replayedEpisodePaths.any { it.contains("ep-88") } }
            assertEquals(AppStatusBarKind.SUCCESS, topBanner.activeItem.value?.kind)
            assertTrue(mainVm.syncCompletedEvents === coordinator.syncCompletedEvents)
        } finally {
            collectJob.cancel()
            cancelAll(mainVm)
            bannerScope.cancel()
        }
    }

    @Test
    fun mainViewModel_incrementsAttemptsAndDropsPoisonActionAfter3FailuresWithoutInfiniteLoop() = runBlocking {
        val attemptsObserved = AtomicInteger(0)
        val kit = KurozoraKit.Builder()
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/favorites") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        attemptsObserved.incrementAndGet()
                        MockRouteResponse(500, """{"errors":[{"status":500,"title":"Permanent Error"}]}""")
                    } else {
                        MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(), next = null)))
                    }
                }
            }
            .build()

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val mockUser = kit.mockState!!.currentUser()
        accountManager.updateCurrentUser(mockUser, token = "tok-retry")
        val queue = OfflineActionQueue(accountManager)
        val connectivity = FakeConnectivityObserver(ConnectivityStatus.Offline)
        val bannerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val topBanner = TopBannerState(scope = bannerScope)
        val coordinator = OfflineSyncCoordinator()

        val mainVm = MainViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            connectivityObserver = connectivity,
            offlineActionQueue = queue,
            userActionHandler = UserActionHandler(kit, queue),
            topBannerState = topBanner,
            appConfig = AppConfig(useMockKit = true),
            offlineSyncCoordinator = coordinator,
        )

        try {
            queue.enqueue(QueuedAction.FavoriteToggle(KKLibrary.Kind.SHOWS.name, "poison-1", isFavorited = true))

            // Attempt 1 -> fails -> persisted with attempts = 1
            mainVm.drainOfflineQueue(showBackOnlineIfEmpty = false)
            assertEquals(1, attemptsObserved.get())
            assertEquals(1, queue.load().single().attempts)

            // Attempt 2 -> fails -> persisted with attempts = 2
            mainVm.drainOfflineQueue(showBackOnlineIfEmpty = false)
            assertEquals(2, attemptsObserved.get())
            assertEquals(2, queue.load().single().attempts)

            // Attempt 3 -> fails -> reaches MAX_ATTEMPTS (3) and is DROPPED cleanly!
            mainVm.drainOfflineQueue(showBackOnlineIfEmpty = false)
            assertEquals(3, attemptsObserved.get())
            assertTrue("Action must be dropped after 3 failed attempts", queue.load().isEmpty())
            assertEquals(0, queue.pendingCount.value)
        } finally {
            cancelAll(mainVm)
            bannerScope.cancel()
        }
    }

    @Test
    fun settingsViewModel_reactsToPendingCountAndTriggersManualSyncNow() = runBlocking {
        val kit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L; requireAuthForMeEndpoints = false }
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val mockUser = kit.mockState!!.currentUser()
        accountManager.updateCurrentUser(mockUser, token = "tok-set")
        val queue = OfflineActionQueue(accountManager)
        val connectivity = FakeConnectivityObserver(ConnectivityStatus.Offline)
        val coordinator = OfflineSyncCoordinator()
        val bannerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        // Register MainViewModel drain handler in coordinator
        val mainVm = MainViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            connectivityObserver = connectivity,
            offlineActionQueue = queue,
            userActionHandler = UserActionHandler(kit, queue),
            topBannerState = TopBannerState(scope = bannerScope),
            appConfig = AppConfig(useMockKit = true),
            offlineSyncCoordinator = coordinator,
        )

        val settingsVm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            offlineActionQueue = queue,
            offlineSyncCoordinator = coordinator,
            connectivityObserver = connectivity,
        )

        try {
            // Search index includes DATA_SYNC_OFFLINE_QUEUE
            assertTrue(buildSettingsSearchIndex(true).any { it.key == SettingsPrefKeys.DATA_SYNC_OFFLINE_QUEUE })

            // Reactive pendingCount updates SettingsState immediately
            queue.enqueue(QueuedAction.FavoriteToggle(KKLibrary.Kind.SHOWS.name, "1", isFavorited = true))
            awaitUntil { settingsVm.state.value.pendingOfflineActionsCount == 1 && !settingsVm.state.value.isOnline }
            assertEquals(1, settingsVm.state.value.pendingOfflineActionsCount)
            assertFalse(settingsVm.state.value.isOnline)

            // Manual Sync Now while offline refuses honestly
            settingsVm.syncOfflineQueueNow()
            assertTrue(settingsVm.state.value.statusBannerIsError)

            // Reconnect and verify manual Sync Now drains cleanly
            connectivity.setStatus(ConnectivityStatus.Online)
            awaitUntil { settingsVm.state.value.isOnline && settingsVm.state.value.pendingOfflineActionsCount == 0 }

            // Enqueue another action while online (e.g. from transport drop) and trigger Sync Now manually
            queue.enqueue(QueuedAction.ReminderToggle(KKLibrary.Kind.SHOWS.name, "1", isReminded = true))
            awaitUntil { settingsVm.state.value.pendingOfflineActionsCount == 1 }
            settingsVm.syncOfflineQueueNow()
            awaitUntil {
                settingsVm.state.value.pendingOfflineActionsCount == 0 &&
                    settingsVm.state.value.statusBannerMessage?.startsWith("@plurals/${app.kurozora.ui.R.plurals.offline_sync_done}[") == true
            }
            assertFalse(settingsVm.state.value.statusBannerIsError)
        } finally {
            cancelAll(mainVm, settingsVm)
            bannerScope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // 4. ViewModels: Offline Cached Browsing + Optimistic Preservation &
    //    Snapshot Patching vs Real Server 500 Rollback
    // -------------------------------------------------------------------------

    @Test
    fun libraryViewModel_rendersCachedSnapshotOfflinePatchesOnQueuedMutationAndRollsBackOnHttp500() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val isOnlineFlag = AtomicBoolean(true)
        val failServer500 = AtomicBoolean(false)

        val kit = KurozoraKit.Builder()
            .isOnline { isOnlineFlag.get() }
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/library") { req, _ ->
                    if (req.method.equals("POST", ignoreCase = true)) {
                        if (failServer500.get()) {
                            MockRouteResponse(500, """{"errors":[{"status":500,"title":"Server Error"}]}""")
                        } else {
                            MockRouteResponse(200, """{"data":{"status":3}}""")
                        }
                    } else {
                        MockRouteResponse(200, json.encodeToString(LibraryResponse(Library(shows = listOf(show1)), next = null)))
                    }
                }
            }
            .build()

        val cache = LocalSnapshotCache(InMemorySnapshotStorage(), ioDispatcher = Dispatchers.Unconfined)
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()), cache)
        accountManager.addAccount(AccountUser(id = "u-lib", token = "tok-lib", username = "Zoro", userJson = ""))
        val queue = OfflineActionQueue(accountManager)
        val handler = UserActionHandler(kit, queue)

        val vm = LibraryViewModel(
            kurozoraKit = kit,
            userActionHandler = handler,
            accountManager = accountManager,
            itemBatchFetcher = ItemBatchFetcher(kit),
            localSnapshotCache = cache,
        )

        // 1. Online load populates UI AND LocalSnapshotCache
        vm.loadLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.INPROGRESS)
        awaitUntil { vm.state.value.shows.map { it.id } == listOf(show1.id) && !vm.state.value.isLoading }
        assertEquals(listOf(show1.id), cache.readLibraryShows("u-lib", KKLibrary.Status.INPROGRESS)?.data?.map { it.id })

        // 2. Go offline & instantiate fresh ViewModel -> serves cached snapshot with ZERO blocking error!
        isOnlineFlag.set(false)
        val offlineVm = LibraryViewModel(
            kurozoraKit = kit,
            userActionHandler = handler,
            accountManager = accountManager,
            itemBatchFetcher = ItemBatchFetcher(kit),
            localSnapshotCache = cache,
        )
        offlineVm.loadLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.INPROGRESS)
        awaitUntil { offlineVm.state.value.shows.map { it.id } == listOf(show1.id) && !offlineVm.state.value.isLoading }
        assertNull("Offline cached library must NOT show blocking error", offlineVm.state.value.errorMessage)

        // 3. Optimistic status change while offline stays applied, queues action, AND patches snapshots!
        offlineVm.updateStatus(show1.id, KKLibrary.Kind.SHOWS, KKLibrary.Status.COMPLETED)
        awaitUntil { queue.pendingCount.value == 1 }
        delay(80L)
        assertTrue("Optimistic removal from INPROGRESS must NOT roll back when queued offline", offlineVm.state.value.shows.isEmpty())
        assertNull("Queued offline mutation must NOT flash red actionError", offlineVm.state.value.actionError)
        assertTrue(cache.readLibraryShows("u-lib", KKLibrary.Status.INPROGRESS)?.data.orEmpty().isEmpty())
        assertEquals(listOf(show1.id), cache.readLibraryShows("u-lib", KKLibrary.Status.COMPLETED)?.data?.map { it.id })

        // 4. Online HTTP 500 MUST roll back cleanly and surface actionError!
        isOnlineFlag.set(true)
        failServer500.set(true)
        vm.loadLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.INPROGRESS)
        awaitUntil { vm.state.value.shows.map { it.id } == listOf(show1.id) }

        vm.updateStatus(show1.id, KKLibrary.Kind.SHOWS, KKLibrary.Status.DROPPED)
        awaitUntil { vm.state.value.actionError != null }
        assertEquals("HTTP 500 must roll back item into INPROGRESS list", listOf(show1.id), vm.state.value.shows.map { it.id })
        cancelAll(vm, offlineVm)
    }

    @Test
    fun scheduleProfileAndExploreViewModels_renderCachedSnapshotsOfflineWithoutError() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val user1 = seedKit.mockState!!.currentUser()
        val categories = (seedKit.explore().getExplore() as Result.Success).data.data
        val isOnlineFlag = AtomicBoolean(true)

        val kit = KurozoraKit.Builder()
            .isOnline { isOnlineFlag.get() }
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("explore") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(ExploreCategoryResponse(categories)))
                }
            }
            .build()

        val cache = LocalSnapshotCache(InMemorySnapshotStorage(), ioDispatcher = Dispatchers.Unconfined)
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()), cache)
        accountManager.updateCurrentUser(user1, token = "tok-offline")

        // 1. ScheduleViewModel: load online -> cache -> load offline -> renders cached schedule!
        val onlineScheduleVm = ScheduleViewModel(kit, accountManager, cache)
        awaitUntil { !onlineScheduleVm.state.value.isLoading && onlineScheduleVm.state.value.shows.isNotEmpty() }
        awaitUntil {
            cache.readSchedule(user1.id, KKScheduleType.shows, onlineScheduleVm.state.value.selectedDate)
                ?.data?.shows?.isNotEmpty() == true
        }
        val expectedScheduleIds = onlineScheduleVm.state.value.shows.map { it.id }

        isOnlineFlag.set(false)
        val offlineScheduleVm = ScheduleViewModel(kit, accountManager, cache)
        awaitUntil { !offlineScheduleVm.state.value.isLoading && offlineScheduleVm.state.value.shows.isNotEmpty() }
        assertEquals(expectedScheduleIds, offlineScheduleVm.state.value.shows.map { it.id })
        assertNull("Offline Schedule must NOT show error when cached", offlineScheduleVm.state.value.errorMessage)

        // 2. ProfileViewModel: falls back to cached profile / AccountManager.currentUser offline!
        cache.writeSelfProfile(
            scope = user1.id,
            snapshot = ProfileSnapshot(user = user1, favoriteShows = listOf(show1)),
        )
        val offlineProfileVm = ProfileViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            accountManager = accountManager,
            localSnapshotCache = cache,
        )
        offlineProfileVm.fetchUserDetails(user1.id)
        awaitUntil { offlineProfileVm.state.value.user?.id == user1.id && !offlineProfileVm.state.value.isLoading }
        assertEquals(listOf(show1.id), offlineProfileVm.state.value.favoriteShows.map { it.id })
        assertNull("Offline own Profile must NOT show error when cached", offlineProfileVm.state.value.errorMessage)

        // 3. ExploreViewModel: hydrate online -> cache -> offline renders cached categories!
        isOnlineFlag.set(true)
        val onlineExploreVm = ExploreViewModel(kit, ItemBatchFetcher(kit), accountManager, cache)
        awaitUntil { !onlineExploreVm.uiState.value.isLoading && onlineExploreVm.uiState.value.categories.isNotEmpty() }
        awaitUntil { cache.readExploreRoot(user1.id)?.data?.categories?.isNotEmpty() == true }

        isOnlineFlag.set(false)
        val offlineExploreVm = ExploreViewModel(kit, ItemBatchFetcher(kit), accountManager, cache)
        awaitUntil { !offlineExploreVm.uiState.value.isLoading && offlineExploreVm.uiState.value.categories.isNotEmpty() }
        assertNull("Offline Explore must NOT show error wall when cached", offlineExploreVm.uiState.value.error)
        assertTrue(offlineExploreVm.uiState.value.isOffline)
        cancelAll(onlineScheduleVm, offlineScheduleVm, offlineProfileVm, onlineExploreVm, offlineExploreVm)
    }

    @Test
    fun favoriteReminderEpisodeAndSeasonViewModels_keepOptimisticOfflineMutationsAndQueueActions() = runBlocking {
        val seedKit = KurozoraKit.mock { latencyMs = 0L; jitterMs = 0L }
        val show1 = seedKit.mockState!!.shows[0]
        val show2 = seedKit.mockState!!.shows[1]
        val ep1 = seedKit.mockState!!.episodes[0]
        val season1 = seedKit.mockState!!.seasons[0]
        val isOnlineFlag = AtomicBoolean(true)

        val kit = KurozoraKit.Builder()
            .isOnline { isOnlineFlag.get() }
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
                requireAuthForMeEndpoints = false
                onRoute("me/favorites") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(FavoriteLibraryResponse(FavoriteLibrary(shows = listOf(show1, show2)), next = null)))
                }
                onRoute("me/reminders") { _, _ ->
                    MockRouteResponse(200, json.encodeToString(ReminderLibraryResponse(ReminderLibrary(shows = listOf(show1, show2)), next = null)))
                }
            }
            .build()

        val cache = LocalSnapshotCache(InMemorySnapshotStorage(), ioDispatcher = Dispatchers.Unconfined)
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()), cache)
        accountManager.addAccount(AccountUser(id = "u-opt", token = "tok-opt", username = "Brook", userJson = ""))
        val queue = OfflineActionQueue(accountManager)
        val handler = UserActionHandler(kit, queue)

        // Load Favorites, Reminders, Episode & Season while Online
        val favVm = FavoriteViewModel(kit, handler, accountManager, cache)
        favVm.loadFavorites(KKLibrary.Kind.SHOWS)
        awaitUntil { favVm.state.value.shows.size == 2 }

        val remVm = ReminderViewModel(kit, handler, accountManager, cache)
        remVm.loadReminders()
        awaitUntil { remVm.state.value.shows.size == 2 }

        val epVm = EpisodeDetailViewModel(kit, ItemBatchFetcher(kit), handler)
        epVm.fetchEpisodeDetails(ep1.id)
        awaitUntil { epVm.state.value.episode?.id == ep1.id }
        val initialEpWatched = epVm.state.value.episode!!.attributes.watchStatus == WatchStatus.watched

        val seasonVm = SeasonDetailViewModel(kit, ItemBatchFetcher(kit), userActionHandler = handler)
        seasonVm.fetchSeasonEpisodes(season1.id)
        awaitUntil { seasonVm.state.value.hydratedEpisodes.isNotEmpty() }
        val hydratedEpId = seasonVm.state.value.hydratedEpisodes.keys.first()
        val initialSeasonEpWatched = seasonVm.state.value.hydratedEpisodes[hydratedEpId]!!.attributes.watchStatus == WatchStatus.watched

        // Now go OFFLINE!
        isOnlineFlag.set(false)

        // Favorite removal offline stays applied & patches cache
        favVm.removeFavorite(show1.id, KKLibrary.Kind.SHOWS)
        awaitUntil { queue.load().any { it is QueuedAction.FavoriteToggle && it.itemId == show1.id && it.isFavorited == false } }
        assertEquals(listOf(show2.id), favVm.state.value.shows.map { it.id })
        assertNull(favVm.state.value.actionError)
        assertEquals(listOf(show2.id), cache.readFavoriteShows("u-opt")?.data?.map { it.id })

        // Reminder removal offline stays applied & patches cache
        remVm.removeReminder(show1.id)
        awaitUntil { queue.load().any { it is QueuedAction.ReminderToggle && it.itemId == show1.id && it.isReminded == false } }
        assertEquals(listOf(show2.id), remVm.state.value.shows.map { it.id })
        assertNull(remVm.state.value.actionError)
        assertEquals(listOf(show2.id), cache.readReminders("u-opt")?.data?.map { it.id })

        // EpisodeDetailViewModel watch toggle offline stays applied & queues EpisodeWatchToggle
        val (epToggled, epErr) = epVm.toggleEpisodeWatched()
        assertEquals(!initialEpWatched, epToggled)
        assertNull(epErr)
        assertEquals(!initialEpWatched, epVm.state.value.episode!!.attributes.watchStatus == WatchStatus.watched)
        assertTrue(queue.load().any { it is QueuedAction.EpisodeWatchToggle && it.episodeId == ep1.id && it.watched == !initialEpWatched })

        // SeasonDetailViewModel watch toggle offline stays applied & queues EpisodeWatchToggle
        val (seasonEpToggled, seasonEpErr) = seasonVm.toggleEpisodeWatched(hydratedEpId)
        assertEquals(!initialSeasonEpWatched, seasonEpToggled)
        assertNull(seasonEpErr)
        assertEquals(
            !initialSeasonEpWatched,
            seasonVm.state.value.hydratedEpisodes[hydratedEpId]!!.attributes.watchStatus == WatchStatus.watched,
        )
        cancelAll(favVm, remVm, epVm, seasonVm)
    }

    @Test
    fun lazyItemLoaderAndExploreViewModel_doNotCrashOnSynchronousOfflineFastFail() = runBlocking {
        // Reproduces Dispatchers.Main.immediate + synchronous offline fast-fail crash where
        // a naive `lateinit var job: Job` throws UninitializedPropertyAccessException inside finally.
        val unconfinedScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined
        )
        val loader = app.kurozora.core.items.LazyItemLoader<String>(
            scope = unconfinedScope,
            fetchByIds = { emptyMap() },
            itemId = { it },
            debounceMillis = 0L,
        )
        loader.requestMany(listOf("1", "2", "3"), immediate = true)
        delay(50L)
        assertTrue(loader.loadingIds.value.isEmpty())
        loader.clear()

        val offlineKit = KurozoraKit.Builder()
            .isOnline { false }
            .mockMode {
                latencyMs = 0L
                jitterMs = 0L
            }
            .build()
        val exploreVm = ExploreViewModel(
            kurozoraKit = offlineKit,
            itemBatchFetcher = ItemBatchFetcher(offlineKit),
        )
        exploreVm.fetchItemDetail("cat-1", "show-1", app.kurozora.ui.screens.explore.ItemType.Show)
        delay(250L)
        assertTrue(exploreVm.uiState.value.categoryItems.isEmpty())
        cancelAll(exploreVm)
    }
}
