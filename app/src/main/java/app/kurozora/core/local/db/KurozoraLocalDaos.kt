package app.kurozora.core.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LocalTrackableDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalTrackableEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalTrackableEntity>)

    @Query("SELECT * FROM local_trackables WHERE kindRaw = :kindRaw AND trackableId IN (:ids)")
    suspend fun getByKindAndIds(kindRaw: Int, ids: List<String>): List<LocalTrackableEntity>

    @Query(
        """
        DELETE FROM local_trackables
        WHERE NOT EXISTS (
            SELECT 1 FROM local_library_entries e
            WHERE e.kindRaw = local_trackables.kindRaw
              AND e.trackableId = local_trackables.trackableId
        )
        """
    )
    suspend fun deleteOrphans(): Int
}

@Dao
interface LocalLibraryEntryDao {
    @Query("SELECT * FROM local_library_entries WHERE accountId = :accountId")
    suspend fun getForAccount(accountId: String): List<LocalLibraryEntryEntity>

    @Query("SELECT * FROM local_library_entries WHERE accountId = :accountId AND kindRaw = :kindRaw")
    suspend fun getByKind(accountId: String, kindRaw: Int): List<LocalLibraryEntryEntity>

    @Query(
        """
        SELECT * FROM local_library_entries
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND trackableId = :trackableId
        ORDER BY CASE WHEN remoteId LIKE 'local-%' THEN 1 ELSE 0 END ASC, updatedAtEpoch DESC
        LIMIT 1
        """
    )
    suspend fun getByTrackable(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LocalLibraryEntryEntity?

    @Query(
        """
        SELECT * FROM local_library_entries
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND remoteId = :remoteId
        LIMIT 1
        """
    )
    suspend fun getByRemoteId(
        accountId: String,
        kindRaw: Int,
        remoteId: String,
    ): LocalLibraryEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalLibraryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalLibraryEntryEntity>)

    @Query(
        """
        DELETE FROM local_library_entries
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND remoteId = :remoteId
        """
    )
    suspend fun deleteByRemoteId(accountId: String, kindRaw: Int, remoteId: String): Int

    @Query(
        """
        DELETE FROM local_library_entries
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND trackableId = :trackableId
        """
    )
    suspend fun deleteByTrackable(accountId: String, kindRaw: Int, trackableId: String): Int

    @Query(
        """
        DELETE FROM local_library_entries
        WHERE accountId = :accountId
          AND kindRaw = :kindRaw
          AND trackableId = :trackableId
          AND remoteId LIKE 'local-%'
        """
    )
    suspend fun deleteLocalPlaceholdersForTrackable(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): Int

    @Query("DELETE FROM local_library_entries WHERE accountId = :accountId AND kindRaw = :kindRaw")
    suspend fun deleteByKind(accountId: String, kindRaw: Int): Int

    @Query("DELETE FROM local_library_entries WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM local_library_entries e
        WHERE e.accountId = :accountId
          AND NOT EXISTS (
              SELECT 1 FROM local_trackables t
              WHERE t.kindRaw = e.kindRaw AND t.trackableId = e.trackableId
          )
        """
    )
    suspend fun countEntriesWithoutTrackable(accountId: String): Int
}

@Dao
interface LocalReviewDao {
    @Query("SELECT * FROM local_reviews WHERE accountId = :accountId")
    suspend fun getForAccount(accountId: String): List<LocalReviewEntity>

    @Query(
        """
        SELECT * FROM local_reviews
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND trackableId = :trackableId
        LIMIT 1
        """
    )
    suspend fun getByTrackable(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LocalReviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalReviewEntity>)

    @Query(
        """
        DELETE FROM local_reviews
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND trackableId = :trackableId
        """
    )
    suspend fun deleteByTrackable(accountId: String, kindRaw: Int, trackableId: String): Int

    @Query("DELETE FROM local_reviews WHERE accountId = :accountId AND kindRaw = :kindRaw")
    suspend fun deleteByKind(accountId: String, kindRaw: Int): Int

    @Query("DELETE FROM local_reviews WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalWatchedEpisodeDao {
    @Query("SELECT * FROM local_watched_episodes WHERE accountId = :accountId")
    suspend fun getForAccount(accountId: String): List<LocalWatchedEpisodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalWatchedEpisodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalWatchedEpisodeEntity>)

    @Query("DELETE FROM local_watched_episodes WHERE accountId = :accountId AND episodeId = :episodeId")
    suspend fun deleteByEpisodeId(accountId: String, episodeId: String): Int

    @Query("DELETE FROM local_watched_episodes WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalEpisodeSnapshotDao {
    @Query("SELECT * FROM local_episode_snapshots WHERE accountId = :accountId ORDER BY startedAtEpoch ASC")
    suspend fun getForAccount(accountId: String): List<LocalEpisodeSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalEpisodeSnapshotEntity>)

    @Query("DELETE FROM local_episode_snapshots WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalNoteDao {
    @Query("SELECT * FROM local_notes WHERE accountId = :accountId")
    suspend fun getForAccount(accountId: String): List<LocalNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalNoteEntity)

    @Query("DELETE FROM local_notes WHERE accountId = :accountId AND kindRaw = :kindRaw AND itemId = :itemId")
    suspend fun delete(accountId: String, kindRaw: Int, itemId: String): Int

    @Query("DELETE FROM local_notes WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalSyncCursorDao {
    @Query(
        """
        SELECT * FROM local_sync_cursors
        WHERE accountId = :accountId AND stream != '__meta__'
        """
    )
    suspend fun getForAccount(accountId: String): List<LocalSyncCursorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalSyncCursorEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalSyncCursorEntity>)

    @Query("DELETE FROM local_sync_cursors WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int

    @Query(
        """
        DELETE FROM local_sync_cursors
        WHERE accountId = :accountId AND stream NOT IN ('entries', '__meta__')
        """
    )
    suspend fun deleteNonEntryCursors(accountId: String): Int

    @Query("SELECT MAX(syncedAtEpoch) FROM local_sync_cursors WHERE accountId = :accountId AND syncedAtEpoch > 0")
    suspend fun getMaxSyncedAtEpoch(accountId: String): Long?

    @Query("SELECT MAX(lastServerStateVersion) FROM local_sync_cursors WHERE accountId = :accountId")
    suspend fun getMaxServerStateVersion(accountId: String): Long?

    @Query("SELECT MAX(throttledUntilEpochMs) FROM local_sync_cursors WHERE accountId = :accountId")
    suspend fun getMaxThrottledUntil(accountId: String): Long?

    @Query("UPDATE local_sync_cursors SET throttledUntilEpochMs = :untilEpochMs WHERE accountId = :accountId")
    suspend fun updateThrottledUntil(accountId: String, untilEpochMs: Long?): Int
}

@Dao
interface LocalOutboxDao {
    @Query(
        """
        SELECT * FROM local_outbox_operations
        WHERE accountId = :accountId
        ORDER BY createdAtEpochMs ASC, id ASC
        """
    )
    suspend fun getForAccount(accountId: String): List<LocalOutboxOperationEntity>

    @Query(
        """
        SELECT COUNT(*) FROM local_outbox_operations
        WHERE accountId = :accountId AND status = 'PENDING'
        """
    )
    suspend fun getPendingCount(accountId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalOutboxOperationEntity)

    @Query("DELETE FROM local_outbox_operations WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int

    @Query(
        """
        DELETE FROM local_outbox_operations
        WHERE accountId = :accountId AND kindRaw = :kindRaw AND trackableId = :trackableId
        """
    )
    suspend fun deleteForTrackable(accountId: String, kindRaw: Int, trackableId: String): Int

    @Query("DELETE FROM local_outbox_operations WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int

    @Query("DELETE FROM local_outbox_operations WHERE accountId = :accountId AND kindRaw = :kindRaw")
    suspend fun deleteForKind(accountId: String, kindRaw: Int): Int
}

@Dao
interface LocalFeedSnapshotDao {
    @Query("SELECT * FROM local_feed_snapshots WHERE accountId = :accountId AND tabKey = :tabKey ORDER BY position ASC")
    suspend fun getForTab(accountId: String, tabKey: String): List<LocalFeedSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalFeedSnapshotEntity>)

    @Query("DELETE FROM local_feed_snapshots WHERE accountId = :accountId AND tabKey = :tabKey")
    suspend fun deleteForTab(accountId: String, tabKey: String): Int

    @Query("DELETE FROM local_feed_snapshots WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalFeedCursorDao {
    @Query("SELECT * FROM local_feed_cursors WHERE accountId = :accountId AND tabKey = :tabKey LIMIT 1")
    suspend fun getForTab(accountId: String, tabKey: String): LocalFeedCursorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFeedCursorEntity)

    @Query("DELETE FROM local_feed_cursors WHERE accountId = :accountId AND tabKey = :tabKey")
    suspend fun deleteForTab(accountId: String, tabKey: String): Int

    @Query("DELETE FROM local_feed_cursors WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalFeedDraftDao {
    @Query("SELECT * FROM local_feed_drafts WHERE accountId = :accountId ORDER BY savedAtMillis DESC")
    suspend fun getForAccount(accountId: String): List<LocalFeedDraftEntity>

    @Query("SELECT * FROM local_feed_drafts WHERE accountId = :accountId AND slot = :slot LIMIT 1")
    suspend fun getBySlot(accountId: String, slot: String): LocalFeedDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFeedDraftEntity)

    @Query("DELETE FROM local_feed_drafts WHERE accountId = :accountId AND slot = :slot")
    suspend fun deleteBySlot(accountId: String, slot: String): Int

    @Query("DELETE FROM local_feed_drafts WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalFeedFavoriteGifDao {
    @Query("SELECT * FROM local_feed_favorite_gifs WHERE accountId = :accountId ORDER BY savedAtMillis DESC")
    suspend fun getForAccount(accountId: String): List<LocalFeedFavoriteGifEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFeedFavoriteGifEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalFeedFavoriteGifEntity>)

    @Query("DELETE FROM local_feed_favorite_gifs WHERE accountId = :accountId AND url = :url")
    suspend fun deleteByUrl(accountId: String, url: String): Int

    @Query("DELETE FROM local_feed_favorite_gifs WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalFeedRecentGlyphDao {
    @Query("SELECT * FROM local_feed_recent_glyphs WHERE accountId = :accountId ORDER BY score DESC, lastUsedAtMillis DESC")
    suspend fun getForAccount(accountId: String): List<LocalFeedRecentGlyphEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFeedRecentGlyphEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalFeedRecentGlyphEntity>)

    @Query("DELETE FROM local_feed_recent_glyphs WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}

@Dao
interface LocalFeedBookmarkDao {
    @Query("SELECT * FROM local_feed_bookmarks WHERE accountId = :accountId ORDER BY bookmarkedAtEpochMs DESC")
    suspend fun getForAccount(accountId: String): List<LocalFeedBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFeedBookmarkEntity)

    @Query("DELETE FROM local_feed_bookmarks WHERE accountId = :accountId AND messageId = :messageId")
    suspend fun deleteByMessageId(accountId: String, messageId: String): Int

    @Query("DELETE FROM local_feed_bookmarks WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String): Int
}
