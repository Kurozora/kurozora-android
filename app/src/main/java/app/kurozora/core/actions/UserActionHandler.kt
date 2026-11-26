package app.kurozora.core.actions

import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.offline.enqueueWhenOffline
import app.kurozora.ui.screens.explore.ItemType
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.episode.update.EpisodeUpdateResponse
import kurozorakit.data.models.favorite.FavoriteResponse
import kurozorakit.data.models.library.LibraryUpdateResponse
import kurozorakit.data.models.user.reminder.ReminderResponse
import kurozorakit.data.models.user.update.block.BlockUpdateResponse
import kurozorakit.data.models.user.update.follow.FollowUpdateResponse
import kurozorakit.shared.Result

/**
 * Centralizes user-driven `KurozoraKit` mutations with automatic [OfflineActionQueue] fallback
 * on both `OfflineError` and mid-flight transport `NetworkError(code <= 0)`.
 *
 * Pass `enqueueOnFailure = false` when replaying actions inside `drainOfflineQueue()` so
 * replay failures never double-enqueue.
 */
class UserActionHandler(
    private val kurozoraKit: KurozoraKit,
    private val offlineActionQueue: OfflineActionQueue,
) {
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
    ): Result<LibraryUpdateResponse> = updateLibraryStatusBatch(
        itemIds = listOf(itemId),
        newStatus = newStatus,
        kind = kind,
        enqueueOnFailure = enqueueOnFailure,
    )

    suspend fun updateLibraryStatusBatch(
        itemIds: List<String>,
        newStatus: KKLibrary.Status,
        kind: KKLibrary.Kind,
        enqueueOnFailure: Boolean = true,
    ): Result<LibraryUpdateResponse> {
        val cleanIds = itemIds.filter { it.isNotBlank() }.distinct()
        val result = if (newStatus == KKLibrary.Status.NONE) {
            kurozoraKit.user().removeFromMyLibrary(kind, cleanIds)
        } else {
            kurozoraKit.user().addToLibrary(kind, newStatus, cleanIds)
        }
        if (enqueueOnFailure && cleanIds.isNotEmpty()) {
            result.enqueueWhenOffline(
                offlineActionQueue,
                QueuedAction.LibraryUpdate(kind.name, newStatus.name, cleanIds),
            )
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
        if (enqueueOnFailure) {
            result.enqueueWhenOffline(
                offlineActionQueue,
                QueuedAction.FavoriteToggle(kind.name, itemId, isFavorited = isFavorited),
            )
        }
        return result
    }

    suspend fun updateReminder(
        itemId: String,
        kind: KKLibrary.Kind,
        isReminded: Boolean? = null,
        enqueueOnFailure: Boolean = true,
    ): Result<ReminderResponse> {
        val result = kurozoraKit.user().updateReminderStatus(kind, listOf(itemId), isReminded)
        if (enqueueOnFailure) {
            result.enqueueWhenOffline(
                offlineActionQueue,
                QueuedAction.ReminderToggle(kind.name, itemId, isReminded = isReminded),
            )
        }
        return result
    }

    suspend fun toggleEpisodeWatched(
        episodeId: String,
        desiredWatched: Boolean? = null,
        enqueueOnFailure: Boolean = true,
    ): Result<EpisodeUpdateResponse> {
        val result = kurozoraKit.episode().updateEpisodeWatchStatus(episodeId)
        if (enqueueOnFailure) {
            result.enqueueWhenOffline(
                offlineActionQueue,
                QueuedAction.EpisodeWatchToggle(episodeId = episodeId, watched = desiredWatched ?: true),
            )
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
