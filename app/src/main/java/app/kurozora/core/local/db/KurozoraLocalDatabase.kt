package app.kurozora.core.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local-first Room SQLite database backing KurozoraLocal offline library,
 * watched episodes, personal reviews, notes, sync cursors, and durable outbox.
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
    ],
    version = 1,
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

    companion object {
        const val DATABASE_NAME = "kurozora_local.db"

        fun create(context: Context): KurozoraLocalDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                KurozoraLocalDatabase::class.java,
                DATABASE_NAME,
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
