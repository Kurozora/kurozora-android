package app.kurozora.ui.screens.feed.bookmarks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.feed.contracts.FeedBookmarkRepository
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.withImmutableHeart
import app.kurozora.core.util.withImmutablePin
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.feed.FeedMessageChange
import app.kurozora.ui.screens.feed.FeedMessageSync
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

data class FeedBookmarksState(
    val paged: PagedState<FeedMessage> = PagedState(),
    val isRefreshing: Boolean = false,
    val isAvailable: Boolean = false,
    val requiresAuth: Boolean = false,
    val pendingHeartIds: Set<String> = emptySet(),
    val pendingBookmarkIds: Set<String> = emptySet(),
    val actionBanner: String? = null,
    val actionError: String? = null,
)

/**
 * ViewModel for `/feed/bookmarks`.
 * Backed by [FeedBookmarkRepository]: honestly reports [FeedBookmarksState.isAvailable] `false`
 * until the backend exposes bookmarks (no fake success), while fully supporting listing,
 * pagination, refresh, hearting, and animated unbookmark removal with [FeedMessageSync].
 */
class FeedBookmarksViewModel(
    private val kurozoraKit: KurozoraKit,
    private val bookmarkRepository: FeedBookmarkRepository,
    private val accountManager: AccountManager? = null,
    private val messageSync: FeedMessageSync? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedBookmarksState(isAvailable = bookmarkRepository.isAvailable))
    val state: StateFlow<FeedBookmarksState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        messageSync?.let { sync ->
            viewModelScope.launch {
                sync.changes.collect { change ->
                    if (change.source !== this@FeedBookmarksViewModel) onMessageChange(change)
                }
            }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun load(forceRefresh: Boolean = false) {
        if (!hasSession()) {
            loadJob?.cancel()
            loadMoreJob?.cancel()
            _state.update {
                it.copy(
                    requiresAuth = true,
                    paged = PagedState(),
                    isRefreshing = false,
                    isAvailable = bookmarkRepository.isAvailable,
                )
            }
            return
        }
        if (!bookmarkRepository.isAvailable) {
            _state.update {
                it.copy(
                    requiresAuth = false,
                    isAvailable = false,
                    paged = PagedState(),
                    isRefreshing = false,
                )
            }
            return
        }
        loadJob?.cancel()
        loadMoreJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    requiresAuth = false,
                    isAvailable = true,
                    isRefreshing = forceRefresh && it.paged.items.isNotEmpty(),
                    paged = it.paged.startInitialLoad(clearExisting = false),
                    actionError = null,
                )
            }
            when (val res = bookmarkRepository.list(next = null, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(res.data.items, res.data.nextCursor) { msg -> msg.id },
                        isRefreshing = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withInitialError(
                            message = ErrorMessageProvider.getMessage(res.error),
                            offline = res.error is KurozoraError.OfflineError,
                        ),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        if (!bookmarkRepository.isAvailable || !hasSession()) return
        val current = _state.value.paged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = bookmarkRepository.list(next = cursor, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.appendItems(res.data.items, res.data.nextCursor) { msg -> msg.id }
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withLoadMoreError(
                            message = ErrorMessageProvider.getMessage(res.error),
                            offline = res.error is KurozoraError.OfflineError,
                        )
                    )
                }
            }
        }
    }

    fun removeBookmark(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingBookmarkIds) return
        if (!bookmarkRepository.isAvailable) {
            _state.update { it.copy(actionError = strings.get(R.string.feed_bookmarks_unavailable)) }
            return
        }
        val prevItems = _state.value.paged.items
        val removed = prevItems.firstOrNull { it.id == messageId } ?: return
        val removedIndex = prevItems.indexOfFirst { it.id == messageId }

        _state.update {
            it.copy(
                pendingBookmarkIds = it.pendingBookmarkIds + messageId,
                paged = it.paged.copy(items = prevItems.filterNot { msg -> msg.id == messageId }),
            )
        }
        messageSync?.emit(FeedMessageChange.Bookmarked(messageId, false, this))

        viewModelScope.launch {
            try {
                when (val res = bookmarkRepository.toggle(messageId)) {
                    is Result.Success -> {
                        if (res.data) {
                            restoreItem(removed, removedIndex)
                            messageSync?.emit(FeedMessageChange.Bookmarked(messageId, true, this@FeedBookmarksViewModel))
                        } else {
                            _state.update {
                                it.copy(actionBanner = strings.get(R.string.feed_banner_bookmark_removed), actionError = null)
                            }
                        }
                    }
                    is Result.Error -> {
                        restoreItem(removed, removedIndex)
                        messageSync?.emit(FeedMessageChange.Bookmarked(messageId, true, this@FeedBookmarksViewModel))
                        _state.update { it.copy(actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
                    }
                }
            } finally {
                _state.update { it.copy(pendingBookmarkIds = it.pendingBookmarkIds - messageId) }
            }
        }
    }

    fun toggleHeart(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingHeartIds) return
        val snapshot = _state.value.paged.items.firstOrNull { it.id == messageId } ?: return
        val prevHeart = snapshot.attributes.isHearted == true
        val prevCount = snapshot.attributes.metrics.heartCount
        val nextHeart = !prevHeart
        val nextCount = (prevCount + if (nextHeart) 1 else -1).coerceAtLeast(0)

        _state.update { it.copy(pendingHeartIds = it.pendingHeartIds + messageId) }
        updateMessage(messageId) { it.withImmutableHeart(nextHeart, nextCount) }
        publishMessage(messageId)

        viewModelScope.launch {
            try {
                when (val res = kurozoraKit.feed().heartFeedMessage(messageId)) {
                    is Result.Success -> {
                        val serverHeart = res.data.data.isHearted
                        if (serverHeart != null && serverHeart != nextHeart) {
                            val reconciled = (prevCount +
                                if (serverHeart && !prevHeart) 1
                                else if (!serverHeart && prevHeart) -1
                                else 0).coerceAtLeast(0)
                            updateMessage(messageId) { it.withImmutableHeart(serverHeart, reconciled) }
                            publishMessage(messageId)
                        }
                    }
                    is Result.Error -> {
                        updateMessage(messageId) { it.withImmutableHeart(prevHeart, prevCount) }
                        publishMessage(messageId)
                        _state.update { it.copy(actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
                    }
                }
            } finally {
                _state.update { it.copy(pendingHeartIds = it.pendingHeartIds - messageId) }
            }
        }
    }

    fun clearBanners() {
        _state.update { it.copy(actionBanner = null, actionError = null) }
    }

    private fun onMessageChange(change: FeedMessageChange) {
        when (change) {
            is FeedMessageChange.Updated -> updateMessage(change.message.id) { change.message }
            is FeedMessageChange.Removed -> removeMessage(change.messageId)
            is FeedMessageChange.Pinned -> updateMessage(change.messageId) { it.withImmutablePin(change.isPinned) }
            is FeedMessageChange.Bookmarked -> if (!change.isBookmarked) removeMessage(change.messageId)
            is FeedMessageChange.UserBlocked -> _state.update { s ->
                s.copy(
                    paged = s.paged.copy(
                        items = s.paged.items.filterNot { msg ->
                            msg.relationships.users.data.firstOrNull()?.id == change.userId
                        }
                    )
                )
            }
            is FeedMessageChange.Created,
            is FeedMessageChange.PollVoted,
            is FeedMessageChange.UserMuted,
            is FeedMessageChange.ConversationMuted -> Unit
        }
    }

    private fun restoreItem(message: FeedMessage, index: Int) {
        _state.update { s ->
            if (s.paged.items.any { it.id == message.id }) return@update s
            val mutable = s.paged.items.toMutableList()
            mutable.add(index.coerceIn(0, mutable.size), message)
            s.copy(paged = s.paged.copy(items = mutable))
        }
    }

    private fun updateMessage(messageId: String, transform: (FeedMessage) -> FeedMessage) {
        _state.update { s ->
            if (s.paged.items.none { it.id == messageId }) return@update s
            s.copy(
                paged = s.paged.copy(
                    items = s.paged.items.map { if (it.id == messageId) transform(it) else it }
                )
            )
        }
    }

    private fun removeMessage(messageId: String) {
        _state.update { s ->
            s.copy(paged = s.paged.copy(items = s.paged.items.filterNot { it.id == messageId }))
        }
    }

    private fun publishMessage(messageId: String) {
        val sync = messageSync ?: return
        _state.value.paged.items.firstOrNull { it.id == messageId }?.let {
            sync.emit(FeedMessageChange.Updated(it, this))
        }
    }
}
