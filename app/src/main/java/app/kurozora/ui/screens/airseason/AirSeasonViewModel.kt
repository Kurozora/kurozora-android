package app.kurozora.ui.screens.airseason

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.SeasonOfYear
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

data class AirSeasonGroup(
    val formatName: String,
    val showIds: Set<String> = emptySet(),
    val literatureIds: Set<String> = emptySet(),
    val gameIds: Set<String> = emptySet(),
) {
    val count: Int get() = showIds.size + literatureIds.size + gameIds.size
}

data class AirSeasonState(
    val mediaType: String = "anime",
    val year: Int = currentCalendarYear(),
    val season: SeasonOfYear = currentCalendarSeason(),
    val selectedFormat: String = "All",
    val formatGroups: List<AirSeasonGroup> = emptyList(),
    val shows: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
    val page: PagedState<Any> = PagedState(),
    val isRefreshing: Boolean = false,
    val error: String? = null,
) {
    val isLoading: Boolean get() = page.isLoading
    val isLoadingMore: Boolean get() = page.isLoadingMore
    val hasMore: Boolean get() = page.hasMore
    val loadMoreError: String? get() = page.loadMoreError

    val filteredShows: List<Show>
        get() {
            if (selectedFormat == "All") return shows
            val allowed = formatGroups.firstOrNull { it.formatName == selectedFormat }?.showIds ?: return shows
            return shows.filter { it.id in allowed }
        }

    val filteredLiteratures: List<Literature>
        get() {
            if (selectedFormat == "All") return literatures
            val allowed = formatGroups.firstOrNull { it.formatName == selectedFormat }?.literatureIds ?: return literatures
            return literatures.filter { it.id in allowed }
        }

    val filteredGames: List<Game>
        get() {
            if (selectedFormat == "All") return games
            val allowed = formatGroups.firstOrNull { it.formatName == selectedFormat }?.gameIds ?: return games
            return games.filter { it.id in allowed }
        }

    /**
     * Live Kurozora API v1 `/v1/manga/seasons` and `/v1/games/seasons` return items under
     * `relationships.shows` in JSON when `literatures`/`games` is omitted. This helper resolves
     * the effective item count across both direct and `shows`-keyed seasonal payloads.
     */
    val activeItemCount: Int
        get() = when (mediaType) {
            "manga" -> if (literatures.isNotEmpty()) filteredLiteratures.size else filteredShows.size
            "games" -> if (games.isNotEmpty()) filteredGames.size else filteredShows.size
            else -> filteredShows.size
        }

    companion object {
        fun currentCalendarYear(): Int =
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year

        fun currentCalendarSeason(): SeasonOfYear {
            val month = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).monthNumber
            return when (month) {
                in 1..3 -> SeasonOfYear.WINTER
                in 4..6 -> SeasonOfYear.SPRING
                in 7..9 -> SeasonOfYear.SUMMER
                else -> SeasonOfYear.FALL
            }
        }
    }
}

/**
 * `AirSeasonViewModel` powering the seasonal Anime / Manga / Games lineup via `kurozoraKit.airSeason()`.
 */
class AirSeasonViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(AirSeasonState())
    val state: StateFlow<AirSeasonState> = _state.asStateFlow()

    private var fetchJob: Job? = null
    private var lastRequestKey: String? = null
    private var highestTargetYear: Int = AirSeasonState.currentCalendarYear() + 1

    val availableYears: List<Int>
        get() = (maxOf(AirSeasonState.currentCalendarYear() + 1, highestTargetYear, _state.value.year) downTo 1960).toList()

    fun ensureLoaded(
        mediaType: String = "anime",
        year: Int? = null,
        season: SeasonOfYear? = null,
    ) {
        val targetMedia = normalizeMediaType(mediaType)
        val targetYear = (year ?: _state.value.year).coerceAtLeast(1960)
        highestTargetYear = maxOf(highestTargetYear, targetYear)
        val targetSeason = season ?: _state.value.season
        val key = "$targetMedia:$targetYear:${targetSeason.name}"
        if (lastRequestKey == key && (_state.value.activeItemCount > 0 || _state.value.isLoading)) {
            return
        }
        fetchAirSeason(targetMedia, targetYear, targetSeason, forceRefresh = true)
    }

    fun selectMediaType(mediaType: String) {
        val normalized = normalizeMediaType(mediaType)
        val s = _state.value
        if (s.mediaType == normalized && s.activeItemCount > 0) return
        fetchAirSeason(normalized, s.year, s.season, forceRefresh = true)
    }

    fun selectSeason(season: SeasonOfYear) {
        val s = _state.value
        if (s.season == season && s.activeItemCount > 0) return
        fetchAirSeason(s.mediaType, s.year, season, forceRefresh = true)
    }

    fun selectYear(year: Int) {
        val clamped = year.coerceAtLeast(1960)
        highestTargetYear = maxOf(highestTargetYear, clamped)
        val s = _state.value
        if (s.year == clamped && s.activeItemCount > 0) return
        fetchAirSeason(s.mediaType, clamped, s.season, forceRefresh = true)
    }

    fun stepSeason(delta: Int) {
        val s = _state.value
        val seasons = SeasonOfYear.entries
        val totalIndex = s.year * 4 + seasons.indexOf(s.season) + delta
        val maxAllowedYear = maxOf(AirSeasonState.currentCalendarYear() + 2, highestTargetYear, s.year + 1)
        val nextYear = (totalIndex / 4).coerceIn(1960, maxAllowedYear)
        highestTargetYear = maxOf(highestTargetYear, nextYear)
        val nextSeasonIndex = ((totalIndex % 4) + 4) % 4
        fetchAirSeason(s.mediaType, nextYear, seasons[nextSeasonIndex], forceRefresh = true)
    }

    fun selectFormat(formatName: String) {
        _state.update { it.copy(selectedFormat = formatName) }
    }

    fun refresh() {
        val s = _state.value
        fetchAirSeason(s.mediaType, s.year, s.season, forceRefresh = true, isRefresh = true)
    }

    fun loadMore() {
        val current = _state.value
        if (current.page.isLoading || current.page.isLoadingMore || current.page.nextUrl.isNullOrBlank()) {
            return
        }
        // Currently AirSeasonRepository returns the complete seasonal lineup in one page;
        // guarded cleanly so concurrent calls are never dispatched.
    }

    fun fetchAirSeason(mediaType: String, year: String, season: String) {
        val parsedYear = year.toIntOrNull() ?: AirSeasonState.currentCalendarYear()
        val parsedSeason = parseSeason(season)
        fetchAirSeason(normalizeMediaType(mediaType), parsedYear, parsedSeason, forceRefresh = true)
    }

    fun fetchAirSeason(
        mediaType: String,
        year: Int,
        season: SeasonOfYear,
        forceRefresh: Boolean = false,
        isRefresh: Boolean = false,
    ) {
        val normalizedMedia = normalizeMediaType(mediaType)
        val safeYear = year.coerceAtLeast(1960)
        highestTargetYear = maxOf(highestTargetYear, safeYear)
        val key = "$normalizedMedia:$safeYear:${season.name}"
        if (!forceRefresh && lastRequestKey == key && _state.value.activeItemCount > 0) return
        lastRequestKey = key

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    mediaType = normalizedMedia,
                    year = safeYear,
                    season = season,
                    selectedFormat = if (isRefresh) it.selectedFormat else "All",
                    page = it.page.startInitialLoad(clearExisting = !isRefresh),
                    isRefreshing = isRefresh,
                    error = null,
                )
            }

            val result = when (normalizedMedia) {
                "manga" -> kurozoraKit.airSeason().getMangaSeason(safeYear.toString(), season)
                "games" -> kurozoraKit.airSeason().getGameSeason(safeYear.toString(), season)
                else -> kurozoraKit.airSeason().getAnimeSeason(safeYear.toString(), season)
            }

            when (result) {
                is Result.Success -> {
                    val sections = result.data.data
                    val shows = sections.flatMap { it.relationships.shows?.data.orEmpty() }.distinctBy { it.id }
                    val literatures = sections.flatMap { it.relationships.literatures?.data.orEmpty() }.distinctBy { it.id }
                    val games = sections.flatMap { it.relationships.games?.data.orEmpty() }.distinctBy { it.id }

                    val groups = sections.mapNotNull { sec ->
                        val name = sec.attributes.type.name.ifBlank { "Other" }
                        val sIds = sec.relationships.shows?.data?.map { it.id }?.toSet().orEmpty()
                        val lIds = sec.relationships.literatures?.data?.map { it.id }?.toSet().orEmpty()
                        val gIds = sec.relationships.games?.data?.map { it.id }?.toSet().orEmpty()
                        val group = AirSeasonGroup(
                            formatName = name,
                            showIds = sIds,
                            literatureIds = lIds,
                            gameIds = gIds,
                        )
                        if (group.count > 0) group else null
                    }

                    val activeList: List<Any> = when (normalizedMedia) {
                        "manga" -> if (literatures.isNotEmpty()) literatures.map { it as Any } else shows.map { it as Any }
                        "games" -> if (games.isNotEmpty()) games.map { it as Any } else shows.map { it as Any }
                        else -> shows.map { it as Any }
                    }
                    val nextCursor = result.data.next

                    _state.update {
                        it.copy(
                            shows = shows,
                            literatures = literatures,
                            games = games,
                            formatGroups = groups,
                            page = it.page.replaceItems(activeList, nextCursor) { item ->
                                when (item) {
                                    is Show -> item.id
                                    is Literature -> item.id
                                    is Game -> item.id
                                    else -> item.hashCode().toString()
                                }
                            },
                            isRefreshing = false,
                            error = null,
                        )
                    }
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(result.error)
                    _state.update {
                        it.copy(
                            shows = if (isRefresh) it.shows else emptyList(),
                            literatures = if (isRefresh) it.literatures else emptyList(),
                            games = if (isRefresh) it.games else emptyList(),
                            formatGroups = if (isRefresh) it.formatGroups else emptyList(),
                            page = it.page.withInitialError(msg, offline = result.error is KurozoraError.OfflineError),
                            isRefreshing = false,
                            error = msg,
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun normalizeMediaType(raw: String?): String = when (raw?.lowercase()) {
            "manga", "literature", "literatures" -> "manga"
            "game", "games" -> "games"
            else -> "anime"
        }

        fun parseSeason(raw: String?): SeasonOfYear = when (raw?.lowercase()?.trim()) {
            "winter", "0" -> SeasonOfYear.WINTER
            "spring", "1" -> SeasonOfYear.SPRING
            "summer", "2" -> SeasonOfYear.SUMMER
            "fall", "autumn", "3" -> SeasonOfYear.FALL
            else -> AirSeasonState.currentCalendarSeason()
        }
    }
}
