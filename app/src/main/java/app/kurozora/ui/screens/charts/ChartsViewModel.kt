package app.kurozora.ui.screens.charts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.items.LazyItemLoader
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.extractSdkEntityId
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `ChartsViewModel` backed by live `/v1/charts/{type}` endpoints via `kurozoraKit.charts()` across all 8 tabs
 * (`Anime`, `Manga`, `Games`, `Episodes`, `Songs`, `Characters`, `People`, `Studios`) with cursor pagination
 * and non-cancelling per-tab [LazyItemLoader] hydration.
 */
class ChartsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {

    private val _state = MutableStateFlow(ChartsState())
    val state: StateFlow<ChartsState> = _state.asStateFlow()

    private val pageJobs = mutableMapOf<ChartTab, Job>()
    private val loaders: Map<ChartTab, LazyItemLoader<Any>> = ChartTab.entries.associateWith { tab ->
        LazyItemLoader<Any>(
            scope = viewModelScope,
            fetchByIds = { ids -> itemBatchFetcher.fetch(tab.itemType, ids) },
            itemId = { item -> extractSdkEntityId(item) },
            debounceMillis = 120L,
            chunkSize = 25,
        )
    }

    init {
        loaders.forEach { (tab, loader) ->
            viewModelScope.launch {
                loader.items.collect { hydrated ->
                    _state.update { current ->
                        current.copy(hydratedItems = current.hydratedItems + (tab to hydrated))
                    }
                }
            }
        }
    }

    fun selectTab(routeKey: String?) {
        selectTab(ChartTab.fromRoute(routeKey))
    }

    fun selectTab(tab: ChartTab, forceRefresh: Boolean = false) {
        _state.update { it.copy(activeTab = tab) }
        val existing = _state.value.pages[tab]
        if (!forceRefresh && existing != null && (existing.ids.isNotEmpty() || existing.isLoading)) {
            return
        }
        loadFirstPage(tab)
    }

    fun refreshActiveTab() {
        loadFirstPage(_state.value.activeTab, isRefresh = true)
    }

    fun loadMore(tab: ChartTab = _state.value.activeTab) {
        val currentPage = _state.value.pages[tab] ?: return
        if (currentPage.isLoading || currentPage.isLoadingMore || currentPage.nextUrl.isNullOrBlank()) {
            return
        }
        val nextCursor = currentPage.nextUrl ?: return

        _state.update { current ->
            val updated = (current.pages[tab] ?: PagedState()).startLoadMore()
            current.copy(pages = current.pages + (tab to updated))
        }

        pageJobs[tab] = viewModelScope.launch {
            val result = fetchChartPage(tab, next = nextCursor, limit = 25)
            when (result) {
                is Result.Success -> {
                    val (newIds, newNext) = result.data
                    _state.update { current ->
                        val updated = (current.pages[tab] ?: PagedState()).appendIds(newIds, newNext)
                        current.copy(pages = current.pages + (tab to updated))
                    }
                    if (newIds.isNotEmpty()) {
                        loaders[tab]?.requestMany(newIds, immediate = true)
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(result.error)
                    val offline = result.error is KurozoraError.OfflineError
                    _state.update { current ->
                        val updated = (current.pages[tab] ?: PagedState()).withLoadMoreError(msg, offline)
                        current.copy(pages = current.pages + (tab to updated))
                    }
                }
            }
        }
    }

    fun requestItemHydration(tab: ChartTab, itemId: String) {
        if (_state.value.hydratedItems[tab]?.containsKey(itemId) == true) return
        loaders[tab]?.request(itemId)
    }

    private fun loadFirstPage(tab: ChartTab, isRefresh: Boolean = false) {
        pageJobs[tab]?.cancel()
        if (!isRefresh) {
            loaders[tab]?.clear()
        }
        _state.update { current ->
            val updatedPage = if (isRefresh) {
                (current.pages[tab] ?: PagedState()).startInitialLoad(clearExisting = false)
            } else {
                PagedState<Any>().startInitialLoad(clearExisting = true)
            }
            current.copy(
                pages = current.pages + (tab to updatedPage),
                hydratedItems = if (isRefresh) current.hydratedItems else current.hydratedItems + (tab to emptyMap()),
                isRefreshing = isRefresh,
            )
        }

        pageJobs[tab] = viewModelScope.launch {
            val result = fetchChartPage(tab, next = null, limit = 25)
            when (result) {
                is Result.Success -> {
                    val (ids, nextUrl) = result.data
                    _state.update { current ->
                        val updated = (current.pages[tab] ?: PagedState()).replaceIds(ids, nextUrl)
                        current.copy(
                            pages = current.pages + (tab to updated),
                            isRefreshing = false,
                        )
                    }
                    if (ids.isNotEmpty()) {
                        loaders[tab]?.requestMany(ids, immediate = true)
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(result.error)
                    val offline = result.error is KurozoraError.OfflineError
                    _state.update { current ->
                        val updated = (current.pages[tab] ?: PagedState()).withInitialError(msg, offline)
                        current.copy(
                            pages = current.pages + (tab to updated),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    private suspend fun fetchChartPage(
        tab: ChartTab,
        next: String?,
        limit: Int,
    ): Result<Pair<List<String>, String?>> = when (tab) {
        ChartTab.ANIME -> kurozoraKit.charts().getChartsAnime(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.MANGA -> kurozoraKit.charts().getChartsManga(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.GAMES -> kurozoraKit.charts().getChartsGames(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.EPISODES -> kurozoraKit.charts().getChartsEpisodes(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.SONGS -> kurozoraKit.charts().getChartsSongs(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.CHARACTERS -> kurozoraKit.charts().getChartsCharacters(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.PEOPLE -> kurozoraKit.charts().getChartsPeople(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
        ChartTab.STUDIOS -> kurozoraKit.charts().getChartsStudios(next = next, limit = limit)
            .map { res -> res.data.map { it.id } to res.next }
    }
}
