package app.kurozora.ui.screens.feed

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.toKitReportReason
import app.kurozora.core.util.withImmutableEdit
import app.kurozora.core.util.withImmutableHeart
import app.kurozora.core.util.withImmutablePin
import app.kurozora.core.util.withImmutableReplyDelta
import app.kurozora.core.util.withImmutableReshare
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageRequest
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.isAccountTimedOut

/**
 * `FeedViewModel` wired directly to `kurozorakit-android` `FeedRepository`.
 *
 * Supports:
 * - Independent cursor pagination (`PagedState<FeedMessage>`) for Explore and Home feeds
 * - Guest auth guard on Home feed and all mutations (never fires doomed 401 requests)
 * - Post, Reply, Quote, Reshare, Heart, Pin, Edit, Delete, and Report with immutable updates & rollback
 * - Paginated Replies thread modal with inline reply posting
 */
class FeedViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
    composerEvents: FeedComposerEvents? = null,
    private val messageSync: FeedMessageSync? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()

    private var lastObservedAccountId: String? = accountManager?.activeAccount?.value?.id

    init {
        composerEvents?.let { events ->
            viewModelScope.launch { events.results.collect(::onComposerResult) }
        }
        messageSync?.let { sync ->
            viewModelScope.launch {
                sync.changes.collect { change -> if (change.source !== this@FeedViewModel) onMessageChange(change) }
            }
        }
        accountManager?.let { manager ->
            viewModelScope.launch {
                manager.activeAccount.collect { account ->
                    val nextId = account?.id
                    if (nextId != lastObservedAccountId) {
                        lastObservedAccountId = nextId
                        _state.value = FeedState(
                            activeTab = _state.value.activeTab,
                            explorePaged = PagedState(),
                            homePaged = PagedState(),
                            isHomeRequiresAuth = !hasSession(),
                        )
                    }
                }
            }
        }
    }

    /** Applies a change another feed or thread made, so both show the same message. */
    fun onMessageChange(change: FeedMessageChange) {
        when (change) {
            is FeedMessageChange.Updated -> updateMessageAcrossLists(change.message.id) { change.message }
            is FeedMessageChange.Removed -> removeMessageAcrossLists(change.messageId)
            is FeedMessageChange.Created -> _state.update { s ->
                s.copy(
                    explorePaged = if (s.explorePaged.items.isNotEmpty()) prependMessages(s.explorePaged, change.messages) else s.explorePaged,
                    homePaged = if (s.homePaged.items.isNotEmpty()) prependMessages(s.homePaged, change.messages) else s.homePaged,
                )
            }
            is FeedMessageChange.Pinned -> updateMessageAcrossLists(change.messageId) { it.withImmutablePin(change.isPinned) }
            is FeedMessageChange.UserBlocked -> filterBlockedUser(change.userId)
            is FeedMessageChange.Bookmarked,
            is FeedMessageChange.PollVoted,
            is FeedMessageChange.UserMuted,
            is FeedMessageChange.ConversationMuted -> Unit
        }
    }

    private fun filterBlockedUser(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return
        val filterOut: (FeedMessage) -> Boolean = { msg -> msg.hasAuthorOrParentAuthor(cleanId) }
        _state.update { cur ->
            val closeThread = cur.activeThreadMessage?.hasAuthorOrParentAuthor(cleanId) == true
            cur.copy(
                explorePaged = cur.explorePaged.copy(items = cur.explorePaged.items.filterNot(filterOut)),
                homePaged = cur.homePaged.copy(items = cur.homePaged.items.filterNot(filterOut)),
                repliesPaged = if (closeThread) PagedState() else cur.repliesPaged.copy(
                    items = cur.repliesPaged.items.filterNot(filterOut)
                ),
                activeThreadMessage = if (closeThread) null else cur.activeThreadMessage,
            )
        }
    }

    private fun FeedMessage.hasAuthorOrParentAuthor(userId: String): Boolean =
        relationships.users.data.firstOrNull()?.id == userId ||
            relationships.parent?.data?.firstOrNull()?.relationships?.users?.data?.firstOrNull()?.id == userId

    /** Tells the other feeds and threads how [messageId] looks here now. */
    private fun publishMessage(messageId: String) {
        val sync = messageSync ?: return
        findMessage(messageId)?.let { sync.emit(FeedMessageChange.Updated(it, this)) }
    }

    /** Applies what the full-screen composer posted or edited to the lists shown here. */
    fun onComposerResult(result: FeedComposerResult) {
        when (result) {
            // The composer shows its own banner: every open feed and thread gets this result.
            is FeedComposerResult.Posted -> applyPosted(
                created = result.created,
                isReply = result.mode == ComposerMode.REPLY && result.target != null,
                isReShare = result.mode == ComposerMode.QUOTE && result.target != null,
                target = result.target,
                showBanner = false,
            )
            is FeedComposerResult.Edited -> applyEdited(
                result.messageId, result.content, result.isNSFW, result.isSpoiler, showBanner = false,
            )
        }
    }

    private fun applyEdited(
        messageId: String,
        content: String,
        isNSFW: Boolean,
        isSpoiler: Boolean,
        showBanner: Boolean = true,
    ) {
        updateMessageAcrossLists(messageId) { msg -> msg.withImmutableEdit(content, isNSFW, isSpoiler) }
        if (showBanner) _state.update { it.copy(actionBanner = "Post updated.", actionError = null) }
    }

    private fun applyPosted(
        created: List<FeedMessage>,
        isReply: Boolean,
        isReShare: Boolean,
        target: FeedMessage?,
        showBanner: Boolean = true,
    ) {
        if (isReply && target != null) {
            updateMessageAcrossLists(target.id) { it.withImmutableReplyDelta(+1) }
            if (_state.value.activeThreadMessage?.id == target.id && created.isNotEmpty()) {
                _state.update { s -> s.copy(repliesPaged = prependMessages(s.repliesPaged, created)) }
            }
        } else {
            if (isReShare && target != null) {
                updateMessageAcrossLists(target.id) {
                    it.withImmutableReshare(true, it.attributes.metrics.reShareCount + 1)
                }
            }
            if (created.isNotEmpty()) {
                _state.update { s ->
                    s.copy(
                        explorePaged = if (s.explorePaged.items.isNotEmpty()) {
                            prependMessages(s.explorePaged, created)
                        } else s.explorePaged,
                        homePaged = if (s.homePaged.items.isNotEmpty()) {
                            prependMessages(s.homePaged, created)
                        } else s.homePaged,
                    )
                }
            }
        }
        if (!showBanner) return
        _state.update {
            it.copy(
                actionBanner = when {
                    isReply -> "Reply posted."
                    isReShare -> "Quote posted."
                    else -> "Post published."
                },
                actionError = null,
            )
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun selectTab(tab: FeedTab) {
        _state.update { it.copy(activeTab = tab, actionError = null) }
        when (tab) {
            FeedTab.EXPLORE -> {
                val cur = _state.value.explorePaged
                if (cur.items.isEmpty() && (!cur.isLoading || cur.error != null)) {
                    loadExploreFeed()
                }
            }
            FeedTab.HOME -> {
                if (!hasSession()) {
                    _state.update {
                        it.copy(
                            isHomeRequiresAuth = true,
                            homePaged = PagedState(),
                        )
                    }
                } else {
                    _state.update { it.copy(isHomeRequiresAuth = false) }
                    val cur = _state.value.homePaged
                    if (cur.items.isEmpty() && !cur.isLoading) {
                        loadHomeFeed()
                    }
                }
            }
        }
    }

    fun refreshActiveFeed() {
        when (_state.value.activeTab) {
            FeedTab.EXPLORE -> loadExploreFeed(forceRefresh = true)
            FeedTab.HOME -> loadHomeFeed(forceRefresh = true)
        }
    }

    fun loadExploreFeed(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isRefreshing = forceRefresh || it.explorePaged.items.isNotEmpty(),
                    explorePaged = it.explorePaged.startInitialLoad(clearExisting = false),
                    actionError = null,
                )
            }
            when (val result = kurozoraKit.feed().getExploreFeed(next = null, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            explorePaged = it.explorePaged.replaceItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { msg -> msg.id },
                            ),
                            isRefreshing = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            explorePaged = it.explorePaged.withInitialError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            ),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun loadHomeFeed(forceRefresh: Boolean = false) {
        if (!hasSession()) {
            _state.update {
                it.copy(
                    isHomeRequiresAuth = true,
                    homePaged = PagedState(),
                    isRefreshing = false,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isHomeRequiresAuth = false,
                    isRefreshing = forceRefresh || it.homePaged.items.isNotEmpty(),
                    homePaged = it.homePaged.startInitialLoad(clearExisting = false),
                    actionError = null,
                )
            }
            when (val result = kurozoraKit.feed().getHomeFeed(next = null, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            homePaged = it.homePaged.replaceItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { msg -> msg.id },
                            ),
                            isRefreshing = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            homePaged = it.homePaged.withInitialError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            ),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        when (_state.value.activeTab) {
            FeedTab.EXPLORE -> loadMoreExplore()
            FeedTab.HOME -> loadMoreHome()
        }
    }

    private fun loadMoreExplore() {
        val current = _state.value.explorePaged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(explorePaged = it.explorePaged.startLoadMore()) }
            when (val result = kurozoraKit.feed().getExploreFeed(next = cursor, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            explorePaged = it.explorePaged.appendItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { msg -> msg.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            explorePaged = it.explorePaged.withLoadMoreError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                }
            }
        }
    }

    private fun loadMoreHome() {
        if (!hasSession()) return
        val current = _state.value.homePaged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(homePaged = it.homePaged.startLoadMore()) }
            when (val result = kurozoraKit.feed().getHomeFeed(next = cursor, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            homePaged = it.homePaged.appendItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { msg -> msg.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            homePaged = it.homePaged.withLoadMoreError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Composer (Post / Reply / Quote / Edit)
    // -------------------------------------------------------------------------

    fun openComposer(mode: ComposerMode, target: FeedMessage? = null) {
        val maxLen = FeedMessage.maxCharacterLimit
        val prefill = when (mode) {
            ComposerMode.EDIT -> target?.displayContent().orEmpty()
            ComposerMode.REPLY -> ""
            ComposerMode.QUOTE -> ""
            ComposerMode.NEW_MESSAGE -> ""
        }
        _state.update {
            it.copy(
                composer = ComposerState(
                    isOpen = true,
                    mode = mode,
                    content = prefill.take(maxLen),
                    isNSFW = if (mode == ComposerMode.EDIT) target?.attributes?.isNSFW == true else false,
                    isSpoiler = if (mode == ComposerMode.EDIT) target?.attributes?.isSpoiler == true else false,
                    isPosting = false,
                    errorMessage = null,
                    targetMessage = target,
                )
            )
        }
    }

    fun closeComposer() {
        _state.update { it.copy(composer = ComposerState()) }
    }

    fun updateComposerContent(content: String) {
        val maxLen = FeedMessage.maxCharacterLimit
        _state.update {
            it.copy(
                composer = it.composer.copy(
                    content = content.take(maxLen),
                    errorMessage = null,
                )
            )
        }
    }

    fun toggleComposerNSFW() {
        _state.update { it.copy(composer = it.composer.copy(isNSFW = !it.composer.isNSFW)) }
    }

    fun toggleComposerSpoiler() {
        _state.update { it.copy(composer = it.composer.copy(isSpoiler = !it.composer.isSpoiler)) }
    }

    fun postMessage() {
        val comp = _state.value.composer
        val text = comp.content.trim()
        if (text.isEmpty() || comp.isPosting) return
        if (!hasSession()) {
            _state.update {
                it.copy(composer = it.composer.copy(errorMessage = strings.get(R.string.error_sign_in_to_post)))
            }
            return
        }

        val target = comp.targetMessage
        val mode = comp.mode

        viewModelScope.launch {
            _state.update {
                it.copy(composer = it.composer.copy(isPosting = true, errorMessage = null))
            }

            if (mode == ComposerMode.EDIT && target != null) {
                val request = FeedMessageRequest(
                    content = text,
                    isNSFW = comp.isNSFW,
                    isSpoiler = comp.isSpoiler,
                )
                when (val res = kurozoraKit.feed().updateFeedMessage(target.id, request)) {
                    is Result.Success -> {
                        val updatedContent = res.data.data.content?.takeIf { it.isNotBlank() } ?: text
                        val updatedNsfw = res.data.data.isNSFW ?: comp.isNSFW
                        val updatedSpoiler = res.data.data.isSpoiler ?: comp.isSpoiler
                        _state.update { it.copy(composer = ComposerState()) }
                        applyEdited(target.id, updatedContent, updatedNsfw, updatedSpoiler)
                    }
                    is Result.Error -> {
                        val timedOut = res.error.isAccountTimedOut
                        _state.update {
                            it.copy(
                                composer = it.composer.copy(
                                    isPosting = false,
                                    errorMessage = ErrorMessageProvider.getDetailedMessage(res.error),
                                ),
                                timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
                return@launch
            }

            val isReply = mode == ComposerMode.REPLY && target != null
            val isReShare = mode == ComposerMode.QUOTE && target != null
            val hasParent = isReply || isReShare
            val request = FeedMessageRequest(
                content = text,
                parentIdentity = if (hasParent) target?.id else null,
                isReply = if (hasParent) isReply else null,
                isReShare = if (hasParent) isReShare else null,
                isNSFW = comp.isNSFW,
                isSpoiler = comp.isSpoiler,
            )

            when (val res = kurozoraKit.feed().postFeedMessage(request)) {
                is Result.Success -> {
                    _state.update { it.copy(composer = ComposerState()) }
                    applyPosted(res.data.data, isReply, isReShare, target)
                }
                is Result.Error -> {
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            composer = it.composer.copy(
                                isPosting = false,
                                errorMessage = ErrorMessageProvider.getDetailedMessage(res.error),
                            ),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Heart, Pin, Reshare, Delete, Report (Immutable updates + rollback)
    // -------------------------------------------------------------------------

    fun toggleHeart(messageId: String) {
        if (!hasSession()) return
        val snapshot = findMessage(messageId) ?: return
        val nextHeart = !(snapshot.attributes.isHearted == true)
        val nextCount = (snapshot.attributes.metrics.heartCount + if (nextHeart) 1 else -1).coerceAtLeast(0)

        updateMessageAcrossLists(messageId) { it.withImmutableHeart(nextHeart, nextCount) }
        publishMessage(messageId)

        viewModelScope.launch {
            when (val res = kurozoraKit.feed().heartFeedMessage(messageId)) {
                is Result.Success -> {
                    val serverHeart = res.data.data.isHearted
                    if (serverHeart != null && serverHeart != nextHeart) {
                        val reconciledCount = (snapshot.attributes.metrics.heartCount +
                            if (serverHeart && snapshot.attributes.isHearted != true) 1
                            else if (!serverHeart && snapshot.attributes.isHearted == true) -1
                            else 0).coerceAtLeast(0)
                        updateMessageAcrossLists(messageId) {
                            it.withImmutableHeart(serverHeart, reconciledCount)
                        }
                        publishMessage(messageId)
                    }
                }
                is Result.Error -> {
                    updateMessageAcrossLists(messageId) { snapshot }
                    publishMessage(messageId)
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    fun togglePin(messageId: String) {
        if (!hasSession()) return
        val snapshot = findMessage(messageId) ?: return
        val nextPinned = !snapshot.attributes.isPinned

        updateMessageAcrossLists(messageId) { it.withImmutablePin(nextPinned) }
        publishMessage(messageId)

        viewModelScope.launch {
            when (val res = kurozoraKit.feed().pinFeedMessage(messageId)) {
                is Result.Success -> {
                    val serverPinned = res.data.data.isPinned ?: nextPinned
                    updateMessageAcrossLists(messageId) { it.withImmutablePin(serverPinned) }
                    publishMessage(messageId)
                    _state.update {
                        it.copy(
                            actionBanner = if (serverPinned) "Post pinned." else "Post unpinned.",
                            actionError = null,
                        )
                    }
                }
                is Result.Error -> {
                    updateMessageAcrossLists(messageId) { snapshot }
                    publishMessage(messageId)
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    fun reshareMessage(messageId: String) {
        if (!hasSession()) return
        val snapshot = findMessage(messageId) ?: return
        val nextCount = snapshot.attributes.metrics.reShareCount + 1

        updateMessageAcrossLists(messageId) { it.withImmutableReshare(true, nextCount) }
        publishMessage(messageId)

        viewModelScope.launch {
            val content = snapshot.displayContent().ifBlank { "Re-shared" }
            val res = kurozoraKit.feed().postFeedMessage(
                FeedMessageRequest(
                    content = content,
                    parentIdentity = messageId,
                    isReply = false,
                    isReShare = true,
                )
            )
            when (res) {
                is Result.Success -> {
                    val created = res.data.data
                    if (created.isNotEmpty()) {
                        messageSync?.emit(FeedMessageChange.Created(created, this@FeedViewModel))
                        _state.update { s ->
                            s.copy(
                                explorePaged = if (s.explorePaged.items.isNotEmpty()) {
                                    prependMessages(s.explorePaged, created)
                                } else s.explorePaged,
                                homePaged = if (s.homePaged.items.isNotEmpty()) {
                                    prependMessages(s.homePaged, created)
                                } else s.homePaged,
                                actionBanner = "Re-shared to feed.",
                                actionError = null,
                            )
                        }
                    } else {
                        _state.update { it.copy(actionBanner = "Re-shared to feed.", actionError = null) }
                    }
                }
                is Result.Error -> {
                    updateMessageAcrossLists(messageId) { snapshot }
                    publishMessage(messageId)
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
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
                    val parentInThread = _state.value.activeThreadMessage
                    val wasReplyInOpenThread = parentInThread != null &&
                        _state.value.repliesPaged.items.any { it.id == target.id }
                    removeMessageAcrossLists(target.id)
                    messageSync?.emit(FeedMessageChange.Removed(target.id, this@FeedViewModel))
                    if (wasReplyInOpenThread) {
                        updateMessageAcrossLists(parentInThread.id) { it.withImmutableReplyDelta(-1) }
                        publishMessage(parentInThread.id)
                    }
                    _state.update {
                        it.copy(
                            deletingMessage = null,
                            isDeleting = false,
                            actionBanner = "Post deleted.",
                            actionError = null,
                        )
                    }
                }
                is Result.Error -> {
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            isDeleting = false,
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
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
                        actionBanner = "Report submitted. Thank you for helping keep Kurozora safe.",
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
                filterBlockedUser(cleanId)
                messageSync?.emit(FeedMessageChange.UserBlocked(cleanId, this@FeedViewModel))
                _state.update { cur ->
                    cur.copy(
                        actionBanner = "Blocked $username. Their posts have been hidden.",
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

    fun consumeTimedOutError() {
        _state.update { it.copy(timedOutErrorToken = 0L) }
    }

    fun clearBanners() {
        _state.update { it.copy(actionBanner = null, actionError = null) }
    }

    // -------------------------------------------------------------------------
    // Replies Thread Sheet / Modal + Paginated Replies
    // -------------------------------------------------------------------------

    fun openMessageById(messageId: String) {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) return
        val existing = _state.value.explorePaged.items.firstOrNull { it.id == cleanId }
            ?: _state.value.homePaged.items.firstOrNull { it.id == cleanId }
            ?: messageSync?.recall(cleanId)
        if (existing != null) {
            openRepliesSheet(existing)
            return
        }
        viewModelScope.launch {
            when (val res = kurozoraKit.feed().getFeedMessage(cleanId)) {
                is Result.Success -> {
                    val message = res.data.data.firstOrNull()
                    if (message != null) {
                        openRepliesSheet(message)
                    } else {
                        _state.update { it.copy(actionError = strings.get(R.string.error_feed_message_not_found)) }
                    }
                }
                is Result.Error -> {
                    _state.update { it.copy(actionError = ErrorMessageProvider.getMessage(res.error)) }
                }
            }
        }
    }

    /** Hands [message] to the `/feed/{id}` screen about to open, so it shows at once. */
    fun prepareThread(message: FeedMessage) {
        messageSync?.remember(message)
    }

    fun openRepliesSheet(message: FeedMessage) {
        _state.update {
            it.copy(
                activeThreadMessage = message,
                repliesPaged = PagedState<FeedMessage>().startInitialLoad(clearExisting = true),
                replyDraft = "",
                replyIsNSFW = false,
                replyIsSpoiler = false,
                isPostingReply = false,
                replyError = null,
            )
        }
        viewModelScope.launch {
            when (val res = kurozoraKit.feed().getFeedMessageReplies(message.id, next = null, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            repliesPaged = it.repliesPaged.replaceItems(
                                newItems = res.data.data,
                                newNext = res.data.next,
                                keySelector = { msg -> msg.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            repliesPaged = it.repliesPaged.withInitialError(
                                message = ErrorMessageProvider.getMessage(res.error),
                                offline = res.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                }
            }
        }
    }

    fun loadMoreReplies() {
        val parent = _state.value.activeThreadMessage ?: return
        val current = _state.value.repliesPaged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(repliesPaged = it.repliesPaged.startLoadMore()) }
            when (val res = kurozoraKit.feed().getFeedMessageReplies(parent.id, next = cursor, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            repliesPaged = it.repliesPaged.appendItems(
                                newItems = res.data.data,
                                newNext = res.data.next,
                                keySelector = { msg -> msg.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            repliesPaged = it.repliesPaged.withLoadMoreError(
                                message = ErrorMessageProvider.getMessage(res.error),
                                offline = res.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                }
            }
        }
    }

    fun closeRepliesSheet() {
        _state.update {
            it.copy(
                activeThreadMessage = null,
                repliesPaged = PagedState(),
                replyDraft = "",
                replyIsNSFW = false,
                replyIsSpoiler = false,
                isPostingReply = false,
                replyError = null,
            )
        }
    }

    fun updateReplyDraft(text: String) {
        val maxLen = FeedMessage.maxCharacterLimit
        _state.update { it.copy(replyDraft = text.take(maxLen), replyError = null) }
    }

    fun toggleReplyNSFW() {
        _state.update { it.copy(replyIsNSFW = !it.replyIsNSFW) }
    }

    fun toggleReplySpoiler() {
        _state.update { it.copy(replyIsSpoiler = !it.replyIsSpoiler) }
    }

    fun postInlineReply() {
        val parent = _state.value.activeThreadMessage ?: return
        val text = _state.value.replyDraft.trim()
        if (text.isEmpty() || _state.value.isPostingReply) return
        if (!hasSession()) {
            _state.update { it.copy(replyError = strings.get(R.string.error_sign_in_to_reply)) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isPostingReply = true, replyError = null) }
            val request = FeedMessageRequest(
                content = text,
                parentIdentity = parent.id,
                isReply = true,
                isReShare = false,
                isNSFW = _state.value.replyIsNSFW,
                isSpoiler = _state.value.replyIsSpoiler,
            )
            when (val res = kurozoraKit.feed().postFeedMessage(request)) {
                is Result.Success -> {
                    val created = res.data.data
                    updateMessageAcrossLists(parent.id) { it.withImmutableReplyDelta(+1) }
                    _state.update { s ->
                        s.copy(
                            repliesPaged = if (created.isNotEmpty()) {
                                prependMessages(s.repliesPaged, created)
                            } else s.repliesPaged,
                            replyDraft = "",
                            replyIsNSFW = false,
                            replyIsSpoiler = false,
                            isPostingReply = false,
                            replyError = null,
                        )
                    }
                }
                is Result.Error -> {
                    val timedOut = res.error.isAccountTimedOut
                    _state.update {
                        it.copy(
                            isPostingReply = false,
                            replyError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (timedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internal Immutable List Helpers
    // -------------------------------------------------------------------------

    private fun findMessage(messageId: String): FeedMessage? {
        val s = _state.value
        return s.explorePaged.items.firstOrNull { it.id == messageId }
            ?: s.homePaged.items.firstOrNull { it.id == messageId }
            ?: s.repliesPaged.items.firstOrNull { it.id == messageId }
            ?: s.activeThreadMessage?.takeIf { it.id == messageId }
    }

    private fun updateMessageAcrossLists(
        messageId: String,
        transform: (FeedMessage) -> FeedMessage,
    ) {
        _state.update { s ->
            s.copy(
                explorePaged = s.explorePaged.copy(
                    items = s.explorePaged.items.map { if (it.id == messageId) transform(it) else it }
                ),
                homePaged = s.homePaged.copy(
                    items = s.homePaged.items.map { if (it.id == messageId) transform(it) else it }
                ),
                repliesPaged = s.repliesPaged.copy(
                    items = s.repliesPaged.items.map { if (it.id == messageId) transform(it) else it }
                ),
                activeThreadMessage = s.activeThreadMessage?.let {
                    if (it.id == messageId) transform(it) else it
                },
            )
        }
    }

    private fun removeMessageAcrossLists(messageId: String) {
        _state.update { s ->
            s.copy(
                explorePaged = s.explorePaged.copy(
                    items = s.explorePaged.items.filterNot { it.id == messageId }
                ),
                homePaged = s.homePaged.copy(
                    items = s.homePaged.items.filterNot { it.id == messageId }
                ),
                repliesPaged = s.repliesPaged.copy(
                    items = s.repliesPaged.items.filterNot { it.id == messageId }
                ),
                activeThreadMessage = s.activeThreadMessage?.takeUnless { it.id == messageId },
            )
        }
    }

    private fun prependMessages(
        paged: PagedState<FeedMessage>,
        created: List<FeedMessage>,
    ): PagedState<FeedMessage> {
        val merged = LinkedHashMap<String, FeedMessage>(created.size + paged.items.size)
        created.forEach { msg -> merged[msg.id] = msg }
        paged.items.forEach { msg -> merged.putIfAbsent(msg.id, msg) }
        return paged.copy(
            items = merged.values.toList(),
            isLoading = false,
            error = null,
        )
    }
}
