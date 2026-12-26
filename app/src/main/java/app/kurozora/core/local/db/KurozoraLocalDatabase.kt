package app.kurozora.core.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local-first Room SQLite database backing KurozoraLocal offline library,
 * watched episodes, personal reviews, notes, sync cursors, durable outbox,
 * and account-scoped feed snapshots/drafts/favorite GIFs/recent glyphs/bookmarks.
 *
 * Destructive migration fallback is intentionally NOT enabled — schema upgrades
 * must provide explicit migrations to preserve unsynced offline user data.
 */
@Database(
    entities = [
        LocalTrackableEntity::class,
        LocalLibraryEntryEntity::class,
        LocalReviewEntity::class,
        LocalWatchedEpisodeEntity::class,
        LocalEpisodeSnapshotEntity::class,
        LocalNoteEntity::class,
        LocalSyncCursorEntity::class,
        LocalOutboxOperationEntity::class,
        LocalFeedSnapshotEntity::class,
        LocalFeedCursorEntity::class,
        LocalFeedDraftEntity::class,
        LocalFeedFavoriteGifEntity::class,
        LocalFeedRecentGlyphEntity::class,
        LocalFeedBookmarkEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class KurozoraLocalDatabase : RoomDatabase() {
    abstract fun trackableDao(): LocalTrackableDao
    abstract fun libraryEntryDao(): LocalLibraryEntryDao
    abstract fun reviewDao(): LocalReviewDao
    abstract fun watchedEpisodeDao(): LocalWatchedEpisodeDao
    abstract fun episodeSnapshotDao(): LocalEpisodeSnapshotDao
    abstract fun noteDao(): LocalNoteDao
    abstract fun syncCursorDao(): LocalSyncCursorDao
    abstract fun outboxDao(): LocalOutboxDao
    abstract fun feedSnapshotDao(): LocalFeedSnapshotDao
    abstract fun feedCursorDao(): LocalFeedCursorDao
    abstract fun feedDraftDao(): LocalFeedDraftDao
    abstract fun feedFavoriteGifDao(): LocalFeedFavoriteGifDao
    abstract fun feedRecentGlyphDao(): LocalFeedRecentGlyphDao
    abstract fun feedBookmarkDao(): LocalFeedBookmarkDao

    companion object {
        const val DATABASE_NAME = "kurozora_local.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_snapshots` (
                        `accountId` TEXT NOT NULL,
                        `tabKey` TEXT NOT NULL,
                        `messageId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `cachedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `tabKey`, `messageId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_feed_snapshots_accountId_tabKey_position` ON `local_feed_snapshots` (`accountId`, `tabKey`, `position`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_cursors` (
                        `accountId` TEXT NOT NULL,
                        `tabKey` TEXT NOT NULL,
                        `nextCursor` TEXT,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `tabKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_drafts` (
                        `accountId` TEXT NOT NULL,
                        `slot` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `isNSFW` INTEGER NOT NULL,
                        `isSpoiler` INTEGER NOT NULL,
                        `pollOptionsJson` TEXT,
                        `pollDurationMinutes` INTEGER,
                        `mentionsJson` TEXT NOT NULL,
                        `savedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `slot`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_feed_drafts_accountId_savedAtMillis` ON `local_feed_drafts` (`accountId`, `savedAtMillis`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_favorite_gifs` (
                        `accountId` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `previewUrl` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `savedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `url`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_feed_favorite_gifs_accountId_savedAtMillis` ON `local_feed_favorite_gifs` (`accountId`, `savedAtMillis`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_recent_glyphs` (
                        `accountId` TEXT NOT NULL,
                        `entry` TEXT NOT NULL,
                        `score` REAL NOT NULL,
                        `lastUsedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `entry`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_feed_recent_glyphs_accountId_score` ON `local_feed_recent_glyphs` (`accountId`, `score`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_feed_bookmarks` (
                        `accountId` TEXT NOT NULL,
                        `messageId` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `bookmarkedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`, `messageId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_feed_bookmarks_accountId_bookmarkedAtEpochMs` ON `local_feed_bookmarks` (`accountId`, `bookmarkedAtEpochMs`)"
                )
            }
        }

        fun create(context: Context): KurozoraLocalDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                KurozoraLocalDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
