package app.kurozora.ui.screens.detail.episode

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.detail.withImmutableVote
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.WatchStatus
import kurozorakit.data.enums.ViewingDatePrecision
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.episode.viewing.EpisodeViewingResponse
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.shared.Result

/**
 * `EpisodeDetailViewModel` hydrating live `Episode`, `Up Next` / `Previous` / `Suggestions`,
 * live `Reviews` (`voteReview`, `deleteReview`, `rateEpisode`), and watched status mutations.
 */
class EpisodeDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val userActionHandler: UserActionHandler? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(EpisodeDetailState())
    val state: StateFlow<EpisodeDetailState> = _state.asStateFlow()

    private var lastRequestedId: String? = null

    fun fetchEpisodeDetails(episodeId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh &&
            _state.value.episode != null &&
            (_state.value.episode?.id == episodeId || lastRequestedId == episodeId) &&
            !_state.value.isLoading
        ) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val epRes = kurozoraKit.episode().getEpisode(
                episodeId = episodeId,
                relationships = listOf("show", "season", "previousEpisodes", "nextEpisodes")
            )
            val sdkEp = when (epRes) {
                is Result.Success -> epRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(epRes.error))
                    }
                    return@launch
                }
            }
            if (sdkEp == null) {
                _state.update { it.copy(isLoading = false, errorMessage = "Episode #$episodeId was not found.") }
                return@launch
            }

            val isDifferentEpisode = lastRequestedId != null && lastRequestedId != episodeId
            lastRequestedId = episodeId
            _state.update { current ->
                if (isDifferentEpisode) {
                    EpisodeDetailState(episode = sdkEp, isLoading = false, errorMessage = null)
                } else {
                    current.copy(episode = sdkEp, isLoading = false, errorMessage = null)
                }
            }

            val parentShowId = sdkEp.relationships?.shows?.data?.firstOrNull()?.id
            val parentShowD = parentShowId?.let { id ->
                async {
                    runCatching {
                        (kurozoraKit.show().getShow(id) as? Result.Success)?.data?.data?.firstOrNull()
                    }.getOrNull()
                }
            }
            val suggestionsD = async { kurozoraKit.episode().getEpisodeSuggestions(sdkEp.id, limit = 12) }
            val castD = async { fetchCast(sdkEp.id, language = null) }
            val castLanguagesD = async {
                (kurozoraKit.episode().getEpisodeCastLanguages(sdkEp.id) as? Result.Success)?.data?.data.orEmpty().distinctBy { it.code }
            }
            val staffD = async {
                (kurozoraKit.episode().getEpisodeStaff(sdkEp.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val reviewsD = async { kurozoraKit.episode().getEpisodeReviews(sdkEp.id, limit = 15) }

            val nextRelId = sdkEp.relationships?.nextEpisodes?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
            val prevRelId = sdkEp.relationships?.previousEpisodes?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
            val sugIds = (suggestionsD.await() as? Result.Success)?.data?.data?.map { it.id }.orEmpty().take(12)

            val allIdsToFetch = buildList {
                if (nextRelId != null) add(nextRelId)
                if (prevRelId != null) add(prevRelId)
                addAll(sugIds)
            }.distinct()

            val epMap = if (allIdsToFetch.isNotEmpty()) {
                itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, allIdsToFetch)
            } else emptyMap()

            val upNext = nextRelId?.let { epMap[it] }
            val prevEpisode = prevRelId?.let { epMap[it] }
            val suggestions = sugIds.mapNotNull { epMap[it] }
                .filter { it.id != sdkEp.id && it.id != upNext?.id && it.id != prevEpisode?.id }
            val parentShow = parentShowD?.await()

            val cast = castD.await().orEmpty()
            val castLanguages = castLanguagesD.await()
            val staff = staffD.await()

            val reviewsRes = reviewsD.await()
            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            _state.update { current ->
                if (current.episode?.id == sdkEp.id) {
                    current.copy(
                        parentShow = parentShow,
                        upNext = upNext,
                        previousEpisode = prevEpisode,
                        suggestions = suggestions,
                        reviews = reviews,
                        reviewsError = reviewsError,
                        cast = cast,
                        castLanguages = castLanguages,
                        staff = staff,
                    )
                } else current
            }
        }
    }

    /** Fetches and hydrates the first page of the episode's cast; null on failure. */
    private suspend fun fetchCast(episodeId: String, language: String?): List<Cast>? {
        val ids = (kurozoraKit.episode().getEpisodeCast(episodeId, limit = 15, language = language) as? Result.Success)
            ?.data?.data?.map { it.id } ?: return null
        if (ids.isEmpty()) return emptyList()
        val map = itemBatchFetcher.fetchTyped<Cast>(ItemType.Cast, ids)
        return ids.mapNotNull { map[it] }
    }

    /** Reloads the cast shelf with the cast voicing in [languageCode]. */
    fun selectCastLanguage(languageCode: String) {
        val current = _state.value
        val episodeId = current.episode?.id ?: return
        val effective = current.selectedCastLanguage ?: current.castLanguages.firstOrNull()?.code
        if (effective == languageCode || current.isLoadingCast) return
        val previousLanguage = current.selectedCastLanguage
        _state.update { it.copy(selectedCastLanguage = languageCode, isLoadingCast = true) }
        viewModelScope.launch {
            val cast = fetchCast(episodeId, languageCode)
            _state.update {
                if (it.episode?.id != episodeId) return@update it
                it.copy(
                    cast = cast ?: it.cast,
                    selectedCastLanguage = if (cast != null) languageCode else previousLanguage,
                    isLoadingCast = false,
                )
            }
        }
    }

    /** Loads the signed-in user's viewings of this episode. */
    fun loadViewings(force: Boolean = false) {
        val current = _state.value
        val episodeId = current.episode?.id ?: return
        if (current.isLoadingViewings || (!force && current.viewings != null)) return
        _state.update { it.copy(isLoadingViewings = true) }
        viewModelScope.launch {
            val res = kurozoraKit.user().getMyEpisodeViewings(episodeIds = listOf(episodeId), limit = 100)
            _state.update {
                if (it.episode?.id != episodeId) return@update it
                it.copy(
                    viewings = (res as? Result.Success)?.data?.data ?: it.viewings,
                    isLoadingViewings = false,
                )
            }
        }
    }

    /**
     * Adds [times] viewings of this episode. Returns the new watched state, or an error message.
     */
    suspend fun addViewings(precision: ViewingDatePrecision, watchedAt: Long?, times: Int = 1): Pair<Boolean?, String?> =
        mutateViewings { episodeId -> kurozoraKit.user().addEpisodeViewings(listOf(episodeId), precision, watchedAt, times) }

    /** Changes the date of one viewing. */
    suspend fun updateViewing(viewingId: String, precision: ViewingDatePrecision, watchedAt: Long?): Pair<Boolean?, String?> =
        mutateViewings { kurozoraKit.user().updateEpisodeViewings(listOf(viewingId), precision, watchedAt) }

    /** Removes one viewing; removing the last one marks the episode unwatched. */
    suspend fun deleteViewing(viewingId: String): Pair<Boolean?, String?> =
        mutateViewings { kurozoraKit.user().deleteEpisodeViewings(listOf(viewingId)) }

    private suspend fun mutateViewings(
        request: suspend (episodeId: String) -> Result<EpisodeViewingResponse>,
    ): Pair<Boolean?, String?> {
        val episodeId = _state.value.episode?.id ?: return null to null
        if (_state.value.isMutatingViewings) return null to null
        _state.update { it.copy(isMutatingViewings = true) }
        return when (val res = request(episodeId)) {
            is Result.Success -> {
                val viewings = res.data.data.filter { it.relationships.episodeId == null || it.relationships.episodeId == episodeId }
                val isWatched = viewings.isNotEmpty()
                val status = if (isWatched) WatchStatus.watched else WatchStatus.notWatched
                _state.update {
                    if (it.episode?.id != episodeId) return@update it.copy(isMutatingViewings = false)
                    it.copy(
                        viewings = viewings,
                        episode = it.episode.copy(attributes = it.episode.attributes.updated(status)),
                        isMutatingViewings = false,
                    )
                }
                isWatched to null
            }
            is Result.Error -> {
                _state.update { it.copy(isMutatingViewings = false) }
                null to ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    fun refreshReviews() {
        val episodeId = _state.value.episode?.id ?: return
        viewModelScope.launch {
            when (val res = kurozoraKit.episode().getEpisodeReviews(episodeId, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it.episode?.id == episodeId) it.copy(reviews = res.data.data, reviewsError = null) else it
                }
                is Result.Error -> _state.update {
                    if (it.episode?.id == episodeId) it.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)) else it
                }
            }
        }
    }

    suspend fun toggleEpisodeWatched(): Pair<Boolean?, String?> {
        val ep = _state.value.episode ?: return null to null
        val previous = ep
        val optimisticStatus = if (ep.attributes.watchStatus == WatchStatus.watched) WatchStatus.notWatched else WatchStatus.watched
        val desiredWatched = optimisticStatus == WatchStatus.watched
        _state.update {
            it.copy(
                episode = ep.copy(attributes = ep.attributes.updated(optimisticStatus)),
                isMutatingWatchStatus = true
            )
        }
        val res = userActionHandler?.toggleEpisodeWatched(ep.id, desiredWatched = desiredWatched)
            ?: kurozoraKit.episode().updateEpisodeWatchStatus(ep.id)
        return when (res) {
            is Result.Success -> {
                val confirmed = res.data.data.watchStatus
                _state.update {
                    it.copy(
                        episode = (it.episode ?: ep).copy(attributes = (it.episode ?: ep).attributes.updated(confirmed)),
                        isMutatingWatchStatus = false
                    )
                }
                if (_state.value.viewings != null) loadViewings(force = true)
                (confirmed == WatchStatus.watched) to null
            }
            is Result.Error -> {
                if (userActionHandler != null && res.isQueuedOffline()) {
                    _state.update { it.copy(isMutatingWatchStatus = false) }
                    desiredWatched to null
                } else {
                    _state.update { it.copy(episode = previous, isMutatingWatchStatus = false) }
                    null to ErrorMessageProvider.getMessage(res.error)
                }
            }
        }
    }

    suspend fun toggleSuggestionWatched(episodeId: String): Pair<Boolean?, String?> {
        val prevState = _state.value
        val existingTarget = prevState.upNext?.takeIf { it.id == episodeId }
            ?: prevState.previousEpisode?.takeIf { it.id == episodeId }
            ?: prevState.suggestions.firstOrNull { it.id == episodeId }
        val optimisticStatus = existingTarget?.let {
            if (it.attributes.watchStatus == WatchStatus.watched) WatchStatus.notWatched else WatchStatus.watched
        }
        val desiredWatched = optimisticStatus?.let { it == WatchStatus.watched }
        if (optimisticStatus != null) {
            _state.update { current ->
                current.copy(
                    upNext = current.upNext?.let {
                        if (it.id == episodeId) it.copy(attributes = it.attributes.updated(optimisticStatus)) else it
                    },
                    previousEpisode = current.previousEpisode?.let {
                        if (it.id == episodeId) it.copy(attributes = it.attributes.updated(optimisticStatus)) else it
                    },
                    suggestions = current.suggestions.map {
                        if (it.id == episodeId) it.copy(attributes = it.attributes.updated(optimisticStatus)) else it
                    }
                )
            }
        }
        val res = userActionHandler?.toggleEpisodeWatched(episodeId, desiredWatched = desiredWatched)
            ?: kurozoraKit.episode().updateEpisodeWatchStatus(episodeId)
        return when (res) {
            is Result.Success -> {
                val confirmed = res.data.data.watchStatus
                _state.update { current ->
                    current.copy(
                        upNext = current.upNext?.let {
                            if (it.id == episodeId) it.copy(attributes = it.attributes.updated(confirmed)) else it
                        },
                        previousEpisode = current.previousEpisode?.let {
                            if (it.id == episodeId) it.copy(attributes = it.attributes.updated(confirmed)) else it
                        },
                        suggestions = current.suggestions.map {
                            if (it.id == episodeId) it.copy(attributes = it.attributes.updated(confirmed)) else it
                        }
                    )
                }
                (confirmed == WatchStatus.watched) to null
            }
            is Result.Error -> {
                if (userActionHandler != null && res.isQueuedOffline()) {
                    (desiredWatched ?: true) to null
                } else {
                    _state.update { current ->
                        current.copy(
                            upNext = prevState.upNext,
                            previousEpisode = prevState.previousEpisode,
                            suggestions = prevState.suggestions,
                        )
                    }
                    null to ErrorMessageProvider.getMessage(res.error)
                }
            }
        }
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val current = _state.value
        val previous = current.reviews
        val target = previous.firstOrNull { it.id == reviewId } ?: return null
        val updated = target.withImmutableVote(targetVote)
        val desiredVote = updated.attributes.isHelpful

        _state.update {
            it.copy(reviews = it.reviews.map { r -> if (r.id == reviewId) updated else r })
        }

        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update { it.copy(reviews = previous) }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    suspend fun deleteReview(reviewId: String): String? {
        val episodeId = _state.value.episode?.id ?: return null
        val res = if (reviewId.startsWith("rev-local-")) {
            kurozoraKit.episode().deleteEpisodeRating(episodeId)
        } else {
            kurozoraKit.review().deleteReview(reviewId)
        }
        return when (res) {
            is Result.Success -> {
                _state.update { it.copy(reviews = it.reviews.filterNot { r -> r.id == reviewId }) }
                null
            }
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }
}
