package app.kurozora.ui.screens.detail.season

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.season.Season

enum class EpisodeSortOption(val label: String) {
    EPISODE_ASC("Episode # (Asc)"),
    EPISODE_DESC("Episode # (Desc)"),
    HIGHEST_RATED("Highest Rated"),
    AIR_DATE("Air Date"),
}

data class SeasonDetailState(
    val seasonId: String = "",
    val season: Season? = null,
    val episodePage: PagedState<Episode> = PagedState(),
    val hydratedEpisodes: Map<String, Episode> = emptyMap(),
    val loadingEpisodeIds: Set<String> = emptySet(),
    val selectedCanonFilter: String = "ALL",
    val hideFillers: Boolean = false,
    val sortOption: EpisodeSortOption = EpisodeSortOption.EPISODE_ASC,
    val isLoading: Boolean = false,
    val isMutatingWatchStatus: Boolean = false,
    val errorMessage: String? = null,
) {
    val episodeIds: List<String> get() = episodePage.ids
    val episodes: List<Episode> get() = episodeIds.mapNotNull { hydratedEpisodes[it] }
    val hasMore: Boolean get() = episodePage.hasMore
    val isLoadingMore: Boolean get() = episodePage.isLoadingMore
    val loadMoreError: String? get() = episodePage.loadMoreError
}
