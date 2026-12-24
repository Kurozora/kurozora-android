package app.kurozora.ui.screens.detail.season

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.items.LazyItemLoader
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.models.episode.Episode
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `SeasonDetailViewModel` supporting full multi-page cursor pagination (`next` cursor, `limit = 25`),
 * server-side `hideFillers` filtering, sorting, non-cancelling batch hydration via [LazyItemLoader],
 * and real season/episode watched mutations with immutable state updates.
 */
class SeasonDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val settingsManager: SettingsManager? = null,
    private val userActionHandler: UserActionHandler? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val initialHideFillers = settingsManager?.isHideFillersByDefault() ?: false
    private val _state = MutableStateFlow(
        SeasonDetailState(
            hideFillers = initialHideFillers,
            selectedCanonFilter = if (initialHideFillers) "HIDE FILLERS" else "ALL",
        )
    )
    val state: StateFlow<SeasonDetailState> = _state.asStateFlow()

    private var activeSeasonId: String = ""
    private var episodesPageJob: Job? = null

    private val episodeLoader = LazyItemLoader<Episode>(
        scope = viewModelScope,
        fetchByIds = { ids -> itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, ids) },
        itemId = { it.id },
        debounceMillis = 100L,
        chunkSize = 25,
    )

    init {
        viewModelScope.launch {
            episodeLoader.items.collect { hydrated ->
                _state.update { it.copy(hydratedEpisodes = hydrated) }
            }
        }
        viewModelScope.launch {
            episodeLoader.loadingIds.collect { loading ->
                _state.update { it.copy(loadingEpisodeIds = loading) }
            }
        }
        if (settingsManager != null) {
            viewModelScope.launch {
                settingsManager.activeScope.drop(1).collect {
                    val nextHideFillers = settingsManager.isHideFillersByDefault()
                    _state.update {
                        it.copy(
                            hideFillers = nextHideFillers,
                            selectedCanonFilter = if (nextHideFillers) "HIDE FILLERS" else "ALL",
                        )
                    }
                }
            }
        }
    }

    fun fetchSeasonEpisodes(seasonId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && activeSeasonId == seasonId && (_state.value.season != null || _state.value.isLoading)) {
            return
        }
        activeSeasonId = seasonId
        episodesPageJob?.cancel()
        episodeLoader.clear()

        viewModelScope.launch {
            val hideFillers = _state.value.hideFillers
            _state.update {
                it.copy(
                    seasonId = seasonId,
                    isLoading = true,
                    errorMessage = null,
                    episodePage = PagedState<Episode>().startInitialLoad(clearExisting = true),
                )
            }

            val seasonRes = kurozoraKit.season().getDetails(seasonId)
            val sdkSeason = when (seasonRes) {
                is Result.Success -> seasonRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(seasonRes.error),
                            episodePage = it.episodePage.withInitialError(
                                ErrorMessageProvider.getMessage(seasonRes.error),
                                seasonRes.error is KurozoraError.OfflineError
                            )
                        )
                    }
                    return@launch
                }
            }
            if (sdkSeason == null) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = strings.get(R.string.error_season_not_found))
                }
                return@launch
            }

            _state.update {
                it.copy(
                    season = sdkSeason,
                    isLoading = false,
                    errorMessage = null,
                )
            }

            loadEpisodesPage(seasonId = sdkSeason.id, nextUrl = null, hideFillers = hideFillers, isInitial = true)
        }
    }

    /**
     * Loads the next cursor page of episodes for the active season.
     * Strictly guarded against concurrent calls and null/blank cursors.
     */
    fun loadMoreEpisodes() {
        val current = _state.value
        val seasonId = current.season?.id ?: activeSeasonId
        if (seasonId.isBlank()) return
        val page = current.episodePage
        if (page.isLoading || page.isLoadingMore || page.nextUrl.isNullOrBlank()) return
        val nextUrl = page.nextUrl ?: return

        _state.update { it.copy(episodePage = it.episodePage.startLoadMore()) }
        episodesPageJob = viewModelScope.launch {
            loadEpisodesPage(
                seasonId = seasonId,
                nextUrl = nextUrl,
                hideFillers = current.hideFillers,
                isInitial = false,
            )
        }
    }

    fun requestEpisodeHydration(episodeId: String) {
        if (_state.value.hydratedEpisodes.containsKey(episodeId)) return
        episodeLoader.request(episodeId)
    }

    /**
     * Switches between `"ALL"`, `"HIDE FILLERS"` (server-side `hideFillers = true`), and `"FILLER"`.
     * Whenever the server-side `hideFillers` boolean changes, resets pagination cursor and re-queries page 1.
     */
    fun selectCanonFilter(filter: String) {
        val normalized = filter.uppercase()
        val nextHideFillers = normalized == "HIDE FILLERS" || normalized == "MANGA CANON" || normalized == "CANON ONLY"
        val previousHideFillers = _state.value.hideFillers

        _state.update {
            it.copy(
                selectedCanonFilter = normalized,
                hideFillers = nextHideFillers,
            )
        }

        val seasonId = _state.value.season?.id ?: activeSeasonId
        if (seasonId.isNotBlank() && nextHideFillers != previousHideFillers) {
            episodesPageJob?.cancel()
            _state.update {
                it.copy(episodePage = PagedState<Episode>().startInitialLoad(clearExisting = true))
            }
            episodesPageJob = viewModelScope.launch {
                loadEpisodesPage(
                    seasonId = seasonId,
                    nextUrl = null,
                    hideFillers = nextHideFillers,
                    isInitial = true,
                )
            }
        }
    }

    fun toggleHideFillers(enabled: Boolean) {
        selectCanonFilter(if (enabled) "HIDE FILLERS" else "ALL")
    }

    fun selectSortOption(option: EpisodeSortOption) {
        _state.update { it.copy(sortOption = option) }
    }

    /**
     * Marks/toggles the entire season's watched status via `POST /seasons/{id}/watched`.
     * Returns `null` on success or an error message on failure.
     */
    suspend fun markSeasonWatched(): Pair<WatchStatus?, String?> {
        val season = _state.value.season ?: return null to null
        _state.update { it.copy(isMutatingWatchStatus = true) }
        return when (val res = kurozoraKit.season().updateWatchStatus(season.id)) {
            is Result.Success -> {
                val newStatus = WatchStatus.fromBoolean(res.data.data.isWatched)
                val updatedSeason = season.copy(attributes = season.attributes.updated(newStatus))
                val updatedEpisodes = _state.value.hydratedEpisodes.mapValues { (_, ep) ->
                    ep.copy(attributes = ep.attributes.updated(newStatus))
                }
                if (updatedEpisodes.isNotEmpty()) {
                    episodeLoader.upsertAll(updatedEpisodes)
                }
                _state.update {
                    it.copy(
                        season = updatedSeason,
                        isMutatingWatchStatus = false,
                    )
                }
                Pair<WatchStatus?, String?>(newStatus, null)
            }
            is Result.Error -> {
                _state.update { it.copy(isMutatingWatchStatus = false) }
                Pair<WatchStatus?, String?>(null, ErrorMessageProvider.getMessage(res.error))
            }
        }
    }

    /**
     * Toggles a single episode's watched status via [UserActionHandler] (with offline queue support)
     * or `POST /episodes/{id}/watched` directly, preserving optimistic UI when queued offline.
     */
    suspend fun toggleEpisodeWatched(episodeId: String): Pair<Boolean?, String?> {
        val previous = _state.value.hydratedEpisodes[episodeId]
        val optimisticWatched = previous?.let { it.attributes.watchStatus != WatchStatus.watched }
        if (previous != null && optimisticWatched != null) {
            val nextStatus = if (optimisticWatched) WatchStatus.watched else WatchStatus.notWatched
            episodeLoader.upsert(episodeId, previous.copy(attributes = previous.attributes.updated(nextStatus)))
        }
        val res = userActionHandler?.toggleEpisodeWatched(episodeId, desiredWatched = optimisticWatched)
            ?: kurozoraKit.episode().updateEpisodeWatchStatus(episodeId)
        return when (res) {
            is Result.Success -> {
                val confirmedStatus = res.data.data.watchStatus
                val isWatched = confirmedStatus == WatchStatus.watched
                val currentEp = _state.value.hydratedEpisodes[episodeId] ?: previous
                if (currentEp != null) {
                    episodeLoader.upsert(episodeId, currentEp.copy(attributes = currentEp.attributes.updated(confirmedStatus)))
                }
                isWatched to null
            }
            is Result.Error -> {
                if (userActionHandler != null && res.isQueuedOffline()) {
                    (optimisticWatched ?: true) to null
                } else {
                    if (previous != null) {
                        episodeLoader.upsert(episodeId, previous)
                    }
                    null to ErrorMessageProvider.getMessage(res.error)
                }
            }
        }
    }

    private suspend fun loadEpisodesPage(
        seasonId: String,
        nextUrl: String?,
        hideFillers: Boolean,
        isInitial: Boolean,
    ) {
        val result = kurozoraKit.season().getEpisodes(
            seasonId = seasonId,
            next = nextUrl,
            limit = 25,
            hideFillers = hideFillers,
        )
        if (activeSeasonId != seasonId && _state.value.season?.id != seasonId) return

        when (result) {
            is Result.Success -> {
                val newIds = result.data.data.map { it.id }
                val nextCursor = result.data.next
                _state.update { current ->
                    val updatedPage = if (isInitial) {
                        current.episodePage.replaceIds(newIds, nextCursor)
                    } else {
                        current.episodePage.appendIds(newIds, nextCursor)
                    }
                    current.copy(episodePage = updatedPage)
                }
                val unhydrated = newIds.filterNot { _state.value.hydratedEpisodes.containsKey(it) }
                if (unhydrated.isNotEmpty()) {
                    episodeLoader.requestMany(unhydrated, immediate = true)
                }
            }
            is Result.Error -> {
                val msg = ErrorMessageProvider.getMessage(result.error)
                val offline = result.error is KurozoraError.OfflineError
                _state.update { current ->
                    val updatedPage = if (isInitial) {
                        current.episodePage.withInitialError(msg, offline)
                    } else {
                        current.episodePage.withLoadMoreError(msg, offline)
                    }
                    current.copy(episodePage = updatedPage)
                }
            }
        }
    }
}
