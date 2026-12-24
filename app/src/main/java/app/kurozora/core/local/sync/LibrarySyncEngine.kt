package app.kurozora.core.local.sync

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.LocalEpisodeSnapshotEntity
import app.kurozora.core.local.db.LocalLibraryEntryEntity
import app.kurozora.core.local.db.LocalReviewEntity
import app.kurozora.core.local.db.LocalSyncCursorEntity
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.db.RemoteEntryKey
import app.kurozora.core.local.db.TrackableKey
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.store.LibraryStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.library.LibrarySyncCursor
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.isSyncCursorExpired
import kurozorakit.shared.retryAfterSecondsOrNull

/**
 * Bidirectional delta-synchronization engine coordinating [LibraryOutbox] flushes and
 * `POST /v1/me/library/sync` delta/full pulls into [LocalDatabaseGateway] & [LibraryStore].
 *
 * Guarantees:
 * - Outbox-first: pending local mutations are always flushed before pulling; if any remain
 *   pending, the pull is deferred so dirty edits are never clobbered.
 * - Per-account coalescing with cancellation-safe cleanup (`withContext(NonCancellable)`),
 *   preventing deadlocks when a sync coroutine is cancelled mid-flight.
 * - Account-switch guard checked before every network round and before every Room commit.
 * - Automatic HTTP 410 Gone cursor-expiry reset & single-call recovery.
 * - Persistent HTTP 429 `Retry-After` throttling and `X-State-Version` echo suppression.
 */
class LibrarySyncEngine(
    private val kurozoraKit: KurozoraKit,
    private val gateway: LocalDatabaseGateway,
    private val libraryStore: LibraryStore,
    private val outbox: LibraryOutbox,
    private val activeAccountIdProvider: () -> String? = { null },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val pageLimit: Int = DEFAULT_PAGE_LIMIT,
    private val strings: AppStrings = AppStrings.ResourceIds,
) {
    private val _progress = MutableStateFlow(LibrarySyncProgressSnapshot())
    val progress: StateFlow<LibrarySyncProgressSnapshot> = _progress.asStateFlow()

    private val _syncEvents = MutableSharedFlow<LibrarySyncEvent>(extraBufferCapacity = 16)
    val syncEvents: SharedFlow<LibrarySyncEvent> = _syncEvents.asSharedFlow()

    private val coordinatorMutex = Mutex()
    private val inFlightUsers = mutableSetOf<String>()
    private val inFlightTokens = mutableMapOf<String, Any>()
    private val activeJobs = mutableMapOf<String, Job>()
    private val rerunRequested = mutableMapOf<String, Boolean>()
    private val rerunForceOutbox = mutableMapOf<String, Boolean>()
    private val rerunWaiters = mutableMapOf<String, MutableList<CompletableDeferred<LibrarySyncResult>>>()

    private fun isAccountActive(accountId: String): Boolean =
        activeAccountIdProvider()?.let { it == accountId } ?: true

    /**
     * Cancels any in-flight sync pass for [accountId] and wakes any coalesced waiters.
     */
    suspend fun cancelForAccount(accountId: String) {
        val jobToCancel: Job?
        val waitersToComplete: List<CompletableDeferred<LibrarySyncResult>>
        coordinatorMutex.withLock {
            inFlightUsers.remove(accountId)
            inFlightTokens.remove(accountId)
            jobToCancel = activeJobs.remove(accountId)
            rerunRequested.remove(accountId)
            rerunForceOutbox.remove(accountId)
            waitersToComplete = rerunWaiters.remove(accountId).orEmpty()
        }
        jobToCancel?.cancel(CancellationException("Library sync cancelled for account $accountId"))
        val cancelledResult = LibrarySyncResult(
            succeeded = false,
            accountId = accountId,
            errorMessage = strings.get(R.string.library_sync_cancelled),
        )
        waitersToComplete.forEach { it.complete(cancelledResult) }
        _progress.update { snap ->
            if (snap.accountId == accountId && snap.isSyncing) {
                snap.copy(isSyncing = false, stage = SyncStage.IDLE)
            } else {
                snap
            }
        }
    }

    /**
     * Flushes pending outbox mutations for [accountId] and then pulls delta updates (or performs
     * a full reconciliation when outbox drops required it). Concurrent calls for the same
     * [accountId] are coalesced into a single follow-up pass.
     */
    suspend fun syncAll(
        accountId: String,
        forceOutbox: Boolean = true,
    ): LibrarySyncResult {
        if (!isAccountActive(accountId)) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                abortedAccountMismatch = true,
            )
        }

        val myToken = Any()
        val myJob = currentCoroutineContext()[Job]
        var waiter: CompletableDeferred<LibrarySyncResult>? = null

        coordinatorMutex.withLock {
            if (accountId in inFlightUsers) {
                rerunRequested[accountId] = true
                rerunForceOutbox[accountId] = (rerunForceOutbox[accountId] == true) || forceOutbox
                val deferred = CompletableDeferred<LibrarySyncResult>()
                rerunWaiters.getOrPut(accountId) { mutableListOf() }.add(deferred)
                waiter = deferred
            } else {
                inFlightUsers += accountId
                inFlightTokens[accountId] = myToken
                if (myJob != null) {
                    activeJobs[accountId] = myJob
                }
            }
        }

        waiter?.let { return it.await() }

        var lastResult: LibrarySyncResult? = null
        var currentForceOutbox = forceOutbox

        try {
            while (true) {
                lastResult = runSingleSyncPass(accountId, forceOutbox = currentForceOutbox)

                val shouldRerun = coordinatorMutex.withLock {
                    if (inFlightTokens[accountId] === myToken && rerunRequested.remove(accountId) == true) {
                        currentForceOutbox = rerunForceOutbox.remove(accountId) ?: false
                        true
                    } else {
                        false
                    }
                }
                if (!shouldRerun) break
            }
            return lastResult!!
        } finally {
            withContext(NonCancellable) {
                val waitersToComplete: List<CompletableDeferred<LibrarySyncResult>>
                coordinatorMutex.withLock {
                    if (inFlightTokens[accountId] === myToken) {
                        inFlightUsers.remove(accountId)
                        inFlightTokens.remove(accountId)
                        activeJobs.remove(accountId)
                        rerunRequested.remove(accountId)
                        rerunForceOutbox.remove(accountId)
                        waitersToComplete = rerunWaiters.remove(accountId).orEmpty()
                    } else {
                        waitersToComplete = emptyList()
                    }
                }
                val resolvedResult = lastResult ?: LibrarySyncResult(
                    succeeded = false,
                    accountId = accountId,
                    errorMessage = strings.get(R.string.library_sync_cancelled),
                )
                waitersToComplete.forEach { it.complete(resolvedResult) }
                _progress.update { snap ->
                    if (snap.accountId == accountId && snap.isSyncing) {
                        snap.copy(isSyncing = false, stage = SyncStage.IDLE)
                    } else {
                        snap
                    }
                }
            }
        }
    }

    /**
     * Handles a server `X-State-Version` notification (e.g., from WebSocket or response headers).
     * Suppresses self-mutation echoes when [incomingVersion] is not greater than the locally
     * stored state version; otherwise triggers a delta sync pass.
     */
    suspend fun serverStateAdvanced(
        accountId: String,
        incomingVersion: Long,
    ): LibrarySyncResult? {
        val localVersion = gateway.getLastServerStateVersion(accountId) ?: 0L
        if (incomingVersion <= localVersion) {
            return null
        }
        return syncAll(accountId = accountId, forceOutbox = false)
    }

    /**
     * Performs a single outbox-first sync pass for [accountId].
     */
    private suspend fun runSingleSyncPass(
        accountId: String,
        forceOutbox: Boolean,
    ): LibrarySyncResult {
        if (!isAccountActive(accountId)) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                abortedAccountMismatch = true,
            )
        }

        val lastSynced = gateway.getLastSyncedAtEpoch(accountId)
        _progress.value = LibrarySyncProgressSnapshot(
            isSyncing = true,
            accountId = accountId,
            stage = SyncStage.FLUSHING_OUTBOX,
            pendingOutboxCount = gateway.getPendingOutboxCount(accountId),
            lastSyncedAtEpoch = lastSynced,
        )

        val flushResult = outbox.flush(accountId = accountId, force = forceOutbox)

        if (flushResult.abortedAccountMismatch) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = flushResult.sentCount,
                remainingOutboxCount = flushResult.remainingCount,
                abortedAccountMismatch = true,
            )
        }

        if (flushResult.pausedForAuth) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = flushResult.sentCount,
                remainingOutboxCount = flushResult.remainingCount,
                pausedForAuth = true,
            )
        }

        if (flushResult.throttledUntilEpochMs != null) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = flushResult.sentCount,
                remainingOutboxCount = flushResult.remainingCount,
                throttledUntilEpochMs = flushResult.throttledUntilEpochMs,
            )
        }

        if (outbox.hasPendingOperations(accountId)) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = flushResult.sentCount,
                remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                deferred = true,
            )
        }

        return if (flushResult.needsReconcile) {
            reconcile(accountId = accountId, sentOutboxCount = flushResult.sentCount)
        } else {
            pull(accountId = accountId, sentOutboxCount = flushResult.sentCount)
        }
    }

    private suspend fun pull(
        accountId: String,
        sentOutboxCount: Int = 0,
    ): LibrarySyncResult = executePull(
        accountId = accountId,
        resetCursorsFirst = false,
        sentOutboxCount = sentOutboxCount,
    )

    private suspend fun reconcile(
        accountId: String,
        sentOutboxCount: Int = 0,
    ): LibrarySyncResult = executePull(
        accountId = accountId,
        resetCursorsFirst = true,
        sentOutboxCount = sentOutboxCount,
    )

    internal suspend fun executePull(
        accountId: String,
        resetCursorsFirst: Boolean,
        sentOutboxCount: Int = 0,
    ): LibrarySyncResult {
        val nowMs = clockMs()
        val throttledUntil = gateway.getThrottledUntil(accountId)
        if (throttledUntil != null && throttledUntil > nowMs) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = sentOutboxCount,
                remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                throttledUntilEpochMs = throttledUntil,
            )
        } else if (throttledUntil != null && throttledUntil <= nowMs) {
            gateway.setThrottledUntil(accountId, null)
        }

        val lastSyncedBefore = gateway.getLastSyncedAtEpoch(accountId)
        val stage = if (resetCursorsFirst) SyncStage.RECONCILING else SyncStage.PULLING_DELTA
        _progress.update {
            it.copy(
                isSyncing = true,
                accountId = accountId,
                stage = stage,
                lastSyncedAtEpoch = lastSyncedBefore,
                errorMessage = null,
            )
        }

        if (resetCursorsFirst) {
            gateway.clearSyncCursors(accountId)
        }

        repairCursorsIfNeeded(accountId)

        val cursorsByStream = gateway.getSyncCursors(accountId)
            .associateBy { it.stream }
            .toMutableMap()

        val entriesCursor = cursorsByStream[LocalSyncCursorEntity.STREAM_ENTRIES]
        var isFullPull = entriesCursor == null ||
            entriesCursor.cursorUpdatedAt.isNullOrBlank() ||
            entriesCursor.cursorId.isNullOrBlank() ||
            cursorsByStream.values.any { it.fullSyncInProgress }

        val seenRemoteKeys = mutableSetOf<RemoteEntryKey>()
        var cursorExpiredRetried = false
        var totalEntriesProcessed = 0
        var totalTrackablesProcessed = 0
        var latestStateVersion: Long? = gateway.getLastServerStateVersion(accountId)
        var anyHasMore = false

        for (round in 0 until MAX_ROUNDS) {
            if (!isAccountActive(accountId)) {
                return LibrarySyncResult(
                    succeeded = false,
                    accountId = accountId,
                    sentOutboxCount = sentOutboxCount,
                    remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                    abortedAccountMismatch = true,
                )
            }

            val since = buildMap<String, LibrarySyncCursor> {
                for ((stream, entity) in cursorsByStream) {
                    if (stream == LocalSyncCursorEntity.STREAM_META) continue
                    val updatedAt = entity.cursorUpdatedAt?.takeIf { it.isNotBlank() } ?: continue
                    val id = entity.cursorId?.takeIf { it.isNotBlank() } ?: continue
                    put(
                        stream,
                        LibrarySyncCursor(
                            updatedAt = updatedAt,
                            id = id,
                            syncedAt = entity.cursorSyncedAt,
                        ),
                    )
                }
            }

            when (
                val result = kurozoraKit.user().syncMyLibrary(
                    since = since.ifEmpty { null },
                    limit = pageLimit,
                )
            ) {
                is Result.Error -> {
                    val error = result.error
                    if (error.isSyncCursorExpired && !cursorExpiredRetried) {
                        cursorExpiredRetried = true
                        gateway.clearSyncCursors(accountId)
                        cursorsByStream.clear()
                        isFullPull = true
                        seenRemoteKeys.clear()
                        continue
                    }

                    if (error is KurozoraError.RateLimitError ||
                        (error is KurozoraError.NetworkError && error.code == 429)
                    ) {
                        val retryAfterSec = (error.retryAfterSecondsOrNull ?: LibraryOutbox.DEFAULT_RATE_LIMIT_RETRY_SECONDS)
                            .coerceAtLeast(1L)
                        val untilMs = clockMs() + retryAfterSec * 1000L
                        gateway.setThrottledUntil(accountId, untilMs)
                        _progress.update {
                            it.copy(
                                isSyncing = false,
                                stage = SyncStage.IDLE,
                                errorMessage = error.message,
                            )
                        }
                        return LibrarySyncResult(
                            succeeded = false,
                            accountId = accountId,
                            syncedEntries = totalEntriesProcessed,
                            syncedTrackables = totalTrackablesProcessed,
                            sentOutboxCount = sentOutboxCount,
                            remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                            throttledUntilEpochMs = untilMs,
                            errorMessage = error.message,
                        )
                    }

                    if (error is KurozoraError.AuthenticationError ||
                        (error is KurozoraError.NetworkError && error.code == 401)
                    ) {
                        _progress.update {
                            it.copy(
                                isSyncing = false,
                                stage = SyncStage.IDLE,
                                errorMessage = error.message,
                            )
                        }
                        return LibrarySyncResult(
                            succeeded = false,
                            accountId = accountId,
                            syncedEntries = totalEntriesProcessed,
                            syncedTrackables = totalTrackablesProcessed,
                            sentOutboxCount = sentOutboxCount,
                            remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                            pausedForAuth = true,
                            errorMessage = error.message,
                        )
                    }

                    _progress.update {
                        it.copy(
                            isSyncing = false,
                            stage = SyncStage.IDLE,
                            errorMessage = error.message,
                        )
                    }
                    return LibrarySyncResult(
                        succeeded = false,
                        accountId = accountId,
                        syncedEntries = totalEntriesProcessed,
                        syncedTrackables = totalTrackablesProcessed,
                        sentOutboxCount = sentOutboxCount,
                        remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                        errorMessage = error.message,
                    )
                }

                is Result.Success -> {
                    // Guard against mid-flight account switch BEFORE committing anything to Room.
                    if (!isAccountActive(accountId)) {
                        return LibrarySyncResult(
                            succeeded = false,
                            accountId = accountId,
                            sentOutboxCount = sentOutboxCount,
                            remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                            abortedAccountMismatch = true,
                        )
                    }

                    val response = result.data
                    val attrs = response.data.attributes
                    val rels = response.data.relationships
                    val roundNowEpoch = clockMs() / 1000L
                    val serverVersion = response.stateVersion ?: latestStateVersion
                    latestStateVersion = serverVersion

                    anyHasMore = attrs.streams.values.any { it.hasMore }

                    val mappedTrackables = rels.trackables.map {
                        LocalTrackableEntity.fromSyncTrackable(it, updatedAtEpoch = roundNowEpoch)
                    }

                    val activeSyncEntries = rels.entries.filter { it.deletedAt == null }
                    val tombstoneSyncEntries = rels.entries.filter { it.deletedAt != null }

                    val mappedEntries = activeSyncEntries.map {
                        LocalLibraryEntryEntity.fromSyncEntry(accountId, it)
                    }
                    val tombstoneRemoteKeys = tombstoneSyncEntries.map {
                        RemoteEntryKey(kindRaw = it.kind, remoteId = it.id)
                    }
                    val tombstoneTrackableKeys = tombstoneSyncEntries.map {
                        TrackableKey(kindRaw = it.kind, trackableId = it.trackableID)
                    }

                    val upsertReviews = mutableListOf<LocalReviewEntity>()
                    val deleteReviewKeys = mutableListOf<TrackableKey>()
                    for (syncEntry in activeSyncEntries) {
                        val review = syncEntry.review
                        if (review != null) {
                            upsertReviews += LocalReviewEntity.fromSyncReview(
                                accountId = accountId,
                                kindRaw = syncEntry.kind,
                                trackableId = syncEntry.trackableID,
                                review = review,
                            )
                        } else {
                            deleteReviewKeys += TrackableKey(
                                kindRaw = syncEntry.kind,
                                trackableId = syncEntry.trackableID,
                            )
                        }
                    }

                    val updatedCursors = mutableListOf<LocalSyncCursorEntity>()
                    for ((stream, streamState) in attrs.streams) {
                        val existing = cursorsByStream[stream]
                        val nextSince = streamState.nextSince
                        val updated = LocalSyncCursorEntity(
                            accountId = accountId,
                            stream = stream,
                            cursorUpdatedAt = nextSince?.updatedAt ?: existing?.cursorUpdatedAt,
                            cursorId = nextSince?.id ?: existing?.cursorId,
                            cursorSyncedAt = nextSince?.syncedAt ?: attrs.syncTime,
                            syncedAtEpoch = if (!anyHasMore) roundNowEpoch else (existing?.syncedAtEpoch ?: 0L),
                            lastServerStateVersion = serverVersion ?: existing?.lastServerStateVersion,
                            fullSyncInProgress = isFullPull && anyHasMore,
                            throttledUntilEpochMs = null,
                        )
                        cursorsByStream[stream] = updated
                        updatedCursors += updated
                    }
                    if (updatedCursors.isEmpty()) {
                        val fallbackCursor = LocalSyncCursorEntity(
                            accountId = accountId,
                            stream = LocalSyncCursorEntity.STREAM_ENTRIES,
                            cursorSyncedAt = attrs.syncTime,
                            syncedAtEpoch = if (!anyHasMore) roundNowEpoch else 0L,
                            lastServerStateVersion = serverVersion,
                            fullSyncInProgress = isFullPull && anyHasMore,
                            throttledUntilEpochMs = null,
                        )
                        cursorsByStream[fallbackCursor.stream] = fallbackCursor
                        updatedCursors += fallbackCursor
                    }

                    seenRemoteKeys += mappedEntries.map { it.remoteEntryKey() }

                    val mappedEpisodes = if (!anyHasMore) {
                        rels.episodes.map { LocalEpisodeSnapshotEntity.fromSyncEpisode(accountId, it) }
                    } else {
                        null
                    }

                    gateway.applySyncRoundTransaction(
                        accountId = accountId,
                        trackables = mappedTrackables,
                        upsertEntries = mappedEntries,
                        tombstoneRemoteKeys = tombstoneRemoteKeys,
                        tombstoneTrackableKeys = tombstoneTrackableKeys,
                        upsertReviews = upsertReviews,
                        deleteReviewKeys = deleteReviewKeys,
                        episodeSnapshots = mappedEpisodes,
                        cursors = updatedCursors,
                        protectedTrackables = gateway.getQueuedTrackableKeys(accountId),
                    )

                    totalEntriesProcessed += rels.entries.size
                    totalTrackablesProcessed += mappedTrackables.size

                    _progress.update {
                        it.copy(
                            processedEntries = totalEntriesProcessed,
                            processedTrackables = totalTrackablesProcessed,
                            pendingOutboxCount = gateway.getPendingOutboxCount(accountId),
                        )
                    }

                    if (!anyHasMore) break
                }
            }
        }

        if (!isAccountActive(accountId)) {
            return LibrarySyncResult(
                succeeded = false,
                accountId = accountId,
                sentOutboxCount = sentOutboxCount,
                remainingOutboxCount = gateway.getPendingOutboxCount(accountId),
                abortedAccountMismatch = true,
            )
        }

        if (!anyHasMore && isFullPull) {
            gateway.sweepEntries(
                accountId = accountId,
                seenRemoteKeys = seenRemoteKeys,
                protectedTrackables = gateway.getQueuedTrackableKeys(accountId),
            )
            gateway.pruneOrphanedTrackables()
        }

        libraryStore.refreshOverlayForAccount(accountId)

        val completedEpoch = clockMs() / 1000L
        val remainingOutbox = gateway.getPendingOutboxCount(accountId)
        _progress.value = LibrarySyncProgressSnapshot(
            isSyncing = false,
            accountId = accountId,
            stage = SyncStage.IDLE,
            processedEntries = totalEntriesProcessed,
            processedTrackables = totalTrackablesProcessed,
            pendingOutboxCount = remainingOutbox,
            lastSyncedAtEpoch = completedEpoch,
            errorMessage = null,
        )
        _syncEvents.tryEmit(
            LibrarySyncEvent(
                accountId = accountId,
                syncedEntries = totalEntriesProcessed,
                syncedTrackables = totalTrackablesProcessed,
                serverStateVersion = latestStateVersion,
                timestampEpoch = completedEpoch,
            )
        )

        return LibrarySyncResult(
            succeeded = true,
            accountId = accountId,
            syncedEntries = totalEntriesProcessed,
            syncedTrackables = totalTrackablesProcessed,
            sentOutboxCount = sentOutboxCount,
            remainingOutboxCount = remainingOutbox,
            serverStateVersion = latestStateVersion,
        )
    }

    private suspend fun repairCursorsIfNeeded(accountId: String) {
        if (gateway.hasEntriesWithoutTrackable(accountId)) {
            gateway.clearNonEntrySyncCursors(accountId)
        }
    }

    companion object {
        const val DEFAULT_PAGE_LIMIT = 2000
        const val MAX_ROUNDS = 50
    }
}
