package app.kurozora.ui.screens.detail.episode

import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show

data class EpisodeDetailState(
    val episode: Episode? = null,
    val parentShow: Show? = null,
    val upNext: Episode? = null,
    val previousEpisode: Episode? = null,
    val suggestions: List<Episode> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val isVideoPlaying: Boolean = false,
    val isMutatingWatchStatus: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
