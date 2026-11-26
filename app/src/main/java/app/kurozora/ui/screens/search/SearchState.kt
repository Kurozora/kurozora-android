package app.kurozora.ui.screens.search

import app.kurozora.core.util.PagedState
import app.kurozora.ui.screens.search.filters.SearchFilterSet
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User

/**
 * All search tabs supported across Global Search (`All` + all 9 [KKSearchType] entities)
 * and catalog browse indexes.
 */
enum class SearchTab(
    val label: String,
    val searchType: KKSearchType?,
) {
    ALL("All", null),
    SHOWS("Anime", KKSearchType.shows),
    LITERATURES("Manga", KKSearchType.literatures),
    GAMES("Games", KKSearchType.games),
    EPISODES("Episodes", KKSearchType.episodes),
    SONGS("Songs", KKSearchType.songs),
    CHARACTERS("Characters", KKSearchType.characters),
    PEOPLE("People", KKSearchType.people),
    STUDIOS("Studios", KKSearchType.studios),
    USERS("Users", KKSearchType.users);

    companion object {
        val allEntityTypes: List<KKSearchType> = listOf(
            KKSearchType.shows,
            KKSearchType.literatures,
            KKSearchType.games,
            KKSearchType.episodes,
            KKSearchType.songs,
            KKSearchType.characters,
            KKSearchType.people,
            KKSearchType.studios,
            KKSearchType.users,
        )

        val libraryEntityTypes: List<KKSearchType> = listOf(
            KKSearchType.shows,
            KKSearchType.literatures,
            KKSearchType.games,
        )

        val globalTabs: List<SearchTab> = listOf(
            ALL,
            SHOWS,
            LITERATURES,
            GAMES,
            EPISODES,
            SONGS,
            CHARACTERS,
            PEOPLE,
            STUDIOS,
            USERS,
        )

        val libraryTabs: List<SearchTab> = listOf(
            ALL,
            SHOWS,
            LITERATURES,
            GAMES,
        )

        fun forSearchType(type: KKSearchType): SearchTab = when (type) {
            KKSearchType.shows -> SHOWS
            KKSearchType.literatures -> LITERATURES
            KKSearchType.games -> GAMES
            KKSearchType.episodes -> EPISODES
            KKSearchType.songs -> SONGS
            KKSearchType.characters -> CHARACTERS
            KKSearchType.people -> PEOPLE
            KKSearchType.studios -> STUDIOS
            KKSearchType.users -> USERS
        }

        fun forCatalogType(catalogType: String): SearchTab? = when (catalogType.lowercase()) {
            "anime", "shows" -> SHOWS
            "manga", "literatures" -> LITERATURES
            "games" -> GAMES
            "episodes" -> EPISODES
            "songs" -> SONGS
            "characters" -> CHARACTERS
            "people" -> PEOPLE
            "studios" -> STUDIOS
            "users" -> USERS
            else -> null
        }
    }
}

enum class SearchSortOption(val label: String) {
    RELEVANCE("Relevance"),
    TITLE_ASC("Title: A-Z"),
    TITLE_DESC("Title: Z-A"),
    RATING_DESC("Rating: High-Low"),
}

data class SearchState(
    val catalogType: String = "search",
    val title: String = "Search Kurozora",
    val subtitle: String? = null,
    val query: String = "",
    val scope: KKSearchScope = KKSearchScope.kurozora,
    val availableTabs: List<SearchTab> = SearchTab.globalTabs,
    val selectedTabIndex: Int = 0,
    val isAuthenticated: Boolean = false,
    val requiresAuthForLibraryScope: Boolean = false,
    // Suggestions & Recent Searches
    val suggestions: List<String> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val showSuggestions: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    // Server Filters & Sort
    val appliedFilters: SearchFilterSet = SearchFilterSet(),
    val draftFilters: SearchFilterSet = SearchFilterSet(),
    val isFilterSheetOpen: Boolean = false,
    val isSortPanelOpen: Boolean = false,
    val selectedSort: SearchSortOption = SearchSortOption.RELEVANCE,
    // Independent per-type cursor pagination state
    val pages: Map<KKSearchType, PagedState<String>> = emptyMap(),
    // Hydrated caches for O(1) lookup inside Lazy grids/lists
    val showsById: Map<String, Show> = emptyMap(),
    val literaturesById: Map<String, Literature> = emptyMap(),
    val gamesById: Map<String, Game> = emptyMap(),
    val episodesById: Map<String, Episode> = emptyMap(),
    val songsById: Map<String, Song> = emptyMap(),
    val charactersById: Map<String, Character> = emptyMap(),
    val peopleById: Map<String, Person> = emptyMap(),
    val studiosById: Map<String, Studio> = emptyMap(),
    val usersById: Map<String, User> = emptyMap(),
    // Ordered hydrated lists (kept in sync with pages + sort option)
    val shows: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val songs: List<Song> = emptyList(),
    val characters: List<Character> = emptyList(),
    val people: List<Person> = emptyList(),
    val studios: List<Studio> = emptyList(),
    val users: List<User> = emptyList(),
    // Static catalog browse lists (/genres, /themes)
    val genres: List<Genre> = emptyList(),
    val themes: List<Theme> = emptyList(),
    // Global loading/error flags
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val hasExecutedSearch: Boolean = false,
) {
    val safeTabIndex: Int
        get() = if (availableTabs.isEmpty()) 0 else selectedTabIndex.coerceIn(0, availableTabs.lastIndex)

    val selectedTab: SearchTab
        get() = availableTabs.getOrElse(safeTabIndex) { SearchTab.ALL }

    val activeSearchType: KKSearchType?
        get() = selectedTab.searchType

    val isGlobalSearchMode: Boolean
        get() = catalogType == "search"

    val isStaticTaxonomyCatalog: Boolean
        get() = catalogType == "genres" || catalogType == "themes"

    val activeFilterCount: Int
        get() = appliedFilters.activeCountFor(
            type = activeSearchType,
            forLibrary = scope == KKSearchScope.library
        )

    val supportsFiltersForActiveTab: Boolean
        get() = !isStaticTaxonomyCatalog &&
            (activeSearchType == null || appliedFilters.supportsServerFilters(activeSearchType))

    fun pageFor(type: KKSearchType): PagedState<String> = pages[type] ?: PagedState()

    val activePage: PagedState<String>
        get() = activeSearchType?.let { pageFor(it) } ?: PagedState()

    val hasAnySearchIds: Boolean
        get() = pages.values.any { it.ids.isNotEmpty() }

    val hasAnyResults: Boolean
        get() = when {
            catalogType == "genres" -> genres.isNotEmpty()
            catalogType == "themes" -> themes.isNotEmpty()
            activeSearchType != null -> pageFor(activeSearchType!!).ids.isNotEmpty()
            else -> hasAnySearchIds
        }
}
