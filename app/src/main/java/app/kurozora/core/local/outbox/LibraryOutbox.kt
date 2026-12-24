package app.kurozora.core.local.outbox

import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.LocalOutboxOperationEntity
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.db.TrackableKey
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FavoriteStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ReminderStatus
import kurozorakit.data.enums.ReviewRecommendation
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.retryAfterSecondsOrNull
import java.util.PriorityQueue
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Per-account durable offline mutation outbox with:
 * - Causal coalescing (in-place updates preserving original `createdAtEpochMs`)
 * - Local-only add+remove cancellation (0 network requests)
 * - Idempotent `(baseServerWatched, desiredWatched)` episode/season watch cancellation
 * - Dependency-ordered topological flushing with batching up to [MAX_BATCH_SIZE] (25)
 * - No head-of-line blocking across unrelated trackables
 * - Batch 4xx single-item fallback isolation
 * - Persistent HTTP 429 `Retry-After` throttling and HTTP 401 pause with 0 attempt consumption
 */
class LibraryOutbox(
    private val kurozoraKit: KurozoraKit,
    private val gateway: LocalDatabaseGateway,
    private val libraryStore: LibraryStore,
    private val watchedEpisodesStore: WatchedEpisodesStore,
    private val activeAccountIdProvider: () -> String? = { null },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onOperationsEnqueued: ((String) -> Unit)? = null,
) {
    private val accountMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastCreatedAtMs = AtomicLong(0L)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private fun mutexFor(accountId: String): Mutex =
        accountMutexes.computeIfAbsent(accountId) { Mutex() }

    private fun nextMonotonicTimestampMs(): Long {
        val now = clockMs()
        while (true) {
            val prev = lastCreatedAtMs.get()
            val candidate = maxOf(now, prev + 1L)
            if (lastCreatedAtMs.compareAndSet(prev, candidate)) return candidate
        }
    }

    private fun isAccountActive(accountId: String): Boolean =
        activeAccountIdProvider()?.let { it == accountId } ?: true

    // ── Enqueue Operations ────────────────────────────────────────────────────

    suspend fun enqueueSetStatus(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        status: KKLibrary.Status,
        seedTrackable: LocalTrackableEntity? = null,
    ) {
        val shouldNotify = mutexFor(accountId).withLock {
            enqueueSetStatusLocked(accountId, kind, trackableId, status, seedTrackable)
        }
        if (shouldNotify) {
            onOperationsEnqueued?.invoke(accountId)
        }
    }

    private suspend fun enqueueSetStatusLocked(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        status: KKLibrary.Status,
        seedTrackable: LocalTrackableEntity?,
    ): Boolean {
        if (status == KKLibrary.Status.NONE) {
            return enqueueRemoveLocked(accountId, kind, trackableId)
        }

        val existingOps = gateway.getOutboxOperations(accountId)
            .filter { it.kindRaw == kind.value && it.trackableId == trackableId }

        val removeIds = existingOps
            .filter { it.operationTypeRaw == LibraryOutboxOperationType.REMOVE.rawValue }
            .map { it.id }
        if (removeIds.isNotEmpty()) {
            gateway.deleteOutboxOperationsByIds(removeIds)
        }

        val payloadJson = json.encodeToString(SetStatusPayload(status = status.value))
        val seedJson = seedTrackable?.let { encodeSeed(it) }
        val existingSetStatus = existingOps.firstOrNull {
            it.operationTypeRaw == LibraryOutboxOperationType.SET_STATUS.rawValue
        }

        // Causality-preserving coalesce: keep original id & createdAtEpochMs in place
        // so dependent ops (SET_FAVORITE, SET_REMINDER, etc.) never execute before SET_STATUS.
        val opToPersist = if (existingSetStatus != null) {
            existingSetStatus.copy(
                payloadJson = payloadJson,
                seedJson = seedJson ?: existingSetStatus.seedJson,
                attemptCount = 0,
                nextRetryAtEpochMs = null,
                lastError = null,
                status = LocalOutboxOperationEntity.STATUS_PENDING,
            )
        } else {
            LocalOutboxOperationEntity(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                targetId = "",
                operationTypeRaw = LibraryOutboxOperationType.SET_STATUS.rawValue,
                payloadJson = payloadJson,
                seedJson = seedJson,
                createdAtEpochMs = nextMonotonicTimestampMs(),
            )
        }

        gateway.upsertOutboxOperation(opToPersist)
        libraryStore.applyStatus(
            accountId = accountId,
            kindRaw = kind.value,
            trackableId = trackableId,
            status = status.value,
            seedTrackable = seedTrackable,
        )
        return true
    }

    suspend fun enqueueRemove(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
    ) {
        val shouldNotify = mutexFor(accountId).withLock {
            enqueueRemoveLocked(accountId, kind, trackableId)
        }
        if (shouldNotify) {
            onOperationsEnqueued?.invoke(accountId)
        }
    }

    private suspend fun enqueueRemoveLocked(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
    ): Boolean {
        val existingEntry = gateway.getEntry(accountId, kind.value, trackableId)
        val isLocalOnlyNotOnServer = existingEntry != null && existingEntry.isLocalPlaceholder

        gateway.deleteOutboxOperationsForTrackable(accountId, kind.value, trackableId)

        if (isLocalOnlyNotOnServer) {
            libraryStore.applyRemove(accountId, kind.value, trackableId)
            return false
        }

        val removeOp = LocalOutboxOperationEntity(
            id = UUID.randomUUID().toString(),
            accountId = accountId,
            kindRaw = kind.value,
            trackableId = trackableId,
            targetId = "",
            operationTypeRaw = LibraryOutboxOperationType.REMOVE.rawValue,
            payloadJson = "{}",
            createdAtEpochMs = nextMonotonicTimestampMs(),
        )
        gateway.upsertOutboxOperation(removeOp)
        libraryStore.applyRemove(accountId, kind.value, trackableId)
        return true
    }

    suspend fun enqueueSetFavorite(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        isFavorited: Boolean,
    ) {
        mutexFor(accountId).withLock {
            val payloadJson = json.encodeToString(SetFavoritePayload(isFavorited = isFavorited))
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.SET_FAVORITE,
                payloadJson = payloadJson,
            )
            libraryStore.applyFavorite(accountId, kind.value, trackableId, isFavorited)
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueSetReminder(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        isReminded: Boolean,
        seedTrackable: LocalTrackableEntity? = null,
    ) {
        mutexFor(accountId).withLock {
            if (isReminded &&
                libraryStore.effectiveLibrary(accountId, kind.value, trackableId) == null &&
                gateway.getEntry(accountId, kind.value, trackableId) == null
            ) {
                enqueueSetStatusLocked(
                    accountId = accountId,
                    kind = kind,
                    trackableId = trackableId,
                    status = KKLibrary.Status.PLANNING,
                    seedTrackable = seedTrackable,
                )
            }
            val payloadJson = json.encodeToString(SetReminderPayload(isReminded = isReminded))
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.SET_REMINDER,
                payloadJson = payloadJson,
            )
            libraryStore.applyReminder(accountId, kind.value, trackableId, isReminded)
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueSetHidden(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        isHidden: Boolean,
    ) {
        mutexFor(accountId).withLock {
            val payloadJson = json.encodeToString(SetHiddenPayload(isHidden = isHidden))
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.SET_HIDDEN,
                payloadJson = payloadJson,
            )
            libraryStore.applyHidden(accountId, kind.value, trackableId, isHidden)
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueSetRewatchCount(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        rewatchCount: Int,
    ) {
        mutexFor(accountId).withLock {
            val sanitizedCount = rewatchCount.coerceAtLeast(0)
            val payloadJson = json.encodeToString(SetRewatchCountPayload(rewatchCount = sanitizedCount))
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.SET_REWATCH_COUNT,
                payloadJson = payloadJson,
            )
            libraryStore.applyRewatchCount(accountId, kind.value, trackableId, sanitizedCount)
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueRate(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
        score: Double,
        description: String? = null,
        isSpoiler: Boolean = false,
        recommendation: Int? = null,
    ) {
        mutexFor(accountId).withLock {
            deleteOpsOfTypeLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.DELETE_RATING,
            )
            val payloadJson = json.encodeToString(
                RatePayload(
                    score = score,
                    description = description,
                    isSpoiler = isSpoiler,
                    recommendation = recommendation,
                )
            )
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.RATE,
                payloadJson = payloadJson,
            )
            libraryStore.applyRating(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                score = score,
                description = description,
                isSpoiler = isSpoiler,
                recommendation = recommendation,
            )
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueDeleteRating(
        accountId: String,
        kind: KKLibrary.Kind,
        trackableId: String,
    ) {
        mutexFor(accountId).withLock {
            deleteOpsOfTypeLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.RATE,
            )
            upsertInPlaceTrackableOpLocked(
                accountId = accountId,
                kindRaw = kind.value,
                trackableId = trackableId,
                opType = LibraryOutboxOperationType.DELETE_RATING,
                payloadJson = "{}",
            )
            libraryStore.applyDeleteRating(accountId, kind.value, trackableId)
        }
        onOperationsEnqueued?.invoke(accountId)
    }

    suspend fun enqueueSetEpisodeWatchStatus(
        accountId: String,
        episodeId: String,
        showId: String? = null,
        baseServerWatched: Boolean,
        desiredWatched: Boolean,
    ) {
        val shouldNotify = mutexFor(accountId).withLock {
            val existing = gateway.getOutboxOperations(accountId).firstOrNull {
                it.operationTypeRaw == LibraryOutboxOperationType.SET_EPISODE_WATCH_STATUS.rawValue &&
                    it.targetId == episodeId
            }
            val originalBase = existing?.let { decodeBaseWatched(it) } ?: baseServerWatched

            val enqueued = if (desiredWatched == originalBase) {
                if (existing != null) {
                    gateway.deleteOutboxOperationsByIds(listOf(existing.id))
                }
                false
            } else {
                val payloadJson = json.encodeToString(
                    WatchStatusPayload(
                        baseWatched = originalBase,
                        desiredWatched = desiredWatched,
                        showId = showId,
                    )
                )
                val opToPersist = if (existing != null) {
                    existing.copy(
                        payloadJson = payloadJson,
                        baseStateJson = originalBase.toString(),
                        attemptCount = 0,
                        nextRetryAtEpochMs = null,
                        lastError = null,
                        status = LocalOutboxOperationEntity.STATUS_PENDING,
                    )
                } else {
                    LocalOutboxOperationEntity(
                        id = UUID.randomUUID().toString(),
                        accountId = accountId,
                        kindRaw = KKLibrary.Kind.SHOWS.value,
                        trackableId = "",
                        targetId = episodeId,
                        operationTypeRaw = LibraryOutboxOperationType.SET_EPISODE_WATCH_STATUS.rawValue,
                        payloadJson = payloadJson,
                        baseStateJson = originalBase.toString(),
                        createdAtEpochMs = nextMonotonicTimestampMs(),
                    )
                }
                gateway.upsertOutboxOperation(opToPersist)
                true
            }

            watchedEpisodesStore.setWatched(
                accountId = accountId,
                episodeId = episodeId,
                showId = showId,
                isWatched = desiredWatched,
            )
            enqueued
        }
        if (shouldNotify) {
            onOperationsEnqueued?.invoke(accountId)
        }
    }

    suspend fun enqueueSetSeasonWatchStatus(
        accountId: String,
        seasonId: String,
        baseServerWatched: Boolean,
        desiredWatched: Boolean,
    ) {
        val shouldNotify = mutexFor(accountId).withLock {
            val existing = gateway.getOutboxOperations(accountId).firstOrNull {
                it.operationTypeRaw == LibraryOutboxOperationType.SET_SEASON_WATCH_STATUS.rawValue &&
                    it.targetId == seasonId
            }
            val originalBase = existing?.let { decodeBaseWatched(it) } ?: baseServerWatched

            if (desiredWatched == originalBase) {
                if (existing != null) {
                    gateway.deleteOutboxOperationsByIds(listOf(existing.id))
                }
                false
            } else {
                val payloadJson = json.encodeToString(
                    WatchStatusPayload(
                        baseWatched = originalBase,
                        desiredWatched = desiredWatched,
                    )
                )
                val opToPersist = if (existing != null) {
                    existing.copy(
                        payloadJson = payloadJson,
                        baseStateJson = originalBase.toString(),
                        attemptCount = 0,
                        nextRetryAtEpochMs = null,
                        lastError = null,
                        status = LocalOutboxOperationEntity.STATUS_PENDING,
                    )
                } else {
                    LocalOutboxOperationEntity(
                        id = UUID.randomUUID().toString(),
                        accountId = accountId,
                        kindRaw = KKLibrary.Kind.SHOWS.value,
                        trackableId = "",
                        targetId = seasonId,
                        operationTypeRaw = LibraryOutboxOperationType.SET_SEASON_WATCH_STATUS.rawValue,
                        payloadJson = payloadJson,
                        baseStateJson = originalBase.toString(),
                        createdAtEpochMs = nextMonotonicTimestampMs(),
                    )
                }
                gateway.upsertOutboxOperation(opToPersist)
                true
            }
        }
        if (shouldNotify) {
            onOperationsEnqueued?.invoke(accountId)
        }
    }

    // ── Query & Maintenance ───────────────────────────────────────────────────

    suspend fun hasPendingOperations(accountId: String): Boolean =
        gateway.getPendingOutboxCount(accountId) > 0

    suspend fun pendingCount(accountId: String): Int =
        gateway.getPendingOutboxCount(accountId)

    suspend fun clearAccount(accountId: String) {
        mutexFor(accountId).withLock {
            gateway.clearOutboxForAccount(accountId)
        }
    }

    suspend fun clearKind(accountId: String, kindRaw: Int) {
        mutexFor(accountId).withLock {
            gateway.clearOutboxForKind(accountId, kindRaw)
        }
    }

    // ── Flush Execution ───────────────────────────────────────────────────────

    suspend fun flush(
        accountId: String,
        force: Boolean = false,
    ): OutboxFlushResult = mutexFor(accountId).withLock {
        if (!isAccountActive(accountId)) {
            return@withLock OutboxFlushResult(
                remainingCount = gateway.getPendingOutboxCount(accountId),
                abortedAccountMismatch = true,
            )
        }

        val nowMs = clockMs()
        val throttledUntil = gateway.getThrottledUntil(accountId)
        if (throttledUntil != null && throttledUntil > nowMs) {
            return@withLock OutboxFlushResult(
                remainingCount = gateway.getPendingOutboxCount(accountId),
                throttledUntilEpochMs = throttledUntil,
            )
        } else if (throttledUntil != null && throttledUntil <= nowMs) {
            gateway.setThrottledUntil(accountId, null)
        }

        val allOps = gateway.getOutboxOperations(accountId)
        if (allOps.isEmpty()) {
            return@withLock OutboxFlushResult(sentCount = 0, remainingCount = 0)
        }

        val orderedOps = topologicallySortOperations(allOps)
        val blockedTrackables = mutableSetOf<TrackableKey>()
        val readyOps = mutableListOf<LocalOutboxOperationEntity>()

        for (op in orderedOps) {
            val hasTrackable = op.trackableId.isNotBlank()
            if (hasTrackable && op.trackableKey() in blockedTrackables) {
                continue
            }
            val retryAt = op.nextRetryAtEpochMs
            if (!force && retryAt != null && retryAt > nowMs) {
                if (hasTrackable) {
                    blockedTrackables += op.trackableKey()
                }
                continue
            }
            readyOps += op
        }

        var sentCount = 0
        var needsReconcile = false
        var index = 0

        while (index < readyOps.size) {
            if (!isAccountActive(accountId)) {
                return@withLock OutboxFlushResult(
                    sentCount = sentCount,
                    remainingCount = gateway.getPendingOutboxCount(accountId),
                    needsReconcile = needsReconcile,
                    abortedAccountMismatch = true,
                )
            }

            val head = readyOps[index]
            if (head.trackableId.isNotBlank() && head.trackableKey() in blockedTrackables) {
                index++
                continue
            }

            val opType = LibraryOutboxOperationType.fromRaw(head.operationTypeRaw)
            if (opType == null) {
                gateway.deleteOutboxOperationsByIds(listOf(head.id))
                index++
                continue
            }

            val batch = mutableListOf(head)
            index++
            if (opType.isBatchable) {
                val seenTrackableIds = hashSetOf(head.trackableId)
                while (index < readyOps.size && batch.size < MAX_BATCH_SIZE) {
                    val candidate = readyOps[index]
                    if (candidate.trackableId.isNotBlank() && candidate.trackableKey() in blockedTrackables) {
                        break
                    }
                    val sameBatchKey = candidate.operationTypeRaw == head.operationTypeRaw &&
                        candidate.kindRaw == head.kindRaw &&
                        candidate.payloadJson == head.payloadJson &&
                        candidate.trackableId !in seenTrackableIds
                    if (!sameBatchKey) break
                    batch += candidate
                    seenTrackableIds += candidate.trackableId
                    index++
                }
            }

            when (val execResult = executeBatch(accountId, opType, batch)) {
                is Result.Success -> {
                    gateway.deleteOutboxOperationsByIds(batch.map { it.id })
                    sentCount += batch.size
                }

                is Result.Error -> {
                    val error = execResult.error
                    when (classifyError(error)) {
                        OutboxErrorKind.RATE_LIMIT -> {
                            val retryAfterSec = (error.retryAfterSecondsOrNull ?: DEFAULT_RATE_LIMIT_RETRY_SECONDS)
                                .coerceAtLeast(1L)
                            val untilMs = clockMs() + retryAfterSec * 1000L
                            gateway.setThrottledUntil(accountId, untilMs)
                            return@withLock OutboxFlushResult(
                                sentCount = sentCount,
                                remainingCount = gateway.getPendingOutboxCount(accountId),
                                needsReconcile = needsReconcile,
                                throttledUntilEpochMs = untilMs,
                            )
                        }

                        OutboxErrorKind.AUTH -> {
                            return@withLock OutboxFlushResult(
                                sentCount = sentCount,
                                remainingCount = gateway.getPendingOutboxCount(accountId),
                                needsReconcile = needsReconcile,
                                pausedForAuth = true,
                            )
                        }

                        OutboxErrorKind.PERMANENT_4XX -> {
                            if (batch.size > 1) {
                                for (singleOp in batch) {
                                    if (!isAccountActive(accountId)) {
                                        return@withLock OutboxFlushResult(
                                            sentCount = sentCount,
                                            remainingCount = gateway.getPendingOutboxCount(accountId),
                                            needsReconcile = needsReconcile,
                                            abortedAccountMismatch = true,
                                        )
                                    }
                                    when (val singleRes = executeBatch(accountId, opType, listOf(singleOp))) {
                                        is Result.Success -> {
                                            gateway.deleteOutboxOperationsByIds(listOf(singleOp.id))
                                            sentCount += 1
                                        }
                                        is Result.Error -> {
                                            val singleErr = singleRes.error
                                            when (classifyError(singleErr)) {
                                                OutboxErrorKind.RATE_LIMIT -> {
                                                    val retryAfterSec = (singleErr.retryAfterSecondsOrNull ?: DEFAULT_RATE_LIMIT_RETRY_SECONDS)
                                                        .coerceAtLeast(1L)
                                                    val untilMs = clockMs() + retryAfterSec * 1000L
                                                    gateway.setThrottledUntil(accountId, untilMs)
                                                    return@withLock OutboxFlushResult(
                                                        sentCount = sentCount,
                                                        remainingCount = gateway.getPendingOutboxCount(accountId),
                                                        needsReconcile = needsReconcile,
                                                        throttledUntilEpochMs = untilMs,
                                                    )
                                                }
                                                OutboxErrorKind.AUTH -> {
                                                    return@withLock OutboxFlushResult(
                                                        sentCount = sentCount,
                                                        remainingCount = gateway.getPendingOutboxCount(accountId),
                                                        needsReconcile = needsReconcile,
                                                        pausedForAuth = true,
                                                    )
                                                }
                                                OutboxErrorKind.PERMANENT_4XX -> {
                                                    gateway.deleteOutboxOperationsByIds(listOf(singleOp.id))
                                                    if (opType.mutatesLibraryEntry) {
                                                        needsReconcile = true
                                                    }
                                                }
                                                OutboxErrorKind.TRANSIENT -> {
                                                    val droppedForReconcile = handleTransientFailureLocked(
                                                        op = singleOp,
                                                        opType = opType,
                                                        errorMessage = singleErr.message,
                                                        blockedTrackables = blockedTrackables,
                                                    )
                                                    if (droppedForReconcile) needsReconcile = true
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                gateway.deleteOutboxOperationsByIds(listOf(head.id))
                                if (opType.mutatesLibraryEntry) {
                                    needsReconcile = true
                                }
                            }
                        }

                        OutboxErrorKind.TRANSIENT -> {
                            for (failedOp in batch) {
                                val droppedForReconcile = handleTransientFailureLocked(
                                    op = failedOp,
                                    opType = opType,
                                    errorMessage = error.message,
                                    blockedTrackables = blockedTrackables,
                                )
                                if (droppedForReconcile) needsReconcile = true
                            }
                        }
                    }
                }
            }
        }

        OutboxFlushResult(
            sentCount = sentCount,
            remainingCount = gateway.getPendingOutboxCount(accountId),
            needsReconcile = needsReconcile,
        )
    }

    // ── Execution Helpers ─────────────────────────────────────────────────────

    private suspend fun executeBatch(
        accountId: String,
        opType: LibraryOutboxOperationType,
        batch: List<LocalOutboxOperationEntity>,
    ): Result<Unit> {
        val head = batch.first()
        val kind = kindFromRaw(head.kindRaw)
        val ids = batch.map { it.trackableId }

        return when (opType) {
            LibraryOutboxOperationType.SET_STATUS -> {
                val payload = decodePayload<SetStatusPayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid SET_STATUS payload"))
                val status = KKLibrary.Status.fromInt(payload.status)
                    ?: return Result.Error(KurozoraError.ValidationError("Unknown library status: ${payload.status}"))
                kurozoraKit.user().addToLibrary(kind, status, ids).toUnitResult()
            }

            LibraryOutboxOperationType.REMOVE -> {
                kurozoraKit.user().removeFromMyLibrary(kind, ids).toUnitResult()
            }

            LibraryOutboxOperationType.SET_FAVORITE -> {
                val payload = decodePayload<SetFavoritePayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid SET_FAVORITE payload"))
                when (val res = kurozoraKit.user().updateMyFavorites(kind, ids, payload.isFavorited)) {
                    is Result.Success -> {
                        val serverFavorite = when (res.data.data.favoriteStatus) {
                            FavoriteStatus.favorited -> true
                            FavoriteStatus.notFavorited -> false
                            FavoriteStatus.disabled -> null
                        }
                        if (serverFavorite != null && serverFavorite != payload.isFavorited) {
                            for (id in ids) {
                                libraryStore.applyFavorite(accountId, head.kindRaw, id, serverFavorite)
                            }
                        }
                        Result.Success(Unit)
                    }
                    is Result.Error -> res
                }
            }

            LibraryOutboxOperationType.SET_REMINDER -> {
                val payload = decodePayload<SetReminderPayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid SET_REMINDER payload"))
                when (val res = kurozoraKit.user().updateReminderStatus(kind, ids, payload.isReminded)) {
                    is Result.Success -> {
                        val serverReminder = when (res.data.data.reminderStatus) {
                            ReminderStatus.reminded -> true
                            ReminderStatus.notReminded -> false
                            ReminderStatus.disabled -> null
                        }
                        if (serverReminder != null && serverReminder != payload.isReminded) {
                            for (id in ids) {
                                libraryStore.applyReminder(accountId, head.kindRaw, id, serverReminder)
                            }
                        }
                        Result.Success(Unit)
                    }
                    is Result.Error -> res
                }
            }

            LibraryOutboxOperationType.SET_HIDDEN -> {
                val payload = decodePayload<SetHiddenPayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid SET_HIDDEN payload"))
                kurozoraKit.user().updateMyLibrary(kind, ids, isHidden = payload.isHidden).toUnitResult()
            }

            LibraryOutboxOperationType.SET_REWATCH_COUNT -> {
                val payload = decodePayload<SetRewatchCountPayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid SET_REWATCH_COUNT payload"))
                kurozoraKit.user().updateMyLibrary(kind, ids, rewatchCount = payload.rewatchCount).toUnitResult()
            }

            LibraryOutboxOperationType.RATE -> {
                val payload = decodePayload<RatePayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid RATE payload"))
                val rec = payload.recommendation?.let { ReviewRecommendation.fromInt(it) }
                when (kind) {
                    KKLibrary.Kind.SHOWS -> kurozoraKit.show().rateShow(
                        showId = head.trackableId,
                        rating = payload.score,
                        review = payload.description,
                        recommendation = rec,
                        isSpoiler = payload.isSpoiler,
                    )
                    KKLibrary.Kind.LITERATURES -> kurozoraKit.literature().rateLiterature(
                        literatureId = head.trackableId,
                        rating = payload.score,
                        review = payload.description,
                        recommendation = rec,
                        isSpoiler = payload.isSpoiler,
                    )
                    KKLibrary.Kind.GAMES -> kurozoraKit.game().rateGame(
                        gameId = head.trackableId,
                        rating = payload.score,
                        review = payload.description,
                        recommendation = rec,
                        isSpoiler = payload.isSpoiler,
                    )
                }
            }

            LibraryOutboxOperationType.DELETE_RATING -> {
                when (kind) {
                    KKLibrary.Kind.SHOWS -> kurozoraKit.show().deleteShowRating(head.trackableId)
                    KKLibrary.Kind.LITERATURES -> kurozoraKit.literature().deleteLiteratureRating(head.trackableId)
                    KKLibrary.Kind.GAMES -> kurozoraKit.game().deleteGameRating(head.trackableId)
                }
            }

            LibraryOutboxOperationType.SET_EPISODE_WATCH_STATUS -> {
                val payload = decodePayload<WatchStatusPayload>(head.payloadJson)
                    ?: return Result.Error(KurozoraError.ValidationError("Invalid episode watch payload"))
                if (!payload.desiredWatched) {
                    kurozoraKit.episode().clearEpisodeWatchStatus(head.targetId).toUnitResult()
                } else {
                    kurozoraKit.episode().updateEpisodeWatchStatus(head.targetId).toUnitResult()
                }
            }

            LibraryOutboxOperationType.SET_SEASON_WATCH_STATUS -> {
                kurozoraKit.season().updateWatchStatus(head.targetId).toUnitResult()
            }
        }
    }

    private suspend fun handleTransientFailureLocked(
        op: LocalOutboxOperationEntity,
        opType: LibraryOutboxOperationType,
        errorMessage: String?,
        blockedTrackables: MutableSet<TrackableKey>,
    ): Boolean {
        val nowMs = clockMs()
        val nextAttempt = op.attemptCount + 1
        if (nextAttempt >= MAX_ATTEMPTS) {
            gateway.deleteOutboxOperationsByIds(listOf(op.id))
            return opType.mutatesLibraryEntry
        }
        val backoffSeconds = minOf(1L shl nextAttempt, MAX_BACKOFF_SECONDS)
        gateway.upsertOutboxOperation(
            op.copy(
                attemptCount = nextAttempt,
                lastAttemptAtEpochMs = nowMs,
                nextRetryAtEpochMs = nowMs + backoffSeconds * 1000L,
                lastError = errorMessage,
            )
        )
        if (op.trackableId.isNotBlank()) {
            blockedTrackables += op.trackableKey()
        }
        return false
    }

    // ── Internal Coalescing & Sorting Helpers ─────────────────────────────────

    private suspend fun upsertInPlaceTrackableOpLocked(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        opType: LibraryOutboxOperationType,
        payloadJson: String,
    ) {
        val existing = gateway.getOutboxOperations(accountId).firstOrNull {
            it.kindRaw == kindRaw &&
                it.trackableId == trackableId &&
                it.operationTypeRaw == opType.rawValue
        }
        val opToPersist = if (existing != null) {
            existing.copy(
                payloadJson = payloadJson,
                attemptCount = 0,
                nextRetryAtEpochMs = null,
                lastError = null,
                status = LocalOutboxOperationEntity.STATUS_PENDING,
            )
        } else {
            LocalOutboxOperationEntity(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                kindRaw = kindRaw,
                trackableId = trackableId,
                targetId = "",
                operationTypeRaw = opType.rawValue,
                payloadJson = payloadJson,
                createdAtEpochMs = nextMonotonicTimestampMs(),
            )
        }
        gateway.upsertOutboxOperation(opToPersist)
    }

    private suspend fun deleteOpsOfTypeLocked(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        opType: LibraryOutboxOperationType,
    ) {
        val idsToDelete = gateway.getOutboxOperations(accountId)
            .filter {
                it.kindRaw == kindRaw &&
                    it.trackableId == trackableId &&
                    it.operationTypeRaw == opType.rawValue
            }
            .map { it.id }
        if (idsToDelete.isNotEmpty()) {
            gateway.deleteOutboxOperationsByIds(idsToDelete)
        }
    }

    /**
     * Topologically orders outbox operations primarily by `createdAtEpochMs`, while strictly
     * guaranteeing that for any `(kindRaw, trackableId)` group, operations with a lower
     * [LibraryOutboxOperationType.dependencyOrder] ALWAYS precede operations with a higher
     * `dependencyOrder`.
     */
    private fun topologicallySortOperations(
        ops: List<LocalOutboxOperationEntity>,
    ): List<LocalOutboxOperationEntity> {
        if (ops.size <= 1) return ops

        val opById = ops.associateBy { it.id }
        val dependencyOrderOf: (LocalOutboxOperationEntity) -> Int = { op ->
            LibraryOutboxOperationType.fromRaw(op.operationTypeRaw)?.dependencyOrder ?: Int.MAX_VALUE
        }
        val inDegree = HashMap<String, Int>(ops.size)
        val outgoing = HashMap<String, MutableList<String>>(ops.size)
        for (op in ops) {
            inDegree[op.id] = 0
        }

        val groupedByTrackable = ops
            .filter { it.trackableId.isNotBlank() }
            .groupBy { it.trackableKey() }

        for ((_, group) in groupedByTrackable) {
            if (group.size <= 1) continue
            val byPriority = group.sortedWith(
                compareBy<LocalOutboxOperationEntity> { dependencyOrderOf(it) }
                    .thenBy { it.createdAtEpochMs }
                    .thenBy { it.id }
            )
            val distinctLevels = byPriority.groupBy { dependencyOrderOf(it) }
                .entries
                .sortedBy { it.key }
                .map { it.value }
            for (levelIdx in 0 until distinctLevels.lastIndex) {
                val parents = distinctLevels[levelIdx]
                val children = distinctLevels[levelIdx + 1]
                for (parent in parents) {
                    val edges = outgoing.getOrPut(parent.id) { mutableListOf() }
                    for (child in children) {
                        edges += child.id
                        inDegree[child.id] = (inDegree[child.id] ?: 0) + 1
                    }
                }
            }
        }

        val comparator = compareBy<LocalOutboxOperationEntity> { it.createdAtEpochMs }
            .thenBy { dependencyOrderOf(it) }
            .thenBy { it.id }

        val readyQueue = PriorityQueue(comparator)
        for (op in ops) {
            if ((inDegree[op.id] ?: 0) == 0) {
                readyQueue.add(op)
            }
        }

        val result = ArrayList<LocalOutboxOperationEntity>(ops.size)
        while (readyQueue.isNotEmpty()) {
            val next = readyQueue.poll() ?: break
            result += next
            val dependents = outgoing[next.id].orEmpty()
            for (depId in dependents) {
                val updated = (inDegree[depId] ?: 1) - 1
                inDegree[depId] = updated
                if (updated == 0) {
                    opById[depId]?.let { readyQueue.add(it) }
                }
            }
        }

        // Defensive fallback if anything remained (should never occur for a DAG).
        if (result.size < ops.size) {
            val emitted = result.mapTo(HashSet(result.size)) { it.id }
            ops.filter { it.id !in emitted }
                .sortedWith(comparator)
                .forEach { result += it }
        }
        return result
    }

    private fun decodeBaseWatched(op: LocalOutboxOperationEntity): Boolean? {
        op.baseStateJson?.toBooleanStrictOrNull()?.let { return it }
        return decodePayload<WatchStatusPayload>(op.payloadJson)?.baseWatched
    }

    private inline fun <reified T> decodePayload(rawJson: String): T? =
        runCatching { json.decodeFromString<T>(rawJson) }.getOrNull()

    private fun encodeSeed(trackable: LocalTrackableEntity): String =
        json.encodeToString(
            TrackableSeedSnapshot(
                kindRaw = trackable.kindRaw,
                trackableId = trackable.trackableId,
                slug = trackable.slug,
                title = trackable.title,
                posterUrl = trackable.posterUrl,
            )
        )

    private fun kindFromRaw(raw: Int): KKLibrary.Kind =
        KKLibrary.Kind.entries.find { it.value == raw } ?: KKLibrary.Kind.SHOWS

    private fun <T> Result<T>.toUnitResult(): Result<Unit> = when (this) {
        is Result.Success -> Result.Success(Unit)
        is Result.Error -> this
    }

    private enum class OutboxErrorKind {
        RATE_LIMIT,
        AUTH,
        PERMANENT_4XX,
        TRANSIENT,
    }

    private fun classifyError(error: KurozoraError): OutboxErrorKind = when (error) {
        is KurozoraError.RateLimitError -> OutboxErrorKind.RATE_LIMIT
        is KurozoraError.AuthenticationError -> OutboxErrorKind.AUTH
        is KurozoraError.ForbiddenError,
        is KurozoraError.ValidationError,
        is KurozoraError.NotFoundError -> OutboxErrorKind.PERMANENT_4XX
        is KurozoraError.ApiError -> {
            when (error.code.toIntOrNull()) {
                429 -> OutboxErrorKind.RATE_LIMIT
                401 -> OutboxErrorKind.AUTH
                in 500..599 -> OutboxErrorKind.TRANSIENT
                else -> OutboxErrorKind.PERMANENT_4XX
            }
        }
        is KurozoraError.NetworkError -> when (error.code) {
            429 -> OutboxErrorKind.RATE_LIMIT
            401 -> OutboxErrorKind.AUTH
            in 400..499 -> OutboxErrorKind.PERMANENT_4XX
            else -> OutboxErrorKind.TRANSIENT
        }
        is KurozoraError.OfflineError,
        is KurozoraError.StorageError,
        is KurozoraError.UnknownError -> OutboxErrorKind.TRANSIENT
    }

    companion object {
        const val MAX_BATCH_SIZE = 25
        const val MAX_ATTEMPTS = 5
        const val MAX_BACKOFF_SECONDS = 3600L
        const val DEFAULT_RATE_LIMIT_RETRY_SECONDS = 60L
    }
}
