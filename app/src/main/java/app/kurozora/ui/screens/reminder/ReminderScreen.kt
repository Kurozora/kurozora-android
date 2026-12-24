package app.kurozora.ui.screens.reminder

import app.kurozora.core.util.currentAppLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.di.kurozoraViewModel
import app.kurozora.widget.WidgetSyncBridge
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteGridScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.ListMediaShimmerCard
import app.kurozora.ui.components.MediaDisplayModeButton
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.PosterShimmerCard
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.MediaCardViewMode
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
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

data class ReminderState(
    val showsPage: PagedState<Show> = PagedState(),
    val isRefreshing: Boolean = false,
    val actionError: String? = null,
) {
    val shows: List<Show> get() = showsPage.items
    val isLoading: Boolean get() = showsPage.isLoading
    val isLoadingMore: Boolean get() = showsPage.isLoadingMore
    val hasMore: Boolean get() = showsPage.hasMore
    val errorMessage: String? get() = showsPage.error
    val loadMoreError: String? get() = showsPage.loadMoreError
}

/**
 * Anime-only `ReminderViewModel` managing `KKLibrary.Kind.SHOWS` episode release reminders
 * with cursor pagination and immutable optimistic unremind + rollback.
 */
class ReminderViewModel(
    private val kurozoraKit: KurozoraKit,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ReminderState())
    val state: StateFlow<ReminderState> = _state.asStateFlow()

    private var fetchJob: Job? = null
    private var lastLoadedScope: String? = null

    init {
        if (offlineSyncCoordinator != null) {
            viewModelScope.launch {
                offlineSyncCoordinator.syncCompletedEvents.collect { syncedCount ->
                    if (syncedCount > 0 && hasSession()) {
                        refresh()
                    }
                }
            }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        LocalSnapshotCache.scopeForAccount(accountManager?.activeAccount?.value?.id)

    fun refresh() {
        loadReminders(isRefresh = true, forceRefresh = true)
    }

    fun loadReminders(isRefresh: Boolean = false, forceRefresh: Boolean = false) {
        val scope = activeScope()
        if (!forceRefresh &&
            !isRefresh &&
            hasSession() &&
            lastLoadedScope == scope &&
            _state.value.showsPage.items.isNotEmpty()
        ) {
            return
        }
        fetchJob?.cancel()
        _state.update { it.copy(actionError = null) }
        if (!hasSession()) {
            lastLoadedScope = null
            _state.update { it.copy(showsPage = PagedState(), isRefreshing = false) }
            return
        }

        fetchJob = viewModelScope.launch {
            var hydratedFromCache = false
            val cached = localSnapshotCache?.readReminders(scope)
            if (cached != null) {
                hydratedFromCache = true
                _state.update { cur ->
                    cur.copy(
                        isRefreshing = isRefresh,
                        showsPage = cur.showsPage.replaceItems(cached.data, cached.nextUrl) { it.id },
                    )
                }
            } else {
                _state.update { cur ->
                    cur.copy(
                        isRefreshing = isRefresh,
                        showsPage = cur.showsPage.startInitialLoad(clearExisting = !isRefresh),
                    )
                }
            }

            when (val res = kurozoraKit.user().getMyReminders(KKLibrary.Kind.SHOWS, next = null, limit = 25)) {
                is Result.Success -> {
                    val shows = res.data.data.shows.orEmpty()
                    val next = res.data.next
                    lastLoadedScope = scope
                    _state.update { cur ->
                        cur.copy(
                            isRefreshing = false,
                            showsPage = cur.showsPage.replaceItems(shows, next) { it.id },
                        )
                    }
                    localSnapshotCache?.writeReminders(scope, shows, next)
                    WidgetSyncBridge.onRemindersLoaded(
                        shows = shows,
                        isAuthenticated = true,
                    )
                }
                is Result.Error -> {
                    val isOffline = res.error.isOfflineOrTransportError()
                    if (isOffline && (hydratedFromCache || _state.value.showsPage.items.isNotEmpty())) {
                        _state.update { cur ->
                            cur.copy(
                                isRefreshing = false,
                                showsPage = cur.showsPage.copy(isLoading = false, error = null, isOffline = true),
                            )
                        }
                    } else {
                        val msg = ErrorMessageProvider.getMessage(res.error)
                        _state.update { cur ->
                            cur.copy(
                                isRefreshing = false,
                                showsPage = cur.showsPage.withInitialError(msg, offline = isOffline),
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!hasSession()) return
        if (!snapshot.showsPage.canLoadMore) return
        val nextUrl = snapshot.showsPage.nextUrl ?: return

        _state.update { cur ->
            cur.copy(showsPage = cur.showsPage.startLoadMore())
        }

        val scope = activeScope()
        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyReminders(KKLibrary.Kind.SHOWS, next = nextUrl, limit = 25)) {
                is Result.Success -> {
                    val shows = res.data.data.shows.orEmpty()
                    val next = res.data.next
                    lastLoadedScope = scope
                    _state.update { cur ->
                        cur.copy(showsPage = cur.showsPage.appendItems(shows, next) { it.id })
                    }
                    localSnapshotCache?.writeReminders(scope, _state.value.showsPage.items, next)
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    val isOffline = res.error.isOfflineOrTransportError()
                    _state.update { cur ->
                        cur.copy(showsPage = cur.showsPage.withLoadMoreError(msg, offline = isOffline))
                    }
                }
            }
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    fun removeReminder(
        showId: String,
        onLocalSync: ((Boolean) -> Unit)? = null,
    ) {
        if (!hasSession()) return
        val prevShows = _state.value.showsPage
        val scope = activeScope()

        _state.update { cur ->
            cur.copy(
                showsPage = cur.showsPage.copy(items = cur.showsPage.items.filterNot { it.id == showId }),
                actionError = null,
            )
        }
        onLocalSync?.invoke(false)

        viewModelScope.launch {
            val res = userActionHandler?.updateReminder(showId, KKLibrary.Kind.SHOWS, false)
                ?: kurozoraKit.user().updateReminderStatus(KKLibrary.Kind.SHOWS, listOf(showId), false)
            val queuedOffline = userActionHandler != null && res.isQueuedOffline()
            if (res is Result.Success || queuedOffline) {
                localSnapshotCache?.removeReminderShow(scope, showId)
                WidgetSyncBridge.onRemindersLoaded(
                    shows = _state.value.shows,
                    isAuthenticated = true,
                )
                if (res is Result.Success) {
                    EpisodeReminderScheduler.triggerImmediateSyncIfEnabledFromKoin()
                }
            } else if (res is Result.Error) {
                _state.update { cur ->
                    cur.copy(
                        showsPage = prevShows,
                        actionError = ErrorMessageProvider.getMessage(res.error),
                    )
                }
                onLocalSync?.invoke(true)
            }
        }
    }
}

@Composable
fun ReminderScreen(
    appState: KurozoraAppState,
    viewModel: ReminderViewModel = kurozoraViewModel(),
) {
    LaunchedEffect(appState.isAuthenticated) {
        viewModel.loadReminders()
    }

    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
    val hasItems = state.shows.isNotEmpty()
    var overrideViewMode by remember(appState.activeSettingsScope) { mutableStateOf<MediaCardViewMode?>(null) }
    var overrideColumns by remember(appState.activeSettingsScope) { mutableStateOf<Int?>(null) }
    val effectiveViewMode = overrideViewMode ?: appState.defaultLibraryViewMode
    val effectiveColumns = overrideColumns ?: appState.defaultLibraryGridColumns
    val isListMode = effectiveViewMode == MediaCardViewMode.List || effectiveViewMode == MediaCardViewMode.Detailed

    InfiniteGridScrollHandler(
        gridState = gridState,
        hasMore = state.hasMore,
        isLoadingMore = state.isLoadingMore,
        isInitialLoading = state.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    KurozoraPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        enabled = isSignedIn,
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val resolvedColumns = resolveMediaGridColumns(
                viewMode = effectiveViewMode,
                preferredColumns = effectiveColumns,
                maxWidthDp = maxWidth.value,
                isGame = false,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(resolvedColumns),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
        item(key = "rem_header", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.reminders_title),
                        color = colors.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSignedIn) {
                        MediaDisplayModeButton(
                            viewMode = effectiveViewMode,
                            columns = effectiveColumns,
                            isOverridden = overrideViewMode != null || overrideColumns != null,
                            onViewModeSelected = { mode ->
                                overrideViewMode = if (mode == appState.defaultLibraryViewMode) null else mode
                            },
                            onColumnsSelected = { cols ->
                                overrideColumns = if (cols == appState.defaultLibraryGridColumns) null else cols
                            },
                            onResetToDefault = {
                                overrideViewMode = null
                                overrideColumns = null
                            },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.reminders_subtitle),
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                state.actionError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(
                            "Dismiss",
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { viewModel.clearActionError() }
                        )
                    }
                }
            }
        }

        when {
            !isSignedIn -> {
                item(key = "rem_guest", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Sign in to manage Reminders",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Get notified when new anime episodes drop.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.tint)
                                .clickable { appState.navigate("/sign-in") }
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.nav_sign_in).uppercase(currentAppLocale()), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            state.isLoading && !hasItems -> {
                if (isListMode) {
                    items(4, key = { "rem_shimmer_list_$it" }) {
                        ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    val aspectRatio = if (effectiveViewMode == MediaCardViewMode.Big) 4f / 5f else 2f / 3f
                    val radius = if (effectiveViewMode == MediaCardViewMode.Big) 12.dp else 8.dp
                    items(6, key = { "rem_shimmer_$it" }) {
                        PosterShimmerCard(aspectRatio = aspectRatio, cornerRadius = radius)
                    }
                }
            }

            state.errorMessage != null && !hasItems -> {
                item(key = "rem_error", span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.loadReminders(forceRefresh = true) }
                    )
                }
            }

            !hasItems -> {
                item(key = "rem_empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "No Anime Reminders Yet",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Enable reminders on any anime detail page to stay up to date.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                itemsIndexed(state.shows, key = { idx, show -> "rem_show_${show.id}_$idx" }) { _, show ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        AnimeCard(
                            show = show,
                            libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                            onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                            onClick = { appState.navigate("/anime/${show.id}") },
                            viewMode = effectiveViewMode,
                            modifier = Modifier.fillMaxWidth()
                        )
                        RemoveReminderBadge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                            onClick = {
                                viewModel.removeReminder(show.id) { synced ->
                                    appState.syncLocalReminder(show.id, synced)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (isSignedIn) {
            item(key = "rem_pagination_footer", span = { GridItemSpan(maxLineSpan) }) {
                PaginationFooter(
                    isLoadingMore = state.isLoadingMore,
                    loadMoreError = state.loadMoreError,
                    hasMore = state.hasMore,
                    onRetry = { viewModel.loadMore() },
                    showEndReached = hasItems
                )
            }
        }

        item(key = "rem_global_footer", span = { GridItemSpan(maxLineSpan) }) {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
            }
        }
    }
}

@Composable
private fun RemoveReminderBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, colors.tint.copy(alpha = 0.8f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.NotificationsOff,
            contentDescription = stringResource(R.string.reminder_remove_cd),
            tint = colors.tint,
            modifier = Modifier.size(15.dp)
        )
    }
}
