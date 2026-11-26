package app.kurozora.ui.screens.trailers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.video.Video
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * ViewModel backing [TrailersScreen]:
 * - Supports pre-selecting a trailer passed from `ShowDetailScreen`'s `Play Trailer` button.
 * - Paginates anime trailers via `kurozoraKit.show().getShowTrailers(next, limit = 25)` without wiping Page 1.
 * - Batch-hydrates all parent [Show] entities via [ItemBatchFetcher.fetchShows] (zero N+1 loops).
 * - Exposes [isMetered] from [ConnectivityObserver] for cellular playback guardrails.
 */
class TrailersViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    connectivityObserver: ConnectivityObserver,
) : ViewModel() {

    private val _state = MutableStateFlow(TrailersState())
    val state: StateFlow<TrailersState> = _state.asStateFlow()

    val isMetered: StateFlow<Boolean> = connectivityObserver.isMetered

    private var initialLoadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var lastLoadedParams: Triple<String?, String?, String?>? = null

    fun loadInitial(
        initialShowId: String? = null,
        initialVideoUrl: String? = null,
        initialTitle: String? = null,
        forceRefresh: Boolean = false,
        isRefresh: Boolean = false,
    ) {
        val cleanShowId = initialShowId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanVideoUrl = initialVideoUrl?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTitle = initialTitle?.trim()?.takeIf { it.isNotEmpty() }
        val paramsKey = Triple(cleanShowId, cleanVideoUrl, cleanTitle)

        if (!forceRefresh && !isRefresh &&
            lastLoadedParams == paramsKey &&
            (_state.value.trailersPage.items.isNotEmpty() || _state.value.trailersPage.isLoading)
        ) {
            return
        }

        lastLoadedParams = paramsKey
        initialLoadJob?.cancel()
        loadMoreJob?.cancel()

        val initialSelected = if (cleanVideoUrl != null || cleanShowId != null) {
            buildPreselectedTrailer(
                showId = cleanShowId,
                videoUrl = cleanVideoUrl,
                title = cleanTitle,
                hydratedShow = cleanShowId?.let { _state.value.hydratedShows[it] },
            )
        } else {
            null
        }

        val nonClearingRefresh = isRefresh && _state.value.trailersPage.items.isNotEmpty()
        _state.update { current ->
            if (nonClearingRefresh) {
                current.copy(
                    trailersPage = current.trailersPage.startInitialLoad(clearExisting = false),
                    isRefreshing = true,
                )
            } else {
                current.copy(
                    selectedTrailer = initialSelected ?: if (forceRefresh) current.selectedTrailer else null,
                    trailersPage = PagedState<Video>().startInitialLoad(clearExisting = true),
                    isRefreshing = false,
                )
            }
        }

        initialLoadJob = viewModelScope.launch {
            if (cleanShowId != null && !_state.value.hydratedShows.containsKey(cleanShowId)) {
                launch {
                    hydrateShowsBatch(listOf(cleanShowId))
                }
            }

            when (val res = kurozoraKit.show().getShowTrailers(next = null, limit = 25)) {
                is Result.Success -> {
                    val videos = res.data.data
                    _state.update { current ->
                        val nextPage = current.trailersPage.replaceItems(
                            newItems = videos,
                            newNext = res.data.next,
                            keySelector = ::videoStableKey,
                        )
                        val resolvedSelected = current.selectedTrailer
                            ?: videos.firstOrNull()?.toSelectedTrailer(
                                parentShow = videos.firstOrNull()
                                    ?.parentShowId()
                                    ?.let { current.hydratedShows[it] }
                            )
                        current.copy(
                            selectedTrailer = resolvedSelected,
                            trailersPage = nextPage,
                            isRefreshing = false,
                        )
                    }

                    val parentIds = videos.mapNotNull { it.parentShowId() }.distinct()
                    if (parentIds.isNotEmpty()) {
                        hydrateShowsBatch(parentIds)
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    val offline = res.error is KurozoraError.OfflineError
                    _state.update { current ->
                        current.copy(
                            trailersPage = current.trailersPage.withInitialError(msg, offline),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (!current.trailersPage.canLoadMore) return
        val nextUrl = current.trailersPage.nextUrl ?: return

        _state.update { it.copy(trailersPage = it.trailersPage.startLoadMore()) }
        loadMoreJob = viewModelScope.launch {
            when (val res = kurozoraKit.show().getShowTrailers(next = nextUrl, limit = 25)) {
                is Result.Success -> {
                    val videos = res.data.data
                    _state.update { stateNow ->
                        stateNow.copy(
                            trailersPage = stateNow.trailersPage.appendItems(
                                newItems = videos,
                                newNext = res.data.next,
                                keySelector = ::videoStableKey,
                            )
                        )
                    }

                    val parentIds = videos.mapNotNull { it.parentShowId() }.distinct()
                    if (parentIds.isNotEmpty()) {
                        hydrateShowsBatch(parentIds)
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    val offline = res.error is KurozoraError.OfflineError
                    _state.update { stateNow ->
                        stateNow.copy(
                            trailersPage = stateNow.trailersPage.withLoadMoreError(msg, offline)
                        )
                    }
                }
            }
        }
    }

    fun selectTrailer(video: Video) {
        val parentId = video.parentShowId()
        val hydratedShow = parentId?.let { _state.value.hydratedShows[it] }
        val selected = video.toSelectedTrailer(hydratedShow)
        _state.update { it.copy(selectedTrailer = selected) }

        if (parentId != null && hydratedShow == null) {
            viewModelScope.launch {
                hydrateShowsBatch(listOf(parentId))
            }
        }
    }

    fun refresh() {
        val params = lastLoadedParams
        val hasLoadedItems = _state.value.trailersPage.items.isNotEmpty()
        loadInitial(
            initialShowId = params?.first,
            initialVideoUrl = params?.second,
            initialTitle = params?.third,
            forceRefresh = true,
            isRefresh = hasLoadedItems,
        )
    }

    private suspend fun hydrateShowsBatch(showIds: List<String>) {
        val missingIds = showIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filterNot { _state.value.hydratedShows.containsKey(it) }

        if (missingIds.isEmpty()) return

        _state.update { it.copy(isHydratingShows = true) }
        val fetched = runCatching { itemBatchFetcher.fetchShows(missingIds) }.getOrDefault(emptyMap())
        _state.update { current ->
            val mergedShows = if (fetched.isEmpty()) current.hydratedShows else current.hydratedShows + fetched
            val enrichedSelected = current.selectedTrailer?.let { selected ->
                val matchingShow = selected.showId?.let { mergedShows[it] }
                if (matchingShow != null) enrichSelectedTrailerWithShow(selected, matchingShow) else selected
            }
            current.copy(
                hydratedShows = mergedShows,
                selectedTrailer = enrichedSelected,
                isHydratingShows = false,
            )
        }
    }

    private fun buildPreselectedTrailer(
        showId: String?,
        videoUrl: String?,
        title: String?,
        hydratedShow: Show?,
    ): SelectedTrailer {
        val extractedId = extractYouTubeVideoId(videoUrl)
            ?: extractYouTubeVideoId(hydratedShow?.attributes?.videoUrl)
        val resolvedUrl = videoUrl?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        } ?: extractedId?.let { buildYouTubeWatchUrl(it) }
        val resolvedTitle = title
            ?: hydratedShow?.attributes?.title?.takeIf { it.isNotBlank() }
            ?: "Anime Trailer"
        val resolvedThumb = hydratedShow?.attributes?.banner.usableImageUrl()
            ?: extractedId?.let { buildYouTubeThumbnailUrl(it) }
            ?: hydratedShow?.attributes?.poster.usableImageUrl()

        return SelectedTrailer(
            id = extractedId ?: "show:${showId.orEmpty()}",
            videoId = extractedId,
            videoUrl = resolvedUrl,
            title = resolvedTitle,
            trailerType = "Official Trailer",
            thumbnailUrl = resolvedThumb,
            showId = showId,
        )
    }

    private fun enrichSelectedTrailerWithShow(
        selected: SelectedTrailer,
        show: Show,
    ): SelectedTrailer {
        val attrs = show.attributes
        val resolvedVideoId = selected.videoId ?: extractYouTubeVideoId(attrs.videoUrl)
        val resolvedUrl = selected.videoUrl
            ?: attrs.videoUrl?.takeIf { it.isNotBlank() }
            ?: resolvedVideoId?.let { buildYouTubeWatchUrl(it) }
        val resolvedTitle = if (selected.title.isBlank() ||
            selected.title == "Anime Trailer" ||
            selected.title == selected.trailerType
        ) {
            attrs.title.takeIf { it.isNotBlank() } ?: selected.title
        } else {
            selected.title
        }
        val resolvedThumb = attrs.banner.usableImageUrl()
            ?: selected.thumbnailUrl
            ?: resolvedVideoId?.let { buildYouTubeThumbnailUrl(it) }
            ?: attrs.poster.usableImageUrl()

        return selected.copy(
            videoId = resolvedVideoId,
            videoUrl = resolvedUrl,
            title = resolvedTitle,
            thumbnailUrl = resolvedThumb,
        )
    }
}

internal fun Video.parentShowId(): String? =
    relationships?.parent?.data?.firstOrNull()?.id?.trim()?.takeIf { it.isNotEmpty() }

internal fun videoStableKey(video: Video): String =
    video.id.ifBlank { "${video.attributes.code.orEmpty()}_${video.attributes.url.orEmpty()}" }

internal fun Video.toSelectedTrailer(parentShow: Show?): SelectedTrailer {
    val attrs = attributes
    val parentId = parentShowId()
    val extractedId = extractYouTubeVideoId(attrs.code)
        ?: extractYouTubeVideoId(attrs.url)
        ?: extractYouTubeVideoId(parentShow?.attributes?.videoUrl)
    val resolvedUrl = attrs.url?.takeIf { it.isNotBlank() }
        ?: extractedId?.let { buildYouTubeWatchUrl(it) }
    val resolvedType = attrs.type?.takeIf { it.isNotBlank() } ?: "Official Trailer"
    val resolvedTitle = parentShow?.attributes?.title?.takeIf { it.isNotBlank() } ?: resolvedType
    val resolvedThumb = parentShow?.attributes?.banner.usableImageUrl()
        ?: extractedId?.let { buildYouTubeThumbnailUrl(it) }
        ?: parentShow?.attributes?.poster.usableImageUrl()

    return SelectedTrailer(
        id = id.ifBlank { extractedId ?: "show:${parentId.orEmpty()}" },
        videoId = extractedId,
        videoUrl = resolvedUrl,
        title = resolvedTitle,
        trailerType = resolvedType,
        isSub = attrs.isSub,
        isDub = attrs.isDub,
        viewCount = attrs.viewCount,
        thumbnailUrl = resolvedThumb,
        showId = parentId,
    )
}
