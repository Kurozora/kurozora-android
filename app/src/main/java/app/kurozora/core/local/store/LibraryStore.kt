package app.kurozora.core.local.store

import app.kurozora.core.local.db.LibraryJoinedItem
import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.LocalLibraryEntryEntity
import app.kurozora.core.local.db.LocalReviewEntity
import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.search.LibrarySearchEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kurozorakit.data.enums.KKLibrary
import java.util.UUID

/**
 * Lightweight in-memory projection of a user's library entry for O(1) UI lookups across
 * cards, shelves, detail screens, and library lists.
 */
data class LibraryEntryOverlay(
    val accountId: String,
    val kindRaw: Int,
    val remoteId: String,
    val trackableId: String,
    val status: Int,
    val isFavorited: Boolean = false,
    val isReminded: Boolean = false,
    val isHidden: Boolean = false,
    val rewatchCount: Int = 0,
    val updatedAtEpoch: Long = 0L,
) {
    val statusEnum: KKLibrary.Status
        get() = KKLibrary.Status.fromInt(status) ?: KKLibrary.Status.NONE
}

fun LocalLibraryEntryEntity.toOverlay(): LibraryEntryOverlay = LibraryEntryOverlay(
    accountId = accountId,
    kindRaw = kindRaw,
    remoteId = remoteId,
    trackableId = trackableId,
    status = status,
    isFavorited = isFavorited,
    isReminded = isReminded,
    isHidden = isHidden,
    rewatchCount = rewatchCount,
    updatedAtEpoch = updatedAtEpoch,
)

/**
 * Single source of truth for per-account local library state, personal reviews, optimistic mutations,
 * and offline queries backed by [LocalDatabaseGateway].
 */
class LibraryStore(
    private val gateway: LocalDatabaseGateway,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
    private val localIdGenerator: () -> String = {
        "${LocalLibraryEntryEntity.LOCAL_ID_PREFIX}${UUID.randomUUID()}"
    },
) {
    private val _overlayCache = MutableStateFlow<Map<String, LibraryEntryOverlay>>(emptyMap())
    val overlayCache: StateFlow<Map<String, LibraryEntryOverlay>> = _overlayCache.asStateFlow()

    private val _reviewOverlayCache = MutableStateFlow<Map<String, LocalReviewEntity>>(emptyMap())
    val reviewOverlayCache: StateFlow<Map<String, LocalReviewEntity>> = _reviewOverlayCache.asStateFlow()

    private val _changeGeneration = MutableStateFlow(0L)
    val changeGeneration: StateFlow<Long> = _changeGeneration.asStateFlow()

    /**
     * Loads all library entries and reviews for [accountId] from [gateway] into the O(1) overlay maps.
     */
    suspend fun hydrateAccount(accountId: String) {
        refreshOverlayForAccount(accountId)
    }

    /**
     * Refreshes the in-memory overlays for [accountId] from [gateway], preserving entries for any
     * other accounts present in the maps.
     */
    suspend fun refreshOverlayForAccount(accountId: String) {
        val entries = gateway.getEntriesForAccount(accountId)
        val reviews = gateway.getReviewsForAccount(accountId)
        val accountPrefix = "$accountId::"

        _overlayCache.update { current ->
            val next = LinkedHashMap<String, LibraryEntryOverlay>(current.size + entries.size)
            for ((k, v) in current) {
                if (!k.startsWith(accountPrefix)) next[k] = v
            }
            for (entry in entries) {
                val key = overlayKey(accountId, entry.kindRaw, entry.trackableId)
                val existing = next[key]
                // If both a server row and placeholder ever coexist briefly, prefer server row.
                if (existing == null || existing.remoteId.startsWith(LocalLibraryEntryEntity.LOCAL_ID_PREFIX)) {
                    next[key] = entry.toOverlay()
                }
            }
            next
        }

        _reviewOverlayCache.update { current ->
            val next = LinkedHashMap<String, LocalReviewEntity>(current.size + reviews.size)
            for ((k, v) in current) {
                if (!k.startsWith(accountPrefix)) next[k] = v
            }
            for (review in reviews) {
                next[overlayKey(accountId, review.kindRaw, review.trackableId)] = review
            }
            next
        }

        bumpGeneration()
    }

    /** O(1) lookup of effective library entry overlay for `(accountId, kindRaw, trackableId)`. */
    fun effectiveLibrary(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LibraryEntryOverlay? = _overlayCache.value[overlayKey(accountId, kindRaw, trackableId)]

    /** O(1) lookup of effective personal review overlay for `(accountId, kindRaw, trackableId)`. */
    fun effectiveReview(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ): LocalReviewEntity? = _reviewOverlayCache.value[overlayKey(accountId, kindRaw, trackableId)]

    /**
     * Optimistically adds or updates a trackable's library status.
     * When [seedTrackable] is supplied, persists the trackable metadata immediately so offline adds
     * render rich cards and never trigger trackable cursor resets.
     */
    suspend fun applyStatus(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        status: Int,
        seedTrackable: LocalTrackableEntity? = null,
    ) {
        if (seedTrackable != null) {
            gateway.upsertTrackable(seedTrackable)
        }
        if (status == KKLibrary.Status.NONE.value) {
            applyRemove(accountId, kindRaw, trackableId)
            return
        }

        val now = nowEpochSeconds()
        val existing = gateway.getEntry(accountId, kindRaw, trackableId)
        val updated = if (existing != null) {
            existing.copy(
                status = status,
                updatedAtEpoch = now,
            )
        } else {
            LocalLibraryEntryEntity(
                accountId = accountId,
                kindRaw = kindRaw,
                remoteId = localIdGenerator(),
                trackableId = trackableId,
                status = status,
                createdAtEpoch = now,
                updatedAtEpoch = now,
            )
        }
        gateway.upsertEntry(updated)
        putOverlay(updated.toOverlay())
        bumpGeneration()
    }

    /** Optimistically removes an item from the user's local library. */
    suspend fun applyRemove(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ) {
        gateway.deleteEntryByTrackable(accountId, kindRaw, trackableId)
        val key = overlayKey(accountId, kindRaw, trackableId)
        _overlayCache.update { current ->
            if (key !in current) current else current - key
        }
        bumpGeneration()
    }

    /** Optimistically toggles favorite state on an existing library entry. */
    suspend fun applyFavorite(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        isFavorited: Boolean,
    ) {
        val existing = gateway.getEntry(accountId, kindRaw, trackableId) ?: return
        val now = nowEpochSeconds()
        val updated = existing.copy(
            isFavorited = isFavorited,
            favoritedAtEpoch = if (isFavorited) now else null,
            updatedAtEpoch = now,
        )
        gateway.upsertEntry(updated)
        putOverlay(updated.toOverlay())
        bumpGeneration()
    }

    /** Optimistically toggles reminder state on an existing library entry. */
    suspend fun applyReminder(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        isReminded: Boolean,
    ) {
        val existing = gateway.getEntry(accountId, kindRaw, trackableId) ?: return
        val now = nowEpochSeconds()
        val updated = existing.copy(
            isReminded = isReminded,
            remindedAtEpoch = if (isReminded) now else null,
            updatedAtEpoch = now,
        )
        gateway.upsertEntry(updated)
        putOverlay(updated.toOverlay())
        bumpGeneration()
    }

    /** Optimistically toggles hidden visibility on an existing library entry. */
    suspend fun applyHidden(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        isHidden: Boolean,
    ) {
        val existing = gateway.getEntry(accountId, kindRaw, trackableId) ?: return
        val now = nowEpochSeconds()
        val updated = existing.copy(
            isHidden = isHidden,
            updatedAtEpoch = now,
        )
        gateway.upsertEntry(updated)
        putOverlay(updated.toOverlay())
        bumpGeneration()
    }

    /** Optimistically updates rewatch/reread/replay count on an existing library entry. */
    suspend fun applyRewatchCount(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        rewatchCount: Int,
    ) {
        val existing = gateway.getEntry(accountId, kindRaw, trackableId) ?: return
        val now = nowEpochSeconds()
        val updated = existing.copy(
            rewatchCount = rewatchCount.coerceAtLeast(0),
            updatedAtEpoch = now,
        )
        gateway.upsertEntry(updated)
        putOverlay(updated.toOverlay())
        bumpGeneration()
    }

    /** Optimistically creates or updates the user's personal rating/review for a trackable. */
    suspend fun applyRating(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
        score: Double,
        description: String? = null,
        isSpoiler: Boolean = false,
        recommendation: Int? = null,
    ) {
        val now = nowEpochSeconds()
        val existing = effectiveReview(accountId, kindRaw, trackableId)
            ?: gateway.getReviewsForAccount(accountId)
                .firstOrNull { it.kindRaw == kindRaw && it.trackableId == trackableId }
        val updated = LocalReviewEntity(
            accountId = accountId,
            kindRaw = kindRaw,
            trackableId = trackableId,
            remoteId = existing?.remoteId,
            score = score,
            description = description,
            isSpoiler = isSpoiler,
            recommendation = recommendation,
            updatedAtEpoch = now,
        )
        gateway.upsertReview(updated)
        val key = overlayKey(accountId, kindRaw, trackableId)
        _reviewOverlayCache.update { current -> current + (key to updated) }
        bumpGeneration()
    }

    /** Optimistically removes the user's personal rating/review for a trackable. */
    suspend fun applyDeleteRating(
        accountId: String,
        kindRaw: Int,
        trackableId: String,
    ) {
        gateway.deleteReview(accountId, kindRaw, trackableId)
        val key = overlayKey(accountId, kindRaw, trackableId)
        _reviewOverlayCache.update { current ->
            if (key !in current) current else current - key
        }
        bumpGeneration()
    }

    /**
     * Queries local library entries for `(accountId, kindRaw)` joined with their catalog metadata
     * and personal reviews, optionally filtered by [status], [includeHidden], and [searchQuery],
     * and ordered via [LibrarySearchEngine].
     */
    suspend fun queryLibraryItems(
        accountId: String,
        kindRaw: Int,
        status: Int? = null,
        includeHidden: Boolean = true,
        searchQuery: String = "",
        sortType: KKLibrary.SortType = KKLibrary.SortType.NONE,
        sortOption: KKLibrary.Option = KKLibrary.Option.NONE,
    ): List<LibraryJoinedItem> {
        val filteredEntries = gateway.getEntriesByKind(accountId, kindRaw)
            .filter { entry ->
                (status == null || entry.status == status) &&
                    (includeHidden || !entry.isHidden)
            }
        if (filteredEntries.isEmpty()) return emptyList()

        val trackablesByKey = gateway.getTrackables(filteredEntries.map { it.trackableKey() })
        val reviewsByKey = gateway.getReviewsForAccount(accountId)
            .asSequence()
            .filter { it.kindRaw == kindRaw }
            .associateBy { it.trackableKey() }

        val joined = filteredEntries.map { entry ->
            val key = entry.trackableKey()
            LibraryJoinedItem(
                entry = entry,
                trackable = trackablesByKey[key],
                review = reviewsByKey[key],
            )
        }

        val trimmedQuery = searchQuery.trim()
        return if (trimmedQuery.isNotEmpty()) {
            val matched = LibrarySearchEngine.search(joined, trimmedQuery)
            if (sortType == KKLibrary.SortType.NONE) {
                matched
            } else {
                LibrarySearchEngine.sortItems(matched, sortType, sortOption)
            }
        } else {
            LibrarySearchEngine.sortItems(joined, sortType, sortOption)
        }
    }

    /**
     * Computes counts per `mediaTypeName` (e.g. `"TV" -> 12, "Movie" -> 3`) for a given
     * `(accountId, kindRaw, status)` tab.
     */
    suspend fun mediaTypeCounts(
        accountId: String,
        kindRaw: Int,
        status: Int,
    ): Map<String, Int> {
        val entries = gateway.getEntriesByKind(accountId, kindRaw)
            .filter { it.status == status }
        if (entries.isEmpty()) return emptyMap()

        val trackables = gateway.getTrackables(entries.map { it.trackableKey() })
        val counts = LinkedHashMap<String, Int>()
        for (entry in entries) {
            val mediaType = trackables[entry.trackableKey()]?.mediaTypeName?.trim()
            if (!mediaType.isNullOrEmpty()) {
                counts[mediaType] = (counts[mediaType] ?: 0) + 1
            }
        }
        return counts
    }

    /** Clears all entries and reviews for `(accountId, kindRaw)` and prunes orphaned trackables. */
    suspend fun clearKind(accountId: String, kindRaw: Int) {
        gateway.clearEntriesForKind(accountId, kindRaw)
        val kindPrefix = "$accountId::$kindRaw::"
        _overlayCache.update { current ->
            current.filterKeys { !it.startsWith(kindPrefix) }
        }
        _reviewOverlayCache.update { current ->
            current.filterKeys { !it.startsWith(kindPrefix) }
        }
        bumpGeneration()
    }

    /** Clears all local data for [accountId], prunes orphaned trackables, and evicts its overlays. */
    suspend fun clearAccount(accountId: String) {
        gateway.clearAllDataForAccount(accountId)
        val accountPrefix = "$accountId::"
        _overlayCache.update { current ->
            current.filterKeys { !it.startsWith(accountPrefix) }
        }
        _reviewOverlayCache.update { current ->
            current.filterKeys { !it.startsWith(accountPrefix) }
        }
        bumpGeneration()
    }

    private fun putOverlay(overlay: LibraryEntryOverlay) {
        val key = overlayKey(overlay.accountId, overlay.kindRaw, overlay.trackableId)
        _overlayCache.update { current -> current + (key to overlay) }
    }

    private fun bumpGeneration() {
        _changeGeneration.update { it + 1L }
    }

    companion object {
        fun overlayKey(accountId: String, kindRaw: Int, trackableId: String): String =
            "$accountId::$kindRaw::$trackableId"
    }
}
