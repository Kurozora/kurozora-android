package app.kurozora.ui.screens.profile.subscreens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.cards.UserCard
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.screens.profile.FannedPosterEmptyState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

enum class ProfileFollowMode {
    FOLLOWERS,
    FOLLOWING,
}

data class ProfileFollowListState(
    val userId: String = "",
    val mode: ProfileFollowMode = ProfileFollowMode.FOLLOWERS,
    val isSelf: Boolean = false,
    val ownerDisplayName: String = "",
    val totalCount: Int? = null,
    val usersPage: PagedState<User> = PagedState(),
) {
    val users: List<User> get() = usersPage.items
    val resolvedTotalCount: Int get() = totalCount ?: users.size
}

class ProfileFollowListViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileFollowListState())
    val state: StateFlow<ProfileFollowListState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var lastRequestedUserId: String? = null
    private var lastLoadedScope: String? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun load(userId: String, mode: ProfileFollowMode, forceRefresh: Boolean = false) {
        val current = _state.value
        val scope = activeScope()
        if (!forceRefresh &&
            lastLoadedScope == scope &&
            (current.userId == userId || lastRequestedUserId == userId) &&
            current.mode == mode &&
            current.users.isNotEmpty()
        ) {
            return
        }
        loadJob?.cancel()

        val activeId = accountManager?.activeAccount?.value?.id
        val isSelf = hasSession() && (userId.isBlank() || userId == "me" || userId == activeId)

        if (!isSelf && (userId.isBlank() || userId == "me")) {
            val label = if (mode == ProfileFollowMode.FOLLOWERS) "followers" else "following"
            _state.update {
                it.copy(
                    userId = userId,
                    mode = mode,
                    isSelf = false,
                    usersPage = it.usersPage.withInitialError("Sign in to view your $label."),
                )
            }
            return
        }

        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    userId = userId,
                    mode = mode,
                    isSelf = isSelf,
                    usersPage = it.usersPage.startInitialLoad(clearExisting = true),
                )
            }

            coroutineScope {
                val profileDeferred = async {
                    if (isSelf) kurozoraKit.user().getMyProfile()
                    else kurozoraKit.auth().getUserProfile(userId)
                }
                val idsDeferred = async {
                    when (mode) {
                        ProfileFollowMode.FOLLOWERS -> {
                            if (isSelf) kurozoraKit.user().getMyFollowers(next = null, limit = 25)
                            else kurozoraKit.auth().getUserFollowers(userId, next = null, limit = 25)
                        }
                        ProfileFollowMode.FOLLOWING -> {
                            if (isSelf) kurozoraKit.user().getMyFollowing(next = null, limit = 25)
                            else kurozoraKit.auth().getUserFollowing(userId, next = null, limit = 25)
                        }
                    }
                }

                val profileRes = profileDeferred.await()
                val idsRes = idsDeferred.await()
                val fetchedUser = (profileRes as? Result.Success)?.data?.data?.firstOrNull()

                when (idsRes) {
                    is Result.Success -> {
                        lastRequestedUserId = userId
                        lastLoadedScope = scope
                        val ids = idsRes.data.data.map { it.id }
                        val userMap = if (ids.isNotEmpty()) {
                            itemBatchFetcher.fetchTyped<User>(ItemType.User, ids)
                        } else emptyMap()
                        val hydrated = ids.mapNotNull { userMap[it] }

                        _state.update { cur ->
                            cur.copy(
                                userId = fetchedUser?.id ?: userId,
                                ownerDisplayName = fetchedUser?.attributes?.username.orEmpty(),
                                totalCount = when (mode) {
                                    ProfileFollowMode.FOLLOWERS -> fetchedUser?.attributes?.followerCount
                                    ProfileFollowMode.FOLLOWING -> fetchedUser?.attributes?.followingCount
                                },
                                usersPage = cur.usersPage.replaceItems(hydrated, idsRes.data.next) { it.id },
                            )
                        }
                    }
                    is Result.Error -> {
                        val msg = ErrorMessageProvider.getMessage(idsRes.error)
                        _state.update { cur ->
                            cur.copy(
                                userId = fetchedUser?.id ?: userId,
                                ownerDisplayName = fetchedUser?.attributes?.username.orEmpty(),
                                usersPage = cur.usersPage.withInitialError(msg),
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!snapshot.usersPage.canLoadMore) return
        val nextUrl = snapshot.usersPage.nextUrl ?: return

        _state.update { it.copy(usersPage = it.usersPage.startLoadMore()) }
        viewModelScope.launch {
            val res = when (snapshot.mode) {
                ProfileFollowMode.FOLLOWERS -> {
                    if (snapshot.isSelf) kurozoraKit.user().getMyFollowers(next = nextUrl, limit = 25)
                    else kurozoraKit.auth().getUserFollowers(snapshot.userId, next = nextUrl, limit = 25)
                }
                ProfileFollowMode.FOLLOWING -> {
                    if (snapshot.isSelf) kurozoraKit.user().getMyFollowing(next = nextUrl, limit = 25)
                    else kurozoraKit.auth().getUserFollowing(snapshot.userId, next = nextUrl, limit = 25)
                }
            }
            when (res) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val userMap = if (ids.isNotEmpty()) {
                        itemBatchFetcher.fetchTyped<User>(ItemType.User, ids)
                    } else emptyMap()
                    val hydrated = ids.mapNotNull { userMap[it] }
                    _state.update { cur ->
                        cur.copy(usersPage = cur.usersPage.appendItems(hydrated, res.data.next) { it.id })
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    _state.update { cur ->
                        cur.copy(usersPage = cur.usersPage.withLoadMoreError(msg))
                    }
                }
            }
        }
    }
}

/**
 * Dedicated paginated `ProfileFollowersScreen` (`/profile/{id}/followers` & `/me/followers`).
 */
@Composable
fun ProfileFollowersScreen(
    userId: String,
    appState: KurozoraAppState,
    viewModel: ProfileFollowListViewModel = kurozoraViewModel(key = "profile-followers:$userId"),
) {
    ProfileFollowListContent(
        userId = userId,
        mode = ProfileFollowMode.FOLLOWERS,
        appState = appState,
        viewModel = viewModel,
    )
}

@Composable
internal fun ProfileFollowListContent(
    userId: String,
    mode: ProfileFollowMode,
    appState: KurozoraAppState,
    viewModel: ProfileFollowListViewModel,
) {
    LaunchedEffect(userId, mode, appState.isAuthenticated) {
        viewModel.load(userId, mode)
    }

    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val page = state.usersPage

    val title = if (mode == ProfileFollowMode.FOLLOWERS) "Followers" else "Following"
    val emptyTitle = if (mode == ProfileFollowMode.FOLLOWERS) "No Followers Yet" else "Not Following Anyone Yet"
    val ownerOrUser = state.ownerDisplayName.ifBlank { "this user" }
    val emptySubtitle = if (mode == ProfileFollowMode.FOLLOWERS) {
        "Users following $ownerOrUser will appear here."
    } else {
        "Users followed by $ownerOrUser will appear here."
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = page.hasMore,
        isLoadingMore = page.isLoadingMore,
        isInitialLoading = page.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    fun handleBack() {
        if (appState.canNavigateBack()) {
            appState.navigateBack()
        } else {
            val targetId = state.userId.ifBlank { userId }
            appState.navigate(if (targetId == "me") "/me" else "/profile/$targetId")
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "follow_top_bar") {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ProfileSubScreenTopBar(
                    title = title,
                    countBadge = "${state.resolvedTotalCount} $title",
                    subtitle = state.ownerDisplayName.takeIf { it.isNotBlank() },
                    onBack = { handleBack() }
                )
            }
        }

        when {
            page.isLoading && state.users.isEmpty() -> {
                items(5, key = { "follow_shimmer_$it" }) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        ListMediaShimmerCard()
                    }
                }
            }

            page.error != null && state.users.isEmpty() -> {
                item(key = "follow_error") {
                    ErrorState(
                        message = page.error.orEmpty(),
                        onRetry = { viewModel.load(userId, mode, forceRefresh = true) }
                    )
                }
            }

            state.users.isEmpty() -> {
                item(key = "follow_empty") {
                    FannedPosterEmptyState(title = emptyTitle, subtitle = emptySubtitle)
                }
            }

            else -> {
                itemsIndexed(state.users, key = { idx, u -> "follow_${mode.name}_${u.id}_$idx" }) { idx, userItem ->
                    Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                        UserCard(
                            user = userItem,
                            onClick = { appState.navigate("/profile/${userItem.id}") }
                        )
                    }
                    if (idx < state.users.lastIndex) {
                        HorizontalDivider(
                            color = colors.borderPrimary.copy(alpha = 0.45f),
                            modifier = Modifier.padding(start = 76.dp, end = 20.dp)
                        )
                    }
                }
            }
        }

        item(key = "follow_pagination_footer") {
            PaginationFooter(
                isLoadingMore = page.isLoadingMore,
                loadMoreError = page.loadMoreError,
                hasMore = page.hasMore,
                onRetry = { viewModel.loadMore() },
                showEndReached = state.users.isNotEmpty()
            )
        }

        item(key = "follow_global_footer") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) }
                )
                Spacer(modifier = Modifier.height(76.dp))
            }
        }
    }
}
