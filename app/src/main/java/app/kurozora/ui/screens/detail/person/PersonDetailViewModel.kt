package app.kurozora.ui.screens.detail.person

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import kurozorakit.data.models.episode.Episode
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
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

/**
 * `PersonDetailViewModel` hydrating `Voiced Characters`, `Anime`, `Manga`, `Games`,
 * and live `Reviews` (`voteReview`, `deleteReview`, `ratePerson`).
 */
class PersonDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow(PersonDetailState())
    val state: StateFlow<PersonDetailState> = _state.asStateFlow()

    private var lastRequestedId: String? = null

    fun fetchPersonDetails(personId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh &&
            _state.value.person != null &&
            (_state.value.person?.id == personId || lastRequestedId == personId) &&
            !_state.value.isLoading
        ) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val personRes = kurozoraKit.people().getPerson(personId)
            val sdkPerson = when (personRes) {
                is Result.Success -> personRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(personRes.error))
                    }
                    return@launch
                }
            }
            if (sdkPerson == null) {
                _state.update { it.copy(isLoading = false, errorMessage = strings.get(R.string.error_person_not_found)) }
                return@launch
            }

            lastRequestedId = personId
            _state.update { it.copy(person = sdkPerson, isLoading = false, errorMessage = null) }

            val charsD = async {
                val ids = (kurozoraKit.people().getPersonCharacters(sdkPerson.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Character>(ItemType.Character, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val showsD = async {
                val ids = (kurozoraKit.people().getPersonShows(sdkPerson.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val litsD = async {
                val ids = (kurozoraKit.people().getPersonLiteratures(sdkPerson.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val episodesD = async {
                val ids = (kurozoraKit.people().getPersonEpisodes(sdkPerson.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val gamesD = async {
                val ids = (kurozoraKit.people().getPersonGames(sdkPerson.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.people().getPersonReviews(sdkPerson.id, limit = 15) }

            val chars = charsD.await()
            val shows = showsD.await()
            val lits = litsD.await()
            val games = gamesD.await()
            val episodes = episodesD.await()
            val reviewsRes = reviewsD.await()
            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            _state.update { current ->
                if (current.person?.id == sdkPerson.id) {
                    current.copy(
                        voicedCharacters = chars,
                        shows = shows,
                        literatures = lits,
                        games = games,
                        episodes = episodes,
                        reviews = reviews,
                        reviewsError = reviewsError,
                    )
                } else current
            }
        }
    }

    fun refreshReviews() {
        val id = _state.value.person?.id ?: return
        viewModelScope.launch {
            when (val res = kurozoraKit.people().getPersonReviews(id, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it.person?.id == id) it.copy(reviews = res.data.data, reviewsError = null) else it
                }
                is Result.Error -> _state.update {
                    if (it.person?.id == id) it.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)) else it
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
        val id = _state.value.person?.id ?: return null
        val res = if (reviewId.startsWith("rev-local-")) {
            kurozoraKit.people().deletePersonRating(id)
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
