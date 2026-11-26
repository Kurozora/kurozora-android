package app.kurozora.ui.screens.detail.song

import kurozorakit.data.models.game.Game
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.song.lyric.SongLyric

data class SongDetailState(
    val song: Song? = null,
    val lyricsTracks: List<SongLyric> = emptyList(),
    val selectedLyricIndex: Int = 0,
    val isLyricsLoading: Boolean = false,
    val relatedShows: List<Show> = emptyList(),
    val relatedGames: List<Game> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val isMoreMenuOpen: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val lyrics: SongLyric?
        get() = lyricsTracks.getOrNull(selectedLyricIndex) ?: lyricsTracks.firstOrNull()
}
