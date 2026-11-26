package app.kurozora.ui.screens.charts

import app.kurozora.core.util.PagedState
import app.kurozora.ui.screens.explore.ItemType

enum class ChartTab(
    val routeKey: String,
    val label: String,
    val subtitle: String,
    val itemType: ItemType,
) {
    ANIME("anime", "Anime", "Top-ranked anime series & movies", ItemType.Show),
    MANGA("manga", "Manga", "Top-ranked manga & light novels", ItemType.Literature),
    GAMES("games", "Games", "Top-ranked video games", ItemType.Game),
    EPISODES("episodes", "Episodes", "Top-ranked anime episodes", ItemType.Episode),
    SONGS("songs", "Songs", "Top-ranked openings, endings & OSTs", ItemType.Song),
    CHARACTERS("characters", "Characters", "Most beloved characters", ItemType.Character),
    PEOPLE("people", "People", "Acclaimed voice actors & creators", ItemType.Person),
    STUDIOS("studios", "Studios", "Top animation & game studios", ItemType.Studio);

    companion object {
        fun fromRoute(routeKey: String?): ChartTab {
            val normalized = routeKey?.lowercase()?.trim()
            return entries.firstOrNull { it.routeKey == normalized } ?: ANIME
        }
    }
}

data class ChartsState(
    val activeTab: ChartTab = ChartTab.ANIME,
    val pages: Map<ChartTab, PagedState<Any>> = emptyMap(),
    val hydratedItems: Map<ChartTab, Map<String, Any>> = emptyMap(),
    val isRefreshing: Boolean = false,
) {
    val activePage: PagedState<Any>
        get() = pages[activeTab] ?: PagedState()

    val activeIds: List<String>
        get() = activePage.ids

    val activeHydrated: Map<String, Any>
        get() = hydratedItems[activeTab].orEmpty()

    val isLoading: Boolean get() = activePage.isLoading
    val isLoadingMore: Boolean get() = activePage.isLoadingMore
    val hasMore: Boolean get() = activePage.hasMore
    val errorMessage: String? get() = activePage.error
    val loadMoreError: String? get() = activePage.loadMoreError
}
