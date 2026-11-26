package app.kurozora.ui.screens.profile.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

data class BlockedAccountsState(
    val paged: PagedState<User> = PagedState(),
    val searchQuery: String = "",
    val unblockingUserIds: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    val actionError: String? = null,
) {
    val filteredUsers: List<User>
        get() {
            val clean = searchQuery.trim()
            if (clean.isEmpty()) return paged.items
            return paged.items.filter { user ->
                user.attributes.username.contains(clean, ignoreCase = true) ||
                    user.attributes.slug.contains(clean, ignoreCase = true)
            }
        }
}

/**
 * Full-screen paginated ViewModel for `/profile/settings/blocked` & `/settings/blocked`.
 * Loads blocked user identities via `user().getMyBlockedList(next, limit = 25)`, hydrates full
 * SDK [User] models via [ItemBatchFetcher] (with direct `user().getUsers(ids)` fallback), and
 * handles optimistic unblocking with rollback on failure.
 */
class BlockedAccountsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {

    private val _state = MutableStateFlow(BlockedAccountsState())
    val state: StateFlow<BlockedAccountsState> = _state.asStateFlow()

    private var loadJob: Job? = null

    private suspend fun hydrateBlockedUsers(ids: List<String>): List<User> {
        val distinctIds = ids.filter { it.isNotBlank() }.distinct()
        if (distinctIds.isEmpty()) return emptyList()

        val fetchedMap = LinkedHashMap<String, User>(distinctIds.size)
        val batchMap: Map<String, User> = itemBatchFetcher.fetchTyped(ItemType.User, distinctIds)
        fetchedMap.putAll(batchMap)

        val missingIds = distinctIds.filterNot { fetchedMap.containsKey(it) }
        if (missingIds.isNotEmpty()) {
            when (val fallbackRes = kurozoraKit.user().getUsers(missingIds)) {
                is Result.Success -> {
                    fallbackRes.data.data.forEach { user ->
                        fetchedMap[user.id] = user
                    }
                }
                is Result.Error -> Unit
            }
        }
        return distinctIds.mapNotNull { fetchedMap[it] }
    }

    fun loadBlockedUsers(forceRefresh: Boolean = false, isRefresh: Boolean = false) {
        val current = _state.value
        if (!forceRefresh && !isRefresh && current.paged.items.isNotEmpty()) return

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { state ->
                if (isRefresh) {
                    state.copy(
                        isRefreshing = true,
                        actionError = null,
                    )
                } else {
                    state.copy(
                        paged = state.paged.startInitialLoad(clearExisting = false),
                        isRefreshing = false,
                        actionError = null,
                    )
                }
            }

            when (val res = kurozoraKit.user().getMyBlockedList(next = null, limit = 25)) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val hydrated = hydrateBlockedUsers(ids)
                    _state.update { state ->
                        state.copy(
                            paged = state.paged.replaceItems(hydrated, res.data.next) { it.id },
                            isRefreshing = false,
                            actionError = null,
                        )
                    }
                }
                is Result.Error -> {
                    val message = ErrorMessageProvider.getMessage(res.error)
                    _state.update { state ->
                        if (isRefresh && state.paged.items.isNotEmpty()) {
                            state.copy(
                                isRefreshing = false,
                                actionError = message,
                            )
                        } else {
                            state.copy(
                                paged = state.paged.withInitialError(message),
                                isRefreshing = false,
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val currentPaged = _state.value.paged
        if (!currentPaged.canLoadMore) return
        val nextUrl = currentPaged.nextUrl ?: return

        _state.update { it.copy(paged = it.paged.startLoadMore()) }
        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyBlockedList(next = nextUrl, limit = 25)) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val hydrated = hydrateBlockedUsers(ids)
                    _state.update { state ->
                        state.copy(
                            paged = state.paged.appendItems(hydrated, res.data.next) { it.id },
                        )
                    }
                }
                is Result.Error -> {
                    val message = ErrorMessageProvider.getMessage(res.error)
                    _state.update { state ->
                        state.copy(paged = state.paged.withLoadMoreError(message))
                    }
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun clearActionError() {
        _state.update { it.copy(actionError = null) }
    }

    fun unblockUser(userId: String) {
        val currentState = _state.value
        if (userId in currentState.unblockingUserIds) return
        val snapshotItems = currentState.paged.items
        if (snapshotItems.none { it.id == userId }) return

        _state.update { state ->
            state.copy(
                paged = state.paged.copy(
                    items = state.paged.items.filterNot { it.id == userId },
                ),
                unblockingUserIds = state.unblockingUserIds + userId,
                actionError = null,
            )
        }

        viewModelScope.launch {
            when (val res = kurozoraKit.auth().updateBlockStatus(userId)) {
                is Result.Success -> {
                    _state.update { state ->
                        state.copy(unblockingUserIds = state.unblockingUserIds - userId)
                    }
                }
                is Result.Error -> {
                    val message = ErrorMessageProvider.getMessage(res.error)
                    _state.update { state ->
                        state.copy(
                            paged = state.paged.copy(items = snapshotItems),
                            unblockingUserIds = state.unblockingUserIds - userId,
                            actionError = message,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen paginated Blocked Accounts management screen (`/profile/settings/blocked` &
 * `/settings/blocked`).
 */
@Composable
fun BlockedAccountsScreen(
    appState: KurozoraAppState,
    viewModel: BlockedAccountsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val paged = state.paged
    val filteredUsers = state.filteredUsers

    LaunchedEffect(appState.isAuthenticated, appState.currentUserId) {
        if (appState.isAuthenticated) {
            viewModel.loadBlockedUsers(forceRefresh = true)
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = paged.hasMore,
        isLoadingMore = paged.isLoadingMore,
        isInitialLoading = paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.loadBlockedUsers(forceRefresh = true, isRefresh = true) },
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // 1. Top Back Header with Count Pill
            item(key = "blocked_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = { appState.navigateBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colors.textPrimary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_blocked_accounts),
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (paged.items.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.tint.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = paged.items.size.toString(),
                                color = colors.tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 2. Inline Action Error Banner
            state.actionError?.let { errorMsg ->
                item(key = "blocked_action_error") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorMsg,
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.dangerRed,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { viewModel.clearActionError() },
                        )
                    }
                }
            }

            // 3. Inline Search Bar
            if (paged.items.isNotEmpty() || state.searchQuery.isNotBlank()) {
                item(key = "blocked_search_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.blocked_accounts_search_placeholder),
                                    color = colors.textSecondary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = { viewModel.updateSearchQuery(it) },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                ),
                                cursorBrush = SolidColor(colors.tint),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { viewModel.updateSearchQuery("") },
                            )
                        }
                    }
                }
            }

            // 4. Main Content States
            when {
                paged.isLoading && paged.items.isEmpty() -> {
                    items(count = 5, key = { "blocked_shimmer_$it" }) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            ListMediaShimmerCard()
                        }
                    }
                }
                paged.error != null && paged.items.isEmpty() -> {
                    item(key = "blocked_error") {
                        ErrorState(
                            message = paged.error.orEmpty(),
                            onRetry = { viewModel.loadBlockedUsers(forceRefresh = true) },
                        )
                    }
                }
                filteredUsers.isEmpty() -> {
                    item(key = "blocked_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 20.dp)
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.blocked_accounts_empty_title),
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.blocked_accounts_empty_desc),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
                else -> {
                    itemsIndexed(
                        items = filteredUsers,
                        key = { index, user -> "${user.id}_$index" },
                    ) { _, user ->
                        BlockedAccountRow(
                            user = user,
                            isUnblocking = user.id in state.unblockingUserIds,
                            onOpenProfile = { appState.navigate("/profile/${user.id}") },
                            onUnblock = { viewModel.unblockUser(user.id) },
                        )
                    }
                }
            }

            // 5. Pagination Footer
            item(key = "blocked_pagination_footer") {
                PaginationFooter(
                    isLoadingMore = paged.isLoadingMore,
                    loadMoreError = paged.loadMoreError,
                    hasMore = paged.hasMore,
                    onRetry = { viewModel.loadMore() },
                )
            }

            // 6. Global Footer
            item(key = "blocked_global_footer") {
                Spacer(modifier = Modifier.height(16.dp))
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) },
                    onExternalLink = { title, url ->
                        if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                            appState.presentAlert(title, url)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun BlockedAccountRow(
    user: User,
    isUnblocking: Boolean,
    onOpenProfile: () -> Unit,
    onUnblock: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val displayName = user.attributes.username.ifBlank { "User #${user.id}" }
    val slug = user.attributes.slug.takeIf { it.isNotBlank() }
    val bio = user.attributes.biography?.trim()?.takeIf { it.isNotBlank() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onOpenProfile)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KurozoraCircularPortrait(
                name = displayName,
                imageUrl = user.attributes.profile?.url,
                primaryColor = colors.bgTertiary,
                size = 44.dp,
                fallbackRes = R.drawable.placeholder_user_profile,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    UserBadgeShelf(
                        user = user.attributes,
                        iconSize = 15.dp,
                        interactive = true,
                    )
                }
                if (slug != null) {
                    Text(
                        text = isolateLtr("@$slug"),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (bio != null) {
                    Text(
                        text = bio,
                        color = colors.textSecondary.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .clip(KurozoraDimens.ShapeMd)
                .background(colors.dangerRed.copy(alpha = 0.10f))
                .border(1.dp, colors.dangerRed.copy(alpha = 0.7f), KurozoraDimens.ShapeMd)
                .clickable(enabled = !isUnblocking, onClick = onUnblock)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isUnblocking) {
                CircularProgressIndicator(
                    color = colors.dangerRed,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp),
                )
            } else {
                Text(
                    text = stringResource(R.string.action_unblock).uppercase(),
                    color = colors.dangerRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
