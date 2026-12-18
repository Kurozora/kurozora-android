package app.kurozora.ui.screens.library

import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.cards.MediaCardViewMode
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show

enum class LibraryTab(val kind: KKLibrary.Kind) {
    Animes(KKLibrary.Kind.SHOWS),
    Mangas(KKLibrary.Kind.LITERATURES),
    Games(KKLibrary.Kind.GAMES),
}

data class LibraryState(
    val selectedKind: KKLibrary.Kind = KKLibrary.Kind.SHOWS,
    val selectedStatus: KKLibrary.Status = KKLibrary.Status.INPROGRESS,
    val sortType: KKLibrary.SortType = KKLibrary.SortType.NONE,
    val sortOption: KKLibrary.Option = KKLibrary.Option.ASCENDING,
    val query: String = "",
    val showsPage: PagedState<Show> = PagedState(),
    val literaturesPage: PagedState<Literature> = PagedState(),
    val gamesPage: PagedState<Game> = PagedState(),
    val mediaCard: MediaCardViewMode = MediaCardViewMode.Compact,
    val columnCount: Int = 3,
    val isRefreshing: Boolean = false,
    val actionError: String? = null,
    val isOffline: Boolean = false,
    val isSyncingLocal: Boolean = false,
    val pendingOutboxCount: Int = 0,
    val lastSyncedAtEpoch: Long? = null,
    val mediaTypeBreakdown: Map<String, Int> = emptyMap(),
    val importProcessedCount: Int? = null,
    val importTotalCount: Int? = null,
    val isServingLocalStore: Boolean = false,
) {
    val isSearchActive: Boolean get() = query.isNotBlank()
    val shows: List<Show> get() = showsPage.items
    val literatures: List<Literature> get() = literaturesPage.items
    val games: List<Game> get() = gamesPage.items

    val activePage: PagedState<*>
        get() = when (selectedKind) {
            KKLibrary.Kind.SHOWS -> showsPage
            KKLibrary.Kind.LITERATURES -> literaturesPage
            KKLibrary.Kind.GAMES -> gamesPage
        }

    val isLoading: Boolean get() = activePage.isLoading
    val isLoadingMore: Boolean get() = activePage.isLoadingMore
    val hasMore: Boolean get() = activePage.hasMore
    val errorMessage: String? get() = activePage.error
    val loadMoreError: String? get() = activePage.loadMoreError
}
