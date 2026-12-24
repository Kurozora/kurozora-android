package app.kurozora.ui.screens.detail.character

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
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

/**
 * `CharacterDetailViewModel` hydrating full cross-media appearances (`Anime`, `Manga`, `Games`),
 * `Voice Actors` (`People`), and live `Reviews` (`voteReview`, `deleteReview`, `rateCharacter`).
 */
class CharacterDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow(CharacterDetailState())
    val state: StateFlow<CharacterDetailState> = _state.asStateFlow()

    private var lastRequestedId: String? = null

    fun fetchCharacterDetails(characterId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh &&
            _state.value.character != null &&
            (_state.value.character?.id == characterId || lastRequestedId == characterId) &&
            !_state.value.isLoading
        ) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val charRes = kurozoraKit.character().getCharacter(characterId, forceRefresh = forceRefresh)
            val sdkChar = when (charRes) {
                is Result.Success -> charRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(charRes.error))
                    }
                    return@launch
                }
            }
            if (sdkChar == null) {
                _state.update { it.copy(isLoading = false, errorMessage = strings.get(R.string.error_character_not_found)) }
                return@launch
            }

            lastRequestedId = characterId
            _state.update { it.copy(character = sdkChar, isLoading = false, errorMessage = null) }

            val showsD = async {
                val ids = (kurozoraKit.character().getCharacterShows(sdkChar.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val litsD = async {
                val ids = (kurozoraKit.character().getCharacterLiteratures(sdkChar.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val episodesD = async {
                val ids = (kurozoraKit.character().getCharacterEpisodes(sdkChar.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val gamesD = async {
                val ids = (kurozoraKit.character().getCharacterGames(sdkChar.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val peopleD = async {
                val ids = (kurozoraKit.character().getCharacterPeople(sdkChar.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Person>(ItemType.Person, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.character().getCharacterReviews(sdkChar.id, limit = 15) }

            val shows = showsD.await()
            val lits = litsD.await()
            val games = gamesD.await()
            val episodes = episodesD.await()
            val people = peopleD.await()
            val reviewsRes = reviewsD.await()
            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            _state.update { current ->
                if (current.character?.id == sdkChar.id) {
                    current.copy(
                        appearances = shows,
                        literatures = lits,
                        games = games,
                        episodes = episodes,
                        people = people,
                        reviews = reviews,
                        reviewsError = reviewsError,
                    )
                } else current
            }
        }
    }

    fun refreshReviews() {
        val id = _state.value.character?.id ?: return
        viewModelScope.launch {
            when (val res = kurozoraKit.character().getCharacterReviews(id, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it.character?.id == id) it.copy(reviews = res.data.data, reviewsError = null) else it
                }
                is Result.Error -> _state.update {
                    if (it.character?.id == id) it.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)) else it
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
        val id = _state.value.character?.id ?: return null
        val res = if (reviewId.startsWith("rev-local-")) {
            kurozoraKit.character().deleteCharacterRating(id)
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
