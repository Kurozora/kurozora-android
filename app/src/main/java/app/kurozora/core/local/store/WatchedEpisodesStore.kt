package app.kurozora.core.local.store

import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.LocalWatchedEpisodeEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Room-backed store persisting per-account watched episode state across process death.
 * Keys in [watchedMap] follow `"$accountId::$episodeId"` for clean multi-account isolation.
 */
class WatchedEpisodesStore(
    private val gateway: LocalDatabaseGateway,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
) {
    private val _watchedMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val watchedMap: StateFlow<Map<String, Boolean>> = _watchedMap.asStateFlow()

    /**
     * Loads persisted watched episodes for [accountId] into [watchedMap],
     * preserving entries belonging to any other accounts.
     */
    suspend fun hydrateAccount(accountId: String) {
        val rows = gateway.getWatchedEpisodesForAccount(accountId)
        val accountPrefix = "$accountId::"
        _watchedMap.update { current ->
            val next = LinkedHashMap<String, Boolean>(current.size + rows.size)
            for ((k, v) in current) {
                if (!k.startsWith(accountPrefix)) next[k] = v
            }
            for (row in rows) {
                next[key(accountId, row.episodeId)] = row.isWatched
            }
            next
        }
    }

    /** O(1) lookup of persisted watched state; returns `null` if unknown/not yet observed. */
    fun isWatched(accountId: String, episodeId: String): Boolean? =
        _watchedMap.value[key(accountId, episodeId)]

    /** Persists a single episode's watched state for [accountId] and updates [watchedMap]. */
    suspend fun setWatched(
        accountId: String,
        episodeId: String,
        showId: String? = null,
        isWatched: Boolean,
    ) {
        val now = nowEpochSeconds()
        gateway.upsertWatchedEpisode(
            LocalWatchedEpisodeEntity(
                accountId = accountId,
                episodeId = episodeId,
                showId = showId,
                isWatched = isWatched,
                watchedAtEpoch = if (isWatched) now else null,
                updatedAtEpoch = now,
            )
        )
        _watchedMap.update { current -> current + (key(accountId, episodeId) to isWatched) }
    }

    /** Batch-persists a set of server-confirmed watched episode IDs for [accountId]. */
    suspend fun applyServerBatch(
        accountId: String,
        watchedIds: Set<String>,
        showId: String? = null,
    ) {
        if (watchedIds.isEmpty()) return
        val now = nowEpochSeconds()
        val entities = watchedIds.map { epId ->
            LocalWatchedEpisodeEntity(
                accountId = accountId,
                episodeId = epId,
                showId = showId,
                isWatched = true,
                watchedAtEpoch = now,
                updatedAtEpoch = now,
            )
        }
        gateway.upsertWatchedEpisodes(entities)
        _watchedMap.update { current ->
            val next = LinkedHashMap<String, Boolean>(current.size + watchedIds.size)
            next.putAll(current)
            for (epId in watchedIds) {
                next[key(accountId, epId)] = true
            }
            next
        }
    }

    /** Clears persisted watched episodes for [accountId] only, preserving other accounts. */
    suspend fun clearAccount(accountId: String) {
        gateway.clearWatchedEpisodesForAccount(accountId)
        val accountPrefix = "$accountId::"
        _watchedMap.update { current ->
            current.filterKeys { !it.startsWith(accountPrefix) }
        }
    }

    companion object {
        fun key(accountId: String, episodeId: String): String = "$accountId::$episodeId"
    }
}
