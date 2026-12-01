package app.kurozora.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.withLibraryStatus
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

/**
 * `LibraryViewModel` wired directly to `kurozorakit-android` `KKLibrary.Kind` / `KKLibrary.Status`
 * with real cursor pagination (`PagedState`), server sorting (`SortType` + `Option`),
 * in-library search (`KKSearchScope.library`), offline-first snapshot caching via [LocalSnapshotCache],
 * and single-source-of-truth status mutations that preserve optimistic updates when queued offline
 * while rolling back cleanly on real server/auth errors.
 */
class LibraryViewModel(
    private val kurozoraKit: KurozoraKit,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    private val itemBatchFetcher: ItemBatchFetcher = ItemBatchFetcher(kurozoraKit),
    private val settingsManager: SettingsManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        LibraryState(
            selectedKind = settingsManager?.getDefaultLibraryKind() ?: KKLibrary.Kind.SHOWS,
            mediaCard = settingsManager?.getDefaultLibraryViewMode() ?: MediaCardViewMode.Compact,
            columnCount = settingsManager?.getDefaultLibraryGridColumns() ?: 3,
        )
    )
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private var fetchJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var lastLoadedScope: String? = null
    private var lastLoadedKind: KKLibrary.Kind? = null
    private var lastLoadedStatus: KKLibrary.Status? = null
    private var lastLoadedSortType: KKLibrary.SortType? = null
    private var lastLoadedSortOption: KKLibrary.Option? = null
    private var lastLoadedQuery: String? = null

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
        if (settingsManager != null) {
            viewModelScope.launch {
                settingsManager.activeScope.drop(1).collect {
                    _state.update {
                        it.copy(
                            selectedKind = settingsManager.getDefaultLibraryKind(),
                            mediaCard = settingsManager.getDefaultLibraryViewMode(),
                            columnCount = settingsManager.getDefaultLibraryGridColumns(),
                        )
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
        loadLibrary(
            kind = _state.value.selectedKind,
            status = _state.value.selectedStatus,
            sortType = _state.value.sortType,
            sortOption = _state.value.sortOption,
            isRefresh = true,
            forceRefresh = true,
        )
    }

    fun loadLibrary(
        kind: KKLibrary.Kind = _state.value.selectedKind,
        status: KKLibrary.Status = _state.value.selectedStatus,
        sortType: KKLibrary.SortType = _state.value.sortType,
        sortOption: KKLibrary.Option = _state.value.sortOption,
        isRefresh: Boolean = false,
        forceRefresh: Boolean = false,
    ) {
        val currentState = _state.value
        val currentQuery = currentState.query.trim()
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
            lastLoadedStatus == status &&
            lastLoadedSortType == sortType &&
            lastLoadedSortOption == sortOption &&
            lastLoadedQuery == currentQuery &&
            currentState.selectedKind == kind &&
            hasActiveItems
        ) {
            return
        }
        fetchJob?.cancel()
        searchDebounceJob?.cancel()
        _state.update {
            it.copy(
                selectedKind = kind,
                selectedStatus = status,
                sortType = sortType,
                sortOption = sortOption,
                actionError = null,
            )
        }
        if (!hasSession()) {
            lastLoadedScope = null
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

        if (currentQuery.isNotEmpty()) {
            executeLibrarySearch(kind = kind, query = currentQuery, nextUrl = null, isRefresh = isRefresh)
            return
        }

        val isDefaultView = sortType == KKLibrary.SortType.NONE

        fetchJob = viewModelScope.launch {
            // Stale-while-revalidate: hydrate from local snapshot immediately for default view
            var hydratedFromCache = false
            if (isDefaultView && localSnapshotCache != null) {
                when (kind) {
                    KKLibrary.Kind.SHOWS -> {
                        val cached = localSnapshotCache.readLibraryShows(scope, status)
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
                        val cached = localSnapshotCache.readLibraryLiteratures(scope, status)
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
                        val cached = localSnapshotCache.readLibraryGames(scope, status)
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

            val effectiveOption = if (sortType == KKLibrary.SortType.NONE) null else sortOption
            when (val res = kurozoraKit.user().getMyLibrary(kind, status, sortType, effectiveOption, next = null, limit = 25)) {
                is Result.Success -> {
                    val lib = res.data.data
                    val next = res.data.next
                    lastLoadedScope = scope
                    lastLoadedKind = kind
                    lastLoadedStatus = status
                    lastLoadedSortType = sortType
                    lastLoadedSortOption = sortOption
                    lastLoadedQuery = ""
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(
                                isRefreshing = false,
                                showsPage = cur.showsPage.replaceItems(lib.shows.orEmpty(), next) { it.id },
                            )
                            KKLibrary.Kind.LITERATURES -> cur.copy(
                                isRefreshing = false,
                                literaturesPage = cur.literaturesPage.replaceItems(lib.literatures.orEmpty(), next) { it.id },
                            )
                            KKLibrary.Kind.GAMES -> cur.copy(
                                isRefreshing = false,
                                gamesPage = cur.gamesPage.replaceItems(lib.games.orEmpty(), next) { it.id },
                            )
                        }
                    }
                    if (isDefaultView && localSnapshotCache != null) {
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> localSnapshotCache.writeLibraryShows(scope, status, lib.shows.orEmpty(), next)
                            KKLibrary.Kind.LITERATURES -> localSnapshotCache.writeLibraryLiteratures(scope, status, lib.literatures.orEmpty(), next)
                            KKLibrary.Kind.GAMES -> localSnapshotCache.writeLibraryGames(scope, status, lib.games.orEmpty(), next)
                        }
                    }
                }
                is Result.Error -> {
                    val isOffline = res.error.isOfflineOrTransportError()
                    val currentItemsNonEmpty = when (kind) {
                        KKLibrary.Kind.SHOWS -> _state.value.showsPage.items.isNotEmpty()
                        KKLibrary.Kind.LITERATURES -> _state.value.literaturesPage.items.isNotEmpty()
                        KKLibrary.Kind.GAMES -> _state.value.gamesPage.items.isNotEmpty()
                    }
                    if (isOffline && (hydratedFromCache || currentItemsNonEmpty)) {
                        // Keep cached items visible and browsable offline without error wall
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
                        val msg = ErrorMessageProvider.getMessage(res.error)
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

        if (snapshot.isSearchActive) {
            executeLibrarySearch(kind = kind, query = snapshot.query.trim(), nextUrl = nextUrl)
            return
        }

        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> cur.copy(showsPage = cur.showsPage.startLoadMore())
                KKLibrary.Kind.LITERATURES -> cur.copy(literaturesPage = cur.literaturesPage.startLoadMore())
                KKLibrary.Kind.GAMES -> cur.copy(gamesPage = cur.gamesPage.startLoadMore())
            }
        }

        val status = snapshot.selectedStatus
        val sortType = snapshot.sortType
        val effectiveOption = if (sortType == KKLibrary.SortType.NONE) null else snapshot.sortOption
        val scope = activeScope()

        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyLibrary(kind, status, sortType, effectiveOption, next = nextUrl, limit = 25)) {
                is Result.Success -> {
                    val lib = res.data.data
                    val next = res.data.next
                    lastLoadedScope = scope
                    lastLoadedKind = kind
                    lastLoadedStatus = status
                    lastLoadedSortType = sortType
                    lastLoadedSortOption = snapshot.sortOption
                    lastLoadedQuery = ""
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(
                                showsPage = cur.showsPage.appendItems(lib.shows.orEmpty(), next) { it.id }
                            )
                            KKLibrary.Kind.LITERATURES -> cur.copy(
                                literaturesPage = cur.literaturesPage.appendItems(lib.literatures.orEmpty(), next) { it.id }
                            )
                            KKLibrary.Kind.GAMES -> cur.copy(
                                gamesPage = cur.gamesPage.appendItems(lib.games.orEmpty(), next) { it.id }
                            )
                        }
                    }
                    if (sortType == KKLibrary.SortType.NONE && localSnapshotCache != null) {
                        val updated = _state.value
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> localSnapshotCache.writeLibraryShows(scope, status, updated.showsPage.items, next)
                            KKLibrary.Kind.LITERATURES -> localSnapshotCache.writeLibraryLiteratures(scope, status, updated.literaturesPage.items, next)
                            KKLibrary.Kind.GAMES -> localSnapshotCache.writeLibraryGames(scope, status, updated.gamesPage.items, next)
                        }
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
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

    fun selectKind(kind: KKLibrary.Kind) = loadLibrary(kind = kind, status = _state.value.selectedStatus, forceRefresh = true)

    fun selectStatus(status: KKLibrary.Status) = loadLibrary(kind = _state.value.selectedKind, status = status, forceRefresh = true)

    fun selectSort(sortType: KKLibrary.SortType, sortOption: KKLibrary.Option? = null) {
        val resolvedOption = sortOption
            ?: sortType.optionValue.firstOrNull()
            ?: KKLibrary.Option.NONE
        loadLibrary(
            kind = _state.value.selectedKind,
            status = _state.value.selectedStatus,
            sortType = sortType,
            sortOption = resolvedOption,
            forceRefresh = true,
        )
    }

    fun toggleSortDirection() {
        val currentType = _state.value.sortType
        val options = currentType.optionValue
        if (options.size < 2) return
        val nextOption = if (_state.value.sortOption == options[0]) options[1] else options[0]
        selectSort(currentType, nextOption)
    }

    fun updateQuery(newQuery: String) {
        _state.update { it.copy(query = newQuery, actionError = null) }
        searchDebounceJob?.cancel()
        if (!hasSession()) return
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            loadLibrary(kind = _state.value.selectedKind, status = _state.value.selectedStatus, forceRefresh = true)
            return
        }
        searchDebounceJob = viewModelScope.launch {
            delay(300L)
            executeLibrarySearch(kind = _state.value.selectedKind, query = trimmed, nextUrl = null)
        }
    }

    fun clearQuery() {
        searchDebounceJob?.cancel()
        _state.update { it.copy(query = "", actionError = null) }
        loadLibrary(kind = _state.value.selectedKind, status = _state.value.selectedStatus, forceRefresh = true)
    }

    private fun executeLibrarySearch(
        kind: KKLibrary.Kind,
        query: String,
        nextUrl: String?,
        isRefresh: Boolean = false,
    ) {
        val isInitial = nextUrl == null
        val clear = isInitial && !isRefresh
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _state.update { cur ->
                when (kind) {
                    KKLibrary.Kind.SHOWS -> cur.copy(
                        isRefreshing = isRefresh,
                        showsPage = if (isInitial) cur.showsPage.startInitialLoad(clearExisting = clear) else cur.showsPage.startLoadMore()
                    )
                    KKLibrary.Kind.LITERATURES -> cur.copy(
                        isRefreshing = isRefresh,
                        literaturesPage = if (isInitial) cur.literaturesPage.startInitialLoad(clearExisting = clear) else cur.literaturesPage.startLoadMore()
                    )
                    KKLibrary.Kind.GAMES -> cur.copy(
                        isRefreshing = isRefresh,
                        gamesPage = if (isInitial) cur.gamesPage.startInitialLoad(clearExisting = clear) else cur.gamesPage.startLoadMore()
                    )
                }
            }

            val searchType = when (kind) {
                KKLibrary.Kind.SHOWS -> KKSearchType.shows
                KKLibrary.Kind.LITERATURES -> KKSearchType.literatures
                KKLibrary.Kind.GAMES -> KKSearchType.games
            }

            when (val res = kurozoraKit.search().search(
                scope = KKSearchScope.library,
                types = listOf(searchType),
                query = query,
                next = nextUrl,
                limit = 25,
            )) {
                is Result.Success -> {
                    val data = res.data.data
                    lastLoadedScope = activeScope()
                    lastLoadedKind = kind
                    lastLoadedStatus = _state.value.selectedStatus
                    lastLoadedSortType = _state.value.sortType
                    lastLoadedSortOption = _state.value.sortOption
                    lastLoadedQuery = query
                    when (kind) {
                        KKLibrary.Kind.SHOWS -> {
                            val ids = data.shows?.data?.map { it.id }.orEmpty()
                            val next = data.shows?.next
                            val hydratedMap = if (ids.isNotEmpty()) itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids) else emptyMap()
                            val items = ids.mapNotNull { hydratedMap[it] }
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = false,
                                    showsPage = if (isInitial) {
                                        cur.showsPage.replaceItems(items, next) { it.id }
                                    } else {
                                        cur.showsPage.appendItems(items, next) { it.id }
                                    }
                                )
                            }
                        }
                        KKLibrary.Kind.LITERATURES -> {
                            val ids = data.literatures?.data?.map { it.id }.orEmpty()
                            val next = data.literatures?.next
                            val hydratedMap = if (ids.isNotEmpty()) itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, ids) else emptyMap()
                            val items = ids.mapNotNull { hydratedMap[it] }
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = false,
                                    literaturesPage = if (isInitial) {
                                        cur.literaturesPage.replaceItems(items, next) { it.id }
                                    } else {
                                        cur.literaturesPage.appendItems(items, next) { it.id }
                                    }
                                )
                            }
                        }
                        KKLibrary.Kind.GAMES -> {
                            val ids = data.games?.data?.map { it.id }.orEmpty()
                            val next = data.games?.next
                            val hydratedMap = if (ids.isNotEmpty()) itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids) else emptyMap()
                            val items = ids.mapNotNull { hydratedMap[it] }
                            _state.update { cur ->
                                cur.copy(
                                    isRefreshing = false,
                                    gamesPage = if (isInitial) {
                                        cur.gamesPage.replaceItems(items, next) { it.id }
                                    } else {
                                        cur.gamesPage.appendItems(items, next) { it.id }
                                    }
                                )
                            }
                        }
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    _state.update { cur ->
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(
                                isRefreshing = false,
                                showsPage = if (isInitial) cur.showsPage.withInitialError(msg) else cur.showsPage.withLoadMoreError(msg)
                            )
                            KKLibrary.Kind.LITERATURES -> cur.copy(
                                isRefreshing = false,
                                literaturesPage = if (isInitial) cur.literaturesPage.withInitialError(msg) else cur.literaturesPage.withLoadMoreError(msg)
                            )
                            KKLibrary.Kind.GAMES -> cur.copy(
                                isRefreshing = false,
                                gamesPage = if (isInitial) cur.gamesPage.withInitialError(msg) else cur.gamesPage.withLoadMoreError(msg)
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateCardViewMode(mode: MediaCardViewMode) {
        _state.update { it.copy(mediaCard = mode) }
    }

    fun updateColumnCount(count: Int) {
        _state.update { it.copy(columnCount = count) }
    }

    fun clearActionError() {
        _state.update { it.copy(actionError = null) }
    }

    /**
     * Single-source-of-truth library status update.
     * Immediately updates/removes the item immutably (handling `attributes.library == null` safely),
     * fires exactly ONE SDK request, preserves optimistic state & patches [LocalSnapshotCache] when
     * queued offline, and rolls back cleanly if the server returns a real 4xx/5xx error.
     */
    fun updateStatus(
        itemId: String,
        kind: KKLibrary.Kind,
        status: KKLibrary.Status,
        onLocalSync: ((KKLibrary.Status) -> Unit)? = null,
    ) {
        if (!hasSession()) return
        val snapshot = _state.value
        val shouldRemoveFromCurrentTab = !snapshot.isSearchActive &&
            (status != snapshot.selectedStatus || status == KKLibrary.Status.NONE)

        val prevShowsPage = snapshot.showsPage
        val prevLitsPage = snapshot.literaturesPage
        val prevGamesPage = snapshot.gamesPage
        val existingShow = prevShowsPage.items.firstOrNull { it.id == itemId }
        val existingLit = prevLitsPage.items.firstOrNull { it.id == itemId }
        val existingGame = prevGamesPage.items.firstOrNull { it.id == itemId }
        val prevStatus: KKLibrary.Status = when (kind) {
            KKLibrary.Kind.SHOWS -> existingShow?.attributes?.library?.status
            KKLibrary.Kind.LITERATURES -> existingLit?.attributes?.library?.status
            KKLibrary.Kind.GAMES -> existingGame?.attributes?.library?.status
        } ?: snapshot.selectedStatus

        val scope = activeScope()
        val fromTab = snapshot.selectedStatus

        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> {
                    val updatedItems = if (shouldRemoveFromCurrentTab) {
                        cur.showsPage.items.filterNot { it.id == itemId }
                    } else {
                        cur.showsPage.items.map { if (it.id == itemId) it.withLibraryStatus(status) else it }
                    }
                    cur.copy(showsPage = cur.showsPage.copy(items = updatedItems), actionError = null)
                }
                KKLibrary.Kind.LITERATURES -> {
                    val updatedItems = if (shouldRemoveFromCurrentTab) {
                        cur.literaturesPage.items.filterNot { it.id == itemId }
                    } else {
                        cur.literaturesPage.items.map { if (it.id == itemId) it.withLibraryStatus(status) else it }
                    }
                    cur.copy(literaturesPage = cur.literaturesPage.copy(items = updatedItems), actionError = null)
                }
                KKLibrary.Kind.GAMES -> {
                    val updatedItems = if (shouldRemoveFromCurrentTab) {
                        cur.gamesPage.items.filterNot { it.id == itemId }
                    } else {
                        cur.gamesPage.items.map { if (it.id == itemId) it.withLibraryStatus(status) else it }
                    }
                    cur.copy(gamesPage = cur.gamesPage.copy(items = updatedItems), actionError = null)
                }
            }
        }
        onLocalSync?.invoke(status)

        viewModelScope.launch {
            val res = if (userActionHandler != null) {
                userActionHandler.updateLibraryStatus(itemId, status, kind)
            } else if (status == KKLibrary.Status.NONE) {
                kurozoraKit.user().removeFromMyLibrary(kind, listOf(itemId))
            } else {
                kurozoraKit.user().addToLibrary(kind, status, listOf(itemId))
            }

            val queuedOffline = userActionHandler != null && res.isQueuedOffline()
            if (res is Result.Success || queuedOffline) {
                // Patch local snapshots in-place so switching tabs or restarting offline stays consistent
                if (localSnapshotCache != null) {
                    when (kind) {
                        KKLibrary.Kind.SHOWS -> localSnapshotCache.patchLibraryShowStatus(
                            scope = scope,
                            itemId = itemId,
                            fromStatus = fromTab,
                            toStatus = status,
                            updatedShow = existingShow?.withLibraryStatus(status),
                        )
                        KKLibrary.Kind.LITERATURES -> localSnapshotCache.patchLibraryLiteratureStatus(
                            scope = scope,
                            itemId = itemId,
                            fromStatus = fromTab,
                            toStatus = status,
                            updatedLiterature = existingLit?.withLibraryStatus(status),
                        )
                        KKLibrary.Kind.GAMES -> localSnapshotCache.patchLibraryGameStatus(
                            scope = scope,
                            itemId = itemId,
                            fromStatus = fromTab,
                            toStatus = status,
                            updatedGame = existingGame?.withLibraryStatus(status),
                        )
                    }
                }
            } else if (res is Result.Error) {
                _state.update { cur ->
                    cur.copy(
                        showsPage = if (kind == KKLibrary.Kind.SHOWS) prevShowsPage else cur.showsPage,
                        literaturesPage = if (kind == KKLibrary.Kind.LITERATURES) prevLitsPage else cur.literaturesPage,
                        gamesPage = if (kind == KKLibrary.Kind.GAMES) prevGamesPage else cur.gamesPage,
                        actionError = ErrorMessageProvider.getMessage(res.error),
                    )
                }
                onLocalSync?.invoke(prevStatus)
            }
        }
    }
}
