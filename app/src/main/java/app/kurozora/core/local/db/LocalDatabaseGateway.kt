package app.kurozora.core.local.db

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Abstraction over [KurozoraLocalDatabase] enabling atomic transactional sync/reconciliation
 * in production via [RoomLocalDatabaseGateway] and fast, deterministic pure-JVM testing via
 * [InMemoryLocalDatabaseGateway].
 */
interface LocalDatabaseGateway {
    // ── Library entries, trackables & reviews ──────────────────────────────────
    suspend fun getEntriesForAccount(accountId: String): List<LocalLibraryEntryEntity>
    suspend fun getEntriesByKind(accountId: String, kindRaw: Int): List<LocalLibraryEntryEntity>
    suspend fun getEntry(accountId: String, kindRaw: Int, trackableId: String): LocalLibraryEntryEntity?
    suspend fun upsertEntry(entry: LocalLibraryEntryEntity)
    suspend fun upsertTrackable(trackable: LocalTrackableEntity)
    suspend fun getTrackables(keys: Collection<TrackableKey>): Map<TrackableKey, LocalTrackableEntity>
    suspend fun deleteEntryByTrackable(accountId: String, kindRaw: Int, trackableId: String)
    suspend fun clearEntriesForKind(accountId: String, kindRaw: Int)
    suspend fun getReviewsForAccount(accountId: String): List<LocalReviewEntity>
    suspend fun upsertReview(review: LocalReviewEntity)
    suspend fun deleteReview(accountId: String, kindRaw: Int, trackableId: String)
    suspend fun hasEntriesWithoutTrackable(accountId: String): Boolean

    // ── Watched episodes ───────────────────────────────────────────────────────
    suspend fun getWatchedEpisodesForAccount(accountId: String): List<LocalWatchedEpisodeEntity>
    suspend fun upsertWatchedEpisode(entity: LocalWatchedEpisodeEntity)
    suspend fun upsertWatchedEpisodes(entities: List<LocalWatchedEpisodeEntity>)
    suspend fun deleteWatchedEpisode(accountId: String, episodeId: String)
    suspend fun clearWatchedEpisodesForAccount(accountId: String)

    // ── Episode snapshots & notes ──────────────────────────────────────────────
    suspend fun getEpisodeSnapshots(accountId: String): List<LocalEpisodeSnapshotEntity>
    suspend fun replaceEpisodeSnapshots(accountId: String, snapshots: List<LocalEpisodeSnapshotEntity>)
    suspend fun getNotesForAccount(accountId: String): List<LocalNoteEntity>
    suspend fun upsertNote(note: LocalNoteEntity)
    suspend fun deleteNote(accountId: String, kindRaw: Int, itemId: String)

    // ── Sync cursors & metadata ────────────────────────────────────────────────
    suspend fun getSyncCursors(accountId: String): List<LocalSyncCursorEntity>
    suspend fun upsertSyncCursors(cursors: List<LocalSyncCursorEntity>)
    suspend fun clearSyncCursors(accountId: String)
    suspend fun clearNonEntrySyncCursors(accountId: String)
    suspend fun getLastSyncedAtEpoch(accountId: String): Long?
    suspend fun getLastServerStateVersion(accountId: String): Long?
    suspend fun setThrottledUntil(accountId: String, untilEpochMs: Long?)
    suspend fun getThrottledUntil(accountId: String): Long?

    // ── Outbox ─────────────────────────────────────────────────────────────────
    suspend fun getOutboxOperations(accountId: String): List<LocalOutboxOperationEntity>
    suspend fun getPendingOutboxCount(accountId: String): Int
    suspend fun getQueuedTrackableKeys(accountId: String): Set<TrackableKey>
    suspend fun upsertOutboxOperation(op: LocalOutboxOperationEntity)
    suspend fun deleteOutboxOperationsByIds(ids: Collection<String>)
    suspend fun deleteOutboxOperationsForTrackable(accountId: String, kindRaw: Int, trackableId: String)
    suspend fun clearOutboxForAccount(accountId: String)
    suspend fun clearOutboxForKind(accountId: String, kindRaw: Int)

    // ── Feed persistence (Room v2) ─────────────────────────────────────────────
    suspend fun getFeedSnapshots(accountId: String, tabKey: String): List<LocalFeedSnapshotEntity>
    suspend fun getFeedCursor(accountId: String, tabKey: String): LocalFeedCursorEntity?
    suspend fun replaceFeedSnapshots(
        accountId: String,
        tabKey: String,
        items: List<LocalFeedSnapshotEntity>,
        nextCursor: String?,
        updatedAtEpochMs: Long,
    )
    suspend fun getFeedDrafts(accountId: String): List<LocalFeedDraftEntity>
    suspend fun getFeedDraft(accountId: String, slot: String): LocalFeedDraftEntity?
    suspend fun upsertFeedDraft(draft: LocalFeedDraftEntity, limit: Int = 20)
    suspend fun deleteFeedDraft(accountId: String, slot: String)
    suspend fun getFeedFavoriteGifs(accountId: String): List<LocalFeedFavoriteGifEntity>
    suspend fun upsertFeedFavoriteGif(gif: LocalFeedFavoriteGifEntity, limit: Int = 100)
    suspend fun upsertFeedFavoriteGifs(gifs: List<LocalFeedFavoriteGifEntity>)
    suspend fun deleteFeedFavoriteGif(accountId: String, url: String)
    suspend fun getFeedRecentGlyphs(accountId: String): List<LocalFeedRecentGlyphEntity>
    suspend fun upsertFeedRecentGlyph(glyph: LocalFeedRecentGlyphEntity, limit: Int = 48)
    suspend fun upsertFeedRecentGlyphs(glyphs: List<LocalFeedRecentGlyphEntity>)
    suspend fun getFeedBookmarks(accountId: String): List<LocalFeedBookmarkEntity>
    suspend fun upsertFeedBookmark(bookmark: LocalFeedBookmarkEntity)
    suspend fun deleteFeedBookmark(accountId: String, messageId: String)
    suspend fun clearFeedDataForAccount(accountId: String)

    // ── Transactional sync & reconciliation ────────────────────────────────────
    suspend fun applySyncRoundTransaction(
        accountId: String,
        trackables: List<LocalTrackableEntity>,
        upsertEntries: List<LocalLibraryEntryEntity>,
        tombstoneRemoteKeys: List<RemoteEntryKey>,
        tombstoneTrackableKeys: List<TrackableKey>,
        upsertReviews: List<LocalReviewEntity>,
        deleteReviewKeys: List<TrackableKey>,
        episodeSnapshots: List<LocalEpisodeSnapshotEntity>?,
        cursors: List<LocalSyncCursorEntity>,
        protectedTrackables: Set<TrackableKey>,
    )

    suspend fun sweepEntries(
        accountId: String,
        seenRemoteKeys: Set<RemoteEntryKey>,
        protectedTrackables: Set<TrackableKey>,
    ): Int

    suspend fun pruneOrphanedTrackables(): Int

    suspend fun clearAllDataForAccount(accountId: String)

    companion object {
        const val SQLITE_BIND_CHUNK_SIZE = 500
    }
}

/**
 * Production Room-backed implementation of [LocalDatabaseGateway].
 */
class RoomLocalDatabaseGateway(
    private val db: KurozoraLocalDatabase,
) : LocalDatabaseGateway {

    private val trackableDao = db.trackableDao()
    private val entryDao = db.libraryEntryDao()
    private val reviewDao = db.reviewDao()
    private val watchedEpisodeDao = db.watchedEpisodeDao()
    private val episodeSnapshotDao = db.episodeSnapshotDao()
    private val noteDao = db.noteDao()
    private val syncCursorDao = db.syncCursorDao()
    private val outboxDao = db.outboxDao()
    private val feedSnapshotDao = db.feedSnapshotDao()
    private val feedCursorDao = db.feedCursorDao()
    private val feedDraftDao = db.feedDraftDao()
    private val feedFavoriteGifDao = db.feedFavoriteGifDao()
    private val feedRecentGlyphDao = db.feedRecentGlyphDao()
    private val feedBookmarkDao = db.feedBookmarkDao()

    override suspend fun getEntriesForAccount(accountId: String): List<LocalLibraryEntryEntity> =
        entryDao.getForAccount(accountId)

    override suspend fun getEntriesByKind(accountId: String, kindRaw: Int): List<LocalLibraryEntryEntity> =
        entryDao.getByKind(accountId, kindRaw)

    override suspend fun getEntry(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LocalLibraryEntryEntity? = entryDao.getByTrackable(accountId, kindRaw, trackableId)

    override suspend fun upsertEntry(entry: LocalLibraryEntryEntity) {
        entryDao.upsert(entry)
    }

    override suspend fun upsertTrackable(trackable: LocalTrackableEntity) {
        trackableDao.upsert(trackable)
    }

    override suspend fun getTrackables(
        keys: Collection<TrackableKey>,
    ): Map<TrackableKey, LocalTrackableEntity> {
        if (keys.isEmpty()) return emptyMap()
        val result = LinkedHashMap<TrackableKey, LocalTrackableEntity>(keys.size)
        val byKind = keys.groupBy({ it.kindRaw }, { it.trackableId })
        for ((kindRaw, ids) in byKind) {
            ids.distinct().chunked(LocalDatabaseGateway.SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
                val rows = trackableDao.getByKindAndIds(kindRaw, chunk)
                for (row in rows) {
                    result[row.trackableKey()] = row
                }
            }
        }
        return result
    }

    override suspend fun deleteEntryByTrackable(accountId: String, kindRaw: Int, trackableId: String) {
        entryDao.deleteByTrackable(accountId, kindRaw, trackableId)
    }

    override suspend fun clearEntriesForKind(accountId: String, kindRaw: Int) {
        db.withTransaction {
            entryDao.deleteByKind(accountId, kindRaw)
            reviewDao.deleteByKind(accountId, kindRaw)
            trackableDao.deleteOrphans()
        }
    }

    override suspend fun getReviewsForAccount(accountId: String): List<LocalReviewEntity> =
        reviewDao.getForAccount(accountId)

    override suspend fun upsertReview(review: LocalReviewEntity) {
        reviewDao.upsert(review)
    }

    override suspend fun deleteReview(accountId: String, kindRaw: Int, trackableId: String) {
        reviewDao.deleteByTrackable(accountId, kindRaw, trackableId)
    }

    override suspend fun hasEntriesWithoutTrackable(accountId: String): Boolean =
        entryDao.countEntriesWithoutTrackable(accountId) > 0

    override suspend fun getWatchedEpisodesForAccount(accountId: String): List<LocalWatchedEpisodeEntity> =
        watchedEpisodeDao.getForAccount(accountId)

    override suspend fun upsertWatchedEpisode(entity: LocalWatchedEpisodeEntity) {
        watchedEpisodeDao.upsert(entity)
    }

    override suspend fun upsertWatchedEpisodes(entities: List<LocalWatchedEpisodeEntity>) {
        if (entities.isEmpty()) return
        watchedEpisodeDao.upsertAll(entities)
    }

    override suspend fun deleteWatchedEpisode(accountId: String, episodeId: String) {
        watchedEpisodeDao.deleteByEpisodeId(accountId, episodeId)
    }

    override suspend fun clearWatchedEpisodesForAccount(accountId: String) {
        watchedEpisodeDao.deleteForAccount(accountId)
    }

    override suspend fun getEpisodeSnapshots(accountId: String): List<LocalEpisodeSnapshotEntity> =
        episodeSnapshotDao.getForAccount(accountId)

    override suspend fun replaceEpisodeSnapshots(
        accountId: String,
        snapshots: List<LocalEpisodeSnapshotEntity>,
    ) {
        db.withTransaction {
            episodeSnapshotDao.deleteForAccount(accountId)
            if (snapshots.isNotEmpty()) {
                episodeSnapshotDao.upsertAll(snapshots.map { it.copy(accountId = accountId) })
            }
        }
    }

    override suspend fun getNotesForAccount(accountId: String): List<LocalNoteEntity> =
        noteDao.getForAccount(accountId)

    override suspend fun upsertNote(note: LocalNoteEntity) {
        noteDao.upsert(note)
    }

    override suspend fun deleteNote(accountId: String, kindRaw: Int, itemId: String) {
        noteDao.delete(accountId, kindRaw, itemId)
    }

    override suspend fun getSyncCursors(accountId: String): List<LocalSyncCursorEntity> =
        syncCursorDao.getForAccount(accountId)

    override suspend fun upsertSyncCursors(cursors: List<LocalSyncCursorEntity>) {
        if (cursors.isEmpty()) return
        syncCursorDao.upsertAll(cursors)
    }

    override suspend fun clearSyncCursors(accountId: String) {
        syncCursorDao.deleteForAccount(accountId)
    }

    override suspend fun clearNonEntrySyncCursors(accountId: String) {
        syncCursorDao.deleteNonEntryCursors(accountId)
    }

    override suspend fun getLastSyncedAtEpoch(accountId: String): Long? =
        syncCursorDao.getMaxSyncedAtEpoch(accountId)

    override suspend fun getLastServerStateVersion(accountId: String): Long? =
        syncCursorDao.getMaxServerStateVersion(accountId)

    override suspend fun setThrottledUntil(accountId: String, untilEpochMs: Long?) {
        db.withTransaction {
            val updated = syncCursorDao.updateThrottledUntil(accountId, untilEpochMs)
            if (updated == 0 && untilEpochMs != null) {
                syncCursorDao.upsert(
                    LocalSyncCursorEntity(
                        accountId = accountId,
                        stream = LocalSyncCursorEntity.STREAM_META,
                        throttledUntilEpochMs = untilEpochMs,
                    )
                )
            }
        }
    }

    override suspend fun getThrottledUntil(accountId: String): Long? =
        syncCursorDao.getMaxThrottledUntil(accountId)

    override suspend fun getOutboxOperations(accountId: String): List<LocalOutboxOperationEntity> =
        outboxDao.getForAccount(accountId)

    override suspend fun getPendingOutboxCount(accountId: String): Int =
        outboxDao.getPendingCount(accountId)

    override suspend fun getQueuedTrackableKeys(accountId: String): Set<TrackableKey> =
        outboxDao.getForAccount(accountId)
            .asSequence()
            .filter { it.trackableId.isNotEmpty() }
            .map { it.trackableKey() }
            .toSet()

    override suspend fun upsertOutboxOperation(op: LocalOutboxOperationEntity) {
        outboxDao.upsert(op)
    }

    override suspend fun deleteOutboxOperationsByIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        ids.distinct().chunked(LocalDatabaseGateway.SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
            outboxDao.deleteByIds(chunk)
        }
    }

    override suspend fun deleteOutboxOperationsForTrackable(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ) {
        outboxDao.deleteForTrackable(accountId, kindRaw, trackableId)
    }

    override suspend fun clearOutboxForAccount(accountId: String) {
        outboxDao.deleteForAccount(accountId)
    }

    override suspend fun clearOutboxForKind(accountId: String, kindRaw: Int) {
        outboxDao.deleteForKind(accountId, kindRaw)
    }

    override suspend fun applySyncRoundTransaction(
        accountId: String,
        trackables: List<LocalTrackableEntity>,
        upsertEntries: List<LocalLibraryEntryEntity>,
        tombstoneRemoteKeys: List<RemoteEntryKey>,
        tombstoneTrackableKeys: List<TrackableKey>,
        upsertReviews: List<LocalReviewEntity>,
        deleteReviewKeys: List<TrackableKey>,
        episodeSnapshots: List<LocalEpisodeSnapshotEntity>?,
        cursors: List<LocalSyncCursorEntity>,
        protectedTrackables: Set<TrackableKey>,
    ) {
        db.withTransaction {
            if (trackables.isNotEmpty()) {
                trackableDao.upsertAll(trackables)
            }

            for (remoteKey in tombstoneRemoteKeys) {
                val existing = entryDao.getByRemoteId(accountId, remoteKey.kindRaw, remoteKey.remoteId)
                if (existing != null && existing.trackableKey() in protectedTrackables) {
                    continue
                }
                entryDao.deleteByRemoteId(accountId, remoteKey.kindRaw, remoteKey.remoteId)
                if (existing != null) {
                    entryDao.deleteLocalPlaceholdersForTrackable(
                        accountId = accountId,
                        kindRaw = existing.kindRaw,
                        trackableId = existing.trackableId,
                    )
                }
            }

            for (trackableKey in tombstoneTrackableKeys) {
                if (trackableKey in protectedTrackables) continue
                entryDao.deleteByTrackable(accountId, trackableKey.kindRaw, trackableKey.trackableId)
            }

            for (entry in upsertEntries) {
                val key = entry.trackableKey()
                if (key in protectedTrackables) continue
                entryDao.deleteLocalPlaceholdersForTrackable(
                    accountId = accountId,
                    kindRaw = entry.kindRaw,
                    trackableId = entry.trackableId,
                )
                entryDao.upsert(entry.copy(accountId = accountId))
            }

            for (review in upsertReviews) {
                if (review.trackableKey() in protectedTrackables) continue
                reviewDao.upsert(review.copy(accountId = accountId))
            }

            for (reviewKey in deleteReviewKeys) {
                if (reviewKey in protectedTrackables) continue
                reviewDao.deleteByTrackable(accountId, reviewKey.kindRaw, reviewKey.trackableId)
            }

            if (episodeSnapshots != null) {
                episodeSnapshotDao.deleteForAccount(accountId)
                if (episodeSnapshots.isNotEmpty()) {
                    episodeSnapshotDao.upsertAll(episodeSnapshots.map { it.copy(accountId = accountId) })
                }
            }

            if (cursors.isNotEmpty()) {
                syncCursorDao.upsertAll(cursors.map { it.copy(accountId = accountId) })
            }
        }
    }

    override suspend fun sweepEntries(
        accountId: String,
        seenRemoteKeys: Set<RemoteEntryKey>,
        protectedTrackables: Set<TrackableKey>,
    ): Int = db.withTransaction {
        var deleted = 0
        val currentEntries = entryDao.getForAccount(accountId)
        for (entry in currentEntries) {
            val trackableKey = entry.trackableKey()
            if (trackableKey in protectedTrackables) continue
            val remoteKey = entry.remoteEntryKey()
            if (remoteKey !in seenRemoteKeys) {
                deleted += entryDao.deleteByRemoteId(accountId, entry.kindRaw, entry.remoteId)
            }
        }
        deleted
    }

    override suspend fun pruneOrphanedTrackables(): Int = trackableDao.deleteOrphans()

    override suspend fun clearAllDataForAccount(accountId: String) {
        db.withTransaction {
            entryDao.deleteForAccount(accountId)
            reviewDao.deleteForAccount(accountId)
            watchedEpisodeDao.deleteForAccount(accountId)
            episodeSnapshotDao.deleteForAccount(accountId)
            noteDao.deleteForAccount(accountId)
            syncCursorDao.deleteForAccount(accountId)
            outboxDao.deleteForAccount(accountId)
            feedSnapshotDao.deleteForAccount(accountId)
            feedCursorDao.deleteForAccount(accountId)
            feedDraftDao.deleteForAccount(accountId)
            feedFavoriteGifDao.deleteForAccount(accountId)
            feedRecentGlyphDao.deleteForAccount(accountId)
            feedBookmarkDao.deleteForAccount(accountId)
            trackableDao.deleteOrphans()
        }
    }

    override suspend fun getFeedSnapshots(accountId: String, tabKey: String): List<LocalFeedSnapshotEntity> =
        feedSnapshotDao.getForTab(accountId, tabKey)

    override suspend fun getFeedCursor(accountId: String, tabKey: String): LocalFeedCursorEntity? =
        feedCursorDao.getForTab(accountId, tabKey)

    override suspend fun replaceFeedSnapshots(
        accountId: String,
        tabKey: String,
        items: List<LocalFeedSnapshotEntity>,
        nextCursor: String?,
        updatedAtEpochMs: Long,
    ) {
        db.withTransaction {
            feedSnapshotDao.deleteForTab(accountId, tabKey)
            if (items.isNotEmpty()) feedSnapshotDao.upsertAll(items.map { it.copy(accountId = accountId, tabKey = tabKey) })
            feedCursorDao.upsert(LocalFeedCursorEntity(accountId, tabKey, nextCursor, updatedAtEpochMs))
        }
    }

    override suspend fun getFeedDrafts(accountId: String): List<LocalFeedDraftEntity> =
        feedDraftDao.getForAccount(accountId)

    override suspend fun getFeedDraft(accountId: String, slot: String): LocalFeedDraftEntity? =
        feedDraftDao.getBySlot(accountId, slot)

    override suspend fun upsertFeedDraft(draft: LocalFeedDraftEntity, limit: Int) {
        db.withTransaction {
            feedDraftDao.upsert(draft)
            val overflow = feedDraftDao.getForAccount(draft.accountId).drop(limit.coerceAtLeast(1))
            overflow.forEach { feedDraftDao.deleteBySlot(it.accountId, it.slot) }
        }
    }

    override suspend fun deleteFeedDraft(accountId: String, slot: String) {
        feedDraftDao.deleteBySlot(accountId, slot)
    }

    override suspend fun getFeedFavoriteGifs(accountId: String): List<LocalFeedFavoriteGifEntity> =
        feedFavoriteGifDao.getForAccount(accountId)

    override suspend fun upsertFeedFavoriteGif(gif: LocalFeedFavoriteGifEntity, limit: Int) {
        db.withTransaction {
            feedFavoriteGifDao.upsert(gif)
            val overflow = feedFavoriteGifDao.getForAccount(gif.accountId).drop(limit.coerceAtLeast(1))
            overflow.forEach { feedFavoriteGifDao.deleteByUrl(it.accountId, it.url) }
        }
    }

    override suspend fun upsertFeedFavoriteGifs(gifs: List<LocalFeedFavoriteGifEntity>) {
        if (gifs.isNotEmpty()) feedFavoriteGifDao.upsertAll(gifs)
    }

    override suspend fun deleteFeedFavoriteGif(accountId: String, url: String) {
        feedFavoriteGifDao.deleteByUrl(accountId, url)
    }

    override suspend fun getFeedRecentGlyphs(accountId: String): List<LocalFeedRecentGlyphEntity> =
        feedRecentGlyphDao.getForAccount(accountId)

    override suspend fun upsertFeedRecentGlyph(glyph: LocalFeedRecentGlyphEntity, limit: Int) {
        db.withTransaction {
            feedRecentGlyphDao.upsert(glyph)
            val all = feedRecentGlyphDao.getForAccount(glyph.accountId)
            val cap = limit.coerceAtLeast(1)
            if (all.size > cap) {
                feedRecentGlyphDao.deleteForAccount(glyph.accountId)
                feedRecentGlyphDao.upsertAll(all.take(cap))
            }
        }
    }

    override suspend fun upsertFeedRecentGlyphs(glyphs: List<LocalFeedRecentGlyphEntity>) {
        if (glyphs.isNotEmpty()) feedRecentGlyphDao.upsertAll(glyphs)
    }

    override suspend fun getFeedBookmarks(accountId: String): List<LocalFeedBookmarkEntity> =
        feedBookmarkDao.getForAccount(accountId)

    override suspend fun upsertFeedBookmark(bookmark: LocalFeedBookmarkEntity) {
        feedBookmarkDao.upsert(bookmark)
    }

    override suspend fun deleteFeedBookmark(accountId: String, messageId: String) {
        feedBookmarkDao.deleteByMessageId(accountId, messageId)
    }

    override suspend fun clearFeedDataForAccount(accountId: String) {
        db.withTransaction {
            feedSnapshotDao.deleteForAccount(accountId)
            feedCursorDao.deleteForAccount(accountId)
            feedDraftDao.deleteForAccount(accountId)
            feedFavoriteGifDao.deleteForAccount(accountId)
            feedRecentGlyphDao.deleteForAccount(accountId)
            feedBookmarkDao.deleteForAccount(accountId)
        }
    }
}

/**
 * Thread-safe, transactionally equivalent in-memory implementation of [LocalDatabaseGateway]
 * for pure-JVM unit tests without Android SQLite / Robolectric.
 */
class InMemoryLocalDatabaseGateway : LocalDatabaseGateway {

    private data class AccountEntryPk(val accountId: String, val kindRaw: Int, val remoteId: String)
    private data class AccountTrackablePk(val accountId: String, val kindRaw: Int, val trackableId: String)
    private data class AccountEpisodePk(val accountId: String, val episodeId: String)
    private data class AccountNotePk(val accountId: String, val kindRaw: Int, val itemId: String)
    private data class AccountCursorPk(val accountId: String, val stream: String)
    private data class AccountFeedTabPk(val accountId: String, val tabKey: String)
    private data class AccountFeedMessagePk(val accountId: String, val tabKey: String, val messageId: String)
    private data class AccountFeedKeyPk(val accountId: String, val key: String)

    private val mutex = Mutex()

    private val trackables = LinkedHashMap<TrackableKey, LocalTrackableEntity>()
    private val entries = LinkedHashMap<AccountEntryPk, LocalLibraryEntryEntity>()
    private val reviews = LinkedHashMap<AccountTrackablePk, LocalReviewEntity>()
    private val watchedEpisodes = LinkedHashMap<AccountEpisodePk, LocalWatchedEpisodeEntity>()
    private val episodeSnapshots = LinkedHashMap<AccountEpisodePk, LocalEpisodeSnapshotEntity>()
    private val notes = LinkedHashMap<AccountNotePk, LocalNoteEntity>()
    private val cursors = LinkedHashMap<AccountCursorPk, LocalSyncCursorEntity>()
    private val feedSnapshots = LinkedHashMap<AccountFeedMessagePk, LocalFeedSnapshotEntity>()
    private val feedCursors = LinkedHashMap<AccountFeedTabPk, LocalFeedCursorEntity>()
    private val feedDrafts = LinkedHashMap<AccountFeedKeyPk, LocalFeedDraftEntity>()
    private val feedFavoriteGifs = LinkedHashMap<AccountFeedKeyPk, LocalFeedFavoriteGifEntity>()
    private val feedRecentGlyphs = LinkedHashMap<AccountFeedKeyPk, LocalFeedRecentGlyphEntity>()
    private val feedBookmarks = LinkedHashMap<AccountFeedKeyPk, LocalFeedBookmarkEntity>()
    private val outbox = LinkedHashMap<String, LocalOutboxOperationEntity>()

    private fun pruneOrphansLocked(): Int {
        val referenced = entries.values.mapTo(HashSet()) { it.trackableKey() }
        var removed = 0
        val iterator = trackables.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next() !in referenced) {
                iterator.remove()
                removed++
            }
        }
        return removed
    }

    private fun deleteLocalPlaceholdersLocked(accountId: String, kindRaw: Int, trackableId: String) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val e = iterator.next().value
            if (e.accountId == accountId &&
                e.kindRaw == kindRaw &&
                e.trackableId == trackableId &&
                e.isLocalPlaceholder
            ) {
                iterator.remove()
            }
        }
    }

    private fun deleteEntriesByTrackableLocked(accountId: String, kindRaw: Int, trackableId: String) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val e = iterator.next().value
            if (e.accountId == accountId && e.kindRaw == kindRaw && e.trackableId == trackableId) {
                iterator.remove()
            }
        }
    }

    override suspend fun getEntriesForAccount(accountId: String): List<LocalLibraryEntryEntity> =
        mutex.withLock {
            entries.values.filter { it.accountId == accountId }
        }

    override suspend fun getEntriesByKind(accountId: String, kindRaw: Int): List<LocalLibraryEntryEntity> =
        mutex.withLock {
            entries.values.filter { it.accountId == accountId && it.kindRaw == kindRaw }
        }

    override suspend fun getEntry(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LocalLibraryEntryEntity? = mutex.withLock {
        entries.values
            .filter { it.accountId == accountId && it.kindRaw == kindRaw && it.trackableId == trackableId }
            .sortedWith(
                compareBy<LocalLibraryEntryEntity> { if (it.isLocalPlaceholder) 1 else 0 }
                    .thenByDescending { it.updatedAtEpoch }
            )
            .firstOrNull()
    }

    override suspend fun upsertEntry(entry: LocalLibraryEntryEntity) {
        mutex.withLock {
            entries[AccountEntryPk(entry.accountId, entry.kindRaw, entry.remoteId)] = entry
        }
    }

    override suspend fun upsertTrackable(trackable: LocalTrackableEntity) {
        mutex.withLock {
            trackables[trackable.trackableKey()] = trackable
        }
    }

    override suspend fun getTrackables(
        keys: Collection<TrackableKey>,
    ): Map<TrackableKey, LocalTrackableEntity> = mutex.withLock {
        val result = LinkedHashMap<TrackableKey, LocalTrackableEntity>(keys.size)
        for (key in keys) {
            trackables[key]?.let { result[key] = it }
        }
        result
    }

    override suspend fun deleteEntryByTrackable(accountId: String, kindRaw: Int, trackableId: String) {
        mutex.withLock {
            deleteEntriesByTrackableLocked(accountId, kindRaw, trackableId)
        }
    }

    override suspend fun clearEntriesForKind(accountId: String, kindRaw: Int) {
        mutex.withLock {
            entries.entries.removeAll { (_, e) -> e.accountId == accountId && e.kindRaw == kindRaw }
            reviews.entries.removeAll { (_, r) -> r.accountId == accountId && r.kindRaw == kindRaw }
            pruneOrphansLocked()
        }
    }

    override suspend fun getReviewsForAccount(accountId: String): List<LocalReviewEntity> =
        mutex.withLock {
            reviews.values.filter { it.accountId == accountId }
        }

    override suspend fun upsertReview(review: LocalReviewEntity) {
        mutex.withLock {
            reviews[AccountTrackablePk(review.accountId, review.kindRaw, review.trackableId)] = review
        }
    }

    override suspend fun deleteReview(accountId: String, kindRaw: Int, trackableId: String) {
        mutex.withLock {
            reviews.remove(AccountTrackablePk(accountId, kindRaw, trackableId))
        }
    }

    override suspend fun hasEntriesWithoutTrackable(accountId: String): Boolean =
        mutex.withLock {
            entries.values.any { e ->
                e.accountId == accountId && e.trackableKey() !in trackables
            }
        }

    override suspend fun getWatchedEpisodesForAccount(accountId: String): List<LocalWatchedEpisodeEntity> =
        mutex.withLock {
            watchedEpisodes.values.filter { it.accountId == accountId }
        }

    override suspend fun upsertWatchedEpisode(entity: LocalWatchedEpisodeEntity) {
        mutex.withLock {
            watchedEpisodes[AccountEpisodePk(entity.accountId, entity.episodeId)] = entity
        }
    }

    override suspend fun upsertWatchedEpisodes(entities: List<LocalWatchedEpisodeEntity>) {
        if (entities.isEmpty()) return
        mutex.withLock {
            for (entity in entities) {
                watchedEpisodes[AccountEpisodePk(entity.accountId, entity.episodeId)] = entity
            }
        }
    }

    override suspend fun deleteWatchedEpisode(accountId: String, episodeId: String) {
        mutex.withLock {
            watchedEpisodes.remove(AccountEpisodePk(accountId, episodeId))
        }
    }

    override suspend fun clearWatchedEpisodesForAccount(accountId: String) {
        mutex.withLock {
            watchedEpisodes.entries.removeAll { (_, e) -> e.accountId == accountId }
        }
    }

    override suspend fun getEpisodeSnapshots(accountId: String): List<LocalEpisodeSnapshotEntity> =
        mutex.withLock {
            episodeSnapshots.values
                .filter { it.accountId == accountId }
                .sortedBy { it.startedAtEpoch ?: Long.MAX_VALUE }
        }

    override suspend fun replaceEpisodeSnapshots(
        accountId: String,
        snapshots: List<LocalEpisodeSnapshotEntity>,
    ) {
        mutex.withLock {
            episodeSnapshots.entries.removeAll { (_, s) -> s.accountId == accountId }
            for (snapshot in snapshots) {
                val scoped = snapshot.copy(accountId = accountId)
                episodeSnapshots[AccountEpisodePk(accountId, scoped.episodeId)] = scoped
            }
        }
    }

    override suspend fun getNotesForAccount(accountId: String): List<LocalNoteEntity> =
        mutex.withLock {
            notes.values.filter { it.accountId == accountId }
        }

    override suspend fun upsertNote(note: LocalNoteEntity) {
        mutex.withLock {
            notes[AccountNotePk(note.accountId, note.kindRaw, note.itemId)] = note
        }
    }

    override suspend fun deleteNote(accountId: String, kindRaw: Int, itemId: String) {
        mutex.withLock {
            notes.remove(AccountNotePk(accountId, kindRaw, itemId))
        }
    }

    override suspend fun getSyncCursors(accountId: String): List<LocalSyncCursorEntity> =
        mutex.withLock {
            cursors.values.filter {
                it.accountId == accountId && it.stream != LocalSyncCursorEntity.STREAM_META
            }
        }

    override suspend fun upsertSyncCursors(cursors: List<LocalSyncCursorEntity>) {
        if (cursors.isEmpty()) return
        mutex.withLock {
            for (cursor in cursors) {
                this.cursors[AccountCursorPk(cursor.accountId, cursor.stream)] = cursor
            }
        }
    }

    override suspend fun clearSyncCursors(accountId: String) {
        mutex.withLock {
            cursors.entries.removeAll { (_, c) -> c.accountId == accountId }
        }
    }

    override suspend fun clearNonEntrySyncCursors(accountId: String) {
        mutex.withLock {
            cursors.entries.removeAll { (_, c) ->
                c.accountId == accountId &&
                    c.stream != LocalSyncCursorEntity.STREAM_ENTRIES &&
                    c.stream != LocalSyncCursorEntity.STREAM_META
            }
        }
    }

    override suspend fun getLastSyncedAtEpoch(accountId: String): Long? =
        mutex.withLock {
            cursors.values
                .asSequence()
                .filter { it.accountId == accountId && it.syncedAtEpoch > 0L }
                .maxOfOrNull { it.syncedAtEpoch }
        }

    override suspend fun getLastServerStateVersion(accountId: String): Long? =
        mutex.withLock {
            cursors.values
                .asSequence()
                .filter { it.accountId == accountId }
                .mapNotNull { it.lastServerStateVersion }
                .maxOrNull()
        }

    override suspend fun setThrottledUntil(accountId: String, untilEpochMs: Long?) {
        mutex.withLock {
            val matching = cursors.entries.filter { it.value.accountId == accountId }
            if (matching.isEmpty()) {
                if (untilEpochMs != null) {
                    val meta = LocalSyncCursorEntity(
                        accountId = accountId,
                        stream = LocalSyncCursorEntity.STREAM_META,
                        throttledUntilEpochMs = untilEpochMs,
                    )
                    cursors[AccountCursorPk(accountId, meta.stream)] = meta
                }
            } else {
                for ((pk, value) in matching) {
                    cursors[pk] = value.copy(throttledUntilEpochMs = untilEpochMs)
                }
            }
        }
    }

    override suspend fun getThrottledUntil(accountId: String): Long? =
        mutex.withLock {
            cursors.values
                .asSequence()
                .filter { it.accountId == accountId }
                .mapNotNull { it.throttledUntilEpochMs }
                .maxOrNull()
        }

    override suspend fun getOutboxOperations(accountId: String): List<LocalOutboxOperationEntity> =
        mutex.withLock {
            outbox.values
                .filter { it.accountId == accountId }
                .sortedWith(compareBy<LocalOutboxOperationEntity> { it.createdAtEpochMs }.thenBy { it.id })
        }

    override suspend fun getPendingOutboxCount(accountId: String): Int =
        mutex.withLock {
            outbox.values.count {
                it.accountId == accountId && it.status == LocalOutboxOperationEntity.STATUS_PENDING
            }
        }

    override suspend fun getQueuedTrackableKeys(accountId: String): Set<TrackableKey> =
        mutex.withLock {
            outbox.values
                .asSequence()
                .filter { it.accountId == accountId && it.trackableId.isNotEmpty() }
                .map { it.trackableKey() }
                .toSet()
        }

    override suspend fun upsertOutboxOperation(op: LocalOutboxOperationEntity) {
        mutex.withLock {
            outbox[op.id] = op
        }
    }

    override suspend fun deleteOutboxOperationsByIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        mutex.withLock {
            for (id in ids) {
                outbox.remove(id)
            }
        }
    }

    override suspend fun deleteOutboxOperationsForTrackable(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ) {
        mutex.withLock {
            outbox.entries.removeAll { (_, op) ->
                op.accountId == accountId && op.kindRaw == kindRaw && op.trackableId == trackableId
            }
        }
    }

    override suspend fun clearOutboxForAccount(accountId: String) {
        mutex.withLock {
            outbox.entries.removeAll { (_, op) -> op.accountId == accountId }
        }
    }

    override suspend fun clearOutboxForKind(accountId: String, kindRaw: Int) {
        mutex.withLock {
            outbox.entries.removeAll { (_, op) ->
                op.accountId == accountId && op.kindRaw == kindRaw
            }
        }
    }

    override suspend fun applySyncRoundTransaction(
        accountId: String,
        trackables: List<LocalTrackableEntity>,
        upsertEntries: List<LocalLibraryEntryEntity>,
        tombstoneRemoteKeys: List<RemoteEntryKey>,
        tombstoneTrackableKeys: List<TrackableKey>,
        upsertReviews: List<LocalReviewEntity>,
        deleteReviewKeys: List<TrackableKey>,
        episodeSnapshots: List<LocalEpisodeSnapshotEntity>?,
        cursors: List<LocalSyncCursorEntity>,
        protectedTrackables: Set<TrackableKey>,
    ) {
        mutex.withLock {
            for (trackable in trackables) {
                this.trackables[trackable.trackableKey()] = trackable
            }

            for (remoteKey in tombstoneRemoteKeys) {
                val pk = AccountEntryPk(accountId, remoteKey.kindRaw, remoteKey.remoteId)
                val existing = entries[pk]
                if (existing != null && existing.trackableKey() in protectedTrackables) {
                    continue
                }
                entries.remove(pk)
                if (existing != null) {
                    deleteLocalPlaceholdersLocked(accountId, existing.kindRaw, existing.trackableId)
                }
            }

            for (trackableKey in tombstoneTrackableKeys) {
                if (trackableKey in protectedTrackables) continue
                deleteEntriesByTrackableLocked(accountId, trackableKey.kindRaw, trackableKey.trackableId)
            }

            for (entry in upsertEntries) {
                if (entry.trackableKey() in protectedTrackables) continue
                deleteLocalPlaceholdersLocked(accountId, entry.kindRaw, entry.trackableId)
                val scoped = entry.copy(accountId = accountId)
                entries[AccountEntryPk(accountId, scoped.kindRaw, scoped.remoteId)] = scoped
            }

            for (review in upsertReviews) {
                if (review.trackableKey() in protectedTrackables) continue
                val scoped = review.copy(accountId = accountId)
                reviews[AccountTrackablePk(accountId, scoped.kindRaw, scoped.trackableId)] = scoped
            }

            for (reviewKey in deleteReviewKeys) {
                if (reviewKey in protectedTrackables) continue
                reviews.remove(AccountTrackablePk(accountId, reviewKey.kindRaw, reviewKey.trackableId))
            }

            if (episodeSnapshots != null) {
                this.episodeSnapshots.entries.removeAll { (_, s) -> s.accountId == accountId }
                for (snapshot in episodeSnapshots) {
                    val scoped = snapshot.copy(accountId = accountId)
                    this.episodeSnapshots[AccountEpisodePk(accountId, scoped.episodeId)] = scoped
                }
            }

            for (cursor in cursors) {
                val scoped = cursor.copy(accountId = accountId)
                this.cursors[AccountCursorPk(accountId, scoped.stream)] = scoped
            }
        }
    }

    override suspend fun sweepEntries(
        accountId: String,
        seenRemoteKeys: Set<RemoteEntryKey>,
        protectedTrackables: Set<TrackableKey>,
    ): Int = mutex.withLock {
        var deleted = 0
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (entry.accountId != accountId) continue
            if (entry.trackableKey() in protectedTrackables) continue
            if (entry.remoteEntryKey() !in seenRemoteKeys) {
                iterator.remove()
                deleted++
            }
        }
        deleted
    }

    override suspend fun pruneOrphanedTrackables(): Int = mutex.withLock {
        pruneOrphansLocked()
    }

    override suspend fun clearAllDataForAccount(accountId: String) {
        mutex.withLock {
            entries.entries.removeAll { (_, e) -> e.accountId == accountId }
            reviews.entries.removeAll { (_, r) -> r.accountId == accountId }
            watchedEpisodes.entries.removeAll { (_, w) -> w.accountId == accountId }
            episodeSnapshots.entries.removeAll { (_, s) -> s.accountId == accountId }
            notes.entries.removeAll { (_, n) -> n.accountId == accountId }
            cursors.entries.removeAll { (_, c) -> c.accountId == accountId }
            outbox.entries.removeAll { (_, op) -> op.accountId == accountId }
            clearFeedDataLocked(accountId)
            pruneOrphansLocked()
        }
    }

    private fun clearFeedDataLocked(accountId: String) {
        feedSnapshots.entries.removeAll { (_, v) -> v.accountId == accountId }
        feedCursors.entries.removeAll { (_, v) -> v.accountId == accountId }
        feedDrafts.entries.removeAll { (_, v) -> v.accountId == accountId }
        feedFavoriteGifs.entries.removeAll { (_, v) -> v.accountId == accountId }
        feedRecentGlyphs.entries.removeAll { (_, v) -> v.accountId == accountId }
        feedBookmarks.entries.removeAll { (_, v) -> v.accountId == accountId }
    }

    override suspend fun getFeedSnapshots(accountId: String, tabKey: String): List<LocalFeedSnapshotEntity> = mutex.withLock {
        feedSnapshots.values.filter { it.accountId == accountId && it.tabKey == tabKey }.sortedBy { it.position }
    }

    override suspend fun getFeedCursor(accountId: String, tabKey: String): LocalFeedCursorEntity? = mutex.withLock {
        feedCursors[AccountFeedTabPk(accountId, tabKey)]
    }

    override suspend fun replaceFeedSnapshots(
        accountId: String,
        tabKey: String,
        items: List<LocalFeedSnapshotEntity>,
        nextCursor: String?,
        updatedAtEpochMs: Long,
    ) {
        mutex.withLock {
            feedSnapshots.entries.removeAll { (_, v) -> v.accountId == accountId && v.tabKey == tabKey }
            items.forEach { item ->
                val scoped = item.copy(accountId = accountId, tabKey = tabKey)
                feedSnapshots[AccountFeedMessagePk(accountId, tabKey, scoped.messageId)] = scoped
            }
            feedCursors[AccountFeedTabPk(accountId, tabKey)] =
                LocalFeedCursorEntity(accountId, tabKey, nextCursor, updatedAtEpochMs)
        }
    }

    override suspend fun getFeedDrafts(accountId: String): List<LocalFeedDraftEntity> = mutex.withLock {
        feedDrafts.values.filter { it.accountId == accountId }.sortedByDescending { it.savedAtMillis }
    }

    override suspend fun getFeedDraft(accountId: String, slot: String): LocalFeedDraftEntity? = mutex.withLock {
        feedDrafts[AccountFeedKeyPk(accountId, slot)]
    }

    override suspend fun upsertFeedDraft(draft: LocalFeedDraftEntity, limit: Int) {
        mutex.withLock {
            feedDrafts[AccountFeedKeyPk(draft.accountId, draft.slot)] = draft
            val overflow = feedDrafts.values
                .filter { it.accountId == draft.accountId }
                .sortedByDescending { it.savedAtMillis }
                .drop(limit.coerceAtLeast(1))
            overflow.forEach { feedDrafts.remove(AccountFeedKeyPk(it.accountId, it.slot)) }
        }
    }

    override suspend fun deleteFeedDraft(accountId: String, slot: String) {
        mutex.withLock { feedDrafts.remove(AccountFeedKeyPk(accountId, slot)) }
    }

    override suspend fun getFeedFavoriteGifs(accountId: String): List<LocalFeedFavoriteGifEntity> = mutex.withLock {
        feedFavoriteGifs.values.filter { it.accountId == accountId }.sortedByDescending { it.savedAtMillis }
    }

    override suspend fun upsertFeedFavoriteGif(gif: LocalFeedFavoriteGifEntity, limit: Int) {
        mutex.withLock {
            feedFavoriteGifs[AccountFeedKeyPk(gif.accountId, gif.url)] = gif
            val overflow = feedFavoriteGifs.values
                .filter { it.accountId == gif.accountId }
                .sortedByDescending { it.savedAtMillis }
                .drop(limit.coerceAtLeast(1))
            overflow.forEach { feedFavoriteGifs.remove(AccountFeedKeyPk(it.accountId, it.url)) }
        }
    }

    override suspend fun upsertFeedFavoriteGifs(gifs: List<LocalFeedFavoriteGifEntity>) {
        mutex.withLock { gifs.forEach { feedFavoriteGifs[AccountFeedKeyPk(it.accountId, it.url)] = it } }
    }

    override suspend fun deleteFeedFavoriteGif(accountId: String, url: String) {
        mutex.withLock { feedFavoriteGifs.remove(AccountFeedKeyPk(accountId, url)) }
    }

    override suspend fun getFeedRecentGlyphs(accountId: String): List<LocalFeedRecentGlyphEntity> = mutex.withLock {
        feedRecentGlyphs.values
            .filter { it.accountId == accountId }
            .sortedWith(compareByDescending<LocalFeedRecentGlyphEntity> { it.score }.thenByDescending { it.lastUsedAtMillis })
    }

    override suspend fun upsertFeedRecentGlyph(glyph: LocalFeedRecentGlyphEntity, limit: Int) {
        mutex.withLock {
            feedRecentGlyphs[AccountFeedKeyPk(glyph.accountId, glyph.entry)] = glyph
            val overflow = feedRecentGlyphs.values
                .filter { it.accountId == glyph.accountId }
                .sortedWith(compareByDescending<LocalFeedRecentGlyphEntity> { it.score }.thenByDescending { it.lastUsedAtMillis })
                .drop(limit.coerceAtLeast(1))
            overflow.forEach { feedRecentGlyphs.remove(AccountFeedKeyPk(it.accountId, it.entry)) }
        }
    }

    override suspend fun upsertFeedRecentGlyphs(glyphs: List<LocalFeedRecentGlyphEntity>) {
        mutex.withLock { glyphs.forEach { feedRecentGlyphs[AccountFeedKeyPk(it.accountId, it.entry)] = it } }
    }

    override suspend fun getFeedBookmarks(accountId: String): List<LocalFeedBookmarkEntity> = mutex.withLock {
        feedBookmarks.values.filter { it.accountId == accountId }.sortedByDescending { it.bookmarkedAtEpochMs }
    }

    override suspend fun upsertFeedBookmark(bookmark: LocalFeedBookmarkEntity) {
        mutex.withLock { feedBookmarks[AccountFeedKeyPk(bookmark.accountId, bookmark.messageId)] = bookmark }
    }

    override suspend fun deleteFeedBookmark(accountId: String, messageId: String) {
        mutex.withLock { feedBookmarks.remove(AccountFeedKeyPk(accountId, messageId)) }
    }

    override suspend fun clearFeedDataForAccount(accountId: String) {
        mutex.withLock { clearFeedDataLocked(accountId) }
    }
}
