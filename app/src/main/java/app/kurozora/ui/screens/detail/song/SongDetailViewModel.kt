package app.kurozora.ui.screens.detail.song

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
import kurozorakit.data.models.show.Show
import kurozorakit.shared.Result

/**
 * `SongDetailViewModel` hydrating live `Song`, live synced `SongLyric` tracks,
 * `As Heard On Anime` (`getSongShows`), `As Heard On Games` (`getSongGames`),
 * and live `Reviews` (`getSongReviews`, `voteReview`, `deleteReview`, `rateSong`).
 */
class SongDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow(SongDetailState())
    val state: StateFlow<SongDetailState> = _state.asStateFlow()

    private var lastRequestedId: String? = null

    fun fetchSongDetails(songId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh &&
            _state.value.song != null &&
            (_state.value.song?.id == songId || lastRequestedId == songId) &&
            !_state.value.isLoading
        ) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, isLyricsLoading = true, errorMessage = null) }
            val songRes = kurozoraKit.song().getSong(songId)
            val sdkSong = when (songRes) {
                is Result.Success -> songRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isLyricsLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(songRes.error)
                        )
                    }
                    return@launch
                }
            }
            if (sdkSong == null) {
                _state.update {
                    it.copy(isLoading = false, isLyricsLoading = false, errorMessage = strings.get(R.string.error_song_not_found))
                }
                return@launch
            }

            lastRequestedId = songId
            _state.update { it.copy(song = sdkSong, isLoading = false, errorMessage = null) }

            val lyricsD = async { kurozoraKit.song().getSongLyrics(sdkSong.id) }
            val showsD = async {
                val ids = (kurozoraKit.song().getSongShows(sdkSong.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val gamesD = async {
                val ids = (kurozoraKit.song().getSongGames(sdkSong.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.song().getSongReviews(sdkSong.id, limit = 15) }

            val lyricTracks = (lyricsD.await() as? Result.Success)?.data?.data.orEmpty()
            val relatedShows = showsD.await()
            val relatedGames = gamesD.await()
            val reviewsRes = reviewsD.await()
            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            _state.update { current ->
                if (current.song?.id == sdkSong.id) {
                    current.copy(
                        lyricsTracks = lyricTracks,
                        selectedLyricIndex = 0,
                        isLyricsLoading = false,
                        relatedShows = relatedShows,
                        relatedGames = relatedGames,
                        reviews = reviews,
                        reviewsError = reviewsError,
                    )
                } else current
            }
        }
    }

    fun selectLyricTrack(index: Int) {
        if (index in _state.value.lyricsTracks.indices) {
            _state.update { it.copy(selectedLyricIndex = index) }
        }
    }

    fun setMoreMenuOpen(open: Boolean) {
        _state.update { it.copy(isMoreMenuOpen = open) }
    }

    fun refreshReviews() {
        val songId = _state.value.song?.id ?: return
        viewModelScope.launch {
            when (val res = kurozoraKit.song().getSongReviews(songId, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it.song?.id == songId) it.copy(reviews = res.data.data, reviewsError = null) else it
                }
                is Result.Error -> _state.update {
                    if (it.song?.id == songId) it.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)) else it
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
        val songId = _state.value.song?.id ?: return null
        val res = if (reviewId.startsWith("rev-local-")) {
            kurozoraKit.song().deleteSongRating(songId)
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
