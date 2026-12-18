package app.kurozora

import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.local.db.LocalLibraryEntryEntity
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.outbox.LibraryOutboxOperationType
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.local.sync.LibrarySyncEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.KurozoraMockConfig
import kurozorakit.core.mock.KurozoraMockState
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.library.LibrarySyncEntry
import kurozorakit.data.models.library.LibrarySyncResponse
import kurozorakit.data.models.library.LibrarySyncStreamState
import kurozorakit.data.models.library.LibrarySyncTrackable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class KurozoraLocalSyncAndOutboxTest {

    private val accountA = "acc-user-A"
    private val accountB = "acc-user-B"
    private val showsKind = KKLibrary.Kind.SHOWS
    private val json = Json { encodeDefaults = true }

    private fun seedTrackable(id: String, title: String = "Show $id"): LocalTrackableEntity =
        LocalTrackableEntity(
            kindRaw = showsKind.value,
            trackableId = id,
            slug = "show-$id",
            title = title,
            sortTitle = LocalTrackableEntity.normalizedSortTitle(title),
            updatedAtEpoch = 1_700_000_000L,
        )

    private fun newMockKit(
        state: KurozoraMockState = KurozoraMockState(),
        configure: KurozoraMockConfig.() -> Unit = {},
    ): Pair<KurozoraKit, KurozoraMockConfig> {
        lateinit var capturedConfig: KurozoraMockConfig
        val kit = KurozoraKit.mock {
            this.state = state
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            configure()
            capturedConfig = this
        }
        return kit to capturedConfig
    }

    // -------------------------------------------------------------------------
    // 1. Causality preservation: Add(PLANNING) -> Favorite(true) -> Update(WATCHING)
    // -------------------------------------------------------------------------

    @Test
    fun causalityPreservation_addThenFavoriteThenUpdateSendsSetStatusBeforeFavoriteWithLatestStatus() = runBlocking {
        val mockState = KurozoraMockState()
        val (kit, _) = newMockKit(mockState)
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        val showId = mockState.shows.last().id
        mockState.library.remove(showsKind.value to showId)
        mockState.favorites.remove(showsKind.value to showId)
        mockState.recordedRequests.clear()

        // Enqueue: Add(PLANNING) -> Favorite(true) -> Update(INPROGRESS / WATCHING)
        outbox.enqueueSetStatus(accountA, showsKind, showId, KKLibrary.Status.PLANNING, seedTrackable(showId))
        outbox.enqueueSetFavorite(accountA, showsKind, showId, isFavorited = true)
        outbox.enqueueSetStatus(accountA, showsKind, showId, KKLibrary.Status.INPROGRESS)

        // Coalescing must keep exactly 2 pending ops (SET_STATUS + SET_FAVORITE), with SET_STATUS older.
        val queued = gateway.getOutboxOperations(accountA)
        assertEquals(2, queued.size)
        val statusOp = queued.first { it.operationTypeRaw == LibraryOutboxOperationType.SET_STATUS.rawValue }
        val favOp = queued.first { it.operationTypeRaw == LibraryOutboxOperationType.SET_FAVORITE.rawValue }
        assertTrue(
            "SET_STATUS must keep its original earlier createdAtEpochMs",
            statusOp.createdAtEpochMs < favOp.createdAtEpochMs,
        )

        val flushResult = outbox.flush(accountA)
        assertEquals(2, flushResult.sentCount)
        assertEquals(0, flushResult.remainingCount)
        assertFalse(flushResult.needsReconcile)

        val libraryPostIdx = mockState.recordedRequests.indexOfFirst {
            it.method == "POST" && it.path == "me/library"
        }
        val favoritesPostIdx = mockState.recordedRequests.indexOfFirst {
            it.method == "POST" && it.path == "me/favorites"
        }
        assertTrue("Expected POST me/library to be called", libraryPostIdx >= 0)
        assertTrue("Expected POST me/favorites to be called", favoritesPostIdx >= 0)
        assertTrue(
            "POST me/library (SET_STATUS) must execute BEFORE POST me/favorites (SET_FAVORITE)",
            libraryPostIdx < favoritesPostIdx,
        )

        val statusReq = mockState.recordedRequests[libraryPostIdx]
        assertEquals(KKLibrary.Status.INPROGRESS.sectionValue, statusReq.formParam("status"))
        assertEquals(KKLibrary.Status.INPROGRESS, mockState.library[showsKind.value to showId]?.status)
        assertTrue((showsKind.value to showId) in mockState.favorites)
    }

    // -------------------------------------------------------------------------
    // 2. Local-only cancel: offline Add + offline Remove -> 0 outbox ops, 0 HTTP calls
    // -------------------------------------------------------------------------

    @Test
    fun localOnlyCancel_offlineAddFollowedByOfflineRemoveMakesZeroHttpRequests() = runBlocking {
        val mockState = KurozoraMockState()
        val (kit, _) = newMockKit(mockState)
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        var notifyCalls = 0
        val outbox = LibraryOutbox(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            watchedEpisodesStore = watchedStore,
            onOperationsEnqueued = { notifyCalls++ },
        )

        val showId = "9999"
        mockState.recordedRequests.clear()

        outbox.enqueueSetStatus(accountA, showsKind, showId, KKLibrary.Status.PLANNING, seedTrackable(showId))
        outbox.enqueueSetFavorite(accountA, showsKind, showId, isFavorited = true)
        assertEquals(2, outbox.pendingCount(accountA))
        assertNotNull(libraryStore.effectiveLibrary(accountA, showsKind.value, showId))
        val notifyCountBeforeRemove = notifyCalls

        // Removing a local-only placeholder cancels everything cleanly without queueing REMOVE.
        outbox.enqueueRemove(accountA, showsKind, showId)
        assertEquals(0, outbox.pendingCount(accountA))
        assertNull(libraryStore.effectiveLibrary(accountA, showsKind.value, showId))
        assertEquals("Local-only remove must not trigger background flush scheduling", notifyCountBeforeRemove, notifyCalls)

        val flushResult = outbox.flush(accountA)
        assertEquals(0, flushResult.sentCount)
        assertEquals(0, flushResult.remainingCount)
        assertTrue("Expected 0 HTTP requests for local-only add+remove", mockState.recordedRequests.isEmpty())
    }

    // -------------------------------------------------------------------------
    // 3. Idempotent episode watch status
    // -------------------------------------------------------------------------

    @Test
    fun idempotentEpisodeWatch_toggleBackCancelsToZeroHttpAndClearUsesDelete() = runBlocking {
        val mockState = KurozoraMockState()
        val (kit, _) = newMockKit(mockState)
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        val ep1 = mockState.episodes.first().id
        val ep2 = mockState.episodes.last().id
        mockState.watchedEpisodeIds.remove(ep1)
        mockState.watchedEpisodeIds.add(ep2)
        mockState.recordedRequests.clear()

        // Case A: base=false -> desired=true -> desired=false => 0 pending ops, 0 HTTP calls
        outbox.enqueueSetEpisodeWatchStatus(
            accountId = accountA,
            episodeId = ep1,
            showId = "1",
            baseServerWatched = false,
            desiredWatched = true,
        )
        assertEquals(1, outbox.pendingCount(accountA))
        assertEquals(true, watchedStore.isWatched(accountA, ep1))

        outbox.enqueueSetEpisodeWatchStatus(
            accountId = accountA,
            episodeId = ep1,
            showId = "1",
            baseServerWatched = true, // Even if caller passes optimistic base, outbox preserves originalBase=false!
            desiredWatched = false,
        )
        assertEquals(0, outbox.pendingCount(accountA))
        assertEquals(false, watchedStore.isWatched(accountA, ep1))

        val noOpFlush = outbox.flush(accountA)
        assertEquals(0, noOpFlush.sentCount)
        assertTrue("Cancelled episode toggle must send 0 HTTP requests", mockState.recordedRequests.isEmpty())

        // Case B: base=true -> desired=false => DELETE /v1/episodes/{id}/watched
        outbox.enqueueSetEpisodeWatchStatus(
            accountId = accountA,
            episodeId = ep2,
            showId = "1",
            baseServerWatched = true,
            desiredWatched = false,
        )
        assertEquals(1, outbox.pendingCount(accountA))
        assertEquals(false, watchedStore.isWatched(accountA, ep2))

        val deleteFlush = outbox.flush(accountA)
        assertEquals(1, deleteFlush.sentCount)
        assertEquals(0, deleteFlush.remainingCount)

        val deleteReq = mockState.recordedRequests.firstOrNull {
            it.method == "DELETE" && it.path == "episodes/$ep2/watched"
        }
        assertNotNull("Expected DELETE episodes/$ep2/watched to be called", deleteReq)
        assertFalse("Mock state should reflect unwatched episode", ep2 in mockState.watchedEpisodeIds)
    }

    // -------------------------------------------------------------------------
    // 4. Batch 4xx single-item fallback isolation
    // -------------------------------------------------------------------------

    @Test
    fun batch4xxSingleItemFallback_persistsValidItemsDropsInvalidAndSetsNeedsReconcile() = runBlocking {
        val mockState = KurozoraMockState()
        val validId1 = mockState.shows[0].id
        val validId2 = mockState.shows[1].id
        val invalidId = "invalid-show-422"

        mockState.library.remove(showsKind.value to validId1)
        mockState.library.remove(showsKind.value to validId2)

        val batchCalls = mutableListOf<List<String>>()
        val (kit, _) = newMockKit(mockState) {
            onRoute("me/library") { req, state ->
                if (req.method == "POST" && req.path == "me/library") {
                    val modelIds = req.formParam("model_ids")
                        .orEmpty()
                        .split(",")
                        .filter { it.isNotBlank() }
                    batchCalls += modelIds
                    if (invalidId in modelIds) {
                        MockRouteResponse(
                            statusCode = 422,
                            body = """{"errors":[{"id":422,"status":422,"title":"Unprocessable Entity","detail":"Invalid show ID"}]}""",
                        )
                    } else {
                        val rawStatus = req.formParam("status").orEmpty()
                        val statusEnum = KKLibrary.Status.entries.find {
                            it.sectionValue.equals(rawStatus, ignoreCase = true) ||
                                it.value.toString() == rawStatus
                        } ?: KKLibrary.Status.PLANNING
                        modelIds.forEach { id ->
                            state.library[showsKind.value to id] =
                                kurozorakit.core.mock.MockLibraryEntry(showsKind.value, id, statusEnum)
                        }
                        MockRouteResponse(
                            statusCode = 200,
                            body = """{"data":{"attributes":{"status":${statusEnum.value}}}}""",
                        )
                    }
                } else {
                    MockRouteResponse(statusCode = 200, body = "{}")
                }
            }
        }

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        outbox.enqueueSetStatus(accountA, showsKind, validId1, KKLibrary.Status.COMPLETED)
        outbox.enqueueSetStatus(accountA, showsKind, invalidId, KKLibrary.Status.COMPLETED)
        outbox.enqueueSetStatus(accountA, showsKind, validId2, KKLibrary.Status.COMPLETED)

        val flushResult = outbox.flush(accountA)

        // First call should have been the 3-item batch, then 3 single-item retries.
        assertEquals(4, batchCalls.size)
        assertEquals(3, batchCalls[0].size)
        assertEquals(listOf(validId1), batchCalls[1])
        assertEquals(listOf(invalidId), batchCalls[2])
        assertEquals(listOf(validId2), batchCalls[3])

        assertEquals(2, flushResult.sentCount)
        assertEquals(0, flushResult.remainingCount)
        assertTrue("Dropping a library-mutating op on 4xx must set needsReconcile=true", flushResult.needsReconcile)
        assertEquals(KKLibrary.Status.COMPLETED, mockState.library[showsKind.value to validId1]?.status)
        assertEquals(KKLibrary.Status.COMPLETED, mockState.library[showsKind.value to validId2]?.status)
        assertNull(mockState.library[showsKind.value to invalidId])
    }

    // -------------------------------------------------------------------------
    // 5. Persistent HTTP 429 Retry-After throttle & HTTP 401 pause
    // -------------------------------------------------------------------------

    @Test
    fun rateLimit429_persistsThrottleAcrossOutboxInstancesConsumesZeroAttemptsAndResumesAfterClockAdvances() = runBlocking {
        val fakeClockMs = AtomicLong(1_700_000_000_000L)
        val return429 = AtomicReference(true)
        val requestCount = AtomicInteger(0)
        val mockState = KurozoraMockState()
        val showId = mockState.shows.first().id

        val (kit, _) = newMockKit(mockState) {
            onRoute("me/library") { req, _ ->
                requestCount.incrementAndGet()
                if (return429.get()) {
                    MockRouteResponse(
                        statusCode = 429,
                        body = """{"message":"Too Many Requests"}""",
                        headers = mapOf("Retry-After" to "45"),
                    )
                } else {
                    val statusInt = req.formParam("status")?.toIntOrNull() ?: KKLibrary.Status.PLANNING.value
                    MockRouteResponse(
                        statusCode = 200,
                        body = """{"data":{"attributes":{"status":$statusInt}}}""",
                    )
                }
            }
        }

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox1 = LibraryOutbox(kit, gateway, libraryStore, watchedStore, clockMs = { fakeClockMs.get() })

        outbox1.enqueueSetStatus(accountA, showsKind, showId, KKLibrary.Status.WATCHING_OR_INPROGRESS)

        val firstFlush = outbox1.flush(accountA)
        val expectedUntil = fakeClockMs.get() + 45_000L
        assertEquals(0, firstFlush.sentCount)
        assertEquals(1, firstFlush.remainingCount)
        assertEquals(expectedUntil, firstFlush.throttledUntilEpochMs)
        assertEquals(1, requestCount.get())

        // 0 attempts consumed on 429!
        val persistedOp = gateway.getOutboxOperations(accountA).single()
        assertEquals(0, persistedOp.attemptCount)

        // Brand-new LibraryOutbox instance sharing the same LocalDatabaseGateway respects persisted throttle!
        val outbox2 = LibraryOutbox(kit, gateway, libraryStore, watchedStore, clockMs = { fakeClockMs.get() })
        fakeClockMs.addAndGet(20_000L) // Still 25s remaining
        val throttledFlush = outbox2.flush(accountA, force = true)
        assertEquals(expectedUntil, throttledFlush.throttledUntilEpochMs)
        assertEquals("Must NOT hit network while persisted 429 throttle is active", 1, requestCount.get())

        // Advance past Retry-After and allow 200 OK
        return429.set(false)
        fakeClockMs.addAndGet(26_000L)
        val resumedFlush = outbox2.flush(accountA)
        assertEquals(1, resumedFlush.sentCount)
        assertEquals(0, resumedFlush.remainingCount)
        assertNull(resumedFlush.throttledUntilEpochMs)
        assertEquals(2, requestCount.get())
    }

    @Test
    fun auth401_pausesFlushConsumesZeroAttemptsAndKeepsUserEditsIntact() = runBlocking {
        val mockState = KurozoraMockState()
        val showId = mockState.shows.first().id
        val (kit, _) = newMockKit(mockState) {
            overrideStatus("me/library", 401)
        }

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore)

        outbox.enqueueSetStatus(accountA, showsKind, showId, KKLibrary.Status.COMPLETED)

        val flushResult = outbox.flush(accountA)
        assertTrue(flushResult.pausedForAuth)
        assertEquals(0, flushResult.sentCount)
        assertEquals(1, flushResult.remainingCount)

        // 0 attempts consumed and optimistic local edit remains intact.
        val op = gateway.getOutboxOperations(accountA).single()
        assertEquals(0, op.attemptCount)
        assertEquals(
            KKLibrary.Status.COMPLETED.value,
            libraryStore.effectiveLibrary(accountA, showsKind.value, showId)?.status,
        )
    }

    // -------------------------------------------------------------------------
    // 6. Full delta sync, tombstones, HTTP 410 recovery, X-State-Version echo suppression
    // -------------------------------------------------------------------------

    @Test
    fun deltaSync_initialPullTombstoneHttp410RecoveryAndStateVersionEchoSuppression() = runBlocking {
        val mockState = KurozoraMockState()
        val (kit, mockConfig) = newMockKit(mockState)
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

        // 6a. Initial full pull hydrates LibraryStore + saves X-State-Version
        val initialResult = engine.syncAll(accountA)
        assertTrue(initialResult.succeeded)
        assertTrue(initialResult.syncedEntries > 0)
        assertTrue(initialResult.syncedTrackables > 0)

        val initialLocalVersion = gateway.getLastServerStateVersion(accountA)
        assertNotNull("Expected X-State-Version to be persisted in sync cursors", initialLocalVersion)
        assertEquals(mockState.stateVersion, initialLocalVersion)

        val seededShowEntry = mockState.library.values.first { it.kind == showsKind.value }
        val targetShowId = seededShowEntry.modelId
        assertNotNull(
            "Initial pull must hydrate LibraryStore overlay",
            libraryStore.effectiveLibrary(accountA, showsKind.value, targetShowId),
        )

        // 6b. Self-mutation echo suppression when incomingVersion <= localVersion
        mockState.recordedRequests.clear()
        val echoResult = engine.serverStateAdvanced(accountA, incomingVersion = initialLocalVersion!!)
        assertNull("Echo state version <= localVersion must be ignored", echoResult)
        assertTrue("Echo suppression must make 0 HTTP calls", mockState.recordedRequests.isEmpty())

        // 6c. Remote deleteFromLibrary creates tombstone -> next delta pull removes local entry
        val removeRes = kit.user().removeFromMyLibrary(showsKind, listOf(targetShowId))
        assertTrue(removeRes is kurozorakit.shared.Result.Success)
        val bumpedVersion = mockState.stateVersion
        assertTrue(bumpedVersion > initialLocalVersion)

        // serverStateAdvanced(version > local) triggers delta pull and deletes tombstoned item locally
        val deltaResult = engine.serverStateAdvanced(accountA, incomingVersion = bumpedVersion)
        assertNotNull("Higher server state version must trigger delta sync", deltaResult)
        assertTrue(deltaResult!!.succeeded)
        assertNull(
            "Tombstoned entry must be removed from LibraryStore after delta pull",
            libraryStore.effectiveLibrary(accountA, showsKind.value, targetShowId),
        )
        assertEquals(bumpedVersion, gateway.getLastServerStateVersion(accountA))

        // 6d. HTTP 410 Gone resets cursors and recovers in a SINGLE syncAll() call!
        mockState.recordedRequests.clear()
        mockConfig.expireNextLibrarySyncCursor = true
        val recoveredResult = engine.syncAll(accountA)
        assertTrue("HTTP 410 Gone must reset cursors and recover within a single syncAll()", recoveredResult.succeeded)
        val syncPosts = mockState.recordedRequests.filter { it.method == "POST" && it.path == "me/library/sync" }
        assertEquals("Expected 1st 410 call + 2nd full recovery call", 2, syncPosts.size)
        assertFalse("Mock one-shot 410 flag should be consumed", mockConfig.expireNextLibrarySyncCursor)
        assertTrue("Recovered full pull must re-populate entries", gateway.getEntriesForAccount(accountA).isNotEmpty())
    }

    // -------------------------------------------------------------------------
    // 7. Cancellation safety: cancelling syncAll mid-flight does NOT deadlock inFlightUsers
    // -------------------------------------------------------------------------

    @Test
    fun cancellationSafety_cancellingMidFlightDoesNotDeadlockSubsequentSyncAll() = runBlocking {
        val mockState = KurozoraMockState()
        val firstCallStarted = CompletableDeferred<Unit>()
        val releaseFirstCall = CompletableDeferred<Unit>()
        val callCounter = AtomicInteger(0)

        val (kit, _) = newMockKit(mockState) {
            onRoute("me/library/sync") { _, _ ->
                val n = callCounter.incrementAndGet()
                if (n == 1) {
                    firstCallStarted.complete(Unit)
                    releaseFirstCall.await()
                }
                val emptyResponse = LibrarySyncResponse(
                    data = LibrarySyncResponse.Data(
                        attributes = LibrarySyncResponse.Attributes(
                            syncTime = 1_700_000_100L,
                            streams = mapOf(
                                "entries" to LibrarySyncStreamState(hasMore = false, total = 0, nextSince = null),
                            ),
                        ),
                        relationships = LibrarySyncResponse.Relationships(),
                    ),
                )
                MockRouteResponse(
                    statusCode = 200,
                    body = json.encodeToString(emptyResponse),
                    headers = mapOf("X-State-Version" to "10"),
                )
            }
        }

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

        val job1 = launch {
            engine.syncAll(accountA)
        }
        withTimeout(3_000L) { firstCallStarted.await() }

        // Cancel mid-flight while awaiting the mock HTTP response!
        job1.cancel()
        job1.join()

        // Immediately subsequent syncAll must NOT deadlock and must succeed cleanly.
        val secondResult = withTimeout(3_000L) {
            engine.syncAll(accountA)
        }
        assertTrue("Subsequent syncAll after mid-flight cancellation must succeed", secondResult.succeeded)
        assertFalse(engine.progress.value.isSyncing)
        assertEquals(2, callCounter.get())
    }

    // -------------------------------------------------------------------------
    // 8. Account-switch guard: switching active account mid-sync aborts cleanly without cross-write
    // -------------------------------------------------------------------------

    @Test
    fun accountSwitchGuard_switchingActiveAccountMidSyncAbortsWithoutWritingUnderOldAccount() = runBlocking {
        val activeAccount = AtomicReference(accountA)
        val mockState = KurozoraMockState()

        val (kit, _) = newMockKit(mockState) {
            onRoute("me/library/sync") { _, _ ->
                // Simulate user switching from Account A -> Account B while Account A's HTTP call is in flight!
                activeAccount.set(accountB)
                val response = LibrarySyncResponse(
                    data = LibrarySyncResponse.Data(
                        attributes = LibrarySyncResponse.Attributes(
                            syncTime = 1_700_000_200L,
                            streams = mapOf(
                                "entries" to LibrarySyncStreamState(hasMore = false, total = 1, nextSince = null),
                            ),
                        ),
                        relationships = LibrarySyncResponse.Relationships(
                            entries = listOf(
                                LibrarySyncEntry(
                                    id = "remote-entry-b-1",
                                    kind = showsKind.value,
                                    trackableID = "show-b-1",
                                    status = KKLibrary.Status.INPROGRESS,
                                    updatedAt = 1_700_000_200L,
                                ),
                            ),
                            trackables = listOf(
                                LibrarySyncTrackable(
                                    id = "show-b-1",
                                    kind = showsKind.value,
                                    slug = "show-b-1",
                                    title = "Account B Show",
                                ),
                            ),
                        ),
                    ),
                )
                MockRouteResponse(
                    statusCode = 200,
                    body = json.encodeToString(response),
                    headers = mapOf("X-State-Version" to "99"),
                )
            }
        }

        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            watchedEpisodesStore = watchedStore,
            activeAccountIdProvider = { activeAccount.get() },
        )
        val engine = LibrarySyncEngine(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            outbox = outbox,
            activeAccountIdProvider = { activeAccount.get() },
        )

        val result = engine.syncAll(accountA)
        assertFalse(result.succeeded)
        assertTrue("Expected abortedAccountMismatch=true on mid-sync account switch", result.abortedAccountMismatch)

        // Zero entries, zero cursors, and zero overlays may be written for Account A!
        assertTrue(gateway.getEntriesForAccount(accountA).isEmpty())
        assertTrue(gateway.getSyncCursors(accountA).isEmpty())
        assertNull(libraryStore.effectiveLibrary(accountA, showsKind.value, "show-b-1"))
    }

    // -------------------------------------------------------------------------
    // 9. Bonus guarantees: Reminder auto-PLANNING & No head-of-line blocking
    // -------------------------------------------------------------------------

    @Test
    fun reminderAutoEnqueuesPlanningAndNoHeadOfLineBlockingOnBackoff() = runBlocking {
        val fakeClockMs = AtomicLong(1_700_000_000_000L)
        val mockState = KurozoraMockState()
        val show1 = mockState.shows[0].id
        val show2 = mockState.shows[1].id
        mockState.library.remove(showsKind.value to show1)
        mockState.library.remove(showsKind.value to show2)

        val (kit, _) = newMockKit(mockState)
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val watchedStore = WatchedEpisodesStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, watchedStore, clockMs = { fakeClockMs.get() })

        // Enqueueing reminder on an item not in library auto-enqueues SET_STATUS(PLANNING) first!
        outbox.enqueueSetReminder(accountA, showsKind, show1, isReminded = true, seedTrackable(show1))
        val opsForShow1 = gateway.getOutboxOperations(accountA)
        assertEquals(2, opsForShow1.size)
        assertEquals(LibraryOutboxOperationType.SET_STATUS.rawValue, opsForShow1[0].operationTypeRaw)
        assertEquals(LibraryOutboxOperationType.SET_REMINDER.rawValue, opsForShow1[1].operationTypeRaw)
        assertEquals(KKLibrary.Status.PLANNING.value, libraryStore.effectiveLibrary(accountA, showsKind.value, show1)?.status)
        assertEquals(true, libraryStore.effectiveLibrary(accountA, showsKind.value, show1)?.isReminded)

        // Put show1's SET_STATUS into future retry backoff, and enqueue show2 as ready
        gateway.upsertOutboxOperation(
            opsForShow1[0].copy(
                attemptCount = 1,
                nextRetryAtEpochMs = fakeClockMs.get() + 60_000L,
            )
        )
        outbox.enqueueSetStatus(accountA, showsKind, show2, KKLibrary.Status.COMPLETED)

        // Flush with force=false: show1 (both SET_STATUS and dependent SET_REMINDER) stays blocked,
        // while unrelated show2 flushes immediately (no head-of-line blocking)!
        val flushResult = outbox.flush(accountA, force = false)
        assertEquals(1, flushResult.sentCount)
        assertEquals(2, flushResult.remainingCount)
        assertEquals(KKLibrary.Status.COMPLETED, mockState.library[showsKind.value to show2]?.status)
        assertNull("show1 must not have flushed while in backoff", mockState.library[showsKind.value to show1])
    }

    private val KKLibrary.Status.Companion.WATCHING_OR_INPROGRESS: KKLibrary.Status
        get() = KKLibrary.Status.INPROGRESS
}
