package app.kurozora.core.feed.gifs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** What the GIF tab shows. */
data class GifPickerState(
    /** False when the app has no GIF search; only favourites show then. */
    val canSearch: Boolean,
    val providerName: String? = null,
    val query: String = "",
    /** Favourites open in place of the category tiles, as Discord's Favourites tile does. */
    val isShowingFavorites: Boolean = false,
    /** Trending feed opened directly from the `Trending GIFs` tile. */
    val isShowingTrending: Boolean = false,
    val results: List<FeedGif> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val hasFailed: Boolean = false,
    val hasLoadMoreError: Boolean = false,
    val favorites: List<FeedGif> = emptyList(),
)

/**
 * The GIF tab's searching, trending feed, pagination and starring: a search waits for typing to
 * pause, pages lock cleanly via a dedicated `loadMoreJob` (never racing newer searches), and
 * page 2+ failures keep already-loaded results with an inline retry state.
 */
class GifPicker(
    private val source: GifSource,
    private val favoriteStore: FavoriteGifStore?,
    private val scope: CoroutineScope,
    private val debounceMillis: Long = GifSource.SEARCH_DEBOUNCE_MILLIS,
) {
    private val _state = MutableStateFlow(
        GifPickerState(
            canSearch = source.isAvailable,
            providerName = source.providerName,
            favorites = favoriteStore?.favorites().orEmpty(),
        )
    )
    val state: StateFlow<GifPickerState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var nextPage = 0

    fun setQuery(query: String) {
        if (query == _state.value.query && !_state.value.isShowingTrending) return
        searchJob?.cancel()
        loadMoreJob?.cancel()
        nextPage = 0
        _state.update {
            it.copy(
                query = query,
                isShowingFavorites = false,
                isShowingTrending = false,
                isLoadingMore = false,
                hasLoadMoreError = false,
            )
        }
        if (query.isBlank() || !source.isAvailable) {
            _state.update { it.copy(results = emptyList(), isLoading = false, hasMore = false, hasFailed = false) }
            return
        }
        _state.update { it.copy(results = emptyList(), isLoading = true, hasFailed = false) }
        searchJob = scope.launch {
            delay(debounceMillis)
            loadPage(query = query.trim(), trending = false, isLoadMore = false)
        }
    }

    /** A category tile: searched at once, as if its word were typed. */
    fun openCategory(word: String) {
        setQuery(word)
        searchJob?.cancel()
        loadMoreJob?.cancel()
        if (!source.isAvailable) return
        _state.update { it.copy(results = emptyList(), isLoading = true, hasFailed = false, hasLoadMoreError = false) }
        searchJob = scope.launch { loadPage(query = word, trending = false, isLoadMore = false) }
    }

    /** Loads the provider's trending GIF feed immediately. */
    fun openTrending() {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        nextPage = 0
        _state.update {
            it.copy(
                query = "",
                isShowingFavorites = false,
                isShowingTrending = true,
                results = emptyList(),
                isLoading = source.isAvailable,
                isLoadingMore = false,
                hasMore = false,
                hasFailed = false,
                hasLoadMoreError = false,
            )
        }
        if (!source.isAvailable) return
        searchJob = scope.launch { loadPage(query = "", trending = true, isLoadMore = false) }
    }

    fun closeTrending() {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        nextPage = 0
        _state.update {
            it.copy(
                isShowingTrending = false,
                results = emptyList(),
                isLoading = false,
                isLoadingMore = false,
                hasMore = false,
                hasFailed = false,
                hasLoadMoreError = false,
            )
        }
    }

    fun showFavorites(show: Boolean) {
        _state.update {
            it.copy(
                isShowingFavorites = show,
                isShowingTrending = if (show) false else it.isShowingTrending,
                favorites = favoriteStore?.favorites().orEmpty(),
            )
        }
    }

    fun loadMore() {
        val current = _state.value
        val activeTrending = current.isShowingTrending
        val activeQuery = current.query.trim()
        if (!source.isAvailable || !current.hasMore || current.isLoading || current.isLoadingMore) return
        if (!activeTrending && activeQuery.isEmpty()) return

        loadMoreJob?.cancel()
        _state.update { it.copy(isLoadingMore = true, hasLoadMoreError = false) }
        loadMoreJob = scope.launch {
            loadPage(query = activeQuery, trending = activeTrending, isLoadMore = true)
        }
    }

    fun retryLoadMore() {
        val current = _state.value
        if (!source.isAvailable || current.isLoading || current.isLoadingMore) return
        if (!current.isShowingTrending && current.query.isBlank()) return
        loadMoreJob?.cancel()
        _state.update { it.copy(isLoadingMore = true, hasLoadMoreError = false) }
        loadMoreJob = scope.launch {
            loadPage(query = current.query.trim(), trending = current.isShowingTrending, isLoadMore = true)
        }
    }

    fun retry() {
        val current = _state.value
        if (!source.isAvailable) return
        if (current.isShowingTrending) {
            openTrending()
            return
        }
        val query = current.query.trim()
        if (query.isEmpty()) return
        nextPage = 0
        searchJob?.cancel()
        loadMoreJob?.cancel()
        _state.update { it.copy(isLoading = true, isLoadingMore = false, hasFailed = false, hasLoadMoreError = false) }
        searchJob = scope.launch { loadPage(query = query, trending = false, isLoadMore = false) }
    }

    fun toggleFavorite(gif: FeedGif) {
        val updated = favoriteStore?.toggle(gif) ?: return
        _state.update { it.copy(favorites = updated) }
    }

    /** Favourites may change from the feed while the composer is closed. */
    fun refreshFavorites() {
        _state.update { it.copy(favorites = favoriteStore?.favorites().orEmpty()) }
    }

    private suspend fun loadPage(query: String, trending: Boolean, isLoadMore: Boolean) {
        val page = nextPage
        val result = try {
            if (trending) source.trending(page) else source.search(query, page)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _state.update {
                if (isLoadMore) {
                    it.copy(isLoadingMore = false, hasLoadMoreError = true)
                } else {
                    it.copy(isLoading = false, hasFailed = true)
                }
            }
            return
        }
        val current = _state.value
        if (trending != current.isShowingTrending || (!trending && current.query.trim() != query)) return
        nextPage = page + 1
        _state.update { state ->
            val known = state.results.mapTo(HashSet()) { it.url }
            state.copy(
                results = state.results + result.gifs.filter { known.add(it.url) },
                isLoading = false,
                isLoadingMore = false,
                hasMore = result.hasMore,
                hasFailed = false,
                hasLoadMoreError = false,
            )
        }
    }
}
