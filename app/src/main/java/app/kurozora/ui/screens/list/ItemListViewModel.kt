package app.kurozora.ui.screens.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.items.LazyItemLoader
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.extractSdkEntityId
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.detail.withImmutableVote
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.explore.ExploreCategory
import kurozorakit.data.models.review.Review
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kotlin.math.roundToInt

/**
 * Paginated [ItemListViewModel] supporting both identity-hydrating endpoints and direct-object
 * endpoints with cursor-based infinite scroll (`next`) and non-cancelling batch hydration.
 */
class ItemListViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {

    private val _state = MutableStateFlow(ItemListState())
    val state: StateFlow<ItemListState> = _state.asStateFlow()

    private var activeSource: ItemListSource? = null
    private var activeItemType: ItemType = ItemType.Show
    private var pageJob: Job? = null
    private var reviewSummaryJob: Job? = null
    private var castLanguagesJob: Job? = null
    private var selectedCastLanguage: String? = null

    private val loader = LazyItemLoader<Any>(
        scope = viewModelScope,
        fetchByIds = { ids -> fetchBatchForCurrentSource(activeItemType, ids) },
        itemId = { extractEntityKey(it) },
        debounceMillis = 120L,
        chunkSize = 25,
    )

    init {
        viewModelScope.launch {
            loader.items.collect { hydrated ->
                _state.update { it.copy(items = hydrated) }
            }
        }
        viewModelScope.launch {
            loader.loadingIds.collect { loading ->
                _state.update { it.copy(loadingItems = loading) }
            }
        }
    }

    private suspend fun fetchBatchForCurrentSource(type: ItemType, ids: List<String>): Map<String, Any> {
        if (type == ItemType.Cast) {
            return when (activeSource) {
                is ItemListSource.LiteratureSubList -> itemBatchFetcher.fetchLiteratureCast(ids)
                is ItemListSource.GameSubList -> itemBatchFetcher.fetchGameCast(ids)
                else -> itemBatchFetcher.fetch(ItemType.Cast, ids)
            }
        }
        return itemBatchFetcher.fetch(type, ids)
    }

    fun setPreloadedItems(
        title: String,
        subtitle: String = "",
        itemType: ItemType,
        items: Map<String, Any>,
    ) {
        activeItemType = itemType
        loader.replaceAll(items)
        _state.update {
            it.copy(
                title = title,
                subtitle = subtitle,
                itemType = itemType,
                page = PagedState<Any>().replaceIds(items.keys.toList(), newNext = null),
                items = items,
            )
        }
    }

    /**
     * Loads the first page for [source]. Skips redundant fetches if [source] is already loaded
     * unless [forceRefresh] is true.
     */
    fun loadSource(
        source: ItemListSource,
        title: String = "",
        subtitle: String = "",
        forceRefresh: Boolean = false,
        isRefresh: Boolean = false,
    ) {
        if (!forceRefresh && !isRefresh && activeSource == source && (_state.value.itemIds.isNotEmpty() || _state.value.isLoading)) {
            if (title.isNotBlank() && _state.value.title.isBlank()) {
                _state.update { it.copy(title = title) }
            }
            return
        }

        val previousSource = activeSource
        activeSource = source
        pageJob?.cancel()
        reviewSummaryJob?.cancel()
        val keepsCastLanguages = previousSource == source && source.supportsCastLanguages
        if (!keepsCastLanguages) selectedCastLanguage = null
        val preservedCastLanguages = if (keepsCastLanguages) _state.value.castLanguages else emptyList()

        val initialType = defaultItemTypeFor(source)
        val nonClearingRefresh = isRefresh && previousSource == source && _state.value.itemIds.isNotEmpty()

        if (!nonClearingRefresh) {
            loader.clear()
            activeItemType = initialType
            val preservedSummary = if (previousSource == source && initialType == ItemType.Review) {
                _state.value.reviewSummary
            } else {
                null
            }

            _state.update {
                ItemListState(
                    source = source,
                    title = title.ifBlank { defaultTitleFor(source) },
                    subtitle = subtitle.ifBlank { defaultSubtitleFor(source) },
                    itemType = initialType,
                    page = PagedState<Any>().startInitialLoad(clearExisting = true),
                    reviewSummary = preservedSummary,
                    isRefreshing = false,
                    castLanguages = preservedCastLanguages,
                    selectedCastLanguage = selectedCastLanguage,
                )
            }
        } else {
            _state.update { current ->
                current.copy(
                    page = current.page.startInitialLoad(clearExisting = false),
                    isRefreshing = true,
                )
            }
        }

        pageJob = viewModelScope.launch {
            fetchPage(source = source, nextUrl = null, isInitial = true)
        }

        if (source.supportsCastLanguages && preservedCastLanguages.isEmpty()) {
            castLanguagesJob?.cancel()
            castLanguagesJob = viewModelScope.launch {
                val languages = fetchCastLanguages(source)
                if (activeSource == source) {
                    _state.update { it.copy(castLanguages = if (languages.size > 1) languages else emptyList()) }
                }
            }
        }

        if (initialType == ItemType.Review) {
            reviewSummaryJob = viewModelScope.launch {
                val summary = fetchReviewTargetSummary(source)
                if (activeSource == source && summary != null) {
                    _state.update { it.copy(reviewSummary = summary) }
                }
            }
        }
    }

    /**
     * Loads the next cursor page for the active [ItemListSource].
     * Strictly guarded against concurrent calls and null/blank cursors.
     */
    fun loadMore() {
        val current = _state.value
        val source = current.source ?: activeSource ?: return
        if (current.page.isLoading || current.page.isLoadingMore || current.page.nextUrl.isNullOrBlank()) {
            return
        }
        val nextUrl = current.page.nextUrl ?: return

        _state.update { it.copy(page = it.page.startLoadMore()) }
        pageJob = viewModelScope.launch {
            fetchPage(source = source, nextUrl = nextUrl, isInitial = false)
        }
    }

    fun refresh() {
        val current = _state.value
        val source = current.source ?: activeSource ?: return
        val hasLoadedItems = current.itemIds.isNotEmpty()
        loadSource(
            source = source,
            title = current.title,
            subtitle = current.subtitle,
            forceRefresh = true,
            isRefresh = hasLoadedItems,
        )
    }

    /**
     * Reloads the cast voicing in [languageCode]; null returns to the server's default language.
     */
    fun selectCastLanguage(languageCode: String?) {
        val source = activeSource ?: return
        if (!source.supportsCastLanguages || selectedCastLanguage == languageCode) return
        selectedCastLanguage = languageCode
        val current = _state.value
        loadSource(source = source, title = current.title, subtitle = current.subtitle, forceRefresh = true)
    }

    private suspend fun fetchCastLanguages(source: ItemListSource): List<kurozorakit.data.models.language.Language> {
        val result = when (source) {
            is ItemListSource.ShowSubList -> kurozoraKit.show().getShowCastLanguages(source.showId)
            is ItemListSource.GameSubList -> kurozoraKit.game().getGameCastLanguages(source.gameId)
            is ItemListSource.EpisodeSubList -> kurozoraKit.episode().getEpisodeCastLanguages(source.episodeId)
            else -> return emptyList()
        }
        return (result as? Result.Success)?.data?.data.orEmpty().distinctBy { it.code }
    }

    fun requestItemHydration(itemId: String) {
        val current = _state.value
        if (current.items.containsKey(itemId)) return
        if (!needsBatchHydration(current.itemType)) return
        loader.request(itemId)
    }

    fun upsertItem(id: String, item: Any) {
        loader.upsert(id, item)
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val previous = _state.value.items[reviewId] as? Review ?: return null
        val updated = previous.withImmutableVote(targetVote)
        val desiredVote = updated.attributes.isHelpful
        loader.upsert(reviewId, updated)
        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                loader.upsert(reviewId, previous)
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    fun updateLocalReviewSummary(rating: Double, reviewText: String) {
        _state.update { current ->
            val existing = current.reviewSummary ?: return@update current
            current.copy(
                reviewSummary = existing.copy(
                    givenRating = rating.takeIf { it > 0.0 },
                    givenReview = reviewText.trim().ifBlank { null },
                )
            )
        }
    }

    suspend fun deleteReview(reviewId: String): String? {
        return when (val res = kurozoraKit.review().deleteReview(reviewId)) {
            is Result.Success -> {
                _state.update { current ->
                    current.copy(
                        page = current.page.copy(ids = current.page.ids.filterNot { it == reviewId }),
                        reviewSummary = current.reviewSummary?.copy(
                            givenRating = null,
                            givenReview = null,
                        ),
                    )
                }
                null
            }
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }

    private fun computePositivePercent(score: Double): Int =
        if (score > 0.0) ((score / 5.0) * 100.0).roundToInt().coerceIn(0, 100) else 0

    private suspend fun fetchReviewTargetSummary(source: ItemListSource): ReviewTargetSummary? {
        return try {
            when (source) {
                is ItemListSource.ShowSubList -> {
                    if (!source.kind.equals("reviews", ignoreCase = true)) return null
                    val show = (kurozoraKit.show().getShow(source.showId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = show.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = show.id,
                        targetKind = "show",
                        targetTitle = attrs.title,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.library?.rating,
                        givenReview = attrs.library?.review,
                    )
                }
                is ItemListSource.LiteratureSubList -> {
                    if (!source.kind.equals("reviews", ignoreCase = true)) return null
                    val lit = (kurozoraKit.literature().getLiterature(source.literatureId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = lit.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = lit.id,
                        targetKind = "literature",
                        targetTitle = attrs.title,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.library?.rating,
                        givenReview = attrs.library?.review,
                    )
                }
                is ItemListSource.GameSubList -> {
                    if (!source.kind.equals("reviews", ignoreCase = true)) return null
                    val game = (kurozoraKit.game().getGame(source.gameId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = game.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = game.id,
                        targetKind = "game",
                        targetTitle = attrs.title,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.library?.rating,
                        givenReview = attrs.library?.review,
                    )
                }
                is ItemListSource.EpisodeReviews -> {
                    val ep = (kurozoraKit.episode().getEpisode(source.episodeId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = ep.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = ep.id,
                        targetKind = "episode",
                        targetTitle = attrs.title.ifBlank { "Episode ${attrs.number}" },
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.givenRating,
                        givenReview = attrs.givenReview,
                    )
                }
                is ItemListSource.SongReviews -> {
                    val song = (kurozoraKit.song().getSong(source.songId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = song.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = song.id,
                        targetKind = "song",
                        targetTitle = attrs.title,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.library?.rating,
                        givenReview = attrs.library?.review,
                    )
                }
                is ItemListSource.CharacterReviews -> {
                    val ch = (kurozoraKit.character().getCharacter(source.characterId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = ch.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = ch.id,
                        targetKind = "character",
                        targetTitle = attrs.name,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.givenRating,
                        givenReview = attrs.givenReview,
                    )
                }
                is ItemListSource.PersonReviews -> {
                    val person = (kurozoraKit.people().getPerson(source.personId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = person.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = person.id,
                        targetKind = "person",
                        targetTitle = attrs.fullName,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.givenRating,
                        givenReview = attrs.givenReview,
                    )
                }
                is ItemListSource.StudioReviews -> {
                    val studio = (kurozoraKit.studio().getStudio(source.studioId) as? Result.Success)?.data?.data?.firstOrNull()
                        ?: return null
                    val attrs = studio.attributes
                    val score = attrs.stats?.ratingAverage ?: 0.0
                    ReviewTargetSummary(
                        targetId = studio.id,
                        targetKind = "studio",
                        targetTitle = attrs.name,
                        score = score,
                        ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0,
                        positivePercent = computePositivePercent(score),
                        givenRating = attrs.library?.rating,
                        givenReview = attrs.library?.review,
                    )
                }
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchPage(
        source: ItemListSource,
        nextUrl: String?,
        isInitial: Boolean,
    ) {
        val pageResult = executeSourceRequest(source, nextUrl, limit = 25)
        if (activeSource != source) return

        when (pageResult) {
            is Result.Success -> {
                val payload = pageResult.data
                activeItemType = payload.itemType

                if (payload.inlineObjects.isNotEmpty()) {
                    loader.upsertAll(payload.inlineObjects)
                }

                _state.update { current ->
                    val nextPage = if (isInitial) {
                        current.page.replaceIds(payload.ids, payload.nextUrl)
                    } else {
                        current.page.appendIds(payload.ids, payload.nextUrl)
                    }
                    current.copy(
                        title = payload.resolvedTitle?.takeIf { it.isNotBlank() } ?: current.title,
                        subtitle = payload.resolvedSubtitle?.takeIf { it.isNotBlank() } ?: current.subtitle,
                        itemType = payload.itemType,
                        page = nextPage,
                        isRefreshing = if (isInitial) false else current.isRefreshing,
                    )
                }

                // Trigger non-cancelling batch hydration for identity-only items on this page
                if (needsBatchHydration(payload.itemType)) {
                    val unhydrated = payload.ids.filterNot { payload.inlineObjects.containsKey(it) }
                    if (unhydrated.isNotEmpty()) {
                        loader.requestMany(unhydrated, immediate = true)
                    }
                }
            }
            is Result.Error -> {
                val msg = ErrorMessageProvider.getMessage(pageResult.error)
                val offline = pageResult.error is KurozoraError.OfflineError
                _state.update { current ->
                    val updatedPage = if (isInitial) {
                        current.page.withInitialError(msg, offline)
                    } else {
                        current.page.withLoadMoreError(msg, offline)
                    }
                    current.copy(
                        page = updatedPage,
                        isRefreshing = if (isInitial) false else current.isRefreshing,
                    )
                }
            }
        }
    }

    private data class PagePayload(
        val itemType: ItemType,
        val ids: List<String>,
        val nextUrl: String?,
        val inlineObjects: Map<String, Any> = emptyMap(),
        val resolvedTitle: String? = null,
        val resolvedSubtitle: String? = null,
    )

    private suspend fun executeSourceRequest(
        source: ItemListSource,
        nextUrl: String?,
        limit: Int,
    ): Result<PagePayload> {
        return when (source) {
            is ItemListSource.ExploreCategory -> {
                when (
                    val exploreRes = kurozoraKit.explore().getExplore(
                        exploreCategoryId = source.categoryId,
                        next = nextUrl,
                        limit = limit,
                    )
                ) {
                    is Result.Success -> {
                        val cat = exploreRes.data.data.firstOrNull()
                        val attrs = cat?.attributes
                        val rel = cat?.relationships
                        val isGenreCategory = cat != null && (
                            attrs?.type.equals("genres", ignoreCase = true) ||
                                attrs?.slug.equals("genres", ignoreCase = true) ||
                                rel?.genres?.data?.isNotEmpty() == true
                            )
                        val isThemeCategory = cat != null && (
                            attrs?.type.equals("themes", ignoreCase = true) ||
                                attrs?.slug.equals("themes", ignoreCase = true) ||
                                rel?.themes?.data?.isNotEmpty() == true
                            )
                        val resolvedTitle = attrs?.title?.takeIf { it.isNotBlank() }
                        val resolvedSubtitle = attrs?.description?.takeIf { it.isNotBlank() }

                        if (isGenreCategory && nextUrl == null) {
                            val allGenres = kurozoraKit.genre().getGenres()
                            if (allGenres is Result.Success && allGenres.data.data.isNotEmpty()) {
                                val genres = allGenres.data.data
                                Result.Success(
                                    PagePayload(
                                        itemType = ItemType.Genre,
                                        ids = genres.map { it.id },
                                        nextUrl = null,
                                        inlineObjects = genres.associateBy { it.id },
                                        resolvedTitle = resolvedTitle ?: "Genres",
                                        resolvedSubtitle = resolvedSubtitle,
                                    )
                                )
                            } else {
                                Result.Success(extractExploreCategoryPayload(cat))
                            }
                        } else if (isThemeCategory && nextUrl == null) {
                            val allThemes = kurozoraKit.theme().getThemes()
                            if (allThemes is Result.Success && allThemes.data.data.isNotEmpty()) {
                                val themes = allThemes.data.data
                                Result.Success(
                                    PagePayload(
                                        itemType = ItemType.Theme,
                                        ids = themes.map { it.id },
                                        nextUrl = null,
                                        inlineObjects = themes.associateBy { it.id },
                                        resolvedTitle = resolvedTitle ?: "Themes",
                                        resolvedSubtitle = resolvedSubtitle,
                                    )
                                )
                            } else {
                                Result.Success(extractExploreCategoryPayload(cat))
                            }
                        } else {
                            Result.Success(extractExploreCategoryPayload(cat))
                        }
                    }
                    is Result.Error -> Result.Error(exploreRes.error)
                }
            }

            ItemListSource.UpcomingAnime -> {
                kurozoraKit.show().getUpcomingShows(next = nextUrl, limit = limit).map { res ->
                    PagePayload(
                        itemType = ItemType.Show,
                        ids = res.data.map { it.id },
                        nextUrl = res.next,
                    )
                }
            }

            ItemListSource.UpcomingManga -> {
                kurozoraKit.literature().getUpcomingLiteratures(next = nextUrl, limit = limit).map { res ->
                    PagePayload(
                        itemType = ItemType.Literature,
                        ids = res.data.map { it.id },
                        nextUrl = res.next,
                    )
                }
            }

            ItemListSource.UpcomingGames -> {
                kurozoraKit.game().getUpcomingGames(next = nextUrl, limit = limit).map { res ->
                    PagePayload(
                        itemType = ItemType.Game,
                        ids = res.data.map { it.id },
                        nextUrl = res.next,
                    )
                }
            }

            ItemListSource.AdaptedManga -> {
                kurozoraKit.literature().getAdaptedLiteratures(next = nextUrl, limit = limit).map { res ->
                    PagePayload(
                        itemType = ItemType.Literature,
                        ids = res.data.map { it.id },
                        nextUrl = res.next,
                    )
                }
            }

            ItemListSource.AdaptedGames -> {
                kurozoraKit.game().getAdaptedGames(next = nextUrl, limit = limit).map { res ->
                    PagePayload(
                        itemType = ItemType.Game,
                        ids = res.data.map { it.id },
                        nextUrl = res.next,
                    )
                }
            }

            is ItemListSource.Trailers -> {
                kurozoraKit.show().getShowTrailers(next = nextUrl, limit = limit).map { videoRes ->
                    val map = linkedMapOf<String, Any>()
                    val ids = videoRes.data.map { video ->
                        val key = video.id.ifBlank { "${video.attributes.code}_${video.attributes.url}" }
                        map[key] = video
                        key
                    }
                    PagePayload(
                        itemType = ItemType.Video,
                        ids = ids,
                        nextUrl = videoRes.next,
                        inlineObjects = map,
                    )
                }
            }

            is ItemListSource.MuseumOverview -> {
                val res = when (source.mediaType) {
                    "manga" -> kurozoraKit.literature().getLiteratureMuseum(next = nextUrl, limit = limit)
                    "games" -> kurozoraKit.game().getGameMuseum(next = nextUrl, limit = limit)
                    else -> kurozoraKit.show().getShowMuseum(next = nextUrl, limit = limit)
                }
                res.map { museumRes ->
                    val map = linkedMapOf<String, Any>()
                    val ids = museumRes.data.map { entry ->
                        val key = "${source.mediaType}-year-${entry.year}"
                        map[key] = entry
                        key
                    }
                    PagePayload(
                        itemType = ItemType.MuseumYear,
                        ids = ids,
                        nextUrl = museumRes.next,
                        inlineObjects = map,
                    )
                }
            }

            is ItemListSource.MuseumYear -> {
                val res = when (source.mediaType) {
                    "manga" -> kurozoraKit.literature().getLiteratureMuseumYear(source.year, next = nextUrl, limit = limit)
                    "games" -> kurozoraKit.game().getGameMuseumYear(source.year, next = nextUrl, limit = limit)
                    else -> kurozoraKit.show().getShowMuseumYear(source.year, next = nextUrl, limit = limit)
                }
                res.map { itemRes ->
                    val map = linkedMapOf<String, Any>()
                    val ids = itemRes.data.map { entry ->
                        map[entry.id] = entry
                        entry.id
                    }
                    PagePayload(
                        itemType = ItemType.MuseumItem,
                        ids = ids,
                        nextUrl = itemRes.next,
                        inlineObjects = map,
                    )
                }
            }

            is ItemListSource.Catalog -> executeCatalogRequest(source.catalogType, nextUrl, limit)
            is ItemListSource.ShowSubList -> executeShowSubList(source.showId, source.kind, nextUrl, limit)
            is ItemListSource.LiteratureSubList -> executeLiteratureSubList(source.literatureId, source.kind, nextUrl, limit)
            is ItemListSource.GameSubList -> executeGameSubList(source.gameId, source.kind, nextUrl, limit)

            // Secondary detail paginated sub-routes (Phase 5)
            is ItemListSource.EpisodeReviews -> kurozoraKit.episode().getEpisodeReviews(source.episodeId, next = nextUrl, limit = limit).map {
                val map = it.data.associateBy { r -> r.id }
                PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
            }
            is ItemListSource.SongShows -> kurozoraKit.song().getSongShows(source.songId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Show, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.SongGames -> kurozoraKit.song().getSongGames(source.songId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Game, it.data.map { g -> g.id }, it.next)
            }
            is ItemListSource.SongReviews -> kurozoraKit.song().getSongReviews(source.songId, next = nextUrl, limit = limit).map {
                val map = it.data.associateBy { r -> r.id }
                PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
            }
            is ItemListSource.CharacterShows -> kurozoraKit.character().getCharacterShows(source.characterId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Show, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.CharacterLiteratures -> kurozoraKit.character().getCharacterLiteratures(source.characterId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Literature, it.data.map { l -> l.id }, it.next)
            }
            is ItemListSource.CharacterGames -> kurozoraKit.character().getCharacterGames(source.characterId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Game, it.data.map { g -> g.id }, it.next)
            }
            is ItemListSource.CharacterPeople -> kurozoraKit.character().getCharacterPeople(source.characterId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Person, it.data.map { p -> p.id }, it.next)
            }
            is ItemListSource.CharacterReviews -> kurozoraKit.character().getCharacterReviews(source.characterId, next = nextUrl, limit = limit).map {
                val map = it.data.associateBy { r -> r.id }
                PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
            }
            is ItemListSource.PersonCharacters -> kurozoraKit.people().getPersonCharacters(source.personId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Character, it.data.map { c -> c.id }, it.next)
            }
            is ItemListSource.PersonShows -> kurozoraKit.people().getPersonShows(source.personId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Show, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.PersonLiteratures -> kurozoraKit.people().getPersonLiteratures(source.personId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Literature, it.data.map { l -> l.id }, it.next)
            }
            is ItemListSource.PersonGames -> kurozoraKit.people().getPersonGames(source.personId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Game, it.data.map { g -> g.id }, it.next)
            }
            is ItemListSource.PersonReviews -> kurozoraKit.people().getPersonReviews(source.personId, next = nextUrl, limit = limit).map {
                val map = it.data.associateBy { r -> r.id }
                PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
            }
            is ItemListSource.StudioShows -> kurozoraKit.studio().getStudioShows(source.studioId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Show, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.StudioLiteratures -> kurozoraKit.studio().getStudioLiteratures(source.studioId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Literature, it.data.map { l -> l.id }, it.next)
            }
            is ItemListSource.StudioGames -> kurozoraKit.studio().getStudioGames(source.studioId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Game, it.data.map { g -> g.id }, it.next)
            }
            is ItemListSource.StudioPredecessors -> kurozoraKit.studio().getStudioPredecessors(source.studioId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Studio, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.StudioSuccessors -> kurozoraKit.studio().getStudioSuccessors(source.studioId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Studio, it.data.map { s -> s.id }, it.next)
            }
            is ItemListSource.EpisodeSubList -> if (source.kind.equals("staff", ignoreCase = true)) {
                kurozoraKit.episode().getEpisodeStaff(source.episodeId, next = nextUrl, limit = limit).map {
                    val map = it.data.associateBy { s -> s.id }
                    PagePayload(ItemType.Staff, it.data.map { s -> s.id }, it.next, inlineObjects = map)
                }
            } else {
                kurozoraKit.episode().getEpisodeCast(source.episodeId, next = nextUrl, limit = limit, language = selectedCastLanguage).map {
                    PagePayload(ItemType.Cast, it.data.map { c -> c.id }, it.next)
                }
            }
            is ItemListSource.CharacterEpisodes -> kurozoraKit.character().getCharacterEpisodes(source.characterId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Episode, it.data.map { x -> x.id }, it.next)
            }
            is ItemListSource.PersonEpisodes -> kurozoraKit.people().getPersonEpisodes(source.personId, next = nextUrl, limit = limit).map {
                PagePayload(ItemType.Episode, it.data.map { x -> x.id }, it.next)
            }
            is ItemListSource.StudioReviews -> kurozoraKit.studio().getStudioReviews(source.studioId, next = nextUrl, limit = limit).map {
                val map = it.data.associateBy { r -> r.id }
                PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
            }
        }
    }

    private fun extractExploreCategoryPayload(category: ExploreCategory?): PagePayload {
        if (category == null) {
            return PagePayload(itemType = activeItemType, ids = emptyList(), nextUrl = null)
        }
        val rel = category.relationships
        val title = category.attributes.title.takeIf { it.isNotBlank() }
        val subtitle = category.attributes.description?.takeIf { it.isNotBlank() }
        val typeHint = category.attributes.type.lowercase()

        val inferredEmptyType = when {
            typeHint.contains("game") -> ItemType.Game
            typeHint.contains("literature") || typeHint.contains("manga") -> ItemType.Literature
            typeHint.contains("episode") -> ItemType.Episode
            typeHint.contains("character") -> ItemType.Character
            typeHint.contains("people") || typeHint.contains("person") -> ItemType.Person
            typeHint.contains("genre") -> ItemType.Genre
            typeHint.contains("theme") -> ItemType.Theme
            typeHint.contains("song") -> ItemType.Song
            typeHint.contains("recap") -> ItemType.Recap
            typeHint.contains("show") || typeHint.contains("anime") -> ItemType.Show
            else -> activeItemType
        }

        return when {
            rel?.shows?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Show,
                ids = rel.shows!!.data.map { it.id },
                nextUrl = rel.shows!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.literatures?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Literature,
                ids = rel.literatures!!.data.map { it.id },
                nextUrl = rel.literatures!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.games?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Game,
                ids = rel.games!!.data.map { it.id },
                nextUrl = rel.games!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.episodes?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Episode,
                ids = rel.episodes!!.data.map { it.id },
                nextUrl = rel.episodes!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.characters?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Character,
                ids = rel.characters!!.data.map { it.id },
                nextUrl = rel.characters!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.people?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Person,
                ids = rel.people!!.data.map { it.id },
                nextUrl = rel.people!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.genres?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Genre,
                ids = rel.genres!!.data.map { it.id },
                nextUrl = rel.genres!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.themes?.data?.isNotEmpty() == true -> PagePayload(
                itemType = ItemType.Theme,
                ids = rel.themes!!.data.map { it.id },
                nextUrl = rel.themes!!.next,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
            rel?.showSongs?.data?.isNotEmpty() == true -> {
                val map = linkedMapOf<String, Any>()
                val ids = rel.showSongs!!.data.map { showSong ->
                    map[showSong.id] = showSong
                    showSong.id
                }
                PagePayload(
                    itemType = ItemType.Song,
                    ids = ids,
                    nextUrl = rel.showSongs!!.next,
                    inlineObjects = map,
                    resolvedTitle = title,
                    resolvedSubtitle = subtitle,
                )
            }
            rel?.recaps?.data?.isNotEmpty() == true -> {
                val map = linkedMapOf<String, Any>()
                val ids = rel.recaps!!.data.map { recap ->
                    map[recap.id] = recap
                    recap.id
                }
                PagePayload(
                    itemType = ItemType.Recap,
                    ids = ids,
                    nextUrl = null,
                    inlineObjects = map,
                    resolvedTitle = title,
                    resolvedSubtitle = subtitle,
                )
            }
            else -> PagePayload(
                itemType = inferredEmptyType,
                ids = emptyList(),
                nextUrl = null,
                resolvedTitle = title,
                resolvedSubtitle = subtitle,
            )
        }
    }

    private suspend fun executeCatalogRequest(
        catalogType: String,
        nextUrl: String?,
        limit: Int,
    ): Result<PagePayload> = when (catalogType.lowercase()) {
        "manga", "literatures" -> kurozoraKit.literature().getLiteratures(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Literature, it.data.map { x -> x.id }, it.next)
        }
        "games" -> kurozoraKit.game().getGames(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Game, it.data.map { x -> x.id }, it.next)
        }
        "songs" -> kurozoraKit.song().getSongs(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Song, it.data.map { x -> x.id }, it.next)
        }
        "characters" -> kurozoraKit.character().getCharacters(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Character, it.data.map { x -> x.id }, it.next)
        }
        "people" -> kurozoraKit.people().getPeople(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Person, it.data.map { x -> x.id }, it.next)
        }
        "studios" -> kurozoraKit.studio().getStudios(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Studio, it.data.map { x -> x.id }, it.next)
        }
        else -> kurozoraKit.show().getShows(next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Show, it.data.map { x -> x.id }, it.next)
        }
    }

    private suspend fun executeShowSubList(
        showId: String,
        kind: String,
        nextUrl: String?,
        limit: Int,
    ): Result<PagePayload> = when (kind.lowercase()) {
        "seasons" -> kurozoraKit.show().getShowSeasons(showId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Season, it.data.map { s -> s.id }, it.next)
        }
        "cast" -> kurozoraKit.show().getShowCast(showId, next = nextUrl, limit = limit, language = selectedCastLanguage).map {
            PagePayload(ItemType.Cast, it.data.map { c -> c.id }, it.next)
        }
        "characters" -> kurozoraKit.show().getShowCharacters(showId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Character, it.data.map { c -> c.id }, it.next)
        }
        "songs" -> kurozoraKit.show().getShowSongs(showId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Song, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "staff" -> kurozoraKit.show().getShowStaff(showId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Staff, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "studios" -> kurozoraKit.show().getShowStudios(showId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Studio, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "reviews" -> kurozoraKit.show().getShowReviews(showId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { r -> r.id }
            PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
        }
        "related-shows" -> kurozoraKit.show().getRelatedShows(showId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.show.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Show, ids, it.next, inlineObjects = map)
        }
        "related-literatures" -> kurozoraKit.show().getRelatedLiteratures(showId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.literature.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Literature, ids, it.next, inlineObjects = map)
        }
        "related-games" -> kurozoraKit.show().getRelatedGames(showId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.game.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Game, ids, it.next, inlineObjects = map)
        }
        else -> kurozoraKit.show().getMoreByStudio(showId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Show, it.data.map { s -> s.id }, it.next)
        }
    }

    private suspend fun executeLiteratureSubList(
        litId: String,
        kind: String,
        nextUrl: String?,
        limit: Int,
    ): Result<PagePayload> = when (kind.lowercase()) {
        "cast" -> kurozoraKit.literature().getLiteratureCast(litId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Cast, it.data.map { c -> c.id }, it.next)
        }
        "characters" -> kurozoraKit.literature().getLiteratureCharacters(litId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Character, it.data.map { c -> c.id }, it.next)
        }
        "staff" -> kurozoraKit.literature().getLiteratureStaff(litId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Staff, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "studios" -> kurozoraKit.literature().getLiteratureStudios(litId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Studio, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "reviews" -> kurozoraKit.literature().getLiteratureReviews(litId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { r -> r.id }
            PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
        }
        "related-shows" -> kurozoraKit.literature().getRelatedShows(litId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.show.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Show, ids, it.next, inlineObjects = map)
        }
        "related-literatures" -> kurozoraKit.literature().getRelatedLiteratures(litId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.literature.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Literature, ids, it.next, inlineObjects = map)
        }
        "related-games" -> kurozoraKit.literature().getRelatedGames(litId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.game.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Game, ids, it.next, inlineObjects = map)
        }
        else -> kurozoraKit.literature().getMoreByStudio(litId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Literature, it.data.map { l -> l.id }, it.next)
        }
    }

    private suspend fun executeGameSubList(
        gameId: String,
        kind: String,
        nextUrl: String?,
        limit: Int,
    ): Result<PagePayload> = when (kind.lowercase()) {
        "cast" -> kurozoraKit.game().getGameCast(gameId, next = nextUrl, limit = limit, language = selectedCastLanguage).map {
            PagePayload(ItemType.Cast, it.data.map { c -> c.id }, it.next)
        }
        "characters" -> kurozoraKit.game().getGameCharacters(gameId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Character, it.data.map { c -> c.id }, it.next)
        }
        "songs" -> kurozoraKit.game().getGameSongs(gameId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Song, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "staff" -> kurozoraKit.game().getGameStaff(gameId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Staff, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "studios" -> kurozoraKit.game().getGameStudios(gameId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { s -> s.id }
            PagePayload(ItemType.Studio, it.data.map { s -> s.id }, it.next, inlineObjects = map)
        }
        "reviews" -> kurozoraKit.game().getGameReviews(gameId, next = nextUrl, limit = limit).map {
            val map = it.data.associateBy { r -> r.id }
            PagePayload(ItemType.Review, it.data.map { r -> r.id }, it.next, inlineObjects = map)
        }
        "related-shows" -> kurozoraKit.game().getRelatedShows(gameId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.show.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Show, ids, it.next, inlineObjects = map)
        }
        "related-literatures" -> kurozoraKit.game().getRelatedLiteratures(gameId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.literature.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Literature, ids, it.next, inlineObjects = map)
        }
        "related-games" -> kurozoraKit.game().getRelatedGames(gameId, next = nextUrl, limit = limit).map {
            val map = linkedMapOf<String, Any>()
            val ids = it.data.map { r ->
                val key = "${r.game.id}:${r.attributes.relation.name}"
                map[key] = r
                key
            }
            PagePayload(ItemType.Game, ids, it.next, inlineObjects = map)
        }
        else -> kurozoraKit.game().getMoreByStudio(gameId, next = nextUrl, limit = limit).map {
            PagePayload(ItemType.Game, it.data.map { g -> g.id }, it.next)
        }
    }

    private fun needsBatchHydration(type: ItemType): Boolean = when (type) {
        ItemType.Recap, ItemType.Video, ItemType.MuseumYear, ItemType.MuseumItem, ItemType.Review, ItemType.Staff -> false
        else -> true
    }

    private fun extractEntityKey(item: Any): String = extractSdkEntityId(item)

    private fun subListItemTypeFor(kind: String, defaultMediaType: ItemType): ItemType = when (kind.lowercase()) {
        "seasons" -> ItemType.Season
        "cast" -> ItemType.Cast
        "characters" -> ItemType.Character
        "songs" -> ItemType.Song
        "staff" -> ItemType.Staff
        "studios" -> ItemType.Studio
        "reviews" -> ItemType.Review
        "related-shows" -> ItemType.Show
        "related-literatures" -> ItemType.Literature
        "related-games" -> ItemType.Game
        else -> defaultMediaType
    }

    private fun subListTitleFor(kind: String): String = when (kind.lowercase()) {
        "seasons" -> "Seasons"
        "cast" -> "Cast"
        "characters" -> "Characters"
        "songs" -> "Songs"
        "staff" -> "Staff"
        "studios" -> "Studios"
        "reviews" -> "Reviews"
        "related-shows" -> "Related Anime"
        "related-literatures" -> "Related Manga"
        "related-games" -> "Related Games"
        "more-by-studio" -> "More by Studio"
        else -> kind.replaceFirstChar { it.uppercase() }
    }

    private fun defaultItemTypeFor(source: ItemListSource): ItemType = when (source) {
        is ItemListSource.ExploreCategory -> ItemType.Show
        ItemListSource.UpcomingAnime -> ItemType.Show
        ItemListSource.UpcomingManga, ItemListSource.AdaptedManga -> ItemType.Literature
        ItemListSource.UpcomingGames, ItemListSource.AdaptedGames -> ItemType.Game
        is ItemListSource.Trailers -> ItemType.Video
        is ItemListSource.MuseumOverview -> ItemType.MuseumYear
        is ItemListSource.MuseumYear -> ItemType.MuseumItem
        is ItemListSource.Catalog -> when (source.catalogType.lowercase()) {
            "manga", "literatures" -> ItemType.Literature
            "games" -> ItemType.Game
            "songs" -> ItemType.Song
            "characters" -> ItemType.Character
            "people" -> ItemType.Person
            "studios" -> ItemType.Studio
            else -> ItemType.Show
        }
        is ItemListSource.ShowSubList -> subListItemTypeFor(source.kind, ItemType.Show)
        is ItemListSource.LiteratureSubList -> subListItemTypeFor(source.kind, ItemType.Literature)
        is ItemListSource.GameSubList -> subListItemTypeFor(source.kind, ItemType.Game)
        is ItemListSource.EpisodeReviews,
        is ItemListSource.SongReviews,
        is ItemListSource.CharacterReviews,
        is ItemListSource.PersonReviews,
        is ItemListSource.StudioReviews -> ItemType.Review
        is ItemListSource.SongShows,
        is ItemListSource.CharacterShows,
        is ItemListSource.PersonShows,
        is ItemListSource.StudioShows -> ItemType.Show
        is ItemListSource.CharacterLiteratures,
        is ItemListSource.PersonLiteratures,
        is ItemListSource.StudioLiteratures -> ItemType.Literature
        is ItemListSource.SongGames,
        is ItemListSource.CharacterGames,
        is ItemListSource.PersonGames,
        is ItemListSource.StudioGames -> ItemType.Game
        is ItemListSource.CharacterPeople -> ItemType.Person
        is ItemListSource.PersonCharacters -> ItemType.Character
        is ItemListSource.StudioPredecessors,
        is ItemListSource.StudioSuccessors -> ItemType.Studio
        is ItemListSource.EpisodeSubList -> if (source.kind.equals("staff", ignoreCase = true)) ItemType.Staff else ItemType.Cast
        is ItemListSource.CharacterEpisodes,
        is ItemListSource.PersonEpisodes -> ItemType.Episode
    }

    private fun defaultTitleFor(source: ItemListSource): String = when (source) {
        is ItemListSource.ExploreCategory -> "Explore"
        ItemListSource.UpcomingAnime -> "Upcoming Anime"
        ItemListSource.UpcomingManga -> "Upcoming Manga"
        ItemListSource.UpcomingGames -> "Upcoming Games"
        ItemListSource.AdaptedManga -> "Manga Adapted to Anime"
        ItemListSource.AdaptedGames -> "Games Adapted to Anime"
        is ItemListSource.Trailers -> "Anime Trailers"
        is ItemListSource.MuseumOverview -> "${source.mediaType.replaceFirstChar { it.uppercase() }} Museum"
        is ItemListSource.MuseumYear -> "${source.mediaType.replaceFirstChar { it.uppercase() }} Museum · ${source.year}"
        is ItemListSource.Catalog -> source.catalogType.replaceFirstChar { it.uppercase() }
        is ItemListSource.ShowSubList -> subListTitleFor(source.kind)
        is ItemListSource.LiteratureSubList -> subListTitleFor(source.kind)
        is ItemListSource.GameSubList -> subListTitleFor(source.kind)
        is ItemListSource.EpisodeReviews -> "Episode Reviews"
        is ItemListSource.SongShows -> "As Heard On Anime"
        is ItemListSource.SongGames -> "As Heard On Games"
        is ItemListSource.SongReviews -> "Song Reviews"
        is ItemListSource.CharacterShows -> "Anime Appearances"
        is ItemListSource.CharacterLiteratures -> "Manga Appearances"
        is ItemListSource.CharacterGames -> "Game Appearances"
        is ItemListSource.CharacterPeople -> "Voice Actors & People"
        is ItemListSource.CharacterReviews -> "Character Reviews"
        is ItemListSource.PersonCharacters -> "Voiced Characters"
        is ItemListSource.PersonShows -> "Anime Credits"
        is ItemListSource.PersonLiteratures -> "Manga Credits"
        is ItemListSource.PersonGames -> "Game Credits"
        is ItemListSource.PersonReviews -> "Reviews"
        is ItemListSource.StudioShows -> "Anime"
        is ItemListSource.StudioLiteratures -> "Manga"
        is ItemListSource.StudioGames -> "Games"
        is ItemListSource.StudioPredecessors -> "Predecessor Studios"
        is ItemListSource.StudioSuccessors -> "Successor Studios"
        is ItemListSource.StudioReviews -> "Studio Reviews"
        is ItemListSource.EpisodeSubList -> subListTitleFor(source.kind)
        is ItemListSource.CharacterEpisodes -> "Episode Appearances"
        is ItemListSource.PersonEpisodes -> "Episode Credits"
    }

    private fun defaultSubtitleFor(source: ItemListSource): String = when (source) {
        ItemListSource.UpcomingAnime -> "Be the first to know about upcoming anime"
        ItemListSource.UpcomingManga -> "Upcoming manga & light novel releases"
        ItemListSource.UpcomingGames -> "Upcoming video game releases"
        ItemListSource.AdaptedManga -> "Manga & light novels adapted into anime"
        ItemListSource.AdaptedGames -> "Video games adapted into anime"
        is ItemListSource.Trailers -> "Watch official promotional videos & trailers"
        is ItemListSource.MuseumOverview -> "Explore catalog milestones across the years"
        is ItemListSource.MuseumYear -> "Catalog titles released in ${source.year}"
        else -> ""
    }
}
