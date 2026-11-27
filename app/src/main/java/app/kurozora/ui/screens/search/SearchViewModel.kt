package app.kurozora.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.items.LazyItemLoader
import app.kurozora.core.settings.KeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.screens.search.filters.SearchFilterSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.search.Search
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

/**
 * Overhauled Phase 3 `SearchViewModel`:
 * - Cancellable 350ms search debounce + cancellable 200ms live suggestions debounce.
 * - Supports all 9 [KKSearchType] categories + `All` overview + `Kurozora` / `My Library` scope selector.
 * - Independent per-type cursor pagination ([PagedState]) guarded against concurrent `loadMore()`.
 * - Zero-N+1 chunked batch hydration via 9 typed [LazyItemLoader]s backed by [ItemBatchFetcher].
 * - Synchronous real [kurozorakit.data.enums.KKSearchFilter] draft/apply/reset state (no async stale-filter race).
 * - Guest-safe `My Library` scope guard (shows sign-in prompt instead of triggering 401).
 */
class SearchViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val keyValueStore: KeyValueStore? = null,
    private val debounceMillis: Long = 350L,
    private val suggestionsDebounceMillis: Long = 200L,
    private val settingsManager: SettingsManager? = null,
) : ViewModel() {

    companion object {
        const val RECENT_SEARCHES_KEY = "app.kurozora.search.recent_queries"
        private const val MAX_RECENT_SEARCHES = 10
        private const val OVERVIEW_LIMIT = 10
        private const val PAGE_LIMIT = 25
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(
        SearchState(recentSearches = loadRecentSearches())
    )
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var suggestionsJob: Job? = null
    private val loadMoreJobs = mutableMapOf<KKSearchType, Job>()

    private var lastConfiguredSignature: Pair<String, String>? = null
    private val catalogBrowseTypes = mutableSetOf<KKSearchType>()

    // 9 independent typed batch loaders (chunkSize = 25, non-cancelling in-flight batches)
    private val showLoader = LazyItemLoader<Show>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Show, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val literatureLoader = LazyItemLoader<Literature>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Literature, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val gameLoader = LazyItemLoader<Game>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Game, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val episodeLoader = LazyItemLoader<Episode>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Episode, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val songLoader = LazyItemLoader<Song>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Song, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val characterLoader = LazyItemLoader<Character>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Character, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val personLoader = LazyItemLoader<Person>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Person, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val studioLoader = LazyItemLoader<Studio>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.Studio, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )
    private val userLoader = LazyItemLoader<User>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped(ItemType.User, ids) },
        itemId = { it.id },
        debounceMillis = 40L,
    )

    init {
        observeLoaders()
        if (settingsManager != null) {
            viewModelScope.launch {
                settingsManager.activeScope.drop(1).collect { newActiveScope ->
                    val defaultScope = if (newActiveScope == SettingsManager.GUEST_SCOPE) {
                        KKSearchScope.kurozora
                    } else {
                        settingsManager.getDefaultSearchScope()
                    }
                    _state.update { current ->
                        if (!current.isGlobalSearchMode) {
                            current
                        } else {
                            val newTabs = if (defaultScope == KKSearchScope.library) {
                                SearchTab.libraryTabs
                            } else {
                                SearchTab.globalTabs
                            }
                            val clampedIndex = current.selectedTabIndex.coerceIn(0, (newTabs.size - 1).coerceAtLeast(0))
                            current.copy(
                                scope = defaultScope,
                                availableTabs = newTabs,
                                selectedTabIndex = clampedIndex,
                                requiresAuthForLibraryScope = false,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun observeLoaders() {
        viewModelScope.launch {
            showLoader.items.collect { map ->
                _state.update { s -> s.copy(showsById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            literatureLoader.items.collect { map ->
                _state.update { s -> s.copy(literaturesById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            gameLoader.items.collect { map ->
                _state.update { s -> s.copy(gamesById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            episodeLoader.items.collect { map ->
                _state.update { s -> s.copy(episodesById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            songLoader.items.collect { map ->
                _state.update { s -> s.copy(songsById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            characterLoader.items.collect { map ->
                _state.update { s -> s.copy(charactersById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            personLoader.items.collect { map ->
                _state.update { s -> s.copy(peopleById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            studioLoader.items.collect { map ->
                _state.update { s -> s.copy(studiosById = map).recomputeOrderedLists() }
            }
        }
        viewModelScope.launch {
            userLoader.items.collect { map ->
                _state.update { s -> s.copy(usersById = map).recomputeOrderedLists() }
            }
        }
    }

    fun setAuthenticated(authenticated: Boolean) {
        val prev = _state.value
        if (prev.isAuthenticated == authenticated) return
        val needsAuth = prev.scope == KKSearchScope.library && !authenticated
        _state.update {
            it.copy(
                isAuthenticated = authenticated,
                requiresAuthForLibraryScope = needsAuth,
            )
        }
        if (authenticated && prev.requiresAuthForLibraryScope) {
            scheduleSearch(immediate = true)
        } else if (needsAuth) {
            cancelPendingWork()
            _state.update { it.copy(isLoading = false, suggestions = emptyList(), showSuggestions = false) }
        }
    }

    /**
     * Configures either Global Search (`catalogType = "search"`) or a dedicated Catalog Browse index
     * (`/anime`, `/manga`, `/games`, `/songs`, `/characters`, `/people`, `/studios`, `/genres`, `/themes`).
     * Idempotent when re-entered via Back navigation with the exact same `(catalogType, initialQuery)`.
     */
    fun configureCatalog(
        catalogType: String,
        title: String,
        subtitle: String?,
        initialQuery: String = "",
        isAuthenticated: Boolean = _state.value.isAuthenticated,
    ) {
        val cleanInitial = initialQuery.trim()
        val signature = catalogType to cleanInitial
        if (lastConfiguredSignature == signature && _state.value.catalogType == catalogType) {
            setAuthenticated(isAuthenticated)
            return
        }
        lastConfiguredSignature = signature

        val isGlobal = catalogType == "search"
        val preferredScope = if (isGlobal && isAuthenticated) {
            settingsManager?.getDefaultSearchScope() ?: KKSearchScope.kurozora
        } else {
            KKSearchScope.kurozora
        }
        val catalogTab = SearchTab.forCatalogType(catalogType)
        val tabs = when {
            isGlobal && preferredScope == KKSearchScope.library -> SearchTab.libraryTabs
            isGlobal -> SearchTab.globalTabs
            catalogTab != null -> listOf(catalogTab)
            else -> emptyList()
        }

        cancelPendingWork()
        if (cleanInitial.isNotBlank()) {
            persistRecentSearch(cleanInitial)
        }

        _state.update { current ->
            current.copy(
                catalogType = catalogType,
                title = title,
                subtitle = subtitle,
                query = cleanInitial,
                scope = preferredScope,
                availableTabs = tabs,
                selectedTabIndex = 0,
                isAuthenticated = isAuthenticated,
                requiresAuthForLibraryScope = false,
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                showSuggestions = false,
                isFilterSheetOpen = false,
                isSortPanelOpen = false,
                pages = emptyMap(),
                errorMessage = null,
                hasExecutedSearch = false,
            ).recomputeOrderedLists()
        }

        if (!isGlobal || cleanInitial.isNotBlank()) {
            scheduleSearch(immediate = true)
        }
    }

    /**
     * Updates query with 350ms cancellable search debounce + 200ms cancellable live suggestions debounce.
     */
    fun onQueryChanged(newQuery: String) {
        val current = _state.value
        val trimmed = newQuery.trim()
        val canSuggest = trimmed.isNotEmpty() && !current.isStaticTaxonomyCatalog && !current.requiresAuthForLibraryScope

        _state.update {
            it.copy(
                query = newQuery,
                showSuggestions = canSuggest,
                suggestions = if (canSuggest) it.suggestions else emptyList(),
                isLoadingSuggestions = canSuggest,
                errorMessage = null,
            )
        }

        scheduleSuggestions(trimmed)
        scheduleSearch(immediate = false)
    }

    /** Alias kept for ergonomics / backward compatibility. */
    fun search(query: String) = onQueryChanged(query)

    fun submitSearch(explicitQuery: String? = null) {
        val targetQuery = (explicitQuery ?: _state.value.query).trim()
        suggestionsJob?.cancel()
        if (targetQuery.isNotBlank()) {
            persistRecentSearch(targetQuery)
        }
        _state.update {
            it.copy(
                query = targetQuery,
                showSuggestions = false,
                isLoadingSuggestions = false,
                errorMessage = null,
            )
        }
        scheduleSearch(immediate = true)
    }

    fun selectSuggestion(suggestion: String) {
        submitSearch(suggestion)
    }

    fun dismissSuggestions() {
        suggestionsJob?.cancel()
        _state.update { it.copy(showSuggestions = false, isLoadingSuggestions = false) }
    }

    fun clearQuery() {
        cancelPendingWork()
        _state.update { current ->
            val hasFilter = current.activeFilterCount > 0
            val shouldClearResults = current.isGlobalSearchMode && !hasFilter
            current.copy(
                query = "",
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                showSuggestions = false,
                errorMessage = null,
                pages = if (shouldClearResults) emptyMap() else current.pages,
                hasExecutedSearch = if (shouldClearResults) false else current.hasExecutedSearch,
                isLoading = false,
            ).recomputeOrderedLists()
        }
        val after = _state.value
        if (!after.isGlobalSearchMode || after.activeFilterCount > 0) {
            scheduleSearch(immediate = true)
        }
    }

    fun removeRecentSearch(query: String) {
        val updated = _state.value.recentSearches.filterNot { it.equals(query, ignoreCase = true) }
        saveRecentSearches(updated)
        _state.update { it.copy(recentSearches = updated) }
    }

    fun clearRecentSearches() {
        saveRecentSearches(emptyList())
        _state.update { it.copy(recentSearches = emptyList()) }
    }

    fun selectScope(newScope: KKSearchScope) {
        val current = _state.value
        if (current.scope == newScope) return

        val previousTab = current.selectedTab
        val newTabs = if (current.isGlobalSearchMode) {
            if (newScope == KKSearchScope.library) SearchTab.libraryTabs else SearchTab.globalTabs
        } else {
            current.availableTabs
        }
        val preservedIndex = newTabs.indexOf(previousTab)
        val clampedIndex = if (preservedIndex >= 0) {
            preservedIndex
        } else {
            current.selectedTabIndex.coerceIn(0, (newTabs.size - 1).coerceAtLeast(0))
        }

        val needsAuth = newScope == KKSearchScope.library && !current.isAuthenticated
        cancelPendingWork()

        _state.update {
            it.copy(
                scope = newScope,
                availableTabs = newTabs,
                selectedTabIndex = clampedIndex,
                requiresAuthForLibraryScope = needsAuth,
                pages = emptyMap(),
                suggestions = emptyList(),
                showSuggestions = false,
                isLoading = false,
                errorMessage = null,
            ).recomputeOrderedLists()
        }

        if (!needsAuth) {
            val s = _state.value
            if (!s.isGlobalSearchMode || s.query.isNotBlank() || s.activeFilterCount > 0) {
                scheduleSearch(immediate = true)
            }
        }
    }

    fun selectTab(index: Int) {
        val current = _state.value
        if (current.availableTabs.isEmpty()) return
        val clamped = index.coerceIn(0, current.availableTabs.lastIndex)
        if (clamped == current.safeTabIndex) return

        cancelPendingWork()
        _state.update {
            it.copy(
                selectedTabIndex = clamped,
                showSuggestions = false,
                errorMessage = null,
            )
        }

        val updated = _state.value
        if (!updated.requiresAuthForLibraryScope &&
            (!updated.isGlobalSearchMode || updated.query.isNotBlank() || updated.activeFilterCount > 0)
        ) {
            scheduleSearch(immediate = true)
        }
    }

    fun selectTab(tab: SearchTab) {
        val idx = _state.value.availableTabs.indexOf(tab)
        if (idx >= 0) selectTab(idx)
    }

    fun selectEntityTypeFromFilterSheet(type: KKSearchType) {
        val tab = SearchTab.forSearchType(type)
        val idx = _state.value.availableTabs.indexOf(tab)
        if (idx >= 0) {
            _state.update {
                it.copy(
                    selectedTabIndex = idx,
                    draftFilters = it.appliedFilters,
                )
            }
        }
    }

    // --- Synchronous Real Filter Sheet Actions ---

    fun openFilterSheet() {
        _state.update {
            it.copy(
                draftFilters = it.appliedFilters,
                isFilterSheetOpen = true,
                isSortPanelOpen = false,
                showSuggestions = false,
            )
        }
    }

    fun dismissFilterSheet() {
        _state.update {
            it.copy(
                draftFilters = it.appliedFilters,
                isFilterSheetOpen = false,
            )
        }
    }

    private var allowNsfwFilter: Boolean = false

    fun setAllowNsfwFilter(allowed: Boolean) {
        allowNsfwFilter = allowed
        if (!allowed) {
            val before = _state.value
            val sanitizedDraft = before.draftFilters.sanitizedForNsfwAccess(false)
            val sanitizedApplied = before.appliedFilters.sanitizedForNsfwAccess(false)
            if (sanitizedDraft != before.draftFilters || sanitizedApplied != before.appliedFilters) {
                _state.update {
                    it.copy(
                        draftFilters = sanitizedDraft,
                        appliedFilters = sanitizedApplied,
                    )
                }
                if (sanitizedApplied != before.appliedFilters && !before.requiresAuthForLibraryScope) {
                    scheduleSearch(immediate = true)
                }
            }
        }
    }

    /**
     * Synchronously mutates the active draft filter state (NEVER asynchronously via coroutine launch!).
     */
    fun updateDraftFilters(transform: (SearchFilterSet) -> SearchFilterSet) {
        _state.update { current ->
            current.copy(draftFilters = transform(current.draftFilters).sanitizedForNsfwAccess(allowNsfwFilter))
        }
    }

    fun applyFilters() {
        val current = _state.value
        val nextApplied = current.draftFilters.sanitizedForNsfwAccess(allowNsfwFilter)
        cancelPendingWork()
        _state.update {
            it.copy(
                draftFilters = nextApplied,
                appliedFilters = nextApplied,
                isFilterSheetOpen = false,
                errorMessage = null,
            )
        }
        val after = _state.value
        if (!after.requiresAuthForLibraryScope &&
            (!after.isGlobalSearchMode || after.query.isNotBlank() || after.activeFilterCount > 0)
        ) {
            scheduleSearch(immediate = true)
        }
    }

    fun resetFiltersForActiveTab() {
        val activeType = _state.value.activeSearchType
        cancelPendingWork()
        _state.update { current ->
            val resetSet = current.appliedFilters.resetFor(activeType)
            current.copy(
                draftFilters = resetSet,
                appliedFilters = resetSet,
                isFilterSheetOpen = false,
                errorMessage = null,
            )
        }
        val after = _state.value
        if (!after.requiresAuthForLibraryScope) {
            if (!after.isGlobalSearchMode || after.query.isNotBlank()) {
                scheduleSearch(immediate = true)
            } else {
                _state.update {
                    it.copy(pages = emptyMap(), hasExecutedSearch = false, isLoading = false).recomputeOrderedLists()
                }
            }
        }
    }

    fun clearAllFilters() {
        cancelPendingWork()
        _state.update {
            it.copy(
                draftFilters = SearchFilterSet(),
                appliedFilters = SearchFilterSet(),
                isFilterSheetOpen = false,
                errorMessage = null,
            )
        }
        val after = _state.value
        if (!after.requiresAuthForLibraryScope && (!after.isGlobalSearchMode || after.query.isNotBlank())) {
            scheduleSearch(immediate = true)
        }
    }

    // --- Sort ---

    fun toggleSortPanel() {
        _state.update {
            it.copy(
                isSortPanelOpen = !it.isSortPanelOpen,
                showSuggestions = false,
            )
        }
    }

    fun applySort(option: SearchSortOption) {
        _state.update { current ->
            current.copy(
                selectedSort = option,
                isSortPanelOpen = false,
            ).recomputeOrderedLists()
        }
    }

    fun retry() {
        scheduleSearch(immediate = true)
    }

    fun requestHydration(type: KKSearchType, id: String) {
        loaderFor(type).request(id)
    }

    // --- Guarded Independent Per-Type Infinite Scroll Pagination ---

    fun loadMore(type: KKSearchType) {
        val current = _state.value
        if (current.requiresAuthForLibraryScope) return
        val page = current.pageFor(type)
        if (page.isLoading || page.isLoadingMore || page.nextUrl.isNullOrBlank()) return

        val nextCursor = page.nextUrl
        val scope = current.scope
        val query = current.query.trim()
        val useCatalogEndpoint = type in catalogBrowseTypes &&
            query.isBlank() &&
            scope == KKSearchScope.kurozora &&
            current.appliedFilters.toSdkFilter(type, forLibrary = false) == null

        // Mark loadingMore synchronously before launching so rapid scroll events never double-fire
        _state.update { s ->
            s.copy(pages = s.pages + (type to s.pageFor(type).startLoadMore()))
        }

        loadMoreJobs[type]?.cancel()
        loadMoreJobs[type] = viewModelScope.launch {
            try {
                if (useCatalogEndpoint) {
                    val result = fetchCatalogPage(type = type, next = nextCursor, limit = PAGE_LIMIT)
                    when (result) {
                        is CatalogPageResult.Success -> {
                            _state.update { s ->
                                val updatedPage = s.pageFor(type).appendIds(result.ids, result.next)
                                s.copy(pages = s.pages + (type to updatedPage)).recomputeOrderedLists()
                            }
                            loaderFor(type).requestMany(result.ids, immediate = true)
                        }
                        is CatalogPageResult.Error -> {
                            _state.update { s ->
                                val updatedPage = s.pageFor(type).withLoadMoreError(result.message)
                                s.copy(pages = s.pages + (type to updatedPage))
                            }
                        }
                    }
                } else {
                    when (
                        val res = kurozoraKit.search().search(
                            scope = scope,
                            types = listOf(type),
                            query = query,
                            next = nextCursor,
                            limit = PAGE_LIMIT,
                            filter = null,
                        )
                    ) {
                        is Result.Success -> {
                            val (newIds, newNext) = extractIdsAndNext(res.data.data, type)
                            _state.update { s ->
                                val updatedPage = s.pageFor(type).appendIds(newIds, newNext)
                                s.copy(pages = s.pages + (type to updatedPage)).recomputeOrderedLists()
                            }
                            loaderFor(type).requestMany(newIds, immediate = true)
                        }
                        is Result.Error -> {
                            val msg = ErrorMessageProvider.getMessage(res.error)
                            _state.update { s ->
                                val updatedPage = s.pageFor(type).withLoadMoreError(msg)
                                s.copy(pages = s.pages + (type to updatedPage))
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                loadMoreJobs.remove(type)
            }
        }
    }

    // --- Internal Execution ---

    private fun scheduleSuggestions(trimmedQuery: String) {
        suggestionsJob?.cancel()
        val current = _state.value
        if (trimmedQuery.isEmpty() || current.isStaticTaxonomyCatalog || current.requiresAuthForLibraryScope) {
            _state.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false, showSuggestions = false) }
            return
        }

        val scope = current.scope
        val primaryType = when (val active = current.activeSearchType) {
            KKSearchType.shows,
            KKSearchType.literatures,
            KKSearchType.games,
            KKSearchType.characters,
            KKSearchType.people,
            KKSearchType.studios,
            KKSearchType.songs -> active
            // Kurozora's /v1/search/suggestions rejects multi-type arrays or unsupported types
            else -> KKSearchType.shows
        }

        suggestionsJob = viewModelScope.launch {
            if (suggestionsDebounceMillis > 0L) {
                delay(suggestionsDebounceMillis)
            }
            val primaryItems = when (val res = kurozoraKit.search().getSearchSuggestions(scope, listOf(primaryType), trimmedQuery)) {
                is Result.Success -> res.data.data.filter { it.isNotBlank() }.distinct().take(10)
                is Result.Error -> emptyList()
            }
            val items = if (primaryItems.isNotEmpty() || primaryType == KKSearchType.shows) {
                primaryItems
            } else {
                when (val fallback = kurozoraKit.search().getSearchSuggestions(scope, listOf(KKSearchType.shows), trimmedQuery)) {
                    is Result.Success -> fallback.data.data.filter { it.isNotBlank() }.distinct().take(10)
                    is Result.Error -> emptyList()
                }
            }
            _state.update { s ->
                if (s.query.trim() == trimmedQuery) {
                    s.copy(
                        suggestions = items,
                        isLoadingSuggestions = false,
                        showSuggestions = s.showSuggestions && items.isNotEmpty(),
                    )
                } else {
                    s
                }
            }
        }
    }

    private fun scheduleSearch(immediate: Boolean) {
        searchJob?.cancel()
        cancelLoadMoreJobs()

        val snapshot = _state.value
        if (snapshot.requiresAuthForLibraryScope) {
            _state.update { it.copy(isLoading = false, errorMessage = null) }
            return
        }

        searchJob = viewModelScope.launch {
            if (!immediate && debounceMillis > 0L) {
                delay(debounceMillis)
            }
            executeSearch()
        }
    }

    private suspend fun executeSearch() {
        val current = _state.value
        if (current.requiresAuthForLibraryScope) return

        val q = current.query.trim()

        // 1. Static Taxonomy Catalogs (/genres, /themes)
        if (current.isStaticTaxonomyCatalog) {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            if (current.catalogType == "genres") {
                when (val res = kurozoraKit.genre().getGenres()) {
                    is Result.Success -> {
                        val filtered = res.data.data.filter { g ->
                            q.isBlank() || g.attributes.name.contains(q, ignoreCase = true)
                        }
                        _state.update {
                            it.copy(genres = filtered, isLoading = false, hasExecutedSearch = true, errorMessage = null)
                        }
                    }
                    is Result.Error -> {
                        _state.update {
                            it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(res.error))
                        }
                    }
                }
            } else {
                when (val res = kurozoraKit.theme().getThemes()) {
                    is Result.Success -> {
                        val filtered = res.data.data.filter { t ->
                            q.isBlank() || t.attributes.name.contains(q, ignoreCase = true)
                        }
                        _state.update {
                            it.copy(themes = filtered, isLoading = false, hasExecutedSearch = true, errorMessage = null)
                        }
                    }
                    is Result.Error -> {
                        _state.update {
                            it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(res.error))
                        }
                    }
                }
            }
            return
        }

        val activeType = current.activeSearchType
        val forLibrary = current.scope == KKSearchScope.library
        val activeFilter = current.appliedFilters
            .sanitizedForNsfwAccess(allowNsfwFilter)
            .toSdkFilter(activeType, forLibrary)

        // 2. Empty Global Search (no query and no active filter) -> show discovery / recent searches
        if (current.isGlobalSearchMode && q.isBlank() && activeFilter == null) {
            _state.update {
                it.copy(
                    pages = emptyMap(),
                    isLoading = false,
                    errorMessage = null,
                    hasExecutedSearch = false,
                ).recomputeOrderedLists()
            }
            return
        }

        // 3. Catalog Browse without query & without filter -> paginated index endpoint
        if (!current.isGlobalSearchMode && activeType != null && q.isBlank() && activeFilter == null && !forLibrary) {
            catalogBrowseTypes.add(activeType)
            _state.update { s ->
                s.copy(
                    isLoading = true,
                    errorMessage = null,
                    pages = s.pages + (activeType to s.pageFor(activeType).startInitialLoad(clearExisting = true)),
                )
            }
            when (val res = fetchCatalogPage(type = activeType, next = null, limit = PAGE_LIMIT)) {
                is CatalogPageResult.Success -> {
                    _state.update { s ->
                        val updatedPage = s.pageFor(activeType).replaceIds(res.ids, res.next)
                        s.copy(
                            pages = s.pages + (activeType to updatedPage),
                            isLoading = false,
                            hasExecutedSearch = true,
                            errorMessage = null,
                        ).recomputeOrderedLists()
                    }
                    loaderFor(activeType).requestMany(res.ids, immediate = true)
                }
                is CatalogPageResult.Error -> {
                    _state.update { s ->
                        val updatedPage = s.pageFor(activeType).withInitialError(res.message)
                        s.copy(
                            pages = s.pages + (activeType to updatedPage),
                            isLoading = false,
                            hasExecutedSearch = true,
                            errorMessage = res.message,
                        )
                    }
                }
            }
            return
        }

        // 4. Live Search API call (either single active KKSearchType or ALL overview)
        val typesToQuery = activeType?.let { listOf(it) }
            ?: if (forLibrary) SearchTab.libraryEntityTypes else SearchTab.allEntityTypes
        val requestLimit = if (activeType != null) PAGE_LIMIT else OVERVIEW_LIMIT
        typesToQuery.forEach { catalogBrowseTypes.remove(it) }

        _state.update { s ->
            val updatedPages = s.pages.toMutableMap()
            typesToQuery.forEach { t ->
                updatedPages[t] = (updatedPages[t] ?: PagedState()).startInitialLoad(clearExisting = true)
            }
            s.copy(
                isLoading = true,
                errorMessage = null,
                pages = updatedPages,
            )
        }

        when (
            val res = kurozoraKit.search().search(
                scope = current.scope,
                types = typesToQuery,
                query = q,
                next = null,
                limit = requestLimit,
                filter = if (activeType != null) activeFilter else null,
            )
        ) {
            is Result.Success -> {
                val payload = res.data.data
                val idsByType = LinkedHashMap<KKSearchType, Pair<List<String>, String?>>(typesToQuery.size)
                typesToQuery.forEach { t ->
                    idsByType[t] = extractIdsAndNext(payload, t)
                }

                _state.update { s ->
                    val updatedPages = s.pages.toMutableMap()
                    idsByType.forEach { (t, pair) ->
                        updatedPages[t] = s.pageFor(t).replaceIds(pair.first, pair.second)
                    }
                    s.copy(
                        pages = updatedPages,
                        isLoading = false,
                        hasExecutedSearch = true,
                        errorMessage = null,
                    ).recomputeOrderedLists()
                }

                // Eagerly batch-hydrate all returned page IDs (chunked at 25, zero N+1!)
                idsByType.forEach { (t, pair) ->
                    if (pair.first.isNotEmpty()) {
                        loaderFor(t).requestMany(pair.first, immediate = true)
                    }
                }
            }
            is Result.Error -> {
                val msg = ErrorMessageProvider.getMessage(res.error)
                _state.update { s ->
                    val updatedPages = s.pages.toMutableMap()
                    typesToQuery.forEach { t ->
                        updatedPages[t] = s.pageFor(t).withInitialError(msg)
                    }
                    s.copy(
                        pages = updatedPages,
                        isLoading = false,
                        hasExecutedSearch = true,
                        errorMessage = msg,
                    )
                }
            }
        }
    }

    private fun cancelPendingWork() {
        searchJob?.cancel()
        searchJob = null
        suggestionsJob?.cancel()
        suggestionsJob = null
        cancelLoadMoreJobs()
    }

    private fun cancelLoadMoreJobs() {
        loadMoreJobs.values.forEach { it.cancel() }
        loadMoreJobs.clear()
    }

    private fun loaderFor(type: KKSearchType): LazyItemLoader<*> = when (type) {
        KKSearchType.shows -> showLoader
        KKSearchType.literatures -> literatureLoader
        KKSearchType.games -> gameLoader
        KKSearchType.episodes -> episodeLoader
        KKSearchType.songs -> songLoader
        KKSearchType.characters -> characterLoader
        KKSearchType.people -> personLoader
        KKSearchType.studios -> studioLoader
        KKSearchType.users -> userLoader
    }

    private fun extractIdsAndNext(search: Search, type: KKSearchType): Pair<List<String>, String?> = when (type) {
        KKSearchType.shows -> search.shows?.data?.map { it.id }.orEmpty() to search.shows?.next
        KKSearchType.literatures -> search.literatures?.data?.map { it.id }.orEmpty() to search.literatures?.next
        KKSearchType.games -> search.games?.data?.map { it.id }.orEmpty() to search.games?.next
        KKSearchType.episodes -> search.episodes?.data?.map { it.id }.orEmpty() to search.episodes?.next
        KKSearchType.songs -> search.songs?.data?.map { it.id }.orEmpty() to search.songs?.next
        KKSearchType.characters -> search.characters?.data?.map { it.id }.orEmpty() to search.characters?.next
        KKSearchType.people -> search.people?.data?.map { it.id }.orEmpty() to search.people?.next
        KKSearchType.studios -> search.studios?.data?.map { it.id }.orEmpty() to search.studios?.next
        KKSearchType.users -> search.users?.data?.map { it.id }.orEmpty() to search.users?.next
    }

    private sealed interface CatalogPageResult {
        data class Success(val ids: List<String>, val next: String?) : CatalogPageResult
        data class Error(val message: String) : CatalogPageResult
    }

    private suspend fun fetchCatalogPage(
        type: KKSearchType,
        next: String?,
        limit: Int,
    ): CatalogPageResult = when (type) {
        KKSearchType.shows -> when (val r = kurozoraKit.show().getShows(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.literatures -> when (val r = kurozoraKit.literature().getLiteratures(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.games -> when (val r = kurozoraKit.game().getGames(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.songs -> when (val r = kurozoraKit.song().getSongs(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.characters -> when (val r = kurozoraKit.character().getCharacters(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.people -> when (val r = kurozoraKit.people().getPeople(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.studios -> when (val r = kurozoraKit.studio().getStudios(next = next, limit = limit)) {
            is Result.Success -> CatalogPageResult.Success(r.data.data.map { it.id }, r.data.next)
            is Result.Error -> CatalogPageResult.Error(ErrorMessageProvider.getMessage(r.error))
        }
        KKSearchType.episodes, KKSearchType.users -> CatalogPageResult.Success(emptyList(), null)
    }

    private fun SearchState.recomputeOrderedLists(): SearchState {
        val sort = selectedSort
        val orderedShows = pageFor(KKSearchType.shows).ids.mapNotNull { showsById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.title.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.title.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedLiteratures = pageFor(KKSearchType.literatures).ids.mapNotNull { literaturesById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.title.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.title.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedGames = pageFor(KKSearchType.games).ids.mapNotNull { gamesById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.title.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.title.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedEpisodes = pageFor(KKSearchType.episodes).ids.mapNotNull { episodesById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.title.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.title.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedSongs = pageFor(KKSearchType.songs).ids.mapNotNull { songsById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.title.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.title.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedCharacters = pageFor(KKSearchType.characters).ids.mapNotNull { charactersById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.name.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.name.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedPeople = pageFor(KKSearchType.people).ids.mapNotNull { peopleById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.fullName.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.fullName.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedStudios = pageFor(KKSearchType.studios).ids.mapNotNull { studiosById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.name.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.name.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.stats?.ratingAverage ?: -1.0 }
            }
        }
        val orderedUsers = pageFor(KKSearchType.users).ids.mapNotNull { usersById[it] }.let { list ->
            when (sort) {
                SearchSortOption.RELEVANCE -> list
                SearchSortOption.TITLE_ASC -> list.sortedBy { it.attributes.username.lowercase() }
                SearchSortOption.TITLE_DESC -> list.sortedByDescending { it.attributes.username.lowercase() }
                SearchSortOption.RATING_DESC -> list.sortedByDescending { it.attributes.followerCount }
            }
        }

        return copy(
            shows = orderedShows,
            literatures = orderedLiteratures,
            games = orderedGames,
            episodes = orderedEpisodes,
            songs = orderedSongs,
            characters = orderedCharacters,
            people = orderedPeople,
            studios = orderedStudios,
            users = orderedUsers,
        )
    }

    private fun persistRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + _state.value.recentSearches.filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        saveRecentSearches(updated)
        _state.update { it.copy(recentSearches = updated) }
    }

    private fun loadRecentSearches(): List<String> {
        val raw = keyValueStore?.getStringOrNull(RECENT_SEARCHES_KEY) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .take(MAX_RECENT_SEARCHES)
    }

    private fun saveRecentSearches(items: List<String>) {
        keyValueStore?.putString(RECENT_SEARCHES_KEY, json.encodeToString(items))
    }
}
