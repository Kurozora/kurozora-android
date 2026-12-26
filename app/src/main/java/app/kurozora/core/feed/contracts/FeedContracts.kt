package app.kurozora.core.feed.contracts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FollowStatus
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * What the live feed backend and SDK currently support beyond basic text posts/replies/hearts.
 *
 * New screens and UI flows are built against the interfaces in this file as if the backend were
 * complete, while [Current] honestly reports what API v1 can execute today (no fake success).
 * Tests and Compose previews can pass [AllEnabled] to exercise every flow end to end.
 */
data class FeedCapabilities(
    val bookmarks: Boolean = false,
    val postActivity: Boolean = false,
    val unReshare: Boolean = false,
    val polls: Boolean = false,
    val images: Boolean = false,
    val mentions: Boolean = false,
    val customEmoji: Boolean = false,
    val gifSearch: Boolean = false,
    val mute: Boolean = false,
    val muteConversation: Boolean = false,
    val editedIndicator: Boolean = false,
    val realtime: Boolean = false,
) {
    companion object {
        val Current = FeedCapabilities()

        val AllEnabled = FeedCapabilities(
            bookmarks = true,
            postActivity = true,
            unReshare = true,
            polls = true,
            images = true,
            mentions = true,
            customEmoji = true,
            gifSearch = true,
            mute = true,
            muteConversation = true,
            editedIndicator = true,
            realtime = true,
        )
    }
}

/** Sort options matching Kurozora's `/feed/{id}/activity` mechanism. */
enum class FeedActivitySort(val queryKey: String) {
    RECENT("recent"),
    TOP("top");

    companion object {
        fun fromQuery(raw: String?): FeedActivitySort =
            entries.firstOrNull { it.queryKey.equals(raw?.trim(), ignoreCase = true) } ?: RECENT
    }
}

/** Tabs on `/feed/{id}/activity`. Note: `reShareCount` aggregates Quotes + Re-shares. */
enum class FeedActivityTab(val queryKey: String) {
    QUOTES("quotes"),
    RESHARES("reshares");

    companion object {
        fun fromQuery(raw: String?): FeedActivityTab =
            entries.firstOrNull { it.queryKey.equals(raw?.trim(), ignoreCase = true) } ?: QUOTES
    }
}

/** A cursor-paginated page of feed messages returned by backend-ready feed sources. */
data class FeedMessagePage(
    val items: List<FeedMessage>,
    val nextCursor: String? = null,
)

/**
 * Bookmark contract for `/feed/bookmarks` and the bookmark action on each message card.
 */
interface FeedBookmarkRepository {
    val isAvailable: Boolean

    suspend fun list(next: String? = null, limit: Int = 25): Result<FeedMessagePage>

    suspend fun toggle(messageId: String): Result<Boolean>
}

object UnavailableFeedBookmarkRepository : FeedBookmarkRepository {
    override val isAvailable: Boolean = false

    override suspend fun list(next: String?, limit: Int): Result<FeedMessagePage> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Bookmarks are not yet available in the API."))

    override suspend fun toggle(messageId: String): Result<Boolean> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Bookmarks are not yet available in the API."))
}

/**
 * Activity source for `/feed/{id}/activity` listing Quotes and Re-shares sorted by Recent or Top.
 */
interface FeedActivitySource {
    val isAvailable: Boolean

    suspend fun quotes(
        messageId: String,
        sort: FeedActivitySort = FeedActivitySort.RECENT,
        next: String? = null,
        limit: Int = 25,
    ): Result<FeedMessagePage>

    suspend fun reShares(
        messageId: String,
        sort: FeedActivitySort = FeedActivitySort.RECENT,
        next: String? = null,
        limit: Int = 25,
    ): Result<FeedMessagePage>
}

object UnavailableFeedActivitySource : FeedActivitySource {
    override val isAvailable: Boolean = false

    override suspend fun quotes(messageId: String, sort: FeedActivitySort, next: String?, limit: Int): Result<FeedMessagePage> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Post activity is not yet available in the API."))

    override suspend fun reShares(messageId: String, sort: FeedActivitySort, next: String?, limit: Int): Result<FeedMessagePage> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Post activity is not yet available in the API."))
}

/** UI-agnostic poll model ready to be mapped from SDK `FeedMessage` once the API exposes polls. */
@Serializable
data class FeedPollOption(
    val id: String,
    val label: String,
    val voteCount: Int = 0,
)

@Serializable
data class FeedPoll(
    val id: String,
    val options: List<FeedPollOption>,
    val endsAtEpochSeconds: Long? = null,
    val votedOptionIndex: Int? = null,
    val isClosed: Boolean = false,
) {
    val totalVotes: Int get() = options.sumOf { it.voteCount.coerceAtLeast(0) }
    val showResults: Boolean get() = isClosed || votedOptionIndex != null
}

/** Contract for casting a vote on a feed poll. */
interface FeedPollVoteSource {
    val isAvailable: Boolean

    suspend fun vote(messageId: String, optionIndex: Int): Result<FeedPoll>
}

object UnavailableFeedPollVoteSource : FeedPollVoteSource {
    override val isAvailable: Boolean = false

    override suspend fun vote(messageId: String, optionIndex: Int): Result<FeedPoll> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Polls are not yet available in the API."))
}

/** UI-agnostic media attachment model for a feed post (photo or GIF with optional CW flags). */
@Serializable
data class FeedAttachmentItem(
    val url: String,
    val previewUrl: String = url,
    val width: Int? = null,
    val height: Int? = null,
    val altText: String = "",
    val isGif: Boolean = false,
    val isSpoiler: Boolean = false,
    val isNsfw: Boolean = false,
)

/** Upload state for an image attached in the composer (eager upload + per-item retry). */
sealed interface FeedMediaUploadState {
    data object Idle : FeedMediaUploadState
    data object Queued : FeedMediaUploadState
    data class Uploading(val fraction: Float) : FeedMediaUploadState
    data class Uploaded(val remoteId: String) : FeedMediaUploadState
    data class Failed(val message: String) : FeedMediaUploadState
}

/** Contract for uploading composer images before or during post submission. */
interface FeedMediaUploader {
    val isAvailable: Boolean

    fun upload(localUri: String, mimeType: String?): Flow<FeedMediaUploadState>

    fun cancel(localUri: String)
}

object UnavailableFeedMediaUploader : FeedMediaUploader {
    override val isAvailable: Boolean = false

    override fun upload(localUri: String, mimeType: String?): Flow<FeedMediaUploadState> = emptyFlow()

    override fun cancel(localUri: String) = Unit
}

/** Optional backend-ready metadata accompanying a [FeedMessage] until SDK exposes these fields. */
@Serializable
data class FeedMessageExtras(
    val isBookmarked: Boolean = false,
    val isMutedConversation: Boolean = false,
    val isEdited: Boolean = false,
    val editedAtEpochSeconds: Long? = null,
    val quoteCount: Int? = null,
    val poll: FeedPoll? = null,
    val attachments: List<FeedAttachmentItem> = emptyList(),
)

/** Follow (live API) + Mute / Mute Conversation (backend-ready contracts) for feed menus. */
interface FeedModerationActions {
    val canMuteUser: Boolean
    val canMuteConversation: Boolean

    suspend fun toggleFollow(userId: String): Result<FollowStatus>
    suspend fun toggleMuteUser(userId: String): Result<Boolean>
    suspend fun toggleMuteConversation(messageId: String): Result<Boolean>
}

class DefaultFeedModerationActions(
    private val kurozoraKit: KurozoraKit,
) : FeedModerationActions {
    override val canMuteUser: Boolean = false
    override val canMuteConversation: Boolean = false

    override suspend fun toggleFollow(userId: String): Result<FollowStatus> =
        when (val res = kurozoraKit.auth().updateFollowStatus(userId)) {
            is Result.Success -> Result.Success(res.data.data.followStatus)
            is Result.Error -> res
        }

    override suspend fun toggleMuteUser(userId: String): Result<Boolean> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Muting users is not yet available in the API."))

    override suspend fun toggleMuteConversation(messageId: String): Result<Boolean> =
        Result.Error(KurozoraError.ApiError(code = "UNSUPPORTED", message = "Muting conversations is not yet available in the API."))
}

/** Persisted offline snapshot page for a feed tab (`For you` or `Following`). */
data class FeedSnapshotPage(
    val items: List<FeedMessage>,
    val nextCursor: String? = null,
    val cachedAtEpochMs: Long = 0L,
)

/** Account-scoped offline cache for feed timelines (backed by Room v2 in production). */
interface FeedSnapshotCache {
    suspend fun load(accountId: String, tabKey: String): FeedSnapshotPage?
    suspend fun save(accountId: String, tabKey: String, items: List<FeedMessage>, nextCursor: String?)
    suspend fun clearAccount(accountId: String)
}

/** Real-time events pushed over Reverb for feed timelines and open threads. */
sealed interface FeedRealtimeEvent {
    data class NewPostHint(
        val tabKey: String,
        val count: Int,
        val avatarUrls: List<String> = emptyList(),
    ) : FeedRealtimeEvent

    data class MessageUpdated(val message: FeedMessage) : FeedRealtimeEvent
    data class MessagePinned(val messageId: String, val isPinned: Boolean) : FeedRealtimeEvent
    data class MessageDeleted(val messageId: String) : FeedRealtimeEvent
    data class MetricsChanged(
        val messageId: String,
        val heartCount: Int? = null,
        val replyCount: Int? = null,
        val reShareCount: Int? = null,
    ) : FeedRealtimeEvent
}

/** Bridge supplying live feed events (no-op until the feed Reverb channel contract is wired). */
interface FeedRealtimeSource {
    val events: SharedFlow<FeedRealtimeEvent>
}

object NoOpFeedRealtimeSource : FeedRealtimeSource {
    private val _events = MutableSharedFlow<FeedRealtimeEvent>()
    override val events: SharedFlow<FeedRealtimeEvent> = _events.asSharedFlow()
}
