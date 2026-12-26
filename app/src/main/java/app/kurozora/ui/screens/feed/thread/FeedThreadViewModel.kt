package app.kurozora.ui.screens.feed.thread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.feed.contracts.DefaultFeedModerationActions
import app.kurozora.core.feed.contracts.FeedBookmarkRepository
import app.kurozora.core.feed.contracts.FeedCapabilities
import app.kurozora.core.feed.contracts.FeedModerationActions
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.toKitReportReason
import app.kurozora.core.util.withFollowState
import app.kurozora.core.util.withImmutableEdit
import app.kurozora.core.util.withImmutableHeart
import app.kurozora.core.util.withImmutablePin
import app.kurozora.core.util.withImmutableReplyDelta
import app.kurozora.core.util.withImmutableReshare
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedMessageChange
import app.kurozora.ui.screens.feed.FeedMessageSync
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerRequest
import app.kurozora.ui.screens.feed.compose.FeedComposerResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FollowStatus
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageRequest
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.isAccountTimedOut

enum class ThreadSortOrder { OLDEST, NEWEST, TOP }
enum class ThreadViewMode { LINEAR, TREE }

data class ThreadReplyRow(
    val message: FeedMessage,
    val depth: Int,
    val hasLineAbove: Boolean,
    val hasLineBelow: Boolean,
)

data class FeedThreadState(
    val messageId: String = "",
    val ancestors: List<FeedMessage> = emptyList(),
    val focalMessage: FeedMessage? = null,
    val repliesPaged: PagedState<FeedMessage> = PagedState(),
    val isLoadingFocal: Boolean = false,
    val isRefreshing: Boolean = false,
    val sortOrder: ThreadSortOrder = ThreadSortOrder.OLDEST,
    val viewMode: ThreadViewMode = ThreadViewMode.TREE,
    val bookmarkedIds: Map<String, Boolean> = emptyMap(),
    val mutedUserIds: Set<String> = emptySet(),
    val mutedConversationIds: Set<String> = emptySet(),
    val pendingHeartIds: Set<String> = emptySet(),
    val pendingPinIds: Set<String> = emptySet(),
    val pendingReshareIds: Set<String> = emptySet(),
    val pendingBookmarkIds: Set<String> = emptySet(),
    val replyDraft: String = "",
    val replySelectionStart: Int = 0,
    val replySelectionEnd: Int = 0,
    val replyIsNSFW: Boolean = false,
    val replyIsSpoiler: Boolean = false,
    val isPostingReply: Boolean = false,
    val replyError: String? = null,
    val deletingMessage: FeedMessage? = null,
    val isDeleting: Boolean = false,
    val reportingMessage: FeedMessage? = null,
    val actionBanner: String? = null,
    val actionError: String? = null,
    val timedOutErrorToken: Long = 0L,
    val deletedFocalToken: Long = 0L,
)

/**
 * Dedicated ViewModel for `/feed/{id}` threads, keeping ancestor chains, focal post,
 * sort/view modes, pull-to-refresh, inline→fullscreen reply handoff, and deletion signaling
 * strictly decoupled from [app.kurozora.ui.screens.feed.FeedViewModel].
 */
class FeedThreadViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
    composerEvents: FeedComposerEvents? = null,
    private val messageSync: FeedMessageSync? = null,
    private val bookmarkRepository: FeedBookmarkRepository? = null,
    private val capabilities: FeedCapabilities = FeedCapabilities.Current,
    private val moderationActions: FeedModerationActions? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(FeedThreadState())
    val state: StateFlow<FeedThreadState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var lastObservedAccountId: String? = accountManager?.activeAccount?.value?.id

    init {
        composerEvents?.let { events ->
            viewModelScope.launch { events.results.collect(::onComposerResult) }
        }
        messageSync?.let { sync ->
            viewModelScope.launch {
                sync.changes.collect { change ->
                    if (change.source !== this@FeedThreadViewModel) onMessageChange(change)
                }
            }
        }
        accountManager?.let { manager ->
            viewModelScope.launch {
                manager.activeAccount.collect { account ->
                    val nextId = account?.id
                    if (nextId != lastObservedAccountId) {
                        lastObservedAccountId = nextId
                        _state.update { cur ->
                            cur.copy(
                                bookmarkedIds = emptyMap(),
                                mutedUserIds = emptySet(),
                                mutedConversationIds = emptySet(),
                                pendingHeartIds = emptySet(),
                                pendingPinIds = emptySet(),
                                pendingReshareIds = emptySet(),
                                pendingBookmarkIds = emptySet(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun open(messageId: String) {
        val cleanId = messageId.trim()
        if (cleanId.isEmpty()) return
        if (_state.value.messageId == cleanId && _state.value.focalMessage != null) return

        val recalled = messageSync?.recall(cleanId)
        _state.update {
            FeedThreadState(
                messageId = cleanId,
                focalMessage = recalled,
                ancestors = recalled?.let(::extractAncestors).orEmpty(),
                isLoadingFocal = recalled == null,
                repliesPaged = PagedState<FeedMessage>().startInitialLoad(clearExisting = true),
            )
        }
        fetchThread(cleanId, isRefresh = false)
    }

    fun refresh() {
        val cleanId = _state.value.messageId
        if (cleanId.isBlank()) return
        _state.update { it.copy(isRefreshing = true, actionError = null) }
        fetchThread(cleanId, isRefresh = true)
    }

    private fun fetchThread(messageId: String, isRefresh: Boolean) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        loadJob = viewModelScope.launch {
            if (_state.value.focalMessage == null || isRefresh) {
                when (val focalRes = kurozoraKit.feed().getFeedMessage(messageId)) {
                    is Result.Success -> {
                        val focal = focalRes.data.data.firstOrNull()
                        if (focal != null) {
                            messageSync?.remember(focal)
                            _state.update { cur ->
                                if (cur.messageId != messageId) return@update cur
                                cur.copy(
                                    focalMessage = focal,
                                    ancestors = extractAncestors(focal),
                                    isLoadingFocal = false,
                                )
                            }
                        } else if (_state.value.focalMessage == null) {
                            _state.update {
                                it.copy(
                                    isLoadingFocal = false,
                                    isRefreshing = false,
                                    actionError = strings.get(R.string.error_feed_message_not_found),
                                )
                            }
                            return@launch
                        }
                    }
                    is Result.Error -> {
                        if (_state.value.focalMessage == null) {
                            _state.update {
                                it.copy(
                                    isLoadingFocal = false,
                                    isRefreshing = false,
                                    actionError = ErrorMessageProvider.getMessage(focalRes.error),
                                )
                            }
                            return@launch
                        } else {
                            _state.update {
                                it.copy(
                                    isLoadingFocal = false,
                                    actionError = ErrorMessageProvider.getMessage(focalRes.error),
                                )
                            }
                        }
                    }
                }
            }

            when (val repliesRes = kurozoraKit.feed().getFeedMessageReplies(messageId, next = null, limit = 25)) {
                is Result.Success -> _state.update { cur ->
                    if (cur.messageId != messageId) return@update cur
                    cur.copy(
                        repliesPaged = cur.repliesPaged.replaceItems(
                            newItems = repliesRes.data.data,
                            newNext = repliesRes.data.next,
                            keySelector = { it.id },
                        ),
                        isRefreshing = false,
                    )
                }
                is Result.Error -> _state.update { cur ->
                    if (cur.messageId != messageId) return@update cur
                    cur.copy(
                        repliesPaged = cur.repliesPaged.withInitialError(
                            message = ErrorMessageProvider.getMessage(repliesRes.error),
                            offline = repliesRes.error is KurozoraError.OfflineError,
                        ),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMoreReplies() {
        val msgId = _state.value.messageId
        val current = _state.value.repliesPaged
        if (msgId.isBlank() || !current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _state.update { it.copy(repliesPaged = it.repliesPaged.startLoadMore()) }
            when (val res = kurozoraKit.feed().getFeedMessageReplies(msgId, next = cursor, limit = 25)) {
                is Result.Success -> _state.update { cur ->
                    if (cur.messageId != msgId) return@update cur
                    cur.copy(
                        repliesPaged = cur.repliesPaged.appendItems(
                            newItems = res.data.data,
                            newNext = res.data.next,
                            keySelector = { it.id },
                        )
                    )
                }
                is Result.Error -> _state.update { cur ->
                    if (cur.messageId != msgId) return@update cur
                    cur.copy(
                        repliesPaged = cur.repliesPaged.withLoadMoreError(
                            message = ErrorMessageProvider.getMessage(res.error),
                            offline = res.error is KurozoraError.OfflineError,
                        )
                    )
                }
            }
        }
    }

    fun setSortOrder(order: ThreadSortOrder) {
        _state.update { it.copy(sortOrder = order) }
    }

    fun setViewMode(mode: ThreadViewMode) {
        _state.update { it.copy(viewMode = mode) }
    }

    fun prepareThread(message: FeedMessage) {
        messageSync?.remember(message)
    }

    // -------------------------------------------------------------------------
    // Hybrid Inline Reply Bar -> Full-screen Composer Handoff
    // -------------------------------------------------------------------------

    fun updateReplyDraft(
        text: String,
        selectionStart: Int = text.length,
        selectionEnd: Int = selectionStart,
    ) {
        val maxLen = FeedMessage.maxCharacterLimit
        val clipped = text.take(maxLen)
        _state.update {
            it.copy(
                replyDraft = clipped,
                replySelectionStart = selectionStart.coerceIn(0, clipped.length),
                replySelectionEnd = selectionEnd.coerceIn(0, clipped.length),
                replyError = null,
            )
        }
    }

    fun toggleReplyNSFW() {
        _state.update { it.copy(replyIsNSFW = !it.replyIsNSFW) }
    }

    fun toggleReplySpoiler() {
        _state.update { it.copy(replyIsSpoiler = !it.replyIsSpoiler) }
    }

    /** Produces the payload carried when expanding the inline reply bar to the fullscreen composer. */
    fun buildComposerHandoff(
        requestId: Long,
        expressionTab: ExpressionTab? = null,
        openPollEditor: Boolean = false,
    ): FeedComposerRequest? {
        val s = _state.value
        val target = s.focalMessage ?: return null
        return FeedComposerRequest(
            mode = ComposerMode.REPLY,
            target = target,
            id = requestId,
            prefillText = s.replyDraft,
            prefillSelectionStart = s.replySelectionStart,
            prefillSelectionEnd = s.replySelectionEnd,
            prefillIsNSFW = s.replyIsNSFW,
            prefillIsSpoiler = s.replyIsSpoiler,
            prefillExpressionTab = expressionTab,
            openPollEditor = openPollEditor,
        )
    }

    fun postInlineReply() {
        val parent = _state.value.focalMessage ?: return
        val text = _state.value.replyDraft.trim()
        if (text.isEmpty() || _state.value.isPostingReply) return
        if (!hasSession()) {
            _state.update { it.copy(replyError = strings.get(R.string.error_sign_in_to_reply)) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isPostingReply = true, replyError = null) }
            val req = FeedMessageRequest(
                content = text,
                parentIdentity = parent.id,
                isReply = true,
                isReShare = false,
                isNSFW = _state.value.replyIsNSFW,
                isSpoiler = _state.value.replyIsSpoiler,
            )
            when (val res = kurozoraKit.feed().postFeedMessage(req)) {
                is Result.Success -> {
                    val created = res.data.data
                    updateMessage(parent.id) { it.withImmutableReplyDelta(+1) }
                    publishMessage(parent.id)
                    _state.update { s ->
                        s.copy(
                            repliesPaged = if (created.isNotEmpty()) prependUnique(s.repliesPaged, created) else s.repliesPaged,
                            replyDraft = "",
                            replySelectionStart = 0,
                            replySelectionEnd = 0,
                            replyIsNSFW = false,
                            replyIsSpoiler = false,
                            isPostingReply = false,
                            replyError = null,
                            actionBanner = strings.get(R.string.feed_banner_reply_posted),
                        )
                    }
                }
                is Result.Error -> {
                    // Preserves replyDraft, flags, and caret so retry never loses typed text.
                    _state.update {
                        it.copy(
                            isPostingReply = false,
                            replyError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Thread Actions (with in-flight guards & sync)
    // -------------------------------------------------------------------------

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
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingHeartIds = it.pendingHeartIds - messageId) }
            }
        }
    }

    fun togglePin(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingPinIds) return
        val snapshot = findMessage(messageId) ?: return
        val prevPinned = snapshot.attributes.isPinned
        val nextPinned = !prevPinned

        _state.update { it.copy(pendingPinIds = it.pendingPinIds + messageId) }
        updateMessage(messageId) { it.withImmutablePin(nextPinned) }
        publishMessage(messageId)

        viewModelScope.launch {
            try {
                when (val res = kurozoraKit.feed().pinFeedMessage(messageId)) {
                    is Result.Success -> {
                        val serverPinned = res.data.data.isPinned ?: nextPinned
                        updateMessage(messageId) { it.withImmutablePin(serverPinned) }
                        publishMessage(messageId)
                        messageSync?.emit(FeedMessageChange.Pinned(messageId, serverPinned, this@FeedThreadViewModel))
                        _state.update {
                            it.copy(
                                actionBanner = strings.get(
                                    if (serverPinned) R.string.feed_banner_post_pinned else R.string.feed_banner_post_unpinned
                                ),
                                actionError = null,
                            )
                        }
                    }
                    is Result.Error -> {
                        updateMessage(messageId) { it.withImmutablePin(prevPinned) }
                        publishMessage(messageId)
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingPinIds = it.pendingPinIds - messageId) }
            }
        }
    }

    fun reshareMessage(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingReshareIds) return
        val snapshot = findMessage(messageId) ?: return
        if (snapshot.attributes.isReShared && !capabilities.unReshare) return
        val prevReshared = snapshot.attributes.isReShared
        val prevCount = snapshot.attributes.metrics.reShareCount

        _state.update { it.copy(pendingReshareIds = it.pendingReshareIds + messageId) }
        updateMessage(messageId) { it.withImmutableReshare(true, prevCount + 1) }
        publishMessage(messageId)

        viewModelScope.launch {
            try {
                val content = snapshot.displayContent().ifBlank { "Re-shared" }.take(FeedMessage.maxCharacterLimit)
                when (
                    val res = kurozoraKit.feed().postFeedMessage(
                        FeedMessageRequest(
                            content = content,
                            parentIdentity = messageId,
                            isReply = false,
                            isReShare = true,
                        )
                    )
                ) {
                    is Result.Success -> {
                        if (res.data.data.isNotEmpty()) {
                            messageSync?.emit(FeedMessageChange.Created(res.data.data, this@FeedThreadViewModel))
                        }
                        _state.update {
                            it.copy(actionBanner = strings.get(R.string.feed_banner_reshared), actionError = null)
                        }
                    }
                    is Result.Error -> {
                        updateMessage(messageId) { it.withImmutableReshare(prevReshared, prevCount) }
                        publishMessage(messageId)
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingReshareIds = it.pendingReshareIds - messageId) }
            }
        }
    }

    fun toggleBookmark(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingBookmarkIds) return
        val repo = bookmarkRepository
        if (repo == null || !repo.isAvailable) {
            _state.update { it.copy(actionError = strings.get(R.string.feed_bookmarks_unavailable)) }
            return
        }
        val prev = _state.value.bookmarkedIds[messageId]
        val next = !(prev == true)
        _state.update {
            it.copy(
                pendingBookmarkIds = it.pendingBookmarkIds + messageId,
                bookmarkedIds = it.bookmarkedIds + (messageId to next),
            )
        }
        messageSync?.emit(FeedMessageChange.Bookmarked(messageId, next, this))

        viewModelScope.launch {
            try {
                when (val res = repo.toggle(messageId)) {
                    is Result.Success -> {
                        _state.update {
                            it.copy(
                                bookmarkedIds = it.bookmarkedIds + (messageId to res.data),
                                actionBanner = strings.get(
                                    if (res.data) R.string.feed_banner_bookmarked else R.string.feed_banner_bookmark_removed
                                ),
                                actionError = null,
                            )
                        }
                    }
                    is Result.Error -> {
                        val restored = if (prev != null) _state.value.bookmarkedIds + (messageId to prev) else _state.value.bookmarkedIds - messageId
                        _state.update { it.copy(bookmarkedIds = restored, actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
                        messageSync?.emit(FeedMessageChange.Bookmarked(messageId, prev == true, this@FeedThreadViewModel))
                    }
                }
            } finally {
                _state.update { it.copy(pendingBookmarkIds = it.pendingBookmarkIds - messageId) }
            }
        }
    }

    fun toggleFollowUser(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty() || !hasSession()) return
        val actions = moderationActions ?: DefaultFeedModerationActions(kurozoraKit)
        viewModelScope.launch {
            when (val res = actions.toggleFollow(cleanId)) {
                is Result.Success -> {
                    val followed = res.data == FollowStatus.followed
                    val transform: (FeedMessage) -> FeedMessage = { msg ->
                        if (msg.relationships.users.data.any { it.id == cleanId }) {
                            msg.copy(
                                relationships = msg.relationships.copy(
                                    users = msg.relationships.users.copy(
                                        data = msg.relationships.users.data.map { u ->
                                            if (u.id == cleanId) u.withFollowState(followed) else u
                                        }
                                    )
                                )
                            )
                        } else msg
                    }
                    _state.update { cur ->
                        cur.copy(
                            focalMessage = cur.focalMessage?.let(transform),
                            ancestors = cur.ancestors.map(transform),
                            repliesPaged = cur.repliesPaged.copy(items = cur.repliesPaged.items.map(transform)),
                        )
                    }
                }
                is Result.Error -> _state.update { it.copy(actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
            }
        }
    }

    fun toggleMuteUser(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty() || !hasSession()) return
        val actions = moderationActions ?: DefaultFeedModerationActions(kurozoraKit)
        if (!actions.canMuteUser) {
            _state.update { it.copy(actionError = strings.get(R.string.feed_mute_unavailable)) }
            return
        }
        viewModelScope.launch {
            when (val res = actions.toggleMuteUser(cleanId)) {
                is Result.Success -> {
                    _state.update { s ->
                        val next = if (res.data) s.mutedUserIds + cleanId else s.mutedUserIds - cleanId
                        s.copy(mutedUserIds = next, actionError = null)
                    }
                    messageSync?.emit(FeedMessageChange.UserMuted(cleanId, res.data, this@FeedThreadViewModel))
                }
                is Result.Error -> _state.update { it.copy(actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
            }
        }
    }

    fun toggleMuteConversation(messageId: String) {
        val cleanId = messageId.trim()
        if (cleanId.isEmpty() || !hasSession()) return
        val actions = moderationActions ?: DefaultFeedModerationActions(kurozoraKit)
        if (!actions.canMuteConversation) {
            _state.update { it.copy(actionError = strings.get(R.string.feed_mute_conversation_unavailable)) }
            return
        }
        viewModelScope.launch {
            when (val res = actions.toggleMuteConversation(cleanId)) {
                is Result.Success -> {
                    _state.update { s ->
                        val next = if (res.data) s.mutedConversationIds + cleanId else s.mutedConversationIds - cleanId
                        s.copy(mutedConversationIds = next, actionError = null)
                    }
                    messageSync?.emit(FeedMessageChange.ConversationMuted(cleanId, res.data, this@FeedThreadViewModel))
                }
                is Result.Error -> _state.update { it.copy(actionError = ErrorMessageProvider.getDetailedMessage(res.error)) }
            }
        }
    }

    fun requestDeleteMessage(message: FeedMessage) {
        _state.update { it.copy(deletingMessage = message, actionError = null) }
    }

    fun dismissDeleteMessage() {
        _state.update { it.copy(deletingMessage = null, isDeleting = false) }
    }

    fun confirmDeleteMessage() {
        val target = _state.value.deletingMessage ?: return
        if (!hasSession() || _state.value.isDeleting) return
        viewModelScope.launch {
            _state.update { it.copy(isDeleting = true, actionError = null) }
            when (val res = kurozoraKit.feed().deleteFeedMessage(target.id)) {
                is Result.Success -> {
                    val deletingFocal = target.id == _state.value.messageId
                    val wasReply = _state.value.repliesPaged.items.any { it.id == target.id }
                    removeMessage(target.id)
                    messageSync?.emit(FeedMessageChange.Removed(target.id, this@FeedThreadViewModel))
                    if (wasReply && !deletingFocal) {
                        _state.value.focalMessage?.id?.let { fid ->
                            updateMessage(fid) { it.withImmutableReplyDelta(-1) }
                            publishMessage(fid)
                        }
                    }
                    _state.update {
                        it.copy(
                            deletingMessage = null,
                            isDeleting = false,
                            deletedFocalToken = if (deletingFocal) it.deletedFocalToken + 1L else it.deletedFocalToken,
                            actionBanner = strings.get(R.string.feed_banner_post_deleted),
                            actionError = null,
                        )
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isDeleting = false,
                        actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                        timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                    )
                }
            }
        }
    }

    fun openReportDialog(message: FeedMessage) {
        _state.update { it.copy(reportingMessage = message, actionError = null) }
    }

    fun dismissReportDialog() {
        _state.update { it.copy(reportingMessage = null) }
    }

    suspend fun submitReport(messageId: String, reason: String, details: String): String? {
        if (!hasSession()) return strings.get(R.string.error_sign_in_to_report)
        return when (
            val res = kurozoraKit.feed().reportFeedMessage(
                messageId = messageId,
                reason = reason.toKitReportReason(),
                details = details.trim().ifBlank { null },
            )
        ) {
            is Result.Success -> {
                _state.update {
                    it.copy(
                        reportingMessage = null,
                        actionBanner = strings.get(R.string.feed_banner_report_submitted),
                        actionError = null,
                    )
                }
                null
            }
            is Result.Error -> {
                if (res.error.isAccountTimedOut) {
                    _state.update { it.copy(timedOutErrorToken = System.nanoTime()) }
                }
                ErrorMessageProvider.getDetailedMessage(res.error)
            }
        }
    }

    suspend fun blockUser(userId: String, username: String): String? {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return strings.get(R.string.error_invalid_user)
        if (!hasSession()) return strings.get(R.string.error_sign_in_to_block)
        return when (val res = kurozoraKit.auth().updateBlockStatus(cleanId)) {
            is Result.Success -> {
                messageSync?.emit(FeedMessageChange.UserBlocked(cleanId, this@FeedThreadViewModel))
                _state.update { cur ->
                    val focalBlocked = cur.focalMessage?.relationships?.users?.data?.firstOrNull()?.id == cleanId
                    cur.copy(
                        ancestors = cur.ancestors.filterNot { it.relationships.users.data.firstOrNull()?.id == cleanId },
                        repliesPaged = cur.repliesPaged.copy(
                            items = cur.repliesPaged.items.filterNot { it.relationships.users.data.firstOrNull()?.id == cleanId }
                        ),
                        deletedFocalToken = if (focalBlocked) cur.deletedFocalToken + 1L else cur.deletedFocalToken,
                        actionBanner = strings.get(R.string.feed_banner_user_blocked, username),
                        actionError = null,
                    )
                }
                null
            }
            is Result.Error -> {
                if (res.error.isAccountTimedOut) _state.update { it.copy(timedOutErrorToken = System.nanoTime()) }
                ErrorMessageProvider.getDetailedMessage(res.error)
            }
        }
    }

    fun consumeTimedOutError() {
        _state.update { it.copy(timedOutErrorToken = 0L) }
    }

    fun clearBanners() {
        _state.update { it.copy(actionBanner = null, actionError = null) }
    }

    private fun onComposerResult(result: FeedComposerResult) {
        when (result) {
            is FeedComposerResult.Edited -> updateMessage(result.messageId) {
                it.withImmutableEdit(result.content, result.isNSFW, result.isSpoiler)
            }
            is FeedComposerResult.Posted -> {
                val target = result.target ?: return
                if (result.mode == ComposerMode.REPLY && target.id == _state.value.messageId) {
                    updateMessage(target.id) { it.withImmutableReplyDelta(+1) }
                    _state.update { s ->
                        s.copy(
                            repliesPaged = if (result.created.isNotEmpty()) prependUnique(s.repliesPaged, result.created) else s.repliesPaged,
                            replyDraft = "",
                            replySelectionStart = 0,
                            replySelectionEnd = 0,
                            replyIsNSFW = false,
                            replyIsSpoiler = false,
                        )
                    }
                } else if (result.mode == ComposerMode.QUOTE) {
                    updateMessage(target.id) { it.withImmutableReshare(true, it.attributes.metrics.reShareCount + 1) }
                }
            }
        }
    }

    private fun onMessageChange(change: FeedMessageChange) {
        when (change) {
            is FeedMessageChange.Updated -> updateMessage(change.message.id) { change.message }
            is FeedMessageChange.Removed -> {
                val deletingFocal = change.messageId == _state.value.messageId
                removeMessage(change.messageId)
                if (deletingFocal) _state.update { it.copy(deletedFocalToken = it.deletedFocalToken + 1L) }
            }
            is FeedMessageChange.Pinned -> updateMessage(change.messageId) { it.withImmutablePin(change.isPinned) }
            is FeedMessageChange.Bookmarked -> _state.update { it.copy(bookmarkedIds = it.bookmarkedIds + (change.messageId to change.isBookmarked)) }
            is FeedMessageChange.UserMuted -> _state.update { s ->
                val next = if (change.isMuted) s.mutedUserIds + change.userId else s.mutedUserIds - change.userId
                s.copy(mutedUserIds = next)
            }
            is FeedMessageChange.ConversationMuted -> _state.update { s ->
                val next = if (change.isMuted) s.mutedConversationIds + change.messageId else s.mutedConversationIds - change.messageId
                s.copy(mutedConversationIds = next)
            }
            is FeedMessageChange.UserBlocked -> _state.update { s ->
                s.copy(
                    ancestors = s.ancestors.filterNot { it.relationships.users.data.firstOrNull()?.id == change.userId },
                    repliesPaged = s.repliesPaged.copy(
                        items = s.repliesPaged.items.filterNot { it.relationships.users.data.firstOrNull()?.id == change.userId }
                    ),
                )
            }
            is FeedMessageChange.Created,
            is FeedMessageChange.PollVoted -> Unit
        }
    }

    private fun findMessage(messageId: String): FeedMessage? {
        val s = _state.value
        return s.focalMessage?.takeIf { it.id == messageId }
            ?: s.ancestors.firstOrNull { it.id == messageId }
            ?: s.repliesPaged.items.firstOrNull { it.id == messageId }
    }

    private fun updateMessage(messageId: String, transform: (FeedMessage) -> FeedMessage) {
        _state.update { s ->
            s.copy(
                focalMessage = s.focalMessage?.let { if (it.id == messageId) transform(it) else it },
                ancestors = s.ancestors.map { if (it.id == messageId) transform(it) else it },
                repliesPaged = s.repliesPaged.copy(
                    items = s.repliesPaged.items.map { if (it.id == messageId) transform(it) else it }
                ),
            )
        }
    }

    private fun removeMessage(messageId: String) {
        _state.update { s ->
            s.copy(
                focalMessage = s.focalMessage?.takeUnless { it.id == messageId },
                ancestors = s.ancestors.filterNot { it.id == messageId },
                repliesPaged = s.repliesPaged.copy(items = s.repliesPaged.items.filterNot { it.id == messageId }),
            )
        }
    }

    private fun publishMessage(messageId: String) {
        val sync = messageSync ?: return
        findMessage(messageId)?.let { sync.emit(FeedMessageChange.Updated(it, this)) }
    }

    private fun prependUnique(paged: PagedState<FeedMessage>, created: List<FeedMessage>): PagedState<FeedMessage> {
        val merged = LinkedHashMap<String, FeedMessage>(created.size + paged.items.size)
        created.forEach { merged[it.id] = it }
        paged.items.forEach { merged.putIfAbsent(it.id, it) }
        return paged.copy(items = merged.values.toList(), isLoading = false, error = null)
    }

    companion object {
        private const val MAX_ANCESTOR_DEPTH = 8
        private const val MAX_TREE_DEPTH = 3

        /** Walks embedded parent relationships oldest-first, stopping on cycles or depth cap. */
        internal fun extractAncestors(message: FeedMessage): List<FeedMessage> {
            val chain = mutableListOf<FeedMessage>()
            val seen = mutableSetOf(message.id)
            var currentParent = message.relationships.parent?.data?.firstOrNull()
            while (currentParent != null && chain.size < MAX_ANCESTOR_DEPTH && seen.add(currentParent.id)) {
                chain.add(currentParent)
                currentParent = currentParent.relationships.parent?.data?.firstOrNull()
            }
            return chain.asReversed()
        }

        internal fun sortReplies(replies: List<FeedMessage>, order: ThreadSortOrder): List<FeedMessage> =
            when (order) {
                ThreadSortOrder.OLDEST -> replies.sortedWith(compareBy({ it.attributes.createdAtTimestamp }, { it.id }))
                ThreadSortOrder.NEWEST -> replies.sortedWith(compareByDescending<FeedMessage> { it.attributes.createdAtTimestamp }.thenBy { it.id })
                ThreadSortOrder.TOP -> replies.sortedWith(
                    compareByDescending<FeedMessage> {
                        val m = it.attributes.metrics
                        m.heartCount * 2 + m.replyCount * 3 + m.reShareCount * 2
                    }.thenByDescending { it.attributes.createdAtTimestamp }
                )
            }

        /** Flattens replies for `LazyColumn` with connector flags for both `Linear` and `Tree` views. */
        internal fun buildThreadRows(
            replies: List<FeedMessage>,
            focalId: String,
            viewMode: ThreadViewMode,
            sortOrder: ThreadSortOrder,
        ): List<ThreadReplyRow> {
            if (replies.isEmpty()) return emptyList()
            val sorted = sortReplies(replies, sortOrder)
            if (viewMode == ThreadViewMode.LINEAR) {
                return sorted.map { msg ->
                    ThreadReplyRow(
                        message = msg,
                        depth = 0,
                        hasLineAbove = false,
                        hasLineBelow = false,
                    )
                }
            }
            val byId = sorted.associateBy { it.id }
            val childrenByParent = LinkedHashMap<String, MutableList<FeedMessage>>()
            val roots = mutableListOf<FeedMessage>()
            sorted.forEach { msg ->
                val pid = msg.relationships.parent?.data?.firstOrNull()?.id
                if (pid != null && pid != focalId && pid in byId) {
                    childrenByParent.getOrPut(pid) { mutableListOf() }.add(msg)
                } else {
                    roots.add(msg)
                }
            }
            val rows = mutableListOf<ThreadReplyRow>()
            fun visit(list: List<FeedMessage>, depth: Int) {
                list.forEachIndexed { idx, msg ->
                    val kids = childrenByParent[msg.id].orEmpty()
                    val clampedDepth = depth.coerceAtMost(MAX_TREE_DEPTH)
                    rows.add(
                        ThreadReplyRow(
                            message = msg,
                            depth = clampedDepth,
                            hasLineAbove = clampedDepth > 0,
                            hasLineBelow = if (clampedDepth == 0) kids.isNotEmpty() else idx < list.lastIndex || kids.isNotEmpty(),
                        )
                    )
                    if (kids.isNotEmpty()) visit(kids, depth + 1)
                }
            }
            visit(roots, depth = 0)
            return rows
        }
    }
}
