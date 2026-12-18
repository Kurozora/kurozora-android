package app.kurozora.core.local.sync

/**
 * Coarse phase of an active [LibrarySyncEngine] pass for UI banners and diagnostics.
 */
enum class SyncStage {
    IDLE,
    FLUSHING_OUTBOX,
    PULLING_DELTA,
    RECONCILING,
}

/**
 * Immutable snapshot of the current library synchronization state.
 */
data class LibrarySyncProgressSnapshot(
    val isSyncing: Boolean = false,
    val accountId: String? = null,
    val stage: SyncStage = SyncStage.IDLE,
    val processedEntries: Int = 0,
    val processedTrackables: Int = 0,
    val pendingOutboxCount: Int = 0,
    val lastSyncedAtEpoch: Long? = null,
    val errorMessage: String? = null,
)

/**
 * Event emitted on [LibrarySyncEngine.syncEvents] whenever a pull or reconciliation completes.
 */
data class LibrarySyncEvent(
    val accountId: String,
    val syncedEntries: Int,
    val syncedTrackables: Int,
    val serverStateVersion: Long?,
    val timestampEpoch: Long,
)

/**
 * Structured outcome returned by [LibrarySyncEngine.syncAll] and related sync triggers.
 */
data class LibrarySyncResult(
    val succeeded: Boolean,
    val accountId: String,
    val syncedEntries: Int = 0,
    val syncedTrackables: Int = 0,
    val sentOutboxCount: Int = 0,
    val remainingOutboxCount: Int = 0,
    val serverStateVersion: Long? = null,
    val deferred: Boolean = false,
    val pausedForAuth: Boolean = false,
    val throttledUntilEpochMs: Long? = null,
    val abortedAccountMismatch: Boolean = false,
    val errorMessage: String? = null,
)
