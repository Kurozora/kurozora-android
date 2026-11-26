package app.kurozora.ui.screens.recap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.recap.item.RecapItem
import kurozorakit.data.models.recap.stat.RecapStat
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.shared.Result
import java.time.LocalDate

/**
 * `RecapItemViewModel` wired directly to `kurozorakit-android` (`user().getMyRecaps`,
 * `user().getMyRecapDetails`, `user().getMyRecapStats`) and `ItemBatchFetcher` for
 * hydrating recap relationships. Strictly uses real dates and live API data with zero fake fallbacks.
 */
class RecapItemViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val itemBatchFetcher: ItemBatchFetcher? = null,
) : ViewModel() {
    private val fetcher: ItemBatchFetcher by lazy { itemBatchFetcher ?: ItemBatchFetcher(kurozoraKit) }

    private val _state = MutableStateFlow(RecapItemState())
    val state: StateFlow<RecapItemState> = _state.asStateFlow()

    private var detailsJob: Job? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun setArchiveMode(archive: Boolean) {
        _state.update {
            it.copy(
                isArchiveMode = archive,
                showingArchiveGrid = archive && it.initialYearParam == null,
            )
        }
    }

    fun fetchRecaps() {
        val current = _state.value
        loadRecaps(
            isArchiveMode = current.isArchiveMode,
            initialYear = current.initialYearParam,
            initialMonth = current.initialMonthParam,
            forceRefresh = true,
        )
    }

    fun loadRecaps(
        isArchiveMode: Boolean = false,
        initialYear: Int? = null,
        initialMonth: Int? = null,
        forceRefresh: Boolean = false,
    ) {
        val showArchive = isArchiveMode && initialYear == null
        _state.update {
            it.copy(
                isArchiveMode = isArchiveMode,
                initialYearParam = initialYear,
                initialMonthParam = initialMonth,
                showingArchiveGrid = showArchive,
            )
        }

        if (!hasSession()) {
            detailsJob?.cancel()
            _state.update {
                it.copy(
                    recaps = emptyList(),
                    selectedRecap = null,
                    selectedYear = null,
                    selectedMonth = null,
                    recapItems = emptyList(),
                    recapStats = emptyList(),
                    showingArchiveGrid = false,
                    isLoading = false,
                    isLoadingDetails = false,
                    errorMessage = null,
                )
            }
            return
        }

        val cached = _state.value.recaps
        if (!forceRefresh && cached.isNotEmpty()) {
            if (initialYear != null) {
                val target = resolveInitialRecap(
                    recaps = cached,
                    initialYear = initialYear,
                    initialMonth = initialMonth,
                    previousSelected = null,
                )
                if (target != null && target.id != _state.value.selectedRecap?.id) {
                    selectRecap(target)
                } else {
                    _state.update { it.copy(showingArchiveGrid = false) }
                }
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val recapsRes = kurozoraKit.user().getMyRecaps()) {
                is Result.Success -> {
                    val sortedRecaps = recapsRes.data.data.sortedWith(
                        compareByDescending<Recap> { it.attributes.year }
                            .thenByDescending { it.attributes.month }
                    )
                    val initialSelected = resolveInitialRecap(
                        recaps = sortedRecaps,
                        initialYear = initialYear,
                        initialMonth = initialMonth,
                        previousSelected = if (initialYear == null) _state.value.selectedRecap else null,
                    )

                    _state.update {
                        it.copy(
                            recaps = sortedRecaps,
                            selectedRecap = initialSelected,
                            selectedYear = initialSelected?.attributes?.year,
                            selectedMonth = initialSelected?.attributes?.month,
                            showingArchiveGrid = showArchive && sortedRecaps.isNotEmpty(),
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                    if (initialSelected != null) {
                        loadRecapPeriod(initialSelected)
                    } else {
                        _state.update {
                            it.copy(
                                recapItems = emptyList(),
                                recapStats = emptyList(),
                                isLoadingDetails = false,
                            )
                        }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            recaps = emptyList(),
                            selectedRecap = null,
                            selectedYear = null,
                            selectedMonth = null,
                            recapItems = emptyList(),
                            recapStats = emptyList(),
                            showingArchiveGrid = false,
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(recapsRes.error),
                        )
                    }
                }
            }
        }
    }

    fun selectRecap(recap: Recap) {
        _state.update {
            it.copy(
                selectedRecap = recap,
                selectedYear = recap.attributes.year,
                selectedMonth = recap.attributes.month,
                showingArchiveGrid = false,
                detailsErrorMessage = null,
            )
        }
        loadRecapPeriod(recap)
    }

    fun selectYear(year: Int) {
        val target = pickBestRecapForYear(
            year = year,
            recaps = _state.value.recaps,
            currentYear = LocalDate.now().year,
        )
        if (target != null) {
            selectRecap(target)
        } else {
            _state.update { it.copy(selectedYear = year) }
        }
    }

    fun openRecapFromArchive(recap: Recap) {
        selectRecap(recap)
    }

    fun showArchiveGrid() {
        if (_state.value.recaps.isNotEmpty()) {
            _state.update { it.copy(showingArchiveGrid = true) }
        }
    }

    private fun resolveInitialRecap(
        recaps: List<Recap>,
        initialYear: Int?,
        initialMonth: Int?,
        previousSelected: Recap?,
    ): Recap? {
        if (recaps.isEmpty()) return null
        val currentYear = LocalDate.now().year

        if (initialYear != null) {
            val requestedMonth = initialMonth ?: 0
            val exact = recaps.firstOrNull {
                it.attributes.year == initialYear && it.attributes.month == requestedMonth
            }
            if (exact != null) return exact

            val sameYear = pickBestRecapForYear(initialYear, recaps, currentYear)
            if (sameYear != null) return sameYear
        }

        if (previousSelected != null) {
            recaps.firstOrNull { it.id == previousSelected.id }?.let { return it }
        }

        val latestYear = recaps.maxOf { it.attributes.year }
        return pickBestRecapForYear(latestYear, recaps, currentYear) ?: recaps.firstOrNull()
    }

    private fun pickBestRecapForYear(
        year: Int,
        recaps: List<Recap>,
        currentYear: Int,
    ): Recap? {
        val forYear = recaps.filter { it.attributes.year == year }
        if (forYear.isEmpty()) return null
        return if (year < currentYear) {
            forYear.firstOrNull { it.attributes.month == 0 }
                ?: forYear.maxByOrNull { it.attributes.month }
        } else {
            forYear.filter { it.attributes.month in 1..12 }.maxByOrNull { it.attributes.month }
                ?: forYear.firstOrNull { it.attributes.month == 0 }
                ?: forYear.firstOrNull()
        }
    }

    private fun loadRecapPeriod(recap: Recap) {
        if (!hasSession()) return
        val yearStr = recap.attributes.year.toString()
        val monthStr = recap.attributes.month.toString()

        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingDetails = true, detailsErrorMessage = null) }
            coroutineScope {
                val itemsDeferred = async { kurozoraKit.user().getMyRecapDetails(yearStr, monthStr) }
                val statsDeferred = async { kurozoraKit.user().getMyRecapStats(yearStr, monthStr) }

                val itemsRes = itemsDeferred.await()
                val statsRes = statsDeferred.await()

                val items = (itemsRes as? Result.Success)?.data?.data.orEmpty()
                val stats = (statsRes as? Result.Success)?.data?.data.orEmpty()
                val err = when {
                    itemsRes is Result.Error && statsRes is Result.Error ->
                        ErrorMessageProvider.getMessage(itemsRes.error)
                    else -> null
                }

                _state.update {
                    it.copy(
                        recapItems = items,
                        recapStats = stats,
                        isLoadingDetails = false,
                        detailsErrorMessage = err,
                    )
                }

                if (items.isNotEmpty() || stats.isNotEmpty()) {
                    hydrateRecapEntities(items, stats)
                }
            }
        }
    }

    private suspend fun hydrateRecapEntities(
        items: List<RecapItem>,
        stats: List<RecapStat>,
    ) = coroutineScope {
        val showIds = buildSet {
            items.forEach { item ->
                item.relationships?.shows?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.shows?.data?.forEach { add(it.id) } }
            }
            stats.forEach { st -> st.relationships?.shows?.data?.forEach { add(it.id) } }
        }.toList()

        val litIds = buildSet {
            items.forEach { item ->
                item.relationships?.literatures?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.literatures?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val gameIds = buildSet {
            items.forEach { item ->
                item.relationships?.games?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.games?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val genreIds = buildSet {
            items.forEach { item ->
                item.relationships?.genres?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.genres?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val themeIds = buildSet {
            items.forEach { item ->
                item.relationships?.themes?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.themes?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val studioIds = buildSet {
            items.forEach { item ->
                item.relationships?.studios?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.studios?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val charIds = buildSet {
            items.forEach { item ->
                item.relationships?.characters?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.characters?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val personIds = buildSet {
            items.forEach { item ->
                item.relationships?.people?.data?.forEach { add(it.id) }
                item.relationships?.items?.data?.forEach { e -> e.relationships?.people?.data?.forEach { add(it.id) } }
            }
        }.toList()

        val showsDef = async { if (showIds.isNotEmpty()) fetcher.fetchTyped<Show>(ItemType.Show, showIds) else emptyMap() }
        val litsDef = async { if (litIds.isNotEmpty()) fetcher.fetchTyped<Literature>(ItemType.Literature, litIds) else emptyMap() }
        val gamesDef = async { if (gameIds.isNotEmpty()) fetcher.fetchTyped<Game>(ItemType.Game, gameIds) else emptyMap() }
        val genresDef = async { if (genreIds.isNotEmpty()) fetcher.fetchTyped<Genre>(ItemType.Genre, genreIds) else emptyMap() }
        val themesDef = async { if (themeIds.isNotEmpty()) fetcher.fetchTyped<Theme>(ItemType.Theme, themeIds) else emptyMap() }
        val studiosDef = async { if (studioIds.isNotEmpty()) fetcher.fetchTyped<Studio>(ItemType.Studio, studioIds) else emptyMap() }
        val charsDef = async { if (charIds.isNotEmpty()) fetcher.fetchTyped<Character>(ItemType.Character, charIds) else emptyMap() }
        val peopleDef = async { if (personIds.isNotEmpty()) fetcher.fetchTyped<Person>(ItemType.Person, personIds) else emptyMap() }

        _state.update { s ->
            s.copy(
                hydratedShows = s.hydratedShows + showsDef.await(),
                hydratedLiteratures = s.hydratedLiteratures + litsDef.await(),
                hydratedGames = s.hydratedGames + gamesDef.await(),
                hydratedGenres = s.hydratedGenres + genresDef.await(),
                hydratedThemes = s.hydratedThemes + themesDef.await(),
                hydratedStudios = s.hydratedStudios + studiosDef.await(),
                hydratedCharacters = s.hydratedCharacters + charsDef.await(),
                hydratedPeople = s.hydratedPeople + peopleDef.await(),
            )
        }
    }
}
