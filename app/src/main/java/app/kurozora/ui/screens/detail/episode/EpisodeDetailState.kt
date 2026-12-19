package app.kurozora.ui.screens.detail.episode

import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.episode.viewing.EpisodeViewing
import kurozorakit.data.models.language.Language
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.data.models.staff.Staff

data class EpisodeDetailState(
    val episode: Episode? = null,
    val parentShow: Show? = null,
    val upNext: Episode? = null,
    val previousEpisode: Episode? = null,
    val suggestions: List<Episode> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val isMutatingWatchStatus: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val cast: List<Cast> = emptyList(),
    val castLanguages: List<Language> = emptyList(),
    val selectedCastLanguage: String? = null,
    val isLoadingCast: Boolean = false,
    val staff: List<Staff> = emptyList(),
    /** The signed-in user's viewings of this episode, newest first; null until loaded. */
    val viewings: List<EpisodeViewing>? = null,
    val isLoadingViewings: Boolean = false,
    val isMutatingViewings: Boolean = false,
)
