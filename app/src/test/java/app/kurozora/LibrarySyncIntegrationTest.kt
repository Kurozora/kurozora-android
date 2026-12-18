package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.outbox.LibraryOutboxOperationType
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.local.sync.LibraryImportProgress
import app.kurozora.core.local.sync.LibraryRealtimeBridge
import app.kurozora.core.local.sync.LibrarySyncEngine
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.KurozoraMockConfig
import kurozorakit.core.mock.KurozoraMockState
import kurozorakit.data.enums.KKLibrary
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/**
 * End-to-end pure-JVM integration tests for Faz E (`KurozoraLocal` Room SSOT, [UserActionHandler],
 * [LibraryViewModel], [SettingsViewModel], [KurozoraAppState], [AccountManager], and
 * [LibraryRealtimeBridge]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibrarySyncIntegrationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val accountA = "1001"
    private val accountB = "2002"

    private fun newMockKit(
        state: KurozoraMockState = KurozoraMockState(),
        isOnline: () -> Boolean = { true },
        configure: KurozoraMockConfig.() -> Unit = {},
    ): KurozoraKit = KurozoraKit.Builder()
        .isOnline(isOnline)
        .mockMode {
            this.state = state
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            configure()
        }
        .build()

    private fun seedTrackable(
        id: String,
        title: String,
        kindRaw: Int = KKLibrary.Kind.SHOWS.value,
        mediaTypeName: String = "TV",
        genres: List<String> = emptyList(),
    ): LocalTrackableEntity = LocalTrackableEntity(
        kindRaw = kindRaw,
        trackableId = id,
        slug = title.lowercase().replace(" ", "-"),
        title = title,
        sortTitle = LocalTrackableEntity.normalizedSortTitle(title),
        mediaTypeName = mediaTypeName,
        genresJson = LocalTrackableEntity.encodeGenres(genres),
        updatedAtEpoch = 1_700_000_000L,
    )

    private suspend fun awaitCondition(
        timeoutMs: Long = 3_000L,
        pollMs: Long = 10L,
        predicate: () -> Boolean,
    ) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                delay(pollMs)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. UserActionHandler zero-double-queue & idempotent unwatch
    // -------------------------------------------------------------------------

    @Test
    fun userActionHandler_zeroDoubleQueueOnlineMirrorOfflineOutboxOnlyAndIdempotentUnwatch() = runBlocking {
        val onlineFlag = AtomicBoolean(true)
        val mockState = KurozoraMockState()
        val kit = newMockKit(state = mockState, isOnline = { onlineFlag.get() })

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        accountManager.addAccount(AccountUser(id = accountA, token = "tok-a", username = "Luffy", userJson = ""))
        val legacyQueue = OfflineActionQueue(accountManager)

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        val handler = UserActionHandler(
            kurozoraKit = kit,
            offlineActionQueue = legacyQueue,
            libraryOutbox = outbox,
            libraryStore = libraryStore,
            watchedEpisodesStore = watchedStore,
            activeAccountIdProvider = { accountManager.activeAccount.value?.id },
        )

        val show1 = mockState.shows[0].id
        val show2 = mockState.shows[1].id
        val ep1 = mockState.episodes[0].id
        val ep2 = mockState.episodes[1].id
        mockState.library.remove(KKLibrary.Kind.SHOWS.value to show1)
        mockState.library.remove(KKLibrary.Kind.SHOWS.value to show2)
        mockState.watchedEpisodeIds.add(ep2)
        mockState.recordedRequests.clear()

        // 1a. Online updateLibraryStatus mirrors directly to LibraryStore with 0 items in both queues.
        val onlineRes = handler.updateLibraryStatus(
            itemId = show1,
            newStatus = KKLibrary.Status.INPROGRESS,
            kind = KKLibrary.Kind.SHOWS,
            seedTrackable = seedTrackable(show1, "Online Show 1"),
        )
        assertTrue("Expected online updateLibraryStatus to succeed", onlineRes is Result.Success)
        assertEquals(
            KKLibrary.Status.INPROGRESS.value,
            libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, show1)?.status,
        )
        assertTrue("Legacy OfflineActionQueue must stay empty on online success", legacyQueue.load().isEmpty())
        assertEquals("LibraryOutbox must stay empty on online success", 0, outbox.pendingCount(accountA))

        // 1b. Offline mutations enqueue ONLY into LibraryOutbox (legacy OfflineActionQueue stays EMPTY).
        onlineFlag.set(false)

        val offStatus = handler.updateLibraryStatus(
            itemId = show2,
            newStatus = KKLibrary.Status.PLANNING,
            kind = KKLibrary.Kind.SHOWS,
            seedTrackable = seedTrackable(show2, "Offline Show 2"),
        )
        assertTrue(offStatus is Result.Error)

        val offFav = handler.updateFavorite(
            itemId = show2,
            kind = KKLibrary.Kind.SHOWS,
            isFavorited = true,
        )
        assertTrue(offFav is Result.Error)

        val offRem = handler.updateReminder(
            itemId = show2,
            kind = KKLibrary.Kind.SHOWS,
            isReminded = true,
            seedTrackable = seedTrackable(show2, "Offline Show 2"),
        )
        assertTrue(offRem is Result.Error)

        val offEp = handler.toggleEpisodeWatched(
            episodeId = ep1,
            desiredWatched = true,
            showId = show2,
            baseServerWatched = false,
        )
        assertTrue(offEp is Result.Error)

        assertTrue("Legacy OfflineActionQueue must remain completely EMPTY when LibraryOutbox is wired", legacyQueue.load().isEmpty())
        assertEquals(0, legacyQueue.pendingCount.value)

        val queuedOps = gateway.getOutboxOperations(accountA)
        val opTypes = queuedOps.map { it.operationTypeRaw }.toSet()
        assertEquals(4, queuedOps.size)
        assertTrue(LibraryOutboxOperationType.SET_STATUS.rawValue in opTypes)
        assertTrue(LibraryOutboxOperationType.SET_FAVORITE.rawValue in opTypes)
        assertTrue(LibraryOutboxOperationType.SET_REMINDER.rawValue in opTypes)
        assertTrue(LibraryOutboxOperationType.SET_EPISODE_WATCH_STATUS.rawValue in opTypes)

        // Optimistic overlays should be immediately visible in LibraryStore & WatchedEpisodesStore
        val show2Overlay = libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, show2)
        assertNotNull(show2Overlay)
        assertEquals(KKLibrary.Status.PLANNING.value, show2Overlay!!.status)
        assertTrue(show2Overlay.isFavorited)
        assertTrue(show2Overlay.isReminded)
        assertEquals(true, watchedStore.isWatched(accountA, ep1))

        // 1c. Online toggleEpisodeWatched(desiredWatched = false) invokes DELETE /v1/episodes/{id}/watched
        //     and persists false in WatchedEpisodesStore.
        onlineFlag.set(true)
        mockState.recordedRequests.clear()

        val unwatchRes = handler.toggleEpisodeWatched(
            episodeId = ep2,
            desiredWatched = false,
            showId = show1,
            baseServerWatched = true,
        )
        assertTrue("Expected unwatch to succeed", unwatchRes is Result.Success)
        val deleteReq = mockState.recordedRequests.firstOrNull {
            it.method == "DELETE" && it.path == "episodes/$ep2/watched"
        }
        assertNotNull("Expected DELETE episodes/$ep2/watched to be called", deleteReq)
        assertFalse("Mock state should mark episode unwatched", ep2 in mockState.watchedEpisodeIds)
        assertEquals(false, watchedStore.isWatched(accountA, ep2))
        assertTrue("Legacy OfflineActionQueue must still be empty", legacyQueue.load().isEmpty())
    }

    // -------------------------------------------------------------------------
    // 2. LibraryViewModel SSOT local-first search, sort, sync & Hide/Rewatch
    // -------------------------------------------------------------------------

    @Test
    fun libraryViewModel_localFirstSyncOfflineSearchSortAndHideRewatchMutations() = runBlocking {
        val onlineFlag = AtomicBoolean(true)
        val mockState = KurozoraMockState()
        val kit = newMockKit(state = mockState, isOnline = { onlineFlag.get() })

        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        accountManager.addAccount(AccountUser(id = accountA, token = "tok-a", username = "Zoro", userJson = ""))
        val legacyQueue = OfflineActionQueue(accountManager)

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)
        val syncEngine = LibrarySyncEngine(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            outbox = outbox,
            activeAccountIdProvider = { accountManager.activeAccount.value?.id },
        )
        val actionHandler = UserActionHandler(
            kurozoraKit = kit,
            offlineActionQueue = legacyQueue,
            libraryOutbox = outbox,
            libraryStore = libraryStore,
            watchedEpisodesStore = watchedStore,
            activeAccountIdProvider = { accountManager.activeAccount.value?.id },
        )
        val realtimeBridge = LibraryRealtimeBridge(kit, syncEngine, importClearDelayMs = 0L)

        val vm = LibraryViewModel(
            kurozoraKit = kit,
            userActionHandler = actionHandler,
            accountManager = accountManager,
            libraryStore = libraryStore,
            libraryOutbox = outbox,
            librarySyncEngine = syncEngine,
            libraryRealtimeBridge = realtimeBridge,
        )

        // 2a. triggerSync() syncs from KurozoraKit.mock() into LibraryStore, populates showsPage,
        //     mediaTypeBreakdown, and real lastSyncedAtEpoch.
        vm.triggerSync()
        awaitCondition {
            val s = vm.state.value
            s.isServingLocalStore &&
                s.showsPage.items.isNotEmpty() &&
                s.lastSyncedAtEpoch != null &&
                !s.isSyncingLocal
        }

        val syncedState = vm.state.value
        assertTrue("Expected showsPage to be populated from LibraryStore", syncedState.showsPage.items.isNotEmpty())
        assertTrue("Expected mediaTypeBreakdown to be populated", syncedState.mediaTypeBreakdown.isNotEmpty())
        assertNotNull("Expected real lastSyncedAtEpoch after sync", syncedState.lastSyncedAtEpoch)
        assertTrue(syncedState.lastSyncedAtEpoch!! > 0L)

        // Seed 3 known shows directly into LibraryStore for deterministic offline search & alphabetical sort.
        libraryStore.applyStatus(
            accountId = accountA,
            kindRaw = KKLibrary.Kind.SHOWS.value,
            trackableId = "loc-z",
            status = KKLibrary.Status.INPROGRESS.value,
            seedTrackable = seedTrackable("loc-z", "Zeta Gundam Chronicles", mediaTypeName = "TV"),
        )
        libraryStore.applyStatus(
            accountId = accountA,
            kindRaw = KKLibrary.Kind.SHOWS.value,
            trackableId = "loc-a",
            status = KKLibrary.Status.INPROGRESS.value,
            seedTrackable = seedTrackable("loc-a", "Alpha Starburst", mediaTypeName = "Movie"),
        )
        libraryStore.applyStatus(
            accountId = accountA,
            kindRaw = KKLibrary.Kind.SHOWS.value,
            trackableId = "loc-m",
            status = KKLibrary.Status.INPROGRESS.value,
            seedTrackable = seedTrackable("loc-m", "Midgard Nebula", mediaTypeName = "OVA"),
        )

        // 2b. Offline local sorting & local search run from LibraryStore with ZERO network calls!
        onlineFlag.set(false)
        mockState.recordedRequests.clear()

        vm.selectSort(KKLibrary.SortType.ALPHABETICALLY, KKLibrary.Option.ASCENDING)
        awaitCondition {
            val ids = vm.state.value.showsPage.items.map { it.id }
            val idxA = ids.indexOf("loc-a")
            val idxM = ids.indexOf("loc-m")
            val idxZ = ids.indexOf("loc-z")
            vm.state.value.sortType == KKLibrary.SortType.ALPHABETICALLY &&
                vm.state.value.sortOption == KKLibrary.Option.ASCENDING &&
                idxA >= 0 && idxM > idxA && idxZ > idxM
        }
        assertTrue("Offline local sorting must make 0 network requests", mockState.recordedRequests.isEmpty())

        val sortedTitles = vm.state.value.showsPage.items.map { it.attributes.title }
        val sortedSublist = sortedTitles.filter { it in setOf("Alpha Starburst", "Midgard Nebula", "Zeta Gundam Chronicles") }
        assertEquals(
            listOf("Alpha Starburst", "Midgard Nebula", "Zeta Gundam Chronicles"),
            sortedSublist,
        )

        vm.updateQuery("Nebula")
        mainDispatcherRule.dispatcher.scheduler.advanceTimeBy(100L)
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
        awaitCondition {
            val items = vm.state.value.showsPage.items
            items.size == 1 && items.first().id == "loc-m"
        }
        assertTrue("Offline local search must make 0 network requests", mockState.recordedRequests.isEmpty())
        assertEquals("Midgard Nebula", vm.state.value.showsPage.items.single().attributes.title)

        // 2c. toggleItemHidden & updateRewatchCount mutate LibraryStore cleanly (test online path).
        onlineFlag.set(true)
        val targetId = syncedState.showsPage.items.first().id
        val initialOverlay = libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, targetId)
        assertNotNull(initialOverlay)
        val initialHidden = initialOverlay!!.isHidden
        val nextHidden = !initialHidden
        val nextRewatchCount = initialOverlay.rewatchCount + 3

        vm.toggleItemHidden(itemId = targetId, kind = KKLibrary.Kind.SHOWS, currentlyHidden = initialHidden)
        awaitCondition {
            libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, targetId)?.isHidden == nextHidden
        }
        assertEquals(nextHidden, libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, targetId)?.isHidden)

        vm.updateRewatchCount(itemId = targetId, kind = KKLibrary.Kind.SHOWS, rewatchCount = nextRewatchCount)
        awaitCondition {
            libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, targetId)?.rewatchCount == nextRewatchCount
        }
        assertEquals(nextRewatchCount, libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, targetId)?.rewatchCount)
    }

    // -------------------------------------------------------------------------
    // 3. SettingsViewModel.clearLibraryViaKit local wipe (kind-scoped)
    // -------------------------------------------------------------------------

    @Test
    fun settingsViewModel_clearLibraryViaKitWipesStoreAndOutboxForKindOnly() = runBlocking {
        val mockState = KurozoraMockState()
        val kit = newMockKit(state = mockState)

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val accountManager = AccountManager(settingsManager)
        accountManager.addAccount(AccountUser(id = accountA, token = "tok-a", username = "Nami", userJson = ""))

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        // Seed both Anime (SHOWS) and Manga (LITERATURES) in LibraryStore and LibraryOutbox
        outbox.enqueueSetStatus(
            accountId = accountA,
            kind = KKLibrary.Kind.SHOWS,
            trackableId = "show-101",
            status = KKLibrary.Status.INPROGRESS,
            seedTrackable = seedTrackable("show-101", "Anime To Wipe", KKLibrary.Kind.SHOWS.value),
        )
        outbox.enqueueSetStatus(
            accountId = accountA,
            kind = KKLibrary.Kind.LITERATURES,
            trackableId = "lit-202",
            status = KKLibrary.Status.INPROGRESS,
            seedTrackable = seedTrackable("lit-202", "Manga To Keep", KKLibrary.Kind.LITERATURES.value),
        )
        assertEquals(2, outbox.pendingCount(accountA))
        assertNotNull(libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, "show-101"))
        assertNotNull(libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.LITERATURES.value, "lit-202"))

        val settingsVm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
            libraryStore = libraryStore,
            libraryOutbox = outbox,
        )

        settingsVm.selectDeleteLibraryKind("Anime")
        mockState.recordedRequests.clear()

        var clearedKind: KKLibrary.Kind? = null
        settingsVm.clearLibraryViaKit(password = "secret123") { kind ->
            clearedKind = kind
        }

        awaitCondition { clearedKind == KKLibrary.Kind.SHOWS && !settingsVm.state.value.isDangerActionLoading }

        // Verify server DELETE /v1/me/library/clear was invoked
        val clearReq = mockState.recordedRequests.firstOrNull {
            it.method == "DELETE" && it.path == "me/library/clear"
        }
        assertNotNull("Expected DELETE me/library/clear to be called", clearReq)

        // SHOWS store & outbox for accountA must be completely empty
        assertNull(libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, "show-101"))
        assertTrue(gateway.getEntriesByKind(accountA, KKLibrary.Kind.SHOWS.value).isEmpty())
        assertTrue(
            gateway.getOutboxOperations(accountA).none { it.kindRaw == KKLibrary.Kind.SHOWS.value },
        )

        // LITERATURES store & outbox for accountA must remain intact
        assertNotNull(libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.LITERATURES.value, "lit-202"))
        assertEquals(1, gateway.getEntriesByKind(accountA, KKLibrary.Kind.LITERATURES.value).size)
        assertEquals(1, outbox.pendingCount(accountA))
        assertEquals(1, settingsVm.state.value.pendingOfflineActionsCount)
    }

    // -------------------------------------------------------------------------
    // 4. KurozoraAppState overlay sync & AccountManager.removeAccount isolation
    // -------------------------------------------------------------------------

    @Test
    fun appStateOverlaySyncAndAccountRemovalIsolation() = runBlocking {
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val kit = newMockKit()
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val removedAccountIds = mutableListOf<String>()
        val accountManager = AccountManager(settingsManager)
        accountManager.setOnAccountRemovedListener { removedId ->
            removedAccountIds += removedId
            runBlocking {
                libraryStore.clearAccount(removedId)
                outbox.clearAccount(removedId)
                watchedStore.clearAccount(removedId)
            }
        }

        accountManager.addAccount(AccountUser(id = accountA, token = "tok-a", username = "UserA", userJson = ""))
        accountManager.addAccount(AccountUser(id = accountB, token = "tok-b", username = "UserB", userJson = ""))
        accountManager.switchAccount(accountA)

        // Seed distinct library entries, outbox ops, and watched episodes for Account A and Account B
        libraryStore.applyStatus(accountA, KKLibrary.Kind.SHOWS.value, "show-a", KKLibrary.Status.INPROGRESS.value)
        libraryStore.applyFavorite(accountA, KKLibrary.Kind.SHOWS.value, "show-a", isFavorited = true)
        libraryStore.applyReminder(accountA, KKLibrary.Kind.SHOWS.value, "show-a", isReminded = true)
        outbox.enqueueSetStatus(accountA, KKLibrary.Kind.SHOWS, "show-a-pending", KKLibrary.Status.PLANNING)
        watchedStore.setWatched(accountA, episodeId = "ep-a-1", showId = "show-a", isWatched = true)

        libraryStore.applyStatus(accountB, KKLibrary.Kind.SHOWS.value, "show-b", KKLibrary.Status.COMPLETED.value)
        libraryStore.applyFavorite(accountB, KKLibrary.Kind.SHOWS.value, "show-b", isFavorited = true)
        libraryStore.applyReminder(accountB, KKLibrary.Kind.SHOWS.value, "show-b", isReminded = true)
        outbox.enqueueSetStatus(accountB, KKLibrary.Kind.SHOWS, "show-b-pending", KKLibrary.Status.ONHOLD)
        watchedStore.setWatched(accountB, episodeId = "ep-b-1", showId = "show-b", isWatched = true)

        // Hydrate KurozoraAppState for active Account A
        val appState = KurozoraAppState(initialAuthenticated = true, accountManager = accountManager)
        assertEquals(accountA, appState.currentUserId)

        appState.syncFromLocalLibraryOverlays(accountA, libraryStore.overlayCache.value)
        appState.syncFromLocalWatchedEpisodes(accountA, watchedStore.watchedMap.value)

        // Active Account A values are hydrated
        assertEquals(KKLibrary.Status.INPROGRESS, appState.getLibraryStatus(KKLibrary.Kind.SHOWS, "show-a"))
        assertTrue(appState.isFavorited("show-a"))
        assertTrue(appState.isReminded("show-a"))
        assertEquals(true, appState.watchedEpisodes["ep-a-1"])

        // Other Account B values are NOT hydrated into Account A's AppState
        assertEquals(KKLibrary.Status.NONE, appState.getLibraryStatus(KKLibrary.Kind.SHOWS, "show-b"))
        assertFalse(appState.isFavorited("show-b"))
        assertFalse(appState.isReminded("show-b"))
        assertNull(appState.watchedEpisodes["ep-b-1"])

        // Even calling sync with Account B's id while Account A is active must be ignored
        appState.syncFromLocalLibraryOverlays(accountB, libraryStore.overlayCache.value)
        appState.syncFromLocalWatchedEpisodes(accountB, watchedStore.watchedMap.value)
        assertEquals(KKLibrary.Status.NONE, appState.getLibraryStatus(KKLibrary.Kind.SHOWS, "show-b"))
        assertNull(appState.watchedEpisodes["ep-b-1"])

        // Removing Account A invokes the removal listener and wipes ONLY Account A's local data
        accountManager.removeAccount(accountA)

        assertEquals(listOf(accountA), removedAccountIds)
        assertTrue(gateway.getEntriesForAccount(accountA).isEmpty())
        assertEquals(0, outbox.pendingCount(accountA))
        assertNull(libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, "show-a"))
        assertNull(watchedStore.isWatched(accountA, "ep-a-1"))

        // Account B remains 100% untouched
        assertEquals(
            KKLibrary.Status.COMPLETED.value,
            libraryStore.effectiveLibrary(accountB, KKLibrary.Kind.SHOWS.value, "show-b")?.status,
        )
        assertEquals(true, libraryStore.effectiveLibrary(accountB, KKLibrary.Kind.SHOWS.value, "show-b")?.isFavorited)
        assertEquals(1, outbox.pendingCount(accountB))
        assertEquals(true, watchedStore.isWatched(accountB, "ep-b-1"))
    }

    // -------------------------------------------------------------------------
    // 5. LibraryRealtimeBridge echo suppression & import progress
    // -------------------------------------------------------------------------

    @Test
    fun libraryRealtimeBridge_echoSuppressionRemotePullAndImportProgressLifecycle() = runBlocking {
        val mockState = KurozoraMockState()
        val kit = newMockKit(state = mockState)
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)
        val engine = LibrarySyncEngine(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            outbox = outbox,
            activeAccountIdProvider = { accountA },
        )
        val bridge = LibraryRealtimeBridge(
            kurozoraKit = kit,
            librarySyncEngine = engine,
            importClearDelayMs = 0L,
        )

        // Establish initial synced baseline & persisted local state version
        val initialSync = engine.syncAll(accountA)
        assertTrue(initialSync.succeeded)
        val localVersion = gateway.getLastServerStateVersion(accountA)
        assertNotNull(localVersion)

        // 5a. Echo suppression: version <= localVersion makes 0 extra sync calls
        mockState.recordedRequests.clear()
        val sameVersionRes = bridge.onUserStateChanged(accountA, stateVersion = localVersion!!)
        val lowerVersionRes = bridge.onUserStateChanged(accountA, stateVersion = (localVersion - 1L).coerceAtLeast(0L))
        assertNull("stateVersion == localVersion must be ignored", sameVersionRes)
        assertNull("stateVersion < localVersion must be ignored", lowerVersionRes)
        assertTrue("Echo suppression must trigger 0 HTTP requests", mockState.recordedRequests.isEmpty())

        // 5b. Remote change bumps server version > localVersion -> bridge pulls change into LibraryStore
        val newShowId = mockState.shows.firstOrNull { (KKLibrary.Kind.SHOWS.value to it.id) !in mockState.library }?.id
            ?: mockState.shows.last().id
        mockState.library.remove(KKLibrary.Kind.SHOWS.value to newShowId)
        val addRes = kit.user().addToLibrary(KKLibrary.Kind.SHOWS, KKLibrary.Status.COMPLETED, listOf(newShowId))
        assertTrue(addRes is Result.Success)
        val remoteVersion = mockState.stateVersion
        assertTrue("Remote mutation should advance server stateVersion", remoteVersion > localVersion)

        val pullRes = bridge.onUserStateChanged(accountA, stateVersion = remoteVersion)
        assertNotNull("Higher version must trigger delta sync", pullRes)
        assertTrue(pullRes!!.succeeded)
        assertEquals(
            KKLibrary.Status.COMPLETED.value,
            libraryStore.effectiveLibrary(accountA, KKLibrary.Kind.SHOWS.value, newShowId)?.status,
        )
        assertEquals(remoteVersion, gateway.getLastServerStateVersion(accountA))

        // 5c. Import progress: 5/10 -> fraction 0.5f; 10/10 -> triggers sync and clears progress cleanly
        mockState.recordedRequests.clear()

        bridge.onImportProgressed(
            processedCount = 5,
            totalCount = 10,
            accountId = accountA,
            scope = this,
        )
        val midProgress = bridge.importProgress.value
        assertEquals(LibraryImportProgress(5, 10), midProgress)
        assertEquals(0.5f, midProgress!!.fraction, 0.0001f)
        assertTrue("In-progress import must not trigger final sync yet", mockState.recordedRequests.isEmpty())

        bridge.onImportProgressed(
            processedCount = 10,
            totalCount = 10,
            accountId = accountA,
            scope = this,
        )
        awaitCondition {
            bridge.importProgress.value == null &&
                mockState.recordedRequests.any { it.method == "POST" && it.path == "me/library/sync" }
        }
        assertNull("Import progress must clear cleanly after completion sync", bridge.importProgress.value)
        assertTrue(
            "Completing import (10/10) must trigger POST me/library/sync",
            mockState.recordedRequests.any { it.method == "POST" && it.path == "me/library/sync" },
        )
    }
}
