package app.kurozora.ui.screens.feed

import app.kurozora.core.feed.contracts.FeedPoll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kurozorakit.data.models.feed.message.FeedMessage

/** A change one feed/thread/profile/activity screen made, for every other screen showing it. */
sealed interface FeedMessageChange {
    /** The instance that made the change, which ignores its own echo. */
    val source: Any

    /** [message] as it now is: hearted, pinned, edited, re-shared or with a new reply count. */
    data class Updated(val message: FeedMessage, override val source: Any) : FeedMessageChange

    data class Removed(val messageId: String, override val source: Any) : FeedMessageChange

    /** New top-level messages, such as a re-share, for the feeds to show first. */
    data class Created(val messages: List<FeedMessage>, override val source: Any) : FeedMessageChange

    data class Pinned(val messageId: String, val isPinned: Boolean, override val source: Any) : FeedMessageChange

    data class Bookmarked(val messageId: String, val isBookmarked: Boolean, override val source: Any) : FeedMessageChange

    data class PollVoted(val messageId: String, val poll: FeedPoll, override val source: Any) : FeedMessageChange

    data class UserBlocked(val userId: String, override val source: Any) : FeedMessageChange

    data class UserMuted(val userId: String, val isMuted: Boolean, override val source: Any) : FeedMessageChange

    data class ConversationMuted(val messageId: String, val isMuted: Boolean, override val source: Any) : FeedMessageChange
}

/**
 * Keeps the feed and each `/feed/{id}` thread in step: every thread screen has its own
 * [FeedViewModel], so a heart given in a thread must also show in the feed behind it.
 */
class FeedMessageSync {
    private val _changes = MutableSharedFlow<FeedMessageChange>(extraBufferCapacity = 32)
    val changes: SharedFlow<FeedMessageChange> = _changes.asSharedFlow()

    fun emit(change: FeedMessageChange) {
        _changes.tryEmit(change)
    }

    private val recent = object : LinkedHashMap<String, FeedMessage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FeedMessage>?) = size > RECENT_LIMIT
    }

    /** Keeps [message] for the thread screen about to open, so it shows without a request. */
    fun remember(message: FeedMessage) {
        synchronized(recent) { recent[message.id] = message }
    }

    fun recall(messageId: String): FeedMessage? = synchronized(recent) { recent[messageId] }

    private companion object {
        const val RECENT_LIMIT = 50
    }
}
