package app.kurozora.ui.screens.feed.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.feed.contracts.FeedActivitySort
import app.kurozora.core.feed.contracts.FeedActivitySource
import app.kurozora.core.feed.contracts.FeedActivityTab
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.withImmutableHeart
import app.kurozora.core.util.withImmutablePin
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

data class FeedActivityState(
    val messageId: String = "",
    val activeTab: FeedActivityTab = FeedActivityTab.QUOTES,
    val sort: FeedActivitySort = FeedActivitySort.RECENT,
    val quotesPaged: PagedState<FeedMessage> = PagedState(),
    val reSharesPaged: PagedState<FeedMessage> = PagedState(),
    val isAvailable: Boolean = false,
    val isRefreshing: Boolean = false,
    val pendingHeartIds: Set<String> = emptySet(),
    val actionError: String? = null,
) {
    val activePaged: PagedState<FeedMessage>
        get() = when (activeTab) {
            FeedActivityTab.QUOTES -> quotesPaged
            FeedActivityTab.RESHARES -> reSharesPaged
        }
}

/**
 * ViewModel for `/feed/{id}/activity` (`Quotes` & `Re-shares` with `Recent` / `Top` sorting).
 */
class FeedActivityViewModel(
    private val kurozoraKit: KurozoraKit,
    private val activitySource: FeedActivitySource,
    private val accountManager: AccountManager? = null,
    private val messageSync: FeedMessageSync? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedActivityState(isAvailable = activitySource.isAvailable))
    val state: StateFlow<FeedActivityState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        messageSync?.let { sync ->
            viewModelScope.launch {
                sync.changes.collect { change ->
                    if (change.source !== this@FeedActivityViewModel) onMessageChange(change)
                }
            }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun open(
        messageId: String,
        initialTab: FeedActivityTab = FeedActivityTab.QUOTES,
        initialSort: FeedActivitySort = FeedActivitySort.RECENT,
    ) {
        val cleanId = messageId.trim()
        if (cleanId.isEmpty()) return
        val unchanged = _state.value.messageId == cleanId &&
            _state.value.activeTab == initialTab &&
            _state.value.sort == initialSort &&
            _state.value.activePaged.items.isNotEmpty()
        if (unchanged) return

        _state.update {
            it.copy(
                messageId = cleanId,
                activeTab = initialTab,
                sort = initialSort,
                isAvailable = activitySource.isAvailable,
            )
        }
        load(forceRefresh = false)
    }

    fun selectTab(tab: FeedActivityTab) {
        if (_state.value.activeTab == tab) return
        _state.update { it.copy(activeTab = tab, actionError = null) }
        val paged = _state.value.activePaged
        if (paged.items.isEmpty() && !paged.isLoading) {
            load(forceRefresh = false)
        }
    }

    fun selectSort(sort: FeedActivitySort) {
        if (_state.value.sort == sort) return
        _state.update {
            it.copy(
                sort = sort,
                quotesPaged = PagedState(),
                reSharesPaged = PagedState(),
                actionError = null,
            )
        }
        load(forceRefresh = true)
    }

    fun load(forceRefresh: Boolean = false) {
        val s = _state.value
        if (s.messageId.isBlank()) return
        if (!activitySource.isAvailable) {
            _state.update { it.copy(isAvailable = false, isRefreshing = false) }
            return
        }
        val tab = s.activeTab
        val sort = s.sort
        val msgId = s.messageId

        loadJob?.cancel()
        loadMoreJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { cur ->
                val active = if (tab == FeedActivityTab.QUOTES) cur.quotesPaged else cur.reSharesPaged
                val updated = active.startInitialLoad(clearExisting = false)
                cur.copy(
                    isAvailable = true,
                    isRefreshing = forceRefresh && active.items.isNotEmpty(),
                    quotesPaged = if (tab == FeedActivityTab.QUOTES) updated else cur.quotesPaged,
                    reSharesPaged = if (tab == FeedActivityTab.RESHARES) updated else cur.reSharesPaged,
                    actionError = null,
                )
            }
            val res = when (tab) {
                FeedActivityTab.QUOTES -> activitySource.quotes(msgId, sort, next = null, limit = 25)
                FeedActivityTab.RESHARES -> activitySource.reShares(msgId, sort, next = null, limit = 25)
            }
            _state.update { cur ->
                if (cur.messageId != msgId || cur.sort != sort) return@update cur
                when (res) {
                    is Result.Success -> {
                        val nextPage = (if (tab == FeedActivityTab.QUOTES) cur.quotesPaged else cur.reSharesPaged)
                            .replaceItems(res.data.items, res.data.nextCursor) { it.id }
                        cur.copy(
                            quotesPaged = if (tab == FeedActivityTab.QUOTES) nextPage else cur.quotesPaged,
                            reSharesPaged = if (tab == FeedActivityTab.RESHARES) nextPage else cur.reSharesPaged,
                            isRefreshing = false,
                        )
                    }
                    is Result.Error -> {
                        val nextPage = (if (tab == FeedActivityTab.QUOTES) cur.quotesPaged else cur.reSharesPaged)
                            .withInitialError(
                                message = ErrorMessageProvider.getMessage(res.error),
                                offline = res.error is KurozoraError.OfflineError,
                            )
                        cur.copy(
                            quotesPaged = if (tab == FeedActivityTab.QUOTES) nextPage else cur.quotesPaged,
                            reSharesPaged = if (tab == FeedActivityTab.RESHARES) nextPage else cur.reSharesPaged,
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (!activitySource.isAvailable || s.messageId.isBlank()) return
        val active = s.activePaged
        if (!active.canLoadMore) return
        val cursor = active.nextUrl ?: return
        val tab = s.activeTab
        val sort = s.sort
        val msgId = s.messageId

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _state.update { cur ->
                cur.copy(
                    quotesPaged = if (tab == FeedActivityTab.QUOTES) cur.quotesPaged.startLoadMore() else cur.quotesPaged,
                    reSharesPaged = if (tab == FeedActivityTab.RESHARES) cur.reSharesPaged.startLoadMore() else cur.reSharesPaged,
                )
            }
            val res = when (tab) {
                FeedActivityTab.QUOTES -> activitySource.quotes(msgId, sort, next = cursor, limit = 25)
                FeedActivityTab.RESHARES -> activitySource.reShares(msgId, sort, next = cursor, limit = 25)
            }
            _state.update { cur ->
                if (cur.messageId != msgId || cur.sort != sort) return@update cur
                val target = if (tab == FeedActivityTab.QUOTES) cur.quotesPaged else cur.reSharesPaged
                val updated = when (res) {
                    is Result.Success -> target.appendItems(res.data.items, res.data.nextCursor) { it.id }
                    is Result.Error -> target.withLoadMoreError(
                        message = ErrorMessageProvider.getMessage(res.error),
                        offline = res.error is KurozoraError.OfflineError,
                    )
                }
                cur.copy(
                    quotesPaged = if (tab == FeedActivityTab.QUOTES) updated else cur.quotesPaged,
                    reSharesPaged = if (tab == FeedActivityTab.RESHARES) updated else cur.reSharesPaged,
                )
            }
        }
    }

    fun toggleHeart(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingHeartIds) return
        val snapshot = findMessage(messageId) ?: return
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

    fun clearError() {
        _state.update { it.copy(actionError = null) }
    }

    private fun onMessageChange(change: FeedMessageChange) {
        when (change) {
            is FeedMessageChange.Updated -> updateMessage(change.message.id) { change.message }
            is FeedMessageChange.Removed -> _state.update { s ->
                s.copy(
                    quotesPaged = s.quotesPaged.copy(items = s.quotesPaged.items.filterNot { it.id == change.messageId }),
                    reSharesPaged = s.reSharesPaged.copy(items = s.reSharesPaged.items.filterNot { it.id == change.messageId }),
                )
            }
            is FeedMessageChange.Pinned -> updateMessage(change.messageId) { it.withImmutablePin(change.isPinned) }
            is FeedMessageChange.UserBlocked -> _state.update { s ->
                s.copy(
                    quotesPaged = s.quotesPaged.copy(
                        items = s.quotesPaged.items.filterNot { it.relationships.users.data.firstOrNull()?.id == change.userId }
                    ),
                    reSharesPaged = s.reSharesPaged.copy(
                        items = s.reSharesPaged.items.filterNot { it.relationships.users.data.firstOrNull()?.id == change.userId }
                    ),
                )
            }
            is FeedMessageChange.Created,
            is FeedMessageChange.Bookmarked,
            is FeedMessageChange.PollVoted,
            is FeedMessageChange.UserMuted,
            is FeedMessageChange.ConversationMuted -> Unit
        }
    }

    private fun findMessage(messageId: String): FeedMessage? =
        _state.value.quotesPaged.items.firstOrNull { it.id == messageId }
            ?: _state.value.reSharesPaged.items.firstOrNull { it.id == messageId }

    private fun updateMessage(messageId: String, transform: (FeedMessage) -> FeedMessage) {
        _state.update { s ->
            s.copy(
                quotesPaged = s.quotesPaged.copy(items = s.quotesPaged.items.map { if (it.id == messageId) transform(it) else it }),
                reSharesPaged = s.reSharesPaged.copy(items = s.reSharesPaged.items.map { if (it.id == messageId) transform(it) else it }),
            )
        }
    }

    private fun publishMessage(messageId: String) {
        val sync = messageSync ?: return
        findMessage(messageId)?.let { sync.emit(FeedMessageChange.Updated(it, this)) }
    }
}
