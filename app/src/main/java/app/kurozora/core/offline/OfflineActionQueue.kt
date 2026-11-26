package app.kurozora.core.offline

import app.kurozora.core.settings.AccountManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.logging.KurozoraLogger

@Serializable
sealed interface QueuedAction {
    val attempts: Int

    fun withAttempts(newAttempts: Int): QueuedAction

    @Serializable
    @SerialName("library")
    data class LibraryUpdate(
        val kind: String,
        val status: String,
        val itemIds: List<String>,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }

    @Serializable
    @SerialName("favorite")
    data class FavoriteToggle(
        val kind: String,
        val itemId: String,
        val isFavorited: Boolean? = null,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }

    @Serializable
    @SerialName("reminder")
    data class ReminderToggle(
        val kind: String,
        val itemId: String,
        val isReminded: Boolean? = null,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }

    @Serializable
    @SerialName("episode_watch")
    data class EpisodeWatchToggle(
        val episodeId: String,
        val watched: Boolean,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }

    @Serializable
    @SerialName("follow")
    data class Follow(
        val userId: String,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }

    @Serializable
    @SerialName("block")
    data class Block(
        val userId: String,
        override val attempts: Int = 0,
    ) : QueuedAction {
        override fun withAttempts(newAttempts: Int): QueuedAction = copy(attempts = newAttempts)
    }
}

/**
 * Account-scoped persistent offline action queue with smart last-write-wins coalescing
 * and reactive [pendingCount].
 */
class OfflineActionQueue(
    private val accountManager: AccountManager,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    init {
        _pendingCount.value = load().size
    }

    /**
     * Enqueues [action] using smart last-write-wins coalescing:
     * - `LibraryUpdate`: coalesces by `(kind, itemIds)` so changing `PLANNING` -> `WATCHING`
     *   replaces the previous queued entry with the newest status instead of queueing both.
     * - `FavoriteToggle` / `ReminderToggle`: coalesces by `(kind, itemId)` with newest intent.
     * - `EpisodeWatchToggle`: coalesces by `episodeId` with newest `watched` state.
     * - `Follow` / `Block`: coalesces by `userId`.
     */
    @Synchronized
    fun enqueue(action: QueuedAction): Boolean {
        if (accountManager.getScopedSettings() == null) {
            _pendingCount.value = 0
            return false
        }
        val current = load()
        val existingIdx = current.indexOfFirst { it.sameTargetAs(action) }
        val updated = if (existingIdx >= 0) {
            current.toMutableList().apply { this[existingIdx] = action.withAttempts(0) }
        } else {
            current + action
        }
        save(updated)
        return true
    }

    @Synchronized
    fun remove(action: QueuedAction) {
        val current = load()
        val updated = current.filterNot { it.sameTargetAs(action) }
        save(updated)
    }

    @Synchronized
    fun clear() {
        save(emptyList())
    }

    @Synchronized
    fun markFailed(action: QueuedAction): Boolean {
        val nextAttempts = action.attempts + 1
        val current = load()
        return if (nextAttempts >= MAX_ATTEMPTS) {
            save(current.filterNot { it.sameTargetAs(action) })
            false
        } else {
            save(current.map { if (it.sameTargetAs(action)) it.withAttempts(nextAttempts) else it })
            true
        }
    }

    @Synchronized
    fun refreshPendingCount(): Int {
        val count = load().size
        _pendingCount.value = count
        return count
    }

    @Synchronized
    fun load(): List<QueuedAction> {
        val settings = accountManager.getScopedSettings()
        if (settings == null) {
            _pendingCount.value = 0
            return emptyList()
        }
        val raw = settings[QUEUE_KEY]
        if (raw.isNullOrBlank()) {
            _pendingCount.value = 0
            return emptyList()
        }
        return try {
            val decoded = json.decodeFromString<List<QueuedAction>>(raw)
            _pendingCount.value = decoded.size
            decoded
        } catch (e: Exception) {
            KurozoraLogger.warning("[OfflineActionQueue]", "Failed to decode queue: ${e.message}")
            settings[QUEUE_KEY] = "[]"
            _pendingCount.value = 0
            emptyList()
        }
    }

    @Synchronized
    fun save(actions: List<QueuedAction>) {
        val settings = accountManager.getScopedSettings()
        if (settings == null) {
            _pendingCount.value = 0
            return
        }
        settings[QUEUE_KEY] = json.encodeToString(actions)
        _pendingCount.value = actions.size
    }

    private fun QueuedAction.sameTargetAs(other: QueuedAction): Boolean = when {
        this is QueuedAction.LibraryUpdate && other is QueuedAction.LibraryUpdate ->
            kind.equals(other.kind, ignoreCase = true) && itemIds == other.itemIds
        this is QueuedAction.FavoriteToggle && other is QueuedAction.FavoriteToggle ->
            kind.equals(other.kind, ignoreCase = true) && itemId == other.itemId
        this is QueuedAction.ReminderToggle && other is QueuedAction.ReminderToggle ->
            kind.equals(other.kind, ignoreCase = true) && itemId == other.itemId
        this is QueuedAction.EpisodeWatchToggle && other is QueuedAction.EpisodeWatchToggle ->
            episodeId == other.episodeId
        this is QueuedAction.Follow && other is QueuedAction.Follow ->
            userId == other.userId
        this is QueuedAction.Block && other is QueuedAction.Block ->
            userId == other.userId
        else -> false
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val QUEUE_KEY = "offline_action_queue"
    }
}

/**
 * Returns `true` when [this] represents either an explicit offline error, a mid-flight
 * transport/socket failure (`NetworkError` with HTTP code `<= 0`), or an `UnknownError`
 * wrapping a transport [java.io.IOException] (such as Ktor socket drops/timeouts).
 */
fun KurozoraError.isOfflineOrTransportError(): Boolean = when (this) {
    is KurozoraError.OfflineError -> true
    is KurozoraError.NetworkError -> this.code <= 0
    is KurozoraError.UnknownError -> {
        var cur: Throwable? = this.cause
        var isIo = false
        while (cur != null) {
            if (cur is java.io.IOException) {
                isIo = true
                break
            }
            cur = cur.cause
        }
        isIo
    }
    else -> false
}

/**
 * Returns `true` when [this] mutation result failed due to offline / transport drop and was
 * eligible for queuing in [OfflineActionQueue] (callers should keep optimistic UI instead of rolling back).
 */
fun Result<*>.isQueuedOffline(): Boolean =
    this is Result.Error && error.isOfflineOrTransportError()

fun Result<*>.enqueueWhenOffline(queue: OfflineActionQueue, action: QueuedAction): Boolean {
    if (this is Result.Error && error.isOfflineOrTransportError()) {
        return queue.enqueue(action)
    }
    return false
}
