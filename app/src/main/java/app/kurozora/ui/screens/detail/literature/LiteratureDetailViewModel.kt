package app.kurozora.ui.screens.detail.literature

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.formatNumber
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.FavoriteStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideReportReason
import kurozorakit.data.enums.ReminderStatus
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.studio.Studio
import kurozorakit.shared.Result
import kotlin.math.roundToInt

/**
 * `LiteratureDetailViewModel` hydrating full Manga/Light Novel details:
 * characters (no voice cast for print media), staff, studios, live reviews, Parents Guide,
 * separate Related Anime/Manga/Games (with relation badges), and More by Studio.
 */
class LiteratureDetailViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    private val _state = MutableStateFlow<LiteratureDetailState>(LiteratureDetailState.Loading)
    val state: StateFlow<LiteratureDetailState> = _state.asStateFlow()

    private var lastLoadedLiteratureId: String? = null
    private var lastLoadedAuthKey: String? = null

    private fun currentAuthKey(): String =
        accountManager?.activeAccount?.value?.let { "${it.id}:${it.token.hashCode()}" }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun fetchLiteratureDetails(literatureId: String, forceRefresh: Boolean = false) {
        val authKey = currentAuthKey()
        val currentSuccess = _state.value as? LiteratureDetailState.Success
        if (!forceRefresh &&
            currentSuccess != null &&
            lastLoadedAuthKey == authKey &&
            (lastLoadedLiteratureId == literatureId || currentSuccess.detail.id == literatureId)
        ) {
            return
        }
        viewModelScope.launch {
            _state.value = LiteratureDetailState.Loading
            val litRes = kurozoraKit.literature().getLiterature(
                id = literatureId,
                relationships = listOf(
                    "characters", "people", "related-shows", "related-games", "related-literatures", "staff", "studios"
                ),
                forceRefresh = forceRefresh,
            )

            val sdkLit = when (litRes) {
                is Result.Success -> litRes.data.data.firstOrNull()
                is Result.Error -> {
                    _state.value = LiteratureDetailState.Error(ErrorMessageProvider.getMessage(litRes.error))
                    return@launch
                }
            }
            if (sdkLit == null) {
                _state.value = LiteratureDetailState.Error("Literature #$literatureId was not found.")
                return@launch
            }

            val attrs = sdkLit.attributes
            val rels = sdkLit.relationships
            val score = attrs.stats?.ratingAverage ?: 0.0
            val ratingsCount = attrs.stats?.ratingCount?.toInt() ?: 0
            val positivePercent = if (score > 0.0) ((score / 5.0) * 100.0).roundToInt().coerceIn(0, 100) else 0
            val languagesText = attrs.languages.orEmpty().joinToString(", ") { it.name }.ifBlank { "Japanese" }

            val baseDetail = DetailData(
                kind = KKLibrary.Kind.LITERATURES,
                id = sdkLit.id,
                slug = attrs.slug,
                title = attrs.title,
                originalTitle = attrs.originalTitle,
                tagline = attrs.tagline,
                synopsis = attrs.synopsis?.takeIf { it.isNotBlank() } ?: strings.get(R.string.detail_no_synopsis),
                mediaType = attrs.type.name,
                tvRating = attrs.tvRating.name,
                airingStatus = attrs.status.name,
                episodesOrChapters = if (attrs.chapterCount > 0) strings.quantity(R.plurals.detail_chapter_count, attrs.chapterCount, attrs.chapterCount) else "",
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
                primaryColorHex = attrs.banner?.backgroundColor ?: attrs.poster?.backgroundColor,
                accentColorHex = attrs.poster?.textColor1,
                nextReleaseLabel = listOfNotNull(attrs.publicationDay, attrs.publicationTime)
                    .filter { it.isNotBlank() }
                    .joinToString(strings.get(R.string.detail_day_time_separator))
                    .ifBlank { null },
                nextReleaseEpochSeconds = attrs.nextPublicationAt?.atStartOfDayIn(TimeZone.UTC)?.epochSeconds,
                infos = buildList {
                    add(InfoCard("Type", attrs.type.name, attrs.type.description))
                    add(InfoCard("Source", attrs.source.name, attrs.source.description))
                    if (!attrs.genres.isNullOrEmpty()) add(InfoCard("Genres", attrs.genres.orEmpty().joinToString(", ")))
                    if (!attrs.themes.isNullOrEmpty()) add(InfoCard("Themes", attrs.themes.orEmpty().joinToString(", ")))
                    add(
                        InfoCard(
                            title = "Chapters",
                            value = if (attrs.chapterCount > 0) "${attrs.chapterCount}" else strings.get(R.string.detail_tba),
                            subtitle = if (attrs.pageCount > 0) strings.quantity(R.plurals.detail_page_count, attrs.pageCount, formatNumber(attrs.pageCount)) else ""
                        )
                    )
                    if (attrs.volumeCount > 0) {
                        add(InfoCard("Volumes", "${attrs.volumeCount}"))
                    }
                    if (attrs.duration.isNotBlank()) {
                        add(
                            InfoCard(
                                title = "Duration",
                                value = attrs.duration,
                                subtitle = attrs.durationTotal
                                    .takeIf { it.isNotBlank() && it != attrs.duration }
                                    ?.let { strings.get(R.string.detail_total_duration, it) }
                                    .orEmpty()
                            )
                        )
                    }
                    val pubStart = formatDisplayDate(attrs.startedAt)
                    val pubEnd = formatDisplayDate(attrs.endedAt)
                    if (!pubStart.isNullOrBlank()) {
                        add(
                            InfoCard(
                                title = "Published",
                                value = pubStart,
                                subtitle = pubEnd?.let { strings.get(R.string.detail_date_range_end, it) } ?: attrs.publicationSeason.orEmpty()
                            )
                        )
                    } else {
                        attrs.publicationSeason?.takeIf { it.isNotBlank() }?.let {
                            add(InfoCard("Published", it, attrs.status.name))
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
                relatedShows = rels?.relatedShows?.data.orEmpty(),
                relatedLiteratures = (rels?.relatedLiteratures?.data ?: rels?.relatedMangas?.data).orEmpty(),
                relatedGames = rels?.relatedGames?.data.orEmpty(),
            )
            lastLoadedLiteratureId = literatureId
            lastLoadedAuthKey = authKey
            _state.value = LiteratureDetailState.Success(baseDetail)

            val peopleIds = rels?.people?.data?.map { it.id }.orEmpty().take(15)
            val studioIds = rels?.studios?.data?.map { it.id }.orEmpty().take(10)

            // Manga/Literature has Characters ONLY (no voice Cast).
            val charsD = async {
                if (baseDetail.characters.isNotEmpty()) baseDetail.characters
                else {
                    val ids = (kurozoraKit.literature().getLiteratureCharacters(sdkLit.id, limit = 15) as? Result.Success)
                        ?.data?.data?.map { it.id }.orEmpty().take(15)
                    if (ids.isNotEmpty()) {
                        val map = itemBatchFetcher.fetchTyped<Character>(ItemType.Character, ids)
                        ids.mapNotNull { map[it] }
                    } else emptyList()
                }
            }
            val staffD = async {
                if (baseDetail.staff.isNotEmpty()) baseDetail.staff
                else (kurozoraKit.literature().getLiteratureStaff(sdkLit.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val peopleD = async {
                if (peopleIds.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Person>(ItemType.Person, peopleIds)
                    peopleIds.mapNotNull { map[it] }
                } else emptyList()
            }
            val studiosD = async {
                val directStudios = (kurozoraKit.literature().getLiteratureStudios(sdkLit.id, limit = 15) as? Result.Success)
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
                else (kurozoraKit.literature().getRelatedShows(sdkLit.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedLitsD = async {
                if (baseDetail.relatedLiteratures.isNotEmpty()) baseDetail.relatedLiteratures
                else (kurozoraKit.literature().getRelatedLiteratures(sdkLit.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val relatedGamesD = async {
                if (baseDetail.relatedGames.isNotEmpty()) baseDetail.relatedGames
                else (kurozoraKit.literature().getRelatedGames(sdkLit.id, limit = 15) as? Result.Success)?.data?.data.orEmpty()
            }
            val moreByStudioD = async {
                val ids = (kurozoraKit.literature().getMoreByStudio(sdkLit.id, limit = 15) as? Result.Success)
                    ?.data?.data?.map { it.id }.orEmpty().take(15)
                if (ids.isNotEmpty()) {
                    val map = itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, ids)
                    ids.mapNotNull { map[it] }
                } else emptyList()
            }
            val reviewsD = async { kurozoraKit.literature().getLiteratureReviews(sdkLit.id, limit = 15) }
            val pgD = async { kurozoraKit.parentalGuide().getLiteratureParentalGuide(sdkLit.id) }
            val languagesD = async {
                runCatching {
                    (kurozoraKit.literature().getLiteratureLanguages(sdkLit.id, limit = 50) as? Result.Success)?.data?.data
                }.getOrNull()
            }

            val characters = charsD.await()
            val staff = staffD.await()
            val people = peopleD.await()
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
                if (current is LiteratureDetailState.Success && current.detail.id == sdkLit.id) {
                    current.copy(
                        detail = current.detail.copy(
                            cast = emptyList(),
                            characters = characters,
                            staff = staff,
                            people = people,
                            studios = studios,
                            primaryStudioId = resolvedPrimaryStudioId ?: current.detail.primaryStudioId,
                            relatedShows = relatedShows,
                            relatedLiteratures = relatedLiteratures,
                            relatedGames = relatedGames,
                            moreByStudioLiteratures = moreByStudio,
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

    fun loadSupportedLanguages() {
        val current = _state.value as? LiteratureDetailState.Success ?: return
        if (current.detail.languagesLoaded || current.detail.isLoadingLanguages) return
        val mediaId = current.detail.id
        _state.update {
            if (it is LiteratureDetailState.Success && it.detail.id == mediaId) {
                it.copy(detail = it.detail.copy(isLoadingLanguages = true))
            } else it
        }
        viewModelScope.launch {
            val fetched = runCatching {
                (kurozoraKit.literature().getLiteratureLanguages(mediaId, limit = 50) as? Result.Success)?.data?.data
            }.getOrNull()
            _state.update {
                if (it is LiteratureDetailState.Success && it.detail.id == mediaId) {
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
        val current = _state.value as? LiteratureDetailState.Success ?: return
        val previous = current.detail.isFavorited
        val next = !previous
        _state.update {
            if (it is LiteratureDetailState.Success) it.copy(detail = it.detail.copy(isFavorited = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateFavorite(current.detail.id, KKLibrary.Kind.LITERATURES, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isFavorited = previous))
                    } else it
                }
                onSync?.invoke(previous)
            }
        }
    }

    fun updateReminderStatus(isAuthenticated: Boolean = true, onSync: ((Boolean) -> Unit)? = null) {
        if (!isAuthenticated) return
        val current = _state.value as? LiteratureDetailState.Success ?: return
        val previous = current.detail.isReminded
        val next = !previous
        _state.update {
            if (it is LiteratureDetailState.Success) it.copy(detail = it.detail.copy(isReminded = next)) else it
        }
        onSync?.invoke(next)
        viewModelScope.launch {
            val res = userActionHandler?.updateReminder(current.detail.id, KKLibrary.Kind.LITERATURES, next)
            val queuedOffline = userActionHandler != null && res != null && res.isQueuedOffline()
            if (res is Result.Error && !queuedOffline) {
                _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(isReminded = previous))
                    } else it
                }
                onSync?.invoke(previous)
            }
        }
    }

    fun refreshReviews() {
        val current = _state.value as? LiteratureDetailState.Success ?: return
        val litId = current.detail.id
        viewModelScope.launch {
            when (val res = kurozoraKit.literature().getLiteratureReviews(litId, limit = 15)) {
                is Result.Success -> _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == litId) {
                        it.copy(detail = it.detail.copy(reviews = res.data.data, reviewsError = null))
                    } else it
                }
                is Result.Error -> _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == litId) {
                        it.copy(detail = it.detail.copy(reviewsError = ErrorMessageProvider.getMessage(res.error)))
                    } else it
                }
            }
        }
    }

    suspend fun voteReview(reviewId: String, targetVote: Boolean): String? {
        val current = _state.value as? LiteratureDetailState.Success ?: return null
        val previousReviews = current.detail.reviews
        val target = previousReviews.firstOrNull { it.id == reviewId } ?: return null
        val updatedReview = target.withImmutableVote(targetVote)
        val desiredVote = updatedReview.attributes.isHelpful

        _state.update {
            if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
                it.copy(detail = it.detail.copy(reviews = it.detail.reviews.map { r -> if (r.id == reviewId) updatedReview else r }))
            } else it
        }

        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
                        it.copy(detail = it.detail.copy(reviews = previousReviews))
                    } else it
                }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    fun updateOwnRatingAndReview(rating: Double?, reviewText: String?) {
        _state.update {
            if (it is LiteratureDetailState.Success) {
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
        val current = _state.value as? LiteratureDetailState.Success ?: return null
        return when (val res = kurozoraKit.review().deleteReview(reviewId)) {
            is Result.Success -> {
                _state.update {
                    if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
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
        val current = _state.value as? LiteratureDetailState.Success ?: return null
        val previousPg = current.detail.parentalGuide ?: return null
        val target = previousPg.entries.firstOrNull { it.id == entryId } ?: return null
        val updatedEntry = target.withImmutableVote(targetVote)
        val desiredVote = updatedEntry.attributes.isHelpful

        _state.update {
            if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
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
                    if (it is LiteratureDetailState.Success && it.detail.id == current.detail.id) {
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
        val current = _state.value as? LiteratureDetailState.Success ?: return "Manga not loaded."
        val litId = current.detail.id
        return when (val res = kurozoraKit.parentalGuide().submitLiteratureEntry(litId, request)) {
            is Result.Success -> {
                val refreshed = kurozoraKit.parentalGuide().getLiteratureParentalGuide(litId)
                if (refreshed is Result.Success) {
                    _state.update {
                        if (it is LiteratureDetailState.Success && it.detail.id == litId) {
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
