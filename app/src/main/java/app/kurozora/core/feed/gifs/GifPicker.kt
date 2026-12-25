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
    val query: String = "",
    /** Favourites open in place of the category tiles, as Discord's Favourites tile does. */
    val isShowingFavorites: Boolean = false,
    val results: List<FeedGif> = emptyList(),
    val isLoading: Boolean = false,
    val hasMore: Boolean = false,
    val hasFailed: Boolean = false,
    val favorites: List<FeedGif> = emptyList(),
)

/**
 * The GIF tab's searching and starring: a search waits for typing to pause, pages follow on
 * scroll and keep what was already found, and a newer search replaces an older one in flight.
 */
class GifPicker(
    private val source: GifSource,
    private val favoriteStore: FavoriteGifStore?,
    private val scope: CoroutineScope,
    private val debounceMillis: Long = GifSource.SEARCH_DEBOUNCE_MILLIS,
) {
    private val _state = MutableStateFlow(
        GifPickerState(canSearch = source.isAvailable, favorites = favoriteStore?.favorites().orEmpty())
    )
    val state: StateFlow<GifPickerState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var nextPage = 0

    fun setQuery(query: String) {
        if (query == _state.value.query) return
        _state.update { it.copy(query = query, isShowingFavorites = false) }
        searchJob?.cancel()
        nextPage = 0
        if (query.isBlank() || !source.isAvailable) {
            _state.update { it.copy(results = emptyList(), isLoading = false, hasMore = false, hasFailed = false) }
            return
        }
        _state.update { it.copy(results = emptyList(), isLoading = true, hasFailed = false) }
        searchJob = scope.launch {
            delay(debounceMillis)
            load(query.trim())
        }
    }

    /** A category tile: searched at once, as if its word were typed. */
    fun openCategory(word: String) {
        setQuery(word)
        searchJob?.cancel()
        if (!source.isAvailable) return
        searchJob = scope.launch { load(word) }
    }

    fun showFavorites(show: Boolean) {
        _state.update { it.copy(isShowingFavorites = show, favorites = favoriteStore?.favorites().orEmpty()) }
    }

    fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.isLoading || current.query.isBlank()) return
        _state.update { it.copy(isLoading = true) }
        searchJob = scope.launch { load(current.query.trim()) }
    }

    fun retry() {
        val query = _state.value.query.trim()
        if (query.isEmpty() || !source.isAvailable) return
        _state.update { it.copy(isLoading = true, hasFailed = false) }
        searchJob?.cancel()
        searchJob = scope.launch { load(query) }
    }

    fun toggleFavorite(gif: FeedGif) {
        val updated = favoriteStore?.toggle(gif) ?: return
        _state.update { it.copy(favorites = updated) }
    }

    /** Favourites may change from the feed while the composer is closed. */
    fun refreshFavorites() {
        _state.update { it.copy(favorites = favoriteStore?.favorites().orEmpty()) }
    }

    private suspend fun load(query: String) {
        val page = nextPage
        val result = try {
            source.search(query, page)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _state.update { it.copy(isLoading = false, hasFailed = true) }
            return
        }
        if (_state.value.query.trim() != query) return
        nextPage = page + 1
        _state.update { state ->
            val known = state.results.mapTo(HashSet()) { it.url }
            state.copy(
                results = state.results + result.gifs.filter { known.add(it.url) },
                isLoading = false,
                hasMore = result.hasMore,
                hasFailed = false,
            )
        }
    }
}
