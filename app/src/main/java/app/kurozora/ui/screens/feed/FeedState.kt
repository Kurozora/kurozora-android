package app.kurozora.ui.screens.feed

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.feed.message.FeedMessage

enum class FeedTab(val label: String) {
    EXPLORE("For you"),
    HOME("Following");

    val tabKey: String
        get() = when (this) {
            EXPLORE -> "for-you"
            HOME -> "following"
        }
}

data class FeedNewPostsHint(
    val count: Int,
    val avatarUrls: List<String> = emptyList(),
)

sealed interface FeedUIState {
    data object Loading : FeedUIState
    data class Success(val feedMessages: List<FeedMessage>, val nextPageUrl: String? = null) : FeedUIState
    data class Error(val message: String, val isOffline: Boolean = false) : FeedUIState
}

enum class ComposerMode { NEW_MESSAGE, REPLY, QUOTE, EDIT }

data class ComposerState(
    val isOpen: Boolean = false,
    val mode: ComposerMode = ComposerMode.NEW_MESSAGE,
    val content: String = "",
    val isNSFW: Boolean = false,
    val isSpoiler: Boolean = false,
    val isPosting: Boolean = false,
    val errorMessage: String? = null,
    val targetMessage: FeedMessage? = null,
)

data class FeedState(
    val activeTab: FeedTab = FeedTab.EXPLORE,
    val explorePaged: PagedState<FeedMessage> = PagedState(isLoading = true),
    val homePaged: PagedState<FeedMessage> = PagedState(),
    val isHomeRequiresAuth: Boolean = false,
    val composer: ComposerState = ComposerState(),
    val activeThreadMessage: FeedMessage? = null,
    val repliesPaged: PagedState<FeedMessage> = PagedState(),
    val replyDraft: String = "",
    val replyIsNSFW: Boolean = false,
    val replyIsSpoiler: Boolean = false,
    val isPostingReply: Boolean = false,
    val replyError: String? = null,
    val reportingMessage: FeedMessage? = null,
    val deletingMessage: FeedMessage? = null,
    val isDeleting: Boolean = false,
    val actionBanner: String? = null,
    val actionError: String? = null,
    val timedOutErrorToken: Long = 0L,
    val isRefreshingExplore: Boolean = false,
    val isRefreshingHome: Boolean = false,
    val isExploreShowingSnapshot: Boolean = false,
    val isHomeShowingSnapshot: Boolean = false,
    val bookmarkedIds: Map<String, Boolean> = emptyMap(),
    val mutedUserIds: Set<String> = emptySet(),
    val mutedConversationIds: Set<String> = emptySet(),
    val pendingHeartIds: Set<String> = emptySet(),
    val pendingPinIds: Set<String> = emptySet(),
    val pendingReshareIds: Set<String> = emptySet(),
    val pendingBookmarkIds: Set<String> = emptySet(),
    val newPostsHintExplore: FeedNewPostsHint? = null,
    val newPostsHintHome: FeedNewPostsHint? = null,
) {
    val activePaged: PagedState<FeedMessage>
        get() = when (activeTab) {
            FeedTab.EXPLORE -> explorePaged
            FeedTab.HOME -> homePaged
        }

    val isRefreshing: Boolean
        get() = when (activeTab) {
            FeedTab.EXPLORE -> isRefreshingExplore
            FeedTab.HOME -> isRefreshingHome
        }

    val isActiveShowingSnapshot: Boolean
        get() = when (activeTab) {
            FeedTab.EXPLORE -> isExploreShowingSnapshot
            FeedTab.HOME -> isHomeShowingSnapshot
        }

    val activeNewPostsHint: FeedNewPostsHint?
        get() = when (activeTab) {
            FeedTab.EXPLORE -> newPostsHintExplore
            FeedTab.HOME -> newPostsHintHome
        }

    val isLoadingMore: Boolean
        get() = activePaged.isLoadingMore

    /** Backward-compatible UI state view over [activePaged]. */
    val uiState: FeedUIState
        get() {
            val paged = activePaged
            return when {
                paged.isLoading && paged.items.isEmpty() -> FeedUIState.Loading
                paged.error != null && paged.items.isEmpty() -> FeedUIState.Error(paged.error, paged.isOffline)
                else -> FeedUIState.Success(feedMessages = paged.items, nextPageUrl = paged.nextUrl)
            }
        }
}
