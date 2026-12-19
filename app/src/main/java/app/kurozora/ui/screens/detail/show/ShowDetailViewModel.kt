package app.kurozora.ui.screens.detail.show

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.detail.DetailData
import app.kurozora.ui.screens.detail.InfoCard
import app.kurozora.ui.screens.detail.withImmutableVote
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FavoriteStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideReportReason
import kurozorakit.data.enums.ReminderStatus
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest
import kurozorakit.data.models.season.Season
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.data.models.studio.Studio
import kurozorakit.shared.Result
import kotlin.math.roundToInt

/**
 * `ShowDetailViewModel` hydrating full Show details, live Reviews, Parents Guide,
 * separate Related Anime/Manga/Games (with relation badges), and More by Studio.
 */
class ShowDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow<ShowDetailState>(ShowDetailState.Loading)
    val state: StateFlow<ShowDetailState> = _state.asStateFlow()

    private var lastLoadedShowId: String? = null
    private var lastLoadedAuthKey: String? = null

    private fun currentAuthKey(): String =
        accountManager?.activeAccount?.value?.let { "${it.id}:${it.token.hashCode()}" }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun fetchShowDetails(showId: String, forceRefresh: Boolean = false) {
        val authKey = currentAuthKey()
        val currentSuccess = _state.value as? ShowDetailState.Success
        if (!forceRefresh &&
            currentSuccess != null &&
            lastLoadedAuthKey == authKey &&
            (lastLoadedShowId == showId || currentSuccess.detail.id == showId)
        ) {
            return
        }
        viewModelScope.launch {
            _state.value = ShowDetailState.Loading
            val showRes = kurozoraKit.show().getShow(
                id = showId,
                relationships = listOf(
                    "cast", "characters", "related-shows", "related-games", "related-literatures",
                    "seasons", "songs", "staff", "studios"
                ),
                forceRefresh = forceRefresh,
            )

            val sdkShow = when (showRes) {
                is Result.Success -> showRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.value = ShowDetailState.Error(ErrorMessageProvider.getMessage(showRes.error))
                    return@launch
                }
            }
            if (sdkShow == null) {
                _state.value = ShowDetailState.Error("Anime #$showId was not found.")
                return@launch
            }

            val attrs = sdkShow.attributes
            val rels = sdkShow.relationships
            val score = attrs.stats?.ratingAverage ?: 0.0
            val ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0
            val positivePercent = if (score > 0.0) ((score / 5.0) * 100.0).roundToInt().coerceIn(0, 100) else 0
            val languagesText = attrs.languages.joinToString(", ") { it.name }.ifBlank { "Japanese" }

            val baseDetail = DetailData(
                kind = KKLibrary.Kind.SHOWS,
                id = sdkShow.id,
                slug = attrs.slug,
                title = attrs.title,
                originalTitle = attrs.originalTitle,
                tagline = attrs.tagline,
                synopsis = attrs.synopsis?.takeIf { it.isNotBlank() } ?: "No synopsis available yet.",
                mediaType = attrs.type.name,
                tvRating = attrs.tvRating.name,
                airingStatus = attrs.status.name,
                episodesOrChapters = if (attrs.episodeCount > 0) "${attrs.episodeCount} Episodes" else "TBA",
                duration = attrs.duration.ifBlank { "24m" },
                seasonAndYear = attrs.airSeason ?: attrs.status.name,
                studioName = attrs.studio.orEmpty(),
                primaryStudioId = rels?.studios?.data?.firstOrNull()?.id,
                country = attrs.countryOfOrigin?.name.orEmpty(),
                languages = languagesText,
                score = score,
                ratingsCount = ratingsCount,
                rank = attrs.stats?.rankGlobal,
                positivePercent = positivePercent,
                posterUrl = attrs.poster.usableImageUrl(),
                bannerUrl = attrs.banner.usableImageUrl(),
                videoUrl = attrs.videoUrl,
                primaryColorHex = attrs.banner?.backgroundColor ?: attrs.poster?.backgroundColor,
                accentColorHex = attrs.poster?.textColor1,
                nextReleaseLabel = listOfNotNull(
                    attrs.airDay,
                    attrs.airTime?.toString()?.substringAfter("T")?.take(5)?.let { "$it UTC" }
                ).joinToString(" at ").ifBlank { null },
                nextReleaseEpochSeconds = attrs.nextBroadcastAt?.epochSeconds,
                infos = buildList {
                    add(InfoCard("Type", attrs.type.name, attrs.type.description))
                    add(InfoCard("Source", attrs.source.name, attrs.source.description))
                    if (!attrs.genres.isNullOrEmpty()) add(InfoCard("Genres", attrs.genres.orEmpty().joinToString(", ")))
                    if (!attrs.themes.isNullOrEmpty()) add(InfoCard("Themes", attrs.themes.orEmpty().joinToString(", ")))
                    add(
                        InfoCard(
                            title = "Episodes",
                            value = if (attrs.episodeCount > 0) "${attrs.episodeCount}" else "TBA",
                            subtitle = if (attrs.seasonCount > 0) {
                                "${attrs.seasonCount} ${if (attrs.seasonCount == 1) "Season" else "Seasons"}"
                            } else ""
                        )
                    )
                    if (attrs.duration.isNotBlank()) {
                        add(
                            InfoCard(
                                title = "Duration",
                                value = attrs.duration,
                                subtitle = attrs.durationTotal
                                    .takeIf { it.isNotBlank() && it != attrs.duration }
                                    ?.let { "Total: $it" }
                                    .orEmpty()
                            )
                        )
                    }
                    val broadcastValue = listOfNotNull(
                        attrs.airDay?.takeIf { it.isNotBlank() },
                        attrs.airTime?.toString()?.substringAfter("T")?.take(5)?.let { "$it UTC" }
                    ).joinToString(" at ")
                    if (broadcastValue.isNotBlank()) {
                        add(InfoCard("Broadcast", broadcastValue, attrs.airSeason.orEmpty()))
                    }
                    val airedStart = formatDisplayDate(attrs.startedAt ?: attrs.firstAired)
                    val airedEnd = formatDisplayDate(attrs.endedAt ?: attrs.lastAired)
                    if (!airedStart.isNullOrBlank()) {
                        add(
                            InfoCard(
                                title = "Aired",
                                value = airedStart,
                                subtitle = airedEnd?.let { "to $it" } ?: attrs.airSeason.orEmpty()
                            )
                        )
                    } else {
                        attrs.airSeason?.takeIf { it.isNotBlank() }?.let {
                            add(InfoCard("Aired", it, attrs.status.name))
                        }
                    }
                    add(InfoCard("TV Rating", attrs.tvRating.name, attrs.tvRating.description))
                    attrs.countryOfOrigin?.name?.takeIf { it.isNotBlank() }?.let {
                        add(InfoCard("Country of Origin", it))
                    }
                    add(InfoCard("Languages", languagesText))
                },
                libraryStatus = attrs.library?.status ?: KKLibrary.Status.NONE,
                isFavorited = attrs.library?.favoriteStatus == FavoriteStatus.favorited,
                isReminded = attrs.library?.reminderStatus == ReminderStatus.reminded,
                givenRating = attrs.library?.rating,
                givenReview = attrs.library?.review,
                characters = rels?.characters?.data.orEmpty(),
                staff = rels?.staff?.data.orEmpty(),
                showSongs = rels?.showSongs?.data.orEmpty(),
                relatedShows = rels?.relatedShows?.data.orEmpty(),
                relatedLiteratures = rels?.relatedLiteratures?.data.orEmpty(),
                relatedGames = rels?.relatedGames?.data.orEmpty(),
            )
            lastLoadedShowId = showId
            lastLoadedAuthKey = authKey
            _state.value = ShowDetailState.Success(baseDetail)

            val seasonIds = rels?.seasons?.data?.map { it.id }.orEmpty().take(15)
            val castIds = rels?.cast?.data?.map { it.id }.orEmpty().take(15)
            val studioIds = rels?.studios?.data?.map { it.id }.orEmpty().take(10)

            val seasonsD = async {
                val ids = seasonIds.ifEmpty {
                    (kurozoraKit.show().getShowSeasons(sdkShow.id, limit = 15) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty()
                }
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Season>(ItemType.Season, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val castD = async {
                val ids = castIds.ifEmpty {
                    (kurozoraKit.show().getShowCast(sdkShow.id, limit = 15) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty()
                }
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Cast>(ItemType.Cast, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val studiosD = async {
                val directStudios = (kurozoraKit.show().getShowStudios(sdkShow.id, limit = 15) as? Result.Success)
                    ?.data?.data.orEmpty()
                if (directStudios.isNotEmpty()) {
                    directStudios
                } else if (studioIds.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Studio>(ItemType.Studio, studioIds)
                    studioIds.mapNotNull { map[it] }
                } else emptyList()
            }
            val staffD = async {
                if (baseDetail.staff.isNotEmpty()) baseDetail.staff
                else (kurozoraKit.show().getShowStaff(sdkShow.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val songsD = async {
                if (baseDetail.showSongs.isNotEmpty()) baseDetail.showSongs
                else (kurozoraKit.show().getShowSongs(sdkShow.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedShowsD = async {
                if (baseDetail.relatedShows.isNotEmpty()) baseDetail.relatedShows
                else (kurozoraKit.show().getRelatedShows(sdkShow.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedLitsD = async {
                if (baseDetail.relatedLiteratures.isNotEmpty()) baseDetail.relatedLiteratures
                else (kurozoraKit.show().getRelatedLiteratures(sdkShow.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedGamesD = async {
                if (baseDetail.relatedGames.isNotEmpty()) baseDetail.relatedGames
                else (kurozoraKit.show().getRelatedGames(sdkShow.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val moreByStudioD = async {
                val ids = (kurozoraKit.show().getMoreByStudio(sdkShow.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Show>(ItemType.Show, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.show().getShowReviews(sdkShow.id, limit = 15) }
            val pgD = async { kurozoraKit.parentalGuide().getShowParentalGuide(sdkShow.id) }
            val languagesD = async {
                runCatching {
                    (kurozoraKit.show().getShowLanguages(sdkShow.id, limit = 50) as? Result.Success)?.data?.data
                }.getOrNull()
            }
            val castLanguagesD = async {
                (kurozoraKit.show().getShowCastLanguages(sdkShow.id) as? Result.Success)?.data?.data.orEmpty().distinctBy { it.code }
            }

            val seasons = seasonsD.await()
            val cast = castD.await()
            val studios = studiosD.await()
            val staff = staffD.await()
            val showSongs = songsD.await()
            val relatedShows = relatedShowsD.await()
            val relatedLiteratures = relatedLitsD.await()
            val relatedGames = relatedGamesD.await()
            val moreByStudio = moreByStudioD.await()
            val reviewsRes = reviewsD.await()
            val pgRes = pgD.await()
            val supportedLanguages = languagesD.await()
            val castLanguages = castLanguagesD.await()

            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }
            val parentalGuide = (pgRes as? Result.Success)?.data?.data
            val parentalGuideError = (pgRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            val resolvedPrimaryStudioId = studios.firstOrNull {
                !attrs.studio.isNullOrBlank() && it.attributes.name.equals(attrs.studio, ignoreCase = true)
            }?.id ?: studios.firstOrNull { it.attributes.isStudio == true }?.id
                ?: studios.firstOrNull()?.id

            _state.update { current ->
                if (current is ShowDetailState.Success && current.detail.id == sdkShow.id) {
                    current.copy(
                        detail = current.detail.copy(
                            seasons = seasons,
                            cast = cast,
                            castLanguages = castLanguages,
                            studios = studios,
                            primaryStudioId = resolvedPrimaryStudioId ?: current.detail.primaryStudioId,
                            staff = staff,
                            showSongs = showSongs,
                            relatedShows = relatedShows,
                            relatedLiteratures = relatedLiteratures,
                            relatedGames = relatedGames,
                            moreByStudioShows = moreByStudio,
                            reviews = reviews,
                            reviewsError = reviewsError,
                            parentalGuide = parentalGuide,
                            parentalGuideError = parentalGuideError,
                            supportedLanguages = supportedLanguages ?: current.detail.supportedLanguages,
                            languagesLoaded = supportedLanguages != null || current.detail.languagesLoaded,
                        )
                    )
                } else current
            }
        }
    }

    /** Reloads the cast shelf with the cast voicing in [languageCode]. */
    fun selectCastLanguage(languageCode: String) {
        val current = _state.value as? ShowDetailState.Success ?: return
        val detail = current.detail
        val effective = detail.selectedCastLanguage ?: detail.castLanguages.firstOrNull()?.code
        if (effective == languageCode || detail.isLoadingCast) return
        val showId = detail.id
        _state.update {
            if (it is ShowDetailState.Success && it.detail.id == showId) {
                it.copy(detail = it.detail.copy(selectedCastLanguage = languageCode, isLoadingCast = true))
            } else it
        }
        viewModelScope.launch {
            val ids = (kurozoraKit.show().getShowCast(showId, limit = 15, language = languageCode) as? Result.Success)
                ?.data?.data?.map { it.id }
            val cast = ids?.let { list ->
                val map = if (list.isEmpty()) emptyMap() else itemBatchFetcher.fetchTyped<Cast>(ItemType.Cast, list)
                list.mapNotNull { map[it] }
            }
            _state.update {
                if (it is ShowDetailState.Success && it.detail.id == showId) {
                    it.copy(
                        detail = it.detail.copy(
                            cast = cast ?: it.detail.cast,
                            selectedCastLanguage = if (cast != null) languageCode else detail.selectedCastLanguage,
                            isLoadingCast = false,
                        )
                    )
                } else it
            }
        }
    }

    fun loadSupportedLanguages() {
        val current = _state.value as? ShowDetailState.Success ?: return
        if (current.detail.languagesLoaded || current.detail.isLoadingLanguages) return
        val mediaId = current.detail.id
        _state.update {
            if (it is ShowDetailState.Success && it.detail.id == mediaId) {
                it.copy(detail = it.detail.copy(isLoadingLanguages = true))
            } else it
        }
        viewModelScope.launch {
            val fetched = runCatching {
                (kurozoraKit.show().getShowLanguages(mediaId, limit = 50) as? Result.Success)?.data?.data
            }.getOrNull()
            _state.update {
                if (it is ShowDetailState.Success && it.detail.id == mediaId) {
                    it.copy(
                        detail = it.detail.copy(
                            supportedLanguages = fetched ?: it.detail.supportedLanguages,
                            isLoadingLanguages = false,
                            languagesLoaded = true,
                        )
                    )
                } else it
            }
        }
    }

    fun updateFavoriteStatus(isAuthenticated: Boolean = true, onSync: ((Boolean) -> Unit)? = null) {
        if (!isAuthenticated) return
        val current = _state.value as? ShowDetailState.Success ?: return
        val previous = current.detail.isFavorited
        val next = !previous
        _state.update {
            if (it is ShowDetailState.Success) it.copy(detail = it.detail.copy(isFavorited = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateFavorite(current.detail.id, KKLibrary.Kind.SHOWS, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isFavorited = previous))
                    } else it
                }
                onSync?.invoke(previous)
            }
        }
    }

    fun updateReminderStatus(isAuthenticated: Boolean = true, onSync: ((Boolean) -> Unit)? = null) {
        if (!isAuthenticated) return
        val current = _state.value as? ShowDetailState.Success ?: return
        val previous = current.detail.isReminded
        val next = !previous
        _state.update {
            if (it is ShowDetailState.Success) it.copy(detail = it.detail.copy(isReminded = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateReminder(current.detail.id, KKLibrary.Kind.SHOWS, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isReminded = previous))
                    } else it
                }
                onSync?.invoke(previous)
            } else if (res is Result.Success) {
                EpisodeReminderScheduler.triggerImmediateSyncIfEnabledFromKoin()
            }
        }
    }

    fun refreshReviews() {
        val current = _state.value as? ShowDetailState.Success ?: return
        val showId = current.detail.id
        viewModelScope.launch {
            when (val res = kurozoraKit.show().getShowReviews(showId, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == showId) {
                        it.copy(detail = it.detail.copy(reviews = res.data.data, reviewsError = null))
                    } else it
                }
                is Result.Error -> _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == showId) {
                        it.copy(detail = it.detail.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)))
                    } else it
                }
            }
        }
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val current = _state.value as? ShowDetailState.Success ?: return null
        val previousReviews = current.detail.reviews
        val target = previousReviews.firstOrNull { it.id == reviewId } ?: return null
        val updatedReview = target.withImmutableVote(targetVote)
        val desiredVote = updatedReview.attributes.isHelpful

        _state.update {
            if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                it.copy(detail = it.detail.copy(reviews = it.detail.reviews.map { r -> if (r.id == reviewId) updatedReview else r }))
            } else it
        }

        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(reviews = previousReviews))
                    } else it
                }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    fun updateOwnRatingAndReview(rating: Double?, reviewText: String?) {
        _state.update {
            if (it is ShowDetailState.Success) {
                it.copy(
                    detail = it.detail.copy(
                        givenRating = rating?.takeIf { score -> score > 0.0 },
                        givenReview = reviewText?.takeIf { text -> text.isNotBlank() },
                    )
                )
            } else it
        }
    }

    suspend fun deleteReview(reviewId: String): String? {
        val current = _state.value as? ShowDetailState.Success ?: return null
        val res = kurozoraKit.review().deleteReview(reviewId)
        return when (res) {
            is Result.Success -> {
                _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(
                            detail = it.detail.copy(
                                reviews = it.detail.reviews.filterNot { r -> r.id == reviewId },
                                givenRating = null,
                                givenReview = null,
                            )
                        )
                    } else it
                }
                null
            }
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }

    suspend fun voteParentalGuideEntry(entryId: String, targetVote: Boolean): String? {
        val current = _state.value as? ShowDetailState.Success ?: return null
        val previousPg = current.detail.parentalGuide ?: return null
        val target = previousPg.entries.firstOrNull { it.id == entryId } ?: return null
        val updatedEntry = target.withImmutableVote(targetVote)
        val desiredVote = updatedEntry.attributes.isHelpful

        _state.update {
            if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                it.copy(
                    detail = it.detail.copy(
                        parentalGuide = previousPg.copy(
                            entries = previousPg.entries.map { e -> if (e.id == entryId) updatedEntry else e }
                        )
                    )
                )
            } else it
        }

        return when (val res = kurozoraKit.parentalGuide().voteEntry(entryId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update {
                    if (it is ShowDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(parentalGuide = previousPg))
                    } else it
                }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    suspend fun reportParentalGuideEntry(
        entryId: String,
        reason: ParentalGuideReportReason,
        details: String?,
    ): String? {
        return when (val res = kurozoraKit.parentalGuide().reportEntry(entryId, reason, details?.ifBlank { null })) {
            is Result.Success -> null
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }

    suspend fun submitParentalGuideEntry(request: ParentalGuideEntryRequest): String? {
        val current = _state.value as? ShowDetailState.Success ?: return "Show not loaded."
        val showId = current.detail.id
        return when (val res = kurozoraKit.parentalGuide().submitShowEntry(showId, request)) {
            is Result.Success -> {
                val refreshed = kurozoraKit.parentalGuide().getShowParentalGuide(showId)
                if (refreshed is Result.Success) {
                    _state.update {
                        if (it is ShowDetailState.Success && it.detail.id == showId) {
                            it.copy(detail = it.detail.copy(parentalGuide = refreshed.data.data, parentalGuideError = null))
                        } else it
                    }
                }
                null
            }
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }
}
