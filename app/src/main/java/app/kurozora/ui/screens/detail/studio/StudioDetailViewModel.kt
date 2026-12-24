package app.kurozora.ui.screens.detail.studio

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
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
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.studio.Studio
import kurozorakit.shared.Result

/**
 * `StudioDetailViewModel` hydrating `Anime`, `Manga`, `Games`, `Predecessors`, `Successors`,
 * and live `Reviews` (`voteReview`, `deleteReview`, `rateStudio`).
 */
class StudioDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow(StudioDetailState())
    val state: StateFlow<StudioDetailState> = _state.asStateFlow()

    private var lastRequestedId: String? = null

    fun fetchStudioDetails(studioId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh &&
            _state.value.studio != null &&
            (_state.value.studio?.id == studioId || lastRequestedId == studioId) &&
            !_state.value.isLoading
        ) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val studioRes = kurozoraKit.studio().getStudio(
                studioId = studioId,
                relationships = listOf("predecessors", "successors")
            )
            val sdkStudio = when (studioRes) {
                is Result.Success -> studioRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(studioRes.error))
                    }
                    return@launch
                }
            }
            if (sdkStudio == null) {
                _state.update { it.copy(isLoading = false, errorMessage = strings.get(R.string.error_studio_not_found)) }
                return@launch
            }

            lastRequestedId = studioId
            _state.update { it.copy(studio = sdkStudio, isLoading = false, errorMessage = null) }

            val showsD = async {
                val ids = (kurozoraKit.studio().getStudioShows(sdkStudio.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val litsD = async {
                val ids = (kurozoraKit.studio().getStudioLiteratures(sdkStudio.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val gamesD = async {
                val ids = (kurozoraKit.studio().getStudioGames(sdkStudio.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val predsD = async {
                val relIds = sdkStudio.relationships?.predecessors?.data?.map { it.id }.orEmpty()
                val ids = relIds.ifEmpty {
                    (kurozoraKit.studio().getStudioPredecessors(sdkStudio.id, limit = 10) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty()
                }.take(10)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Studio>(ItemType.Studio, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val succsD = async {
                val relIds = sdkStudio.relationships?.successors?.data?.map { it.id }.orEmpty()
                val ids = relIds.ifEmpty {
                    (kurozoraKit.studio().getStudioSuccessors(sdkStudio.id, limit = 10) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty()
                }.take(10)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Studio>(ItemType.Studio, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.studio().getStudioReviews(sdkStudio.id, limit = 15) }

            val shows = showsD.await()
            val lits = litsD.await()
            val games = gamesD.await()
            val preds = predsD.await()
            val succs = succsD.await()
            val reviewsRes = reviewsD.await()
            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            _state.update { current ->
                if (current.studio?.id == sdkStudio.id) {
                    current.copy(
                        producedWorks = shows,
                        literatures = lits,
                        games = games,
                        predecessors = preds,
                        successors = succs,
                        reviews = reviews,
                        reviewsError = reviewsError,
                    )
                } else current
            }
        }
    }

    fun refreshReviews() {
        val id = _state.value.studio?.id ?: return
        viewModelScope.launch {
            when (val res = kurozoraKit.studio().getStudioReviews(id, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it.studio?.id == id) it.copy(reviews = res.data.data, reviewsError = null) else it
                }
                is Result.Error -> _state.update {
                    if (it.studio?.id == id) it.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)) else it
                }
            }
        }
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val previous = _state.value.reviews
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
        val id = _state.value.studio?.id ?: return null
        val res = if (reviewId.startsWith("rev-local-")) {
            kurozoraKit.studio().deleteStudioRating(id)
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
