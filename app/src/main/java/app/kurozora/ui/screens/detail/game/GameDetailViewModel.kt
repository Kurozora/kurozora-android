package app.kurozora.ui.screens.detail.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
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
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio
import kurozorakit.shared.Result
import kotlin.math.roundToInt

/**
 * `GameDetailViewModel` hydrating full Game details:
 * cast (via `fetchGameCast`), characters, songs, staff, studios, live reviews, Parents Guide,
 * separate Related Anime/Manga/Games (with relation badges), and More by Studio.
 */
class GameDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow<GameDetailState>(GameDetailState.Loading)
    val state: StateFlow<GameDetailState> = _state.asStateFlow()

    private var lastLoadedGameId: String? = null
    private var lastLoadedAuthKey: String? = null

    private fun currentAuthKey(): String =
        accountManager?.activeAccount?.value?.let { "${it.id}:${it.token.hashCode()}" }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun fetchGameDetails(gameId: String, forceRefresh: Boolean = false) {
        val authKey = currentAuthKey()
        val currentSuccess = _state.value as? GameDetailState.Success
        if (!forceRefresh &&
            currentSuccess != null &&
            lastLoadedAuthKey == authKey &&
            (lastLoadedGameId == gameId || currentSuccess.detail.id == gameId)
        ) {
            return
        }
        viewModelScope.launch {
            _state.value = GameDetailState.Loading
            val gameRes = kurozoraKit.game().getGame(
                id = gameId,
                relationships = listOf(
                    "cast", "characters", "people", "related-shows", "related-games", "related-literatures",
                    "songs", "staff", "studios"
                ),
                forceRefresh = forceRefresh,
            )

            val sdkGame = when (gameRes) {
                is Result.Success -> gameRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.value = GameDetailState.Error(ErrorMessageProvider.getMessage(gameRes.error))
                    return@launch
                }
            }
            if (sdkGame == null) {
                _state.value = GameDetailState.Error("Game #$gameId was not found.")
                return@launch
            }

            val attrs = sdkGame.attributes
            val rels = sdkGame.relationships
            val score = attrs.stats?.ratingAverage ?: 0.0
            val ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0
            val positivePercent = if (score > 0.0) ((score / 5.0) * 100.0).roundToInt().coerceIn(0, 100) else 0
            val languagesText = attrs.languages.orEmpty().joinToString(", ") { it.name }.ifBlank { "Japanese" }

            val baseDetail = DetailData(
                kind = KKLibrary.Kind.GAMES,
                id = sdkGame.id,
                slug = attrs.slug,
                title = attrs.title,
                originalTitle = attrs.originalTitle,
                tagline = attrs.tagline,
                synopsis = attrs.synopsis?.takeIf { it.isNotBlank() } ?: "No synopsis available yet.",
                mediaType = attrs.type.name,
                tvRating = attrs.tvRating.name,
                airingStatus = attrs.status.name,
                episodesOrChapters = if (attrs.editionCount > 0) "${attrs.editionCount} Editions" else "Standard Edition",
                duration = attrs.duration.ifBlank { "—" },
                seasonAndYear = attrs.publicationSeason ?: attrs.status.name,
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
                infos = buildList {
                    add(InfoCard("Type", attrs.type.name, attrs.type.description))
                    add(InfoCard("Source", attrs.source.name, attrs.source.description))
                    if (!attrs.genres.isNullOrEmpty()) add(InfoCard("Genres", attrs.genres.orEmpty().joinToString(", ")))
                    if (!attrs.themes.isNullOrEmpty()) add(InfoCard("Themes", attrs.themes.orEmpty().joinToString(", ")))
                    add(InfoCard("Editions", if (attrs.editionCount > 0) "${attrs.editionCount}" else "1"))
                    if (attrs.duration.isNotBlank()) {
                        add(
                            InfoCard(
                                title = "Duration",
                                value = attrs.duration,
                                subtitle = attrs.durationTotal
                                    .takeIf { it.isNotBlank() && it != attrs.duration }
                                    ?.let { "Completionist: $it" }
                                    .orEmpty()
                            )
                        )
                    }
                    val releasedDate = formatDisplayDate(attrs.publishedAt ?: attrs.startedAt)
                    if (!releasedDate.isNullOrBlank()) {
                        add(
                            InfoCard(
                                title = "Released",
                                value = releasedDate,
                                subtitle = attrs.publicationSeason.orEmpty()
                            )
                        )
                    } else {
                        attrs.publicationSeason?.takeIf { it.isNotBlank() }?.let {
                            add(InfoCard("Released", it, attrs.status.name))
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
            lastLoadedGameId = gameId
            lastLoadedAuthKey = authKey
            _state.value = GameDetailState.Success(baseDetail)

            val castIds = rels?.cast?.data?.map { it.id }.orEmpty().take(15)
            val peopleIds = rels?.people?.data?.map { it.id }.orEmpty().take(15)
            val songIds = rels?.songs?.data?.map { it.id }.orEmpty().take(15)
            val studioIds = rels?.studios?.data?.map { it.id }.orEmpty().take(10)

            val castD = async {
                val ids = castIds.ifEmpty {
                    (kurozoraKit.game().getGameCast(sdkGame.id, limit = 15) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty()
                }
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchGameCast(ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val charsD = async {
                if (baseDetail.characters.isNotEmpty()) baseDetail.characters
                else {
                    val ids = (kurozoraKit.game().getGameCharacters(sdkGame.id, limit = 15) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty().take(15)
                    if (ids.isNotEmpty()) {
                        val map = itemBatchFetcher.fetchTyped<Character>(ItemType.Character, ids)
                        ids.mapNotNull { map[it] }
                    } else emptyList()
                }
            }
            val staffD = async {
                if (baseDetail.staff.isNotEmpty()) baseDetail.staff
                else (kurozoraKit.game().getGameStaff(sdkGame.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val peopleD = async {
                if (peopleIds.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Person>(ItemType.Person, peopleIds)
                    peopleIds.mapNotNull { map[it] }
                } else emptyList()
            }
            val showSongsD = async {
                if (baseDetail.showSongs.isNotEmpty()) baseDetail.showSongs
                else (kurozoraKit.game().getGameSongs(sdkGame.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val songsD = async {
                if (songIds.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Song>(ItemType.Song, songIds)
                    songIds.mapNotNull { map[it] }
                } else emptyList()
            }
            val studiosD = async {
                val directStudios = (kurozoraKit.game().getGameStudios(sdkGame.id, limit = 15) as? Result.Success)
                    ?.data?.data.orEmpty()
                if (directStudios.isNotEmpty()) {
                    directStudios
                } else if (studioIds.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Studio>(ItemType.Studio, studioIds)
                    studioIds.mapNotNull { map[it] }
                } else emptyList()
            }
            val relatedShowsD = async {
                if (baseDetail.relatedShows.isNotEmpty()) baseDetail.relatedShows
                else (kurozoraKit.game().getRelatedShows(sdkGame.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedLitsD = async {
                if (baseDetail.relatedLiteratures.isNotEmpty()) baseDetail.relatedLiteratures
                else (kurozoraKit.game().getRelatedLiteratures(sdkGame.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedGamesD = async {
                if (baseDetail.relatedGames.isNotEmpty()) baseDetail.relatedGames
                else (kurozoraKit.game().getRelatedGames(sdkGame.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val moreByStudioD = async {
                val ids = (kurozoraKit.game().getMoreByStudio(sdkGame.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Game>(ItemType.Game, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.game().getGameReviews(sdkGame.id, limit = 15) }
            val pgD = async { kurozoraKit.parentalGuide().getGameParentalGuide(sdkGame.id) }
            val languagesD = async {
                runCatching {
                    (kurozoraKit.game().getGameLanguages(sdkGame.id, limit = 50) as? Result.Success)?.data?.data
                }.getOrNull()
            }
            val castLanguagesD = async {
                (kurozoraKit.game().getGameCastLanguages(sdkGame.id) as? Result.Success)?.data?.data.orEmpty().distinctBy { it.code }
            }

            val cast = castD.await()
            val castLanguages = castLanguagesD.await()
            val characters = charsD.await()
            val staff = staffD.await()
            val people = peopleD.await()
            val showSongs = showSongsD.await()
            val songs = songsD.await()
            val studios = studiosD.await()
            val relatedShows = relatedShowsD.await()
            val relatedLiteratures = relatedLitsD.await()
            val relatedGames = relatedGamesD.await()
            val moreByStudio = moreByStudioD.await()
            val reviewsRes = reviewsD.await()
            val pgRes = pgD.await()
            val supportedLanguages = languagesD.await()

            val reviews = (reviewsRes as? Result.Success)?.data?.data.orEmpty()
            val reviewsError = (reviewsRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }
            val parentalGuide = (pgRes as? Result.Success)?.data?.data
            val parentalGuideError = (pgRes as? Result.Error)?.let { ErrorMessageProvider.getMessage(it.error) }

            val resolvedPrimaryStudioId = studios.firstOrNull {
                !attrs.studio.isNullOrBlank() && it.attributes.name.equals(attrs.studio, ignoreCase = true)
            }?.id ?: studios.firstOrNull { it.attributes.isStudio == true }?.id
                ?: studios.firstOrNull()?.id

            _state.update { current ->
                if (current is GameDetailState.Success && current.detail.id == sdkGame.id) {
                    current.copy(
                        detail = current.detail.copy(
                            cast = cast,
                            castLanguages = castLanguages,
                            characters = characters,
                            staff = staff,
                            people = people,
                            showSongs = showSongs,
                            songs = songs,
                            studios = studios,
                            primaryStudioId = resolvedPrimaryStudioId ?: current.detail.primaryStudioId,
                            relatedShows = relatedShows,
                            relatedLiteratures = relatedLiteratures,
                            relatedGames = relatedGames,
                            moreByStudioGames = moreByStudio,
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
        val current = _state.value as? GameDetailState.Success ?: return
        val detail = current.detail
        val effective = detail.selectedCastLanguage ?: detail.castLanguages.firstOrNull()?.code
        if (effective == languageCode || detail.isLoadingCast) return
        val gameId = detail.id
        _state.update {
            if (it is GameDetailState.Success && it.detail.id == gameId) {
                it.copy(detail = it.detail.copy(selectedCastLanguage = languageCode, isLoadingCast = true))
            } else it
        }
        viewModelScope.launch {
            val ids = (kurozoraKit.game().getGameCast(gameId, limit = 15, language = languageCode) as? Result.Success)
                ?.data?.data?.map { it.id }
            val cast = ids?.let { list ->
                val map = if (list.isEmpty()) emptyMap() else itemBatchFetcher.fetchGameCast(list)
                list.mapNotNull { map[it] }
            }
            _state.update {
                if (it is GameDetailState.Success && it.detail.id == gameId) {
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
        val current = _state.value as? GameDetailState.Success ?: return
        if (current.detail.languagesLoaded || current.detail.isLoadingLanguages) return
        val mediaId = current.detail.id
        _state.update {
            if (it is GameDetailState.Success && it.detail.id == mediaId) {
                it.copy(detail = it.detail.copy(isLoadingLanguages = true))
            } else it
        }
        viewModelScope.launch {
            val fetched = runCatching {
                (kurozoraKit.game().getGameLanguages(mediaId, limit = 50) as? Result.Success)?.data?.data
            }.getOrNull()
            _state.update {
                if (it is GameDetailState.Success && it.detail.id == mediaId) {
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
        val current = _state.value as? GameDetailState.Success ?: return
        val previous = current.detail.isFavorited
        val next = !previous
        _state.update {
            if (it is GameDetailState.Success) it.copy(detail = it.detail.copy(isFavorited = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateFavorite(current.detail.id, KKLibrary.Kind.GAMES, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isFavorited = previous))
                    } else it
                }
                onSync?.invoke(previous)
            }
        }
    }

    fun updateReminderStatus(isAuthenticated: Boolean = true, onSync: ((Boolean) -> Unit)? = null) {
        if (!isAuthenticated) return
        val current = _state.value as? GameDetailState.Success ?: return
        val previous = current.detail.isReminded
        val next = !previous
        _state.update {
            if (it is GameDetailState.Success) it.copy(detail = it.detail.copy(isReminded = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateReminder(current.detail.id, KKLibrary.Kind.GAMES, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isReminded = previous))
                    } else it
                }
                onSync?.invoke(previous)
            }
        }
    }

    fun refreshReviews() {
        val current = _state.value as? GameDetailState.Success ?: return
        val gameId = current.detail.id
        viewModelScope.launch {
            when (val res = kurozoraKit.game().getGameReviews(gameId, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it is GameDetailState.Success && it.detail.id == gameId) {
                        it.copy(detail = it.detail.copy(reviews = res.data.data, reviewsError = null))
                    } else it
                }
                is Result.Error -> _state.update {
                    if (it is GameDetailState.Success && it.detail.id == gameId) {
                        it.copy(detail = it.detail.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)))
                    } else it
                }
            }
        }
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val current = _state.value as? GameDetailState.Success ?: return null
        val previousReviews = current.detail.reviews
        val target = previousReviews.firstOrNull { it.id == reviewId } ?: return null
        val updatedReview = target.withImmutableVote(targetVote)
        val desiredVote = updatedReview.attributes.isHelpful

        _state.update {
            if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
                it.copy(detail = it.detail.copy(reviews = it.detail.reviews.map { r -> if (r.id == reviewId) updatedReview else r }))
            } else it
        }

        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update {
                    if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(reviews = previousReviews))
                    } else it
                }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    fun updateOwnRatingAndReview(rating: Double?, reviewText: String?) {
        _state.update {
            if (it is GameDetailState.Success) {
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
        val current = _state.value as? GameDetailState.Success ?: return null
        return when (val res = kurozoraKit.review().deleteReview(reviewId)) {
            is Result.Success -> {
                _state.update {
                    if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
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
        val current = _state.value as? GameDetailState.Success ?: return null
        val previousPg = current.detail.parentalGuide ?: return null
        val target = previousPg.entries.firstOrNull { it.id == entryId } ?: return null
        val updatedEntry = target.withImmutableVote(targetVote)
        val desiredVote = updatedEntry.attributes.isHelpful

        _state.update {
            if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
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
                    if (it is GameDetailState.Success && it.detail.id == current.detail.id) {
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
        val current = _state.value as? GameDetailState.Success ?: return "Game not loaded."
        val gameId = current.detail.id
        return when (val res = kurozoraKit.parentalGuide().submitGameEntry(gameId, request)) {
            is Result.Success -> {
                val refreshed = kurozoraKit.parentalGuide().getGameParentalGuide(gameId)
                if (refreshed is Result.Success) {
                    _state.update {
                        if (it is GameDetailState.Success && it.detail.id == gameId) {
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
