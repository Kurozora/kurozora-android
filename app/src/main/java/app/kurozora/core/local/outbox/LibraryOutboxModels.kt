package app.kurozora.core.local.outbox

import kotlinx.serialization.Serializable

/**
 * Durable offline mutation operation types persisted in `local_outbox_operations`.
 *
 * @property rawValue Stable integer discriminator stored in SQLite (`operationTypeRaw`).
 * @property isBatchable Whether consecutive ready ops sharing `(operationTypeRaw, kindRaw, payloadJson)`
 * can be coalesced into a single batched API request (up to 25 IDs).
 * @property mutatesLibraryEntry Whether this operation mutates a row in `local_library_entries` or
 * `local_reviews`, requiring a reconciliation pull if permanently dropped.
 * @property dependencyOrder Relative causal priority for operations targeting the same trackable;
 * lower values MUST execute before higher values (e.g., `SET_STATUS` before `SET_FAVORITE`).
 */
enum class LibraryOutboxOperationType(
    val rawValue: Int,
    val isBatchable: Boolean,
    val mutatesLibraryEntry: Boolean,
    val dependencyOrder: Int,
) {
    SET_STATUS(0, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 0),
    SET_FAVORITE(2, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 1),
    SET_REMINDER(3, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 1),
    SET_HIDDEN(4, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 1),
    SET_REWATCH_COUNT(5, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 1),
    RATE(6, isBatchable = false, mutatesLibraryEntry = true, dependencyOrder = 1),
    DELETE_RATING(7, isBatchable = false, mutatesLibraryEntry = true, dependencyOrder = 2),
    REMOVE(1, isBatchable = true, mutatesLibraryEntry = true, dependencyOrder = 3),
    SET_EPISODE_WATCH_STATUS(8, isBatchable = false, mutatesLibraryEntry = false, dependencyOrder = 4),
    SET_SEASON_WATCH_STATUS(9, isBatchable = false, mutatesLibraryEntry = false, dependencyOrder = 4);

    companion object {
        fun fromRaw(rawValue: Int): LibraryOutboxOperationType? =
            entries.find { it.rawValue == rawValue }
    }
}

/**
 * Outcome summary of a [LibraryOutbox.flush] pass for a single account.
 */
data class OutboxFlushResult(
    val sentCount: Int = 0,
    val remainingCount: Int = 0,
    val needsReconcile: Boolean = false,
    val pausedForAuth: Boolean = false,
    val throttledUntilEpochMs: Long? = null,
    val abortedAccountMismatch: Boolean = false,
)

@Serializable
internal data class SetStatusPayload(
    val status: Int,
)

@Serializable
internal data class SetFavoritePayload(
    val isFavorited: Boolean,
)

@Serializable
internal data class SetReminderPayload(
    val isReminded: Boolean,
)

@Serializable
internal data class SetHiddenPayload(
    val isHidden: Boolean,
)

@Serializable
internal data class SetRewatchCountPayload(
    val rewatchCount: Int,
)

@Serializable
internal data class RatePayload(
    val score: Double,
    val description: String? = null,
    val isSpoiler: Boolean = false,
    val recommendation: Int? = null,
)

@Serializable
internal data class WatchStatusPayload(
    val baseWatched: Boolean,
    val desiredWatched: Boolean,
    val showId: String? = null,
)

@Serializable
internal data class TrackableSeedSnapshot(
    val kindRaw: Int,
    val trackableId: String,
    val slug: String = "",
    val title: String,
    val posterUrl: String? = null,
)
