package app.kurozora.ui.screens.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.ExploreSnapshot
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.explore.ExploreCategory
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.theme.Theme
import kurozorakit.shared.Result
import kurozorakit.shared.logging.KurozoraLogger

/**
 * `ExploreViewModel` loading real `ExploreCategory` shelves directly from `kurozoraKit.explore()`.
 *
 * Uses a non-cancelling debounced batch hydration queue:
 * - [debounceJob] only delays batch dispatch; once flushed, each batch runs in its own independent
 *   job in [activeBatchJobs] tracked by [inFlightKeys] so fast scrolling never drops in-flight loads.
 */
class ExploreViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreState())
    val uiState: StateFlow<ExploreState> = _uiState.asStateFlow()

    private val batchLock = Any()
    private val pendingBatch = mutableMapOf<ItemType, MutableList<Pair<String, String>>>()
    private val inFlightKeys = mutableSetOf<String>()
    private val activeBatchJobs = mutableSetOf<Job>()
    private var debounceJob: Job? = null
    private var snapshotPersistJob: Job? = null
    private var exploreLoadJob: Job? = null
    private var lastLoadedKey: String? = null

    init {
        fetchExplore()
        if (offlineSyncCoordinator != null) {
            viewModelScope.launch {
                offlineSyncCoordinator.syncCompletedEvents.collect { syncedCount ->
                    if (syncedCount > 0) {
                        refresh()
                    }
                }
            }
        }
    }

    private fun activeScope(): String =
        LocalSnapshotCache.scopeForAccount(accountManager?.activeAccount?.value?.id)

    private fun buildCategoryMaps(
        categories: List<ExploreCategory>,
        featuredShows: List<Show> = emptyList(),
        cachedSnapshot: ExploreSnapshot? = null,
    ): Pair<Map<String, List<String>>, Map<String, Map<String, Any>>> {
        val identitiesMap = linkedMapOf<String, List<String>>()
        val initialItemsMap = linkedMapOf<String, Map<String, Any>>()

        val showsById = cachedSnapshot?.cachedShows?.associateBy { it.id }.orEmpty()
        val literaturesById = cachedSnapshot?.cachedLiteratures?.associateBy { it.id }.orEmpty()
        val gamesById = cachedSnapshot?.cachedGames?.associateBy { it.id }.orEmpty()
        val episodesById = cachedSnapshot?.cachedEpisodes?.associateBy { it.id }.orEmpty()
        val charactersById = cachedSnapshot?.cachedCharacters?.associateBy { it.id }.orEmpty()
        val peopleById = cachedSnapshot?.cachedPeople?.associateBy { it.id }.orEmpty()
        val genresById = cachedSnapshot?.cachedGenres?.associateBy { it.id }.orEmpty()
        val themesById = cachedSnapshot?.cachedThemes?.associateBy { it.id }.orEmpty()

        categories.forEach { cat ->
            val rel = cat.relationships
            val ids = buildList {
                rel?.shows?.data?.forEach { add(it.id) }
                rel?.literatures?.data?.forEach { add(it.id) }
                rel?.games?.data?.forEach { add(it.id) }
                rel?.episodes?.data?.forEach { add(it.id) }
                rel?.characters?.data?.forEach { add(it.id) }
                rel?.people?.data?.forEach { add(it.id) }
                rel?.genres?.data?.forEach { add(it.id) }
                rel?.themes?.data?.forEach { add(it.id) }
                rel?.showSongs?.data?.forEach { add(it.id) }
                rel?.recaps?.data?.forEach { add(it.id) }
            }.distinct()
            identitiesMap[cat.id] = ids

            val inline = linkedMapOf<String, Any>()
            rel?.shows?.data?.forEach { showsById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.literatures?.data?.forEach { literaturesById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.games?.data?.forEach { gamesById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.episodes?.data?.forEach { episodesById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.characters?.data?.forEach { charactersById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.people?.data?.forEach { peopleById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.genres?.data?.forEach { genresById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.themes?.data?.forEach { themesById[it.id]?.let { item -> inline[it.id] = item } }
            rel?.showSongs?.data?.forEach { inline[it.id] = it }
            rel?.recaps?.data?.forEach { inline[it.id] = it }
            if (inline.isNotEmpty()) {
                initialItemsMap[cat.id] = inline
            }
        }

        if (featuredShows.isNotEmpty()) {
            val featuredCat = categories.firstOrNull {
                it.attributes.slug.equals("featured", ignoreCase = true) ||
                    it.attributes.title.equals("Featured", ignoreCase = true) ||
                    it.relationships?.shows?.data?.isNotEmpty() == true
            }
            if (featuredCat != null) {
                val merged = initialItemsMap[featuredCat.id].orEmpty().toMutableMap()
                featuredShows.forEach { merged[it.id] = it }
                initialItemsMap[featuredCat.id] = merged
            }
        }

        return identitiesMap to initialItemsMap
    }

    private fun buildCurrentExploreSnapshot(
        categories: List<ExploreCategory> = _uiState.value.categories,
        featuredShows: List<Show> = _uiState.value.featuredShows,
        categoryItems: Map<String, Map<String, Any>> = _uiState.value.categoryItems,
    ): ExploreSnapshot {
        val shows = linkedMapOf<String, Show>()
        val literatures = linkedMapOf<String, Literature>()
        val games = linkedMapOf<String, Game>()
        val episodes = linkedMapOf<String, Episode>()
        val characters = linkedMapOf<String, Character>()
        val people = linkedMapOf<String, Person>()
        val genres = linkedMapOf<String, Genre>()
        val themes = linkedMapOf<String, Theme>()

        featuredShows.forEach { shows[it.id] = it }
        categoryItems.values.forEach { items ->
            items.values.forEach { item ->
                when (item) {
                    is Show -> shows[item.id] = item
                    is Literature -> literatures[item.id] = item
                    is Game -> games[item.id] = item
                    is Episode -> episodes[item.id] = item
                    is Character -> characters[item.id] = item
                    is Person -> people[item.id] = item
                    is Genre -> genres[item.id] = item
                    is Theme -> themes[item.id] = item
                }
            }
        }

        return ExploreSnapshot(
            categories = categories,
            featuredShows = featuredShows,
            cachedShows = shows.values.toList(),
            cachedLiteratures = literatures.values.toList(),
            cachedGames = games.values.toList(),
            cachedEpisodes = episodes.values.toList(),
            cachedCharacters = characters.values.toList(),
            cachedPeople = people.values.toList(),
            cachedGenres = genres.values.toList(),
            cachedThemes = themes.values.toList(),
        )
    }

    private fun schedulePersistRootSnapshot() {
        val cache = localSnapshotCache ?: return
        val state = _uiState.value
        if (!state.filterGenreId.isNullOrBlank() || !state.filterThemeId.isNullOrBlank()) return
        if (state.categories.isEmpty()) return

        snapshotPersistJob?.cancel()
        snapshotPersistJob = viewModelScope.launch {
            delay(500L)
            val latest = _uiState.value
            if (!latest.filterGenreId.isNullOrBlank() || !latest.filterThemeId.isNullOrBlank()) return@launch
            if (latest.categories.isEmpty()) return@launch
            cache.writeExploreRoot(
                scope = activeScope(),
                snapshot = buildCurrentExploreSnapshot(
                    categories = latest.categories,
                    featuredShows = latest.featuredShows,
                    categoryItems = latest.categoryItems,
                ),
            )
        }
    }

    fun ensureLoaded(
        genreId: String? = null,
        themeId: String? = null,
        filterTitle: String? = null,
    ) {
        val key = "${genreId.orEmpty()}|${themeId.orEmpty()}"
        if (lastLoadedKey == key && (_uiState.value.categories.isNotEmpty() || _uiState.value.isLoading)) {
            if (!filterTitle.isNullOrBlank() && _uiState.value.filterTitle.isNullOrBlank()) {
                _uiState.update { it.copy(filterTitle = filterTitle) }
            }
            return
        }
        fetchExploreByIds(genreId = genreId, themeId = themeId, filterTitle = filterTitle, forceRefresh = true)
    }

    fun fetchExplore(
        genre: Genre? = null,
        theme: Theme? = null,
        forceRefresh: Boolean = false,
    ) {
        fetchExploreByIds(
            genreId = genre?.id,
            themeId = theme?.id,
            genre = genre,
            theme = theme,
            filterTitle = genre?.attributes?.name ?: theme?.attributes?.name,
            forceRefresh = forceRefresh,
        )
    }

    fun refresh() {
        val current = _uiState.value
        fetchExploreByIds(
            genreId = current.filterGenreId,
            themeId = current.filterThemeId,
            genre = current.genre,
            theme = current.theme,
            filterTitle = current.filterTitle,
            forceRefresh = true,
            isRefresh = true,
        )
    }

    fun fetchExploreByIds(
        genreId: String? = null,
        themeId: String? = null,
        genre: Genre? = null,
        theme: Theme? = null,
        filterTitle: String? = null,
        forceRefresh: Boolean = false,
        isRefresh: Boolean = false,
    ) {
        val requestKey = "${genreId.orEmpty()}|${themeId.orEmpty()}"
        if (!forceRefresh && lastLoadedKey == requestKey && _uiState.value.categories.isNotEmpty()) {
            return
        }
        lastLoadedKey = requestKey

        exploreLoadJob?.cancel()
        if (!isRefresh) {
            cancelAllPendingBatches()
        }

        val isRootExplore = genreId.isNullOrBlank() && themeId.isNullOrBlank()
        val scope = activeScope()

        exploreLoadJob = viewModelScope.launch {
            val cachedRoot = if (isRootExplore) localSnapshotCache?.readExploreRoot(scope)?.data else null
            val hydratedFromCache = cachedRoot != null && cachedRoot.categories.isNotEmpty()
            if (hydratedFromCache) {
                val snap = cachedRoot!!
                val (identitiesMap, initialItemsMap) = buildCategoryMaps(
                    categories = snap.categories,
                    featuredShows = snap.featuredShows,
                    cachedSnapshot = snap,
                )
                _uiState.update {
                    it.copy(
                        genre = null,
                        theme = null,
                        filterGenreId = null,
                        filterThemeId = null,
                        filterTitle = null,
                        categories = snap.categories,
                        categoryItemIdentities = identitiesMap,
                        categoryItems = initialItemsMap,
                        featuredShows = snap.featuredShows,
                        isLoading = false,
                        isRefreshing = isRefresh,
                        error = null,
                        isOffline = false,
                    )
                }
            } else {
                _uiState.update {
                    val keepContent = isRefresh && it.categories.isNotEmpty()
                    it.copy(
                        genre = genre,
                        theme = theme,
                        filterGenreId = genreId,
                        filterThemeId = themeId,
                        filterTitle = filterTitle ?: genre?.attributes?.name ?: theme?.attributes?.name,
                        featuredShows = if (genreId != null || themeId != null) emptyList() else it.featuredShows,
                        isLoading = !keepContent,
                        isRefreshing = isRefresh,
                        error = null,
                        isOffline = false,
                    )
                }
            }

            // Always hydrate full Genre / Theme metadata (symbol, gradient colors, description)
            // even when filterTitle was supplied via route query parameters.
            if (genre == null && !genreId.isNullOrBlank()) {
                launch {
                    val gRes = kurozoraKit.genre().getGenre(genreId)
                    val resolved = (gRes as? Result.Success)?.data?.data?.firstOrNull()
                    if (resolved != null) {
                        _uiState.update { st ->
                            if (st.filterGenreId == genreId) {
                                st.copy(
                                    genre = resolved,
                                    filterTitle = resolved.attributes.name.ifBlank { st.filterTitle },
                                )
                            } else st
                        }
                    }
                }
            }
            if (theme == null && !themeId.isNullOrBlank()) {
                launch {
                    val tRes = kurozoraKit.theme().getTheme(themeId)
                    val resolved = (tRes as? Result.Success)?.data?.data?.firstOrNull()
                    if (resolved != null) {
                        _uiState.update { st ->
                            if (st.filterThemeId == themeId) {
                                st.copy(
                                    theme = resolved,
                                    filterTitle = resolved.attributes.name.ifBlank { st.filterTitle },
                                )
                            } else st
                        }
                    }
                }
            }

            when (val res = kurozoraKit.explore().getExplore(genreId = genreId, themeId = themeId)) {
                is Result.Success -> {
                    val categories = res.data.data.sortedBy { it.attributes.position }
                    val (identitiesMap, initialItemsMap) = buildCategoryMaps(categories)

                    _uiState.update {
                        val mergedItems = if (isRefresh || hydratedFromCache) {
                            val combined = LinkedHashMap<String, Map<String, Any>>()
                            categories.forEach { cat ->
                                val prev = it.categoryItems[cat.id].orEmpty()
                                val next = initialItemsMap[cat.id].orEmpty()
                                val merged = prev + next
                                if (merged.isNotEmpty()) combined[cat.id] = merged
                            }
                            combined
                        } else {
                            initialItemsMap
                        }
                        it.copy(
                            categories = categories,
                            categoryItemIdentities = identitiesMap,
                            categoryItems = mergedItems,
                            activeHeroSlide = if (isRefresh) it.activeHeroSlide else 0,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            isOffline = false,
                        )
                    }

                    // Immediately hydrate featured hero banner shows so the hero carousel renders right away
                    var orderedShows = emptyList<Show>()
                    val featuredCat = categories.firstOrNull {
                        it.attributes.slug.equals("featured", ignoreCase = true) ||
                            it.attributes.title.equals("Featured", ignoreCase = true) ||
                            it.relationships?.shows?.data?.isNotEmpty() == true
                    }
                    if (featuredCat != null) {
                        val heroIds = featuredCat.relationships?.shows?.data?.map { it.id }?.distinct()?.take(10).orEmpty()
                        if (heroIds.isNotEmpty()) {
                            val showsMap = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, heroIds)
                            orderedShows = heroIds.mapNotNull { showsMap[it] }
                            _uiState.update { state ->
                                val mergedCat = state.categoryItems[featuredCat.id].orEmpty() + showsMap
                                state.copy(
                                    featuredShows = orderedShows,
                                    categoryItems = state.categoryItems + (featuredCat.id to mergedCat),
                                )
                            }
                        }
                    }

                    if (isRootExplore && localSnapshotCache != null) {
                        localSnapshotCache.writeExploreRoot(
                            scope = scope,
                            snapshot = buildCurrentExploreSnapshot(
                                categories = categories,
                                featuredShows = orderedShows.ifEmpty { _uiState.value.featuredShows },
                                categoryItems = _uiState.value.categoryItems,
                            ),
                        )
                    }
                }
                is Result.Error -> {
                    val isOffline = res.error.isOfflineOrTransportError()
                    if (isOffline && (hydratedFromCache || _uiState.value.categories.isNotEmpty())) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = null,
                                isOffline = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = ErrorMessageProvider.getMessage(res.error),
                                isOffline = isOffline,
                            )
                        }
                    }
                }
            }
        }
    }

    fun determineItemType(category: ExploreCategory, itemId: String): ItemType? {
        val rel = category.relationships ?: return null
        return when {
            rel.shows?.data?.any { it.id == itemId } == true -> ItemType.Show
            rel.literatures?.data?.any { it.id == itemId } == true -> ItemType.Literature
            rel.games?.data?.any { it.id == itemId } == true -> ItemType.Game
            rel.episodes?.data?.any { it.id == itemId } == true -> ItemType.Episode
            rel.characters?.data?.any { it.id == itemId } == true -> ItemType.Character
            rel.people?.data?.any { it.id == itemId } == true -> ItemType.Person
            rel.genres?.data?.any { it.id == itemId } == true -> ItemType.Genre
            rel.themes?.data?.any { it.id == itemId } == true -> ItemType.Theme
            rel.showSongs?.data?.any { it.id == itemId } == true -> ItemType.Song
            rel.recaps?.data?.any { it.id == itemId } == true -> ItemType.Recap
            else -> null
        }
    }

    fun fetchItemDetail(categoryId: String, itemId: String, itemType: ItemType) {
        if (itemType == ItemType.Recap) return // Already inline
        if (_uiState.value.categoryItems[categoryId]?.containsKey(itemId) == true) return

        val key = "$categoryId:$itemId"
        val shouldSchedule = synchronized(batchLock) {
            if (!inFlightKeys.add(key)) {
                false
            } else {
                pendingBatch.getOrPut(itemType) { mutableListOf() }.add(categoryId to itemId)
                true
            }
        }
        if (!shouldSchedule) return

        synchronized(batchLock) {
            debounceJob?.cancel()
            debounceJob = viewModelScope.launch {
                delay(150L)
                dispatchPendingBatches()
            }
        }
    }

    private fun dispatchPendingBatches() {
        val snapshot = synchronized(batchLock) {
            if (pendingBatch.isEmpty()) return
            val copy = pendingBatch.mapValues { it.value.toList() }
            pendingBatch.clear()
            copy
        }

        snapshot.forEach { (type, entries) ->
            val uniqueIds = entries.map { it.second }.distinct()
            if (uniqueIds.isEmpty()) return@forEach

            val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
                try {
                    val fetched = itemBatchFetcher.fetch(type, uniqueIds)
                    if (fetched.isNotEmpty()) {
                        _uiState.update { state ->
                            val updatedMap = state.categoryItems.toMutableMap()
                            entries.forEach { (catId, itemId) ->
                                val obj = fetched[itemId] ?: return@forEach
                                val existing = updatedMap[catId].orEmpty().toMutableMap()
                                existing[itemId] = obj
                                updatedMap[catId] = existing
                            }
                            state.copy(categoryItems = updatedMap)
                        }
                        schedulePersistRootSnapshot()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KurozoraLogger.error("[ExploreViewModel]", "Batch hydrate failed for $type", e)
                } finally {
                    synchronized(batchLock) {
                        entries.forEach { (catId, itemId) ->
                            inFlightKeys.remove("$catId:$itemId")
                        }
                    }
                }
            }
            synchronized(batchLock) {
                activeBatchJobs.add(job)
            }
            job.invokeOnCompletion {
                synchronized(batchLock) {
                    activeBatchJobs.remove(job)
                }
            }
            job.start()
        }
    }

    private fun cancelAllPendingBatches() {
        val jobs = synchronized(batchLock) {
            debounceJob?.cancel()
            debounceJob = null
            pendingBatch.clear()
            inFlightKeys.clear()
            val copy = activeBatchJobs.toList()
            activeBatchJobs.clear()
            copy
        }
        jobs.forEach { it.cancel() }
    }

    fun toggleHeroAutoPlay() {
        _uiState.update { it.copy(isHeroAutoPlaying = !it.isHeroAutoPlaying) }
    }

    fun selectHeroSlide(index: Int) {
        _uiState.update { it.copy(activeHeroSlide = index) }
    }

    fun changeGenre(genre: Genre?) {
        fetchExplore(genre = genre, theme = null, forceRefresh = true)
    }

    fun changeTheme(theme: Theme?) {
        fetchExplore(genre = null, theme = theme, forceRefresh = true)
    }
}
