package app.kurozora.ui.screens.trailers

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.video.Video

/**
 * Currently active anime trailer displayed in the top [InAppTrailerPlayer] on [TrailersScreen].
 */
data class SelectedTrailer(
    val id: String,
    val videoId: String?,
    val videoUrl: String?,
    val title: String,
    val trailerType: String = "Official Trailer",
    val isSub: Boolean = false,
    val isDub: Boolean = false,
    val viewCount: Int = 0,
    val thumbnailUrl: String? = null,
    val showId: String? = null,
)

/**
 * UI state for [TrailersScreen] & [TrailersViewModel].
 */
data class TrailersState(
    val selectedTrailer: SelectedTrailer? = null,
    val trailersPage: PagedState<Video> = PagedState(),
    val hydratedShows: Map<String, Show> = emptyMap(),
    val isHydratingShows: Boolean = false,
    val isRefreshing: Boolean = false,
)
