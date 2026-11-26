package app.kurozora.ui.screens.detail.studio

import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.studio.Studio

data class StudioDetailState(
    val studio: Studio? = null,
    val producedWorks: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
    val predecessors: List<Studio> = emptyList(),
    val successors: List<Studio> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val reviewsError: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
