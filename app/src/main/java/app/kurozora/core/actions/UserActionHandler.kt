package app.kurozora.core.actions

import app.kurozora.core.local.db.LocalTrackableEntity
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.offline.enqueueWhenOffline
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.ui.screens.explore.ItemType
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FavoriteStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ReminderStatus
import kurozorakit.data.models.episode.update.EpisodeUpdateResponse
import kurozorakit.data.models.favorite.FavoriteResponse
import kurozorakit.data.models.library.LibraryUpdateResponse
import kurozorakit.data.models.user.reminder.ReminderResponse
import kurozorakit.data.models.user.update.block.BlockUpdateResponse
import kurozorakit.data.models.user.update.follow.FollowUpdateResponse
import kurozorakit.shared.Result

/**
 * Centralizes user-driven `KurozoraKit` mutations with Room SSOT mirroring ([LibraryStore] /
 * [WatchedEpisodesStore]) and durable [LibraryOutbox] offline fallback (or legacy
 * [OfflineActionQueue] fallback when Room dependencies are not wired or for Follow/Block actions).
 *
 * Pass `enqueueOnFailure = false` when replaying actions inside `drainOfflineQueue()` so
 * replay failures never double-enqueue.
 */
class UserActionHandler(
    private val kurozoraKit: KurozoraKit,
    private val offlineActionQueue: OfflineActionQueue,
    private val libraryOutbox: LibraryOutbox? = null,
    private val libraryStore: LibraryStore? = null,
    private val watchedEpisodesStore: WatchedEpisodesStore? = null,
    private val activeAccountIdProvider: () -> String? = { null },
) {
    private fun resolveAccountId(): String? = activeAccountIdProvider()?.takeIf { it.isNotBlank() }

    fun kindFor(type: ItemType): KKLibrary.Kind? = when (type) {
        ItemType.Show -> KKLibrary.Kind.SHOWS
        ItemType.Literature -> KKLibrary.Kind.LITERATURES
        ItemType.Game -> KKLibrary.Kind.GAMES
        else -> null
    }

    suspend fun updateLibraryStatus(
        itemId: String,
        newStatus: KKLibrary.Status,
        kind: KKLibrary.Kind,
        enqueueOnFailure: Boolean = true,
        seedTrackable: LocalTrackableEntity? = null,
    ): Result<LibraryUpdateResponse> = updateLibraryStatusBatch(
        itemIds = listOf(itemId),
        newStatus = newStatus,
        kind = kind,
        enqueueOnFailure = enqueueOnFailure,
        seedTrackables = seedTrackable?.let { mapOf(itemId to it) } ?: emptyMap(),
    )

    suspend fun updateLibraryStatusBatch(
        itemIds: List<String>,
        newStatus: KKLibrary.Status,
        kind: KKLibrary.Kind,
        enqueueOnFailure: Boolean = true,
        seedTrackables: Map<String, LocalTrackableEntity> = emptyMap(),
    ): Result<LibraryUpdateResponse> {
        val cleanIds = itemIds.filter { it.isNotBlank() }.distinct()
        val result = if (newStatus == KKLibrary.Status.NONE) {
            kurozoraKit.user().removeFromMyLibrary(kind, cleanIds)
        } else {
            kurozoraKit.user().addToLibrary(kind, newStatus, cleanIds)
        }
        val accountId = resolveAccountId()
        if (cleanIds.isNotEmpty()) {
            when (result) {
                is Result.Success -> {
                    if (libraryStore != null && accountId != null) {
                        for (id in cleanIds) {
                            if (newStatus == KKLibrary.Status.NONE) {
                                libraryStore.applyRemove(accountId, kind.value, id)
                            } else {
                                libraryStore.applyStatus(
                                    accountId = accountId,
                                    kindRaw = kind.value,
                                    trackableId = id,
                                    status = newStatus.value,
                                    seedTrackable = seedTrackables[id],
                                )
                            }
                        }
                    }
                }
                is Result.Error -> {
                    if (enqueueOnFailure && result.error.isOfflineOrTransportError()) {
                        if (libraryOutbox != null && accountId != null) {
                            for (id in cleanIds) {
                                if (newStatus == KKLibrary.Status.NONE) {
                                    libraryOutbox.enqueueRemove(accountId, kind, id)
                                } else {
                                    libraryOutbox.enqueueSetStatus(
                                        accountId = accountId,
                                        kind = kind,
                                        trackableId = id,
                                        status = newStatus,
                                        seedTrackable = seedTrackables[id],
                                    )
                                }
                            }
                        } else {
                            result.enqueueWhenOffline(
                                offlineActionQueue,
                                QueuedAction.LibraryUpdate(kind.name, newStatus.name, cleanIds),
                            )
                        }
                    }
                }
            }
        }
        return result
    }

    suspend fun updateFavorite(
        itemId: String,
        kind: KKLibrary.Kind,
        isFavorited: Boolean? = null,
        enqueueOnFailure: Boolean = true,
    ): Result<FavoriteResponse> {
        val result = kurozoraKit.user().updateMyFavorites(kind, listOf(itemId), isFavorited)
        val accountId = resolveAccountId()
        when (result) {
            is Result.Success -> {
                if (libraryStore != null && accountId != null) {
                    val resolvedFavorite = when (result.data.data.favoriteStatus) {
                        FavoriteStatus.favorited -> true
                        FavoriteStatus.notFavorited -> false
                        FavoriteStatus.disabled -> isFavorited
                    }
                    if (resolvedFavorite != null) {
                        libraryStore.applyFavorite(accountId, kind.value, itemId, resolvedFavorite)
                    }
                }
            }
            is Result.Error -> {
                if (enqueueOnFailure && result.error.isOfflineOrTransportError()) {
                    if (libraryOutbox != null && accountId != null) {
                        val desired = isFavorited
                            ?: !(libraryStore?.effectiveLibrary(accountId, kind.value, itemId)?.isFavorited ?: false)
                        libraryOutbox.enqueueSetFavorite(
                            accountId = accountId,
                            kind = kind,
                            trackableId = itemId,
                            isFavorited = desired,
                        )
                    } else {
                        result.enqueueWhenOffline(
                            offlineActionQueue,
                            QueuedAction.FavoriteToggle(kind.name, itemId, isFavorited = isFavorited),
                        )
                    }
                }
            }
        }
        return result
    }

    suspend fun updateReminder(
        itemId: String,
        kind: KKLibrary.Kind,
        isReminded: Boolean? = null,
        enqueueOnFailure: Boolean = true,
        seedTrackable: LocalTrackableEntity? = null,
    ): Result<ReminderResponse> {
        val result = kurozoraKit.user().updateReminderStatus(kind, listOf(itemId), isReminded)
        val accountId = resolveAccountId()
        when (result) {
            is Result.Success -> {
                if (libraryStore != null && accountId != null) {
                    val resolvedReminder = when (result.data.data.reminderStatus) {
                        ReminderStatus.reminded -> true
                        ReminderStatus.notReminded -> false
                        ReminderStatus.disabled -> isReminded
                    }
                    if (resolvedReminder != null) {
                        if (resolvedReminder && libraryStore.effectiveLibrary(accountId, kind.value, itemId) == null) {
                            libraryStore.applyStatus(
                                accountId = accountId,
                                kindRaw = kind.value,
                                trackableId = itemId,
                                status = KKLibrary.Status.PLANNING.value,
                                seedTrackable = seedTrackable,
                            )
                        }
                        libraryStore.applyReminder(accountId, kind.value, itemId, resolvedReminder)
                    }
                }
            }
            is Result.Error -> {
                if (enqueueOnFailure && result.error.isOfflineOrTransportError()) {
                    if (libraryOutbox != null && accountId != null) {
                        val desired = isReminded
                            ?: !(libraryStore?.effectiveLibrary(accountId, kind.value, itemId)?.isReminded ?: false)
                        libraryOutbox.enqueueSetReminder(
                            accountId = accountId,
                            kind = kind,
                            trackableId = itemId,
                            isReminded = desired,
                            seedTrackable = seedTrackable,
                        )
                    } else {
                        result.enqueueWhenOffline(
                            offlineActionQueue,
                            QueuedAction.ReminderToggle(kind.name, itemId, isReminded = isReminded),
                        )
                    }
                }
            }
        }
        return result
    }

    suspend fun toggleEpisodeWatched(
        episodeId: String,
        desiredWatched: Boolean? = null,
        enqueueOnFailure: Boolean = true,
        showId: String? = null,
        baseServerWatched: Boolean? = null,
    ): Result<EpisodeUpdateResponse> {
        val result = if (desiredWatched == false) {
            kurozoraKit.episode().clearEpisodeWatchStatus(episodeId)
        } else {
            kurozoraKit.episode().updateEpisodeWatchStatus(episodeId)
        }
        val accountId = resolveAccountId()
        when (result) {
            is Result.Success -> {
                if (watchedEpisodesStore != null && accountId != null) {
                    val actualWatched = result.data.data.isWatched
                    watchedEpisodesStore.setWatched(
                        accountId = accountId,
                        episodeId = episodeId,
                        showId = showId,
                        isWatched = actualWatched,
                    )
                }
            }
            is Result.Error -> {
                if (enqueueOnFailure && result.error.isOfflineOrTransportError()) {
                    if (libraryOutbox != null && accountId != null) {
                        val targetWatched = desiredWatched ?: true
                        libraryOutbox.enqueueSetEpisodeWatchStatus(
                            accountId = accountId,
                            episodeId = episodeId,
                            showId = showId,
                            baseServerWatched = baseServerWatched ?: !targetWatched,
                            desiredWatched = targetWatched,
                        )
                    } else {
                        result.enqueueWhenOffline(
                            offlineActionQueue,
                            QueuedAction.EpisodeWatchToggle(episodeId = episodeId, watched = desiredWatched ?: true),
                        )
                    }
                }
            }
        }
        return result
    }

    suspend fun updateLibraryHidden(
        itemIds: List<String>,
        kind: KKLibrary.Kind,
        isHidden: Boolean,
        enqueueOnFailure: Boolean = true,
    ): Result<LibraryUpdateResponse> {
        val cleanIds = itemIds.filter { it.isNotBlank() }.distinct()
        val result = kurozoraKit.user().updateMyLibrary(
            libraryKind = kind,
            modelIDs = cleanIds,
            isHidden = isHidden,
        )
        val accountId = resolveAccountId()
        if (cleanIds.isNotEmpty() && accountId != null) {
            when (result) {
                is Result.Success -> {
                    if (libraryStore != null) {
                        for (id in cleanIds) {
                            libraryStore.applyHidden(accountId, kind.value, id, isHidden)
                        }
                    }
                }
                is Result.Error -> {
                    if (enqueueOnFailure && result.error.isOfflineOrTransportError() && libraryOutbox != null) {
                        for (id in cleanIds) {
                            libraryOutbox.enqueueSetHidden(accountId, kind, id, isHidden)
                        }
                    }
                }
            }
        }
        return result
    }

    suspend fun updateLibraryRewatchCount(
        itemId: String,
        kind: KKLibrary.Kind,
        rewatchCount: Int,
        enqueueOnFailure: Boolean = true,
    ): Result<LibraryUpdateResponse> {
        val sanitizedCount = rewatchCount.coerceAtLeast(0)
        val result = kurozoraKit.user().updateMyLibrary(
            libraryKind = kind,
            modelIDs = listOf(itemId),
            rewatchCount = sanitizedCount,
        )
        val accountId = resolveAccountId()
        if (itemId.isNotBlank() && accountId != null) {
            when (result) {
                is Result.Success -> {
                    libraryStore?.applyRewatchCount(accountId, kind.value, itemId, sanitizedCount)
                }
                is Result.Error -> {
                    if (enqueueOnFailure && result.error.isOfflineOrTransportError() && libraryOutbox != null) {
                        libraryOutbox.enqueueSetRewatchCount(accountId, kind, itemId, sanitizedCount)
                    }
                }
            }
        }
        return result
    }

    suspend fun toggleFollow(
        userId: String,
        enqueueOnFailure: Boolean = true,
    ): Result<FollowUpdateResponse> {
        val result = kurozoraKit.auth().updateFollowStatus(userId)
        if (enqueueOnFailure) {
            result.enqueueWhenOffline(offlineActionQueue, QueuedAction.Follow(userId))
        }
        return result
    }

    suspend fun toggleBlock(
        userId: String,
        enqueueOnFailure: Boolean = true,
    ): Result<BlockUpdateResponse> {
        val result = kurozoraKit.auth().updateBlockStatus(userId)
        if (enqueueOnFailure) {
            result.enqueueWhenOffline(offlineActionQueue, QueuedAction.Block(userId))
        }
        return result
    }
}
