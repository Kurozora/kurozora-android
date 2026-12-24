package app.kurozora.ui.screens.favorite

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
import androidx.compose.material.icons.filled.Favorite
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
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.displayName
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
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
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.components.cards.LiteratureCard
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
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

data class FavoriteState(
    val selectedKind: KKLibrary.Kind = KKLibrary.Kind.SHOWS,
    val showsPage: PagedState<Show> = PagedState(),
    val literaturesPage: PagedState<Literature> = PagedState(),
    val gamesPage: PagedState<Game> = PagedState(),
    val isRefreshing: Boolean = false,
    val actionError: String? = null,
) {
    val shows: List<Show> get() = showsPage.items
    val literatures: List<Literature> get() = literaturesPage.items
    val games: List<Game> get() = gamesPage.items

    val activePage: PagedState<*>
        get() = when (selectedKind) {
            KKLibrary.Kind.SHOWS -> showsPage
            KKLibrary.Kind.LITERATURES -> literaturesPage
            KKLibrary.Kind.GAMES -> gamesPage
        }

    val isLoading: Boolean get() = activePage.isLoading
    val isLoadingMore: Boolean get() = activePage.isLoadingMore
    val hasMore: Boolean get() = activePage.hasMore
    val errorMessage: String? get() = activePage.error
    val loadMoreError: String? get() = activePage.loadMoreError
}

class FavoriteViewModel(
    private val kurozoraKit: KurozoraKit,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(FavoriteState())
    val state: StateFlow<FavoriteState> = _state.asStateFlow()

    private var fetchJob: Job? = null
    private var lastLoadedScope: String? = null
    private var lastLoadedKind: KKLibrary.Kind? = null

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
        loadFavorites(kind = _state.value.selectedKind, isRefresh = true, forceRefresh = true)
    }

    fun loadFavorites(
        kind: KKLibrary.Kind = _state.value.selectedKind,
        isRefresh: Boolean = false,
        forceRefresh: Boolean = false,
    ) {
        val currentState = _state.value
        val scope = activeScope()
        val hasActiveItems = when (kind) {
            KKLibrary.Kind.SHOWS -> currentState.showsPage.items.isNotEmpty()
            KKLibrary.Kind.LITERATURES -> currentState.literaturesPage.items.isNotEmpty()
            KKLibrary.Kind.GAMES -> currentState.gamesPage.items.isNotEmpty()
        }
        if (!forceRefresh &&
            !isRefresh &&
            hasSession() &&
            lastLoadedScope == scope &&
            lastLoadedKind == kind &&
            currentState.selectedKind == kind &&
            hasActiveItems
        ) {
            return
        }
        fetchJob?.cancel()
        _state.update { it.copy(selectedKind = kind, actionError = null) }
        if (!hasSession()) {
            lastLoadedScope = null
            lastLoadedKind = null
            _state.update {
                it.copy(
                    showsPage = PagedState(),
                    literaturesPage = PagedState(),
                    gamesPage = PagedState(),
                    isRefreshing = false,
                )
            }
            return
        }

        fetchJob = viewModelScope.launch {
            var hydratedFromCache = false
            if (localSnapshotCache != null) {
                when (kind) {
                    KKLibrary.Kind.SHOWS -> {
                        val cached = localSnapshotCache.readFavoriteShows(scope)
                        if (cached != null) {
                            hydratedFromCache = true
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = isRefresh,
                                    showsPage = cur.showsPage.replaceItems(cached.data, cached.nextUrl) { it.id },
                                )
                            }
                        }
                    }
                    KKLibrary.Kind.LITERATURES -> {
                        val cached = localSnapshotCache.readFavoriteLiteratures(scope)
                        if (cached != null) {
                            hydratedFromCache = true
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = isRefresh,
                                    literaturesPage = cur.literaturesPage.replaceItems(cached.data, cached.nextUrl) { it.id },
                                )
                            }
                        }
                    }
                    KKLibrary.Kind.GAMES -> {
                        val cached = localSnapshotCache.readFavoriteGames(scope)
                        if (cached != null) {
                            hydratedFromCache = true
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = isRefresh,
                                    gamesPage = cur.gamesPage.replaceItems(cached.data, cached.nextUrl) { it.id },
                                )
                            }
                        }
                    }
                }
            }

            if (!hydratedFromCache) {
                _state.update { cur ->
                    val clear = !isRefresh
                    when (kind) {
                        KKLibrary.Kind.SHOWS -> cur.copy(
                            isRefreshing = isRefresh,
                            showsPage = cur.showsPage.startInitialLoad(clearExisting = clear),
                        )
                        KKLibrary.Kind.LITERATURES -> cur.copy(
                            isRefreshing = isRefresh,
                            literaturesPage = cur.literaturesPage.startInitialLoad(clearExisting = clear),
                        )
                        KKLibrary.Kind.GAMES -> cur.copy(
                            isRefreshing = isRefresh,
                            gamesPage = cur.gamesPage.startInitialLoad(clearExisting = clear),
                        )
                    }
                }
            }

            when (val res = kurozoraKit.user().getMyFavorites(kind, next = null, limit = 25)) {
                is Result.Success -> {
                    val data = res.data.data
                    val next = res.data.next
                    lastLoadedScope = scope
                    lastLoadedKind = kind
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(
                                isRefreshing = false,
                                showsPage = cur.showsPage.replaceItems(data.shows.orEmpty(), next) { it.id },
                            )
                            KKLibrary.Kind.LITERATURES -> cur.copy(
                                isRefreshing = false,
                                literaturesPage = cur.literaturesPage.replaceItems(data.literatures.orEmpty(), next) { it.id },
                            )
                            KKLibrary.Kind.GAMES -> cur.copy(
                                isRefreshing = false,
                                gamesPage = cur.gamesPage.replaceItems(data.games.orEmpty(), next) { it.id },
                            )
                        }
                    }
                    if (localSnapshotCache != null) {
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> localSnapshotCache.writeFavoriteShows(scope, data.shows.orEmpty(), next)
                            KKLibrary.Kind.LITERATURES -> localSnapshotCache.writeFavoriteLiteratures(scope, data.literatures.orEmpty(), next)
                            KKLibrary.Kind.GAMES -> localSnapshotCache.writeFavoriteGames(scope, data.games.orEmpty(), next)
                        }
                    }
                }
                is Result.Error -> {
                    val isOffline = res.error.isOfflineOrTransportError()
                    val hasItems = when (kind) {
                        KKLibrary.Kind.SHOWS -> _state.value.showsPage.items.isNotEmpty()
                        KKLibrary.Kind.LITERATURES -> _state.value.literaturesPage.items.isNotEmpty()
                        KKLibrary.Kind.GAMES -> _state.value.gamesPage.items.isNotEmpty()
                    }
                    if (isOffline && (hydratedFromCache || hasItems)) {
                        _state.update { cur ->
                            when (kind) {
                                KKLibrary.Kind.SHOWS -> cur.copy(
                                    isRefreshing = false,
                                    showsPage = cur.showsPage.copy(isLoading = false, error = null, isOffline = true),
                                )
                                KKLibrary.Kind.LITERATURES -> cur.copy(
                                    isRefreshing = false,
                                    literaturesPage = cur.literaturesPage.copy(isLoading = false, error = null, isOffline = true),
                                )
                                KKLibrary.Kind.GAMES -> cur.copy(
                                    isRefreshing = false,
                                    gamesPage = cur.gamesPage.copy(isLoading = false, error = null, isOffline = true),
                                )
                            }
                        }
                    } else {
                        val msg = app.kurozora.ui.components.ErrorMessageProvider.getMessage(res.error)
                        _state.update { cur ->
                            when (kind) {
                                KKLibrary.Kind.SHOWS -> cur.copy(
                                    isRefreshing = false,
                                    showsPage = cur.showsPage.withInitialError(msg, offline = isOffline),
                                )
                                KKLibrary.Kind.LITERATURES -> cur.copy(
                                    isRefreshing = false,
                                    literaturesPage = cur.literaturesPage.withInitialError(msg, offline = isOffline),
                                )
                                KKLibrary.Kind.GAMES -> cur.copy(
                                    isRefreshing = false,
                                    gamesPage = cur.gamesPage.withInitialError(msg, offline = isOffline),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!hasSession()) return
        val kind = snapshot.selectedKind
        val page = snapshot.activePage
        if (!page.canLoadMore) return
        val nextUrl = page.nextUrl ?: return

        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> cur.copy(showsPage = cur.showsPage.startLoadMore())
                KKLibrary.Kind.LITERATURES -> cur.copy(literaturesPage = cur.literaturesPage.startLoadMore())
                KKLibrary.Kind.GAMES -> cur.copy(gamesPage = cur.gamesPage.startLoadMore())
            }
        }

        val scope = activeScope()
        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyFavorites(kind, next = nextUrl, limit = 25)) {
                is Result.Success -> {
                    val data = res.data.data
                    val next = res.data.next
                    lastLoadedScope = scope
                    lastLoadedKind = kind
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(
                                showsPage = cur.showsPage.appendItems(data.shows.orEmpty(), next) { it.id }
                            )
                            KKLibrary.Kind.LITERATURES -> cur.copy(
                                literaturesPage = cur.literaturesPage.appendItems(data.literatures.orEmpty(), next) { it.id }
                            )
                            KKLibrary.Kind.GAMES -> cur.copy(
                                gamesPage = cur.gamesPage.appendItems(data.games.orEmpty(), next) { it.id }
                            )
                        }
                    }
                    if (localSnapshotCache != null) {
                        val updated = _state.value
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> localSnapshotCache.writeFavoriteShows(scope, updated.showsPage.items, next)
                            KKLibrary.Kind.LITERATURES -> localSnapshotCache.writeFavoriteLiteratures(scope, updated.literaturesPage.items, next)
                            KKLibrary.Kind.GAMES -> localSnapshotCache.writeFavoriteGames(scope, updated.gamesPage.items, next)
                        }
                    }
                }
                is Result.Error -> {
                    val msg = app.kurozora.ui.components.ErrorMessageProvider.getMessage(res.error)
                    val isOffline = res.error.isOfflineOrTransportError()
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(showsPage = cur.showsPage.withLoadMoreError(msg, offline = isOffline))
                            KKLibrary.Kind.LITERATURES -> cur.copy(literaturesPage = cur.literaturesPage.withLoadMoreError(msg, offline = isOffline))
                            KKLibrary.Kind.GAMES -> cur.copy(gamesPage = cur.gamesPage.withLoadMoreError(msg, offline = isOffline))
                        }
                    }
                }
            }
        }
    }

    fun selectKind(kind: KKLibrary.Kind) = loadFavorites(kind, forceRefresh = true)

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    fun removeFavorite(
        itemId: String,
        kind: KKLibrary.Kind = _state.value.selectedKind,
        onLocalSync: ((Boolean) -> Unit)? = null,
    ) {
        if (!hasSession()) return
        val snapshot = _state.value
        val prevShows = snapshot.showsPage
        val prevLits = snapshot.literaturesPage
        val prevGames = snapshot.gamesPage
        val scope = activeScope()

        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> cur.copy(
                    showsPage = cur.showsPage.copy(items = cur.showsPage.items.filterNot { it.id == itemId }),
                    actionError = null,
                )
                KKLibrary.Kind.LITERATURES -> cur.copy(
                    literaturesPage = cur.literaturesPage.copy(items = cur.literaturesPage.items.filterNot { it.id == itemId }),
                    actionError = null,
                )
                KKLibrary.Kind.GAMES -> cur.copy(
                    gamesPage = cur.gamesPage.copy(items = cur.gamesPage.items.filterNot { it.id == itemId }),
                    actionError = null,
                )
            }
        }
        onLocalSync?.invoke(false)

        viewModelScope.launch {
            val res = userActionHandler?.updateFavorite(itemId, kind, false)
                ?: kurozoraKit.user().updateMyFavorites(kind, listOf(itemId), false)
            val queuedOffline = userActionHandler != null && res.isQueuedOffline()
            if (res is Result.Success || queuedOffline) {
                localSnapshotCache?.removeFavoriteItem(scope, kind, itemId)
            } else if (res is Result.Error) {
                _state.update { cur ->
                    cur.copy(
                        showsPage = if (kind == KKLibrary.Kind.SHOWS) prevShows else cur.showsPage,
                        literaturesPage = if (kind == KKLibrary.Kind.LITERATURES) prevLits else cur.literaturesPage,
                        gamesPage = if (kind == KKLibrary.Kind.GAMES) prevGames else cur.gamesPage,
                        actionError = app.kurozora.ui.components.ErrorMessageProvider.getMessage(res.error),
                    )
                }
                onLocalSync?.invoke(true)
            }
        }
    }
}

@Composable
fun FavoriteScreen(
    initialKind: KKLibrary.Kind = KKLibrary.Kind.SHOWS,
    appState: KurozoraAppState,
    viewModel: FavoriteViewModel = kurozoraViewModel(),
) {
    LaunchedEffect(initialKind, appState.isAuthenticated) {
        viewModel.loadFavorites(initialKind)
    }

    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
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

    val hasItems = when (state.selectedKind) {
        KKLibrary.Kind.SHOWS -> state.shows.isNotEmpty()
        KKLibrary.Kind.LITERATURES -> state.literatures.isNotEmpty()
        KKLibrary.Kind.GAMES -> state.games.isNotEmpty()
    }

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
                isGame = state.selectedKind == KKLibrary.Kind.GAMES,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(resolvedColumns),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
        item(key = "fav_header", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val activeKindLabel = when (state.selectedKind) {
                    KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
                    KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
                    KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${stringResource(R.string.favorites_title)} · $activeKindLabel",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(KKLibrary.Kind.SHOWS, KKLibrary.Kind.LITERATURES, KKLibrary.Kind.GAMES).forEach { kind ->
                        val active = state.selectedKind == kind
                        val kindLabel = when (kind) {
                            KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
                            KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
                            KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (active) colors.tint else colors.bgSecondary)
                                .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .clickable { viewModel.selectKind(kind) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = kindLabel,
                                color = if (active) colors.btnTintedText else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                state.actionError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                item(key = "fav_guest", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Sign in to view your Favorites",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Keep your favorite Anime, Manga, and Games synced across all devices.",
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
                    items(4, key = { "fav_shimmer_list_$it" }) {
                        ListMediaShimmerCard(modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    val aspectRatio = when {
                        state.selectedKind == KKLibrary.Kind.GAMES -> 1f
                        effectiveViewMode == MediaCardViewMode.Big -> 4f / 5f
                        else -> 2f / 3f
                    }
                    val radius = when {
                        state.selectedKind == KKLibrary.Kind.GAMES -> 16.dp
                        effectiveViewMode == MediaCardViewMode.Big -> 12.dp
                        else -> 8.dp
                    }
                    items(6, key = { "fav_shimmer_$it" }) {
                        PosterShimmerCard(aspectRatio = aspectRatio, cornerRadius = radius)
                    }
                }
            }

            state.errorMessage != null && !hasItems -> {
                item(key = "fav_error", span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.loadFavorites(forceRefresh = true) }
                    )
                }
            }

            !hasItems -> {
                item(key = "fav_empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "No Favorite ${state.selectedKind.displayName} Yet",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Tap the heart icon on any ${state.selectedKind.displayName.lowercase()} detail page to add it here.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                when (state.selectedKind) {
                    KKLibrary.Kind.SHOWS -> {
                        itemsIndexed(state.shows, key = { idx, show -> "fav_show_${show.id}_$idx" }) { _, show ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                AnimeCard(
                                    show = show,
                                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                                    onClick = { appState.navigate("/anime/${show.id}") },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                RemoveFavoriteBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    onClick = {
                                        viewModel.removeFavorite(show.id, KKLibrary.Kind.SHOWS) { synced ->
                                            appState.syncLocalFavorite(show.id, synced)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    KKLibrary.Kind.LITERATURES -> {
                        itemsIndexed(state.literatures, key = { idx, lit -> "fav_lit_${lit.id}_$idx" }) { _, lit ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                LiteratureCard(
                                    literature = lit,
                                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, lit.attributes.library?.status),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.LITERATURES, lit.id, it) },
                                    onClick = { appState.navigate("/manga/${lit.id}") },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                RemoveFavoriteBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    onClick = {
                                        viewModel.removeFavorite(lit.id, KKLibrary.Kind.LITERATURES) { synced ->
                                            appState.syncLocalFavorite(lit.id, synced)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    KKLibrary.Kind.GAMES -> {
                        itemsIndexed(state.games, key = { idx, game -> "fav_game_${game.id}_$idx" }) { _, game ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                GameCard(
                                    game = game,
                                    libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                                    onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                                    onClick = { appState.navigate("/games/${game.id}") },
                                    viewMode = effectiveViewMode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                RemoveFavoriteBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    onClick = {
                                        viewModel.removeFavorite(game.id, KKLibrary.Kind.GAMES) { synced ->
                                            appState.syncLocalFavorite(game.id, synced)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isSignedIn) {
            item(key = "fav_pagination_footer", span = { GridItemSpan(maxLineSpan) }) {
                PaginationFooter(
                    isLoadingMore = state.isLoadingMore,
                    loadMoreError = state.loadMoreError,
                    hasMore = state.hasMore,
                    onRetry = { viewModel.loadMore() },
                    showEndReached = hasItems
                )
            }
        }

        item(key = "fav_global_footer", span = { GridItemSpan(maxLineSpan) }) {
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) }
            )
        }
            }
        }
    }
}

@Composable
private fun RemoveFavoriteBadge(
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
            imageVector = Icons.Default.Favorite,
            contentDescription = stringResource(R.string.favorite_remove_cd),
            tint = colors.tint,
            modifier = Modifier.size(15.dp)
        )
    }
}
