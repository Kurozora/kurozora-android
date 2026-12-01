package app.kurozora.ui.screens.profile.subscreens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.detail.withImmutableVote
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
import kurozorakit.data.enums.ReportReason
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.studio.Studio
import kurozorakit.shared.Result

enum class ReviewEntityFilter(val label: String) {
    ALL("All"),
    SHOW("Anime"),
    LITERATURE("Manga"),
    GAME("Games"),
    EPISODE("Episodes"),
    SONG("Songs"),
    CHARACTER("Characters"),
    PERSON("People"),
    STUDIO("Studios"),
}

data class ReviewEntityRef(
    val filter: ReviewEntityFilter,
    val id: String,
)

/**
 * Extracts the primary reviewed entity reference from a [Review]'s `relationships`.
 */
fun Review.targetEntityRef(): ReviewEntityRef? {
    val rel = relationships ?: return null
    rel.shows?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.SHOW, it)
    }
    rel.literatures?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.LITERATURE, it)
    }
    rel.games?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.GAME, it)
    }
    rel.episodes?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.EPISODE, it)
    }
    rel.songs?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.SONG, it)
    }
    rel.characters?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.CHARACTER, it)
    }
    rel.people?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.PERSON, it)
    }
    rel.studios?.data?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let {
        return ReviewEntityRef(ReviewEntityFilter.STUDIO, it)
    }
    return null
}

data class ProfileReviewsState(
    val userId: String = "",
    val isSelf: Boolean = false,
    val ownerDisplayName: String = "",
    val totalReviewsCount: Int? = null,
    val selectedFilter: ReviewEntityFilter = ReviewEntityFilter.ALL,
    val reviewsPage: PagedState<Review> = PagedState(),
    val shows: Map<String, Show> = emptyMap(),
    val literatures: Map<String, Literature> = emptyMap(),
    val games: Map<String, Game> = emptyMap(),
    val episodes: Map<String, Episode> = emptyMap(),
    val songs: Map<String, Song> = emptyMap(),
    val characters: Map<String, Character> = emptyMap(),
    val people: Map<String, Person> = emptyMap(),
    val studios: Map<String, Studio> = emptyMap(),
    val isHydratingEntities: Boolean = false,
    val actionError: String? = null,
    val revision: Long = 0L,
) {
    val reviews: List<Review> get() = reviewsPage.items
    val resolvedTotalCount: Int get() = totalReviewsCount ?: reviews.size
    val filteredReviews: List<Review>
        get() = if (selectedFilter == ReviewEntityFilter.ALL) {
            reviews
        } else {
            reviews.filter { it.targetEntityRef()?.filter == selectedFilter }
        }
}

/**
 * Dedicated `ProfileReviewsViewModel` serving `/profile/{id}/reviews`, `/profile/{id}/ratings`,
 * `/me/reviews`, and `/me/ratings`.
 *
 * - Paginates user reviews via `getMyReviews` (self) or `getUserReviews` (other).
 * - Batch-hydrates ALL 8 target entity relationship types per page in parallel via [ItemBatchFetcher]
 *   (zero N+1 loops!).
 * - Supports live helpful/unhelpful voting with immutable `.copy(...)` optimistic updates,
 *   monotonic [ProfileReviewsState.revision], rollback on failure, reporting, and deletion.
 */
class ProfileReviewsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileReviewsState())
    val state: StateFlow<ProfileReviewsState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var lastRequestedUserId: String? = null
    private var lastLoadedScope: String? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun loadReviews(userId: String, forceRefresh: Boolean = false) {
        val current = _state.value
        val scope = activeScope()
        if (!forceRefresh &&
            lastLoadedScope == scope &&
            (current.userId == userId || lastRequestedUserId == userId) &&
            current.reviews.isNotEmpty()
        ) {
            return
        }
        loadJob?.cancel()

        val activeId = accountManager?.activeAccount?.value?.id
        val isSelf = hasSession() && (userId.isBlank() || userId == "me" || userId == activeId)

        if (!isSelf && (userId.isBlank() || userId == "me")) {
            _state.update {
                it.copy(
                    userId = userId,
                    isSelf = false,
                    reviewsPage = it.reviewsPage.withInitialError("Sign in to view your reviews."),
                )
            }
            return
        }

        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    userId = userId,
                    isSelf = isSelf,
                    actionError = null,
                    reviewsPage = it.reviewsPage.startInitialLoad(clearExisting = true),
                )
            }

            coroutineScope {
                val profileDeferred = async {
                    if (isSelf) kurozoraKit.user().getMyProfile()
                    else kurozoraKit.auth().getUserProfile(userId)
                }
                val reviewsDeferred = async {
                    if (isSelf) kurozoraKit.user().getMyReviews(next = null, limit = 25)
                    else kurozoraKit.auth().getUserReviews(userId, next = null, limit = 25)
                }

                val profileRes = profileDeferred.await()
                val reviewsRes = reviewsDeferred.await()
                val fetchedUser = (profileRes as? Result.Success)?.data?.data?.firstOrNull()

                when (reviewsRes) {
                    is Result.Success -> {
                        lastRequestedUserId = userId
                        lastLoadedScope = scope
                        val loadedReviews = reviewsRes.data.data
                        _state.update { cur ->
                            cur.copy(
                                userId = fetchedUser?.id ?: userId,
                                ownerDisplayName = fetchedUser?.attributes?.username.orEmpty(),
                                totalReviewsCount = fetchedUser?.attributes?.ratingsCount,
                                reviewsPage = cur.reviewsPage.replaceItems(loadedReviews, reviewsRes.data.next) { it.id },
                                revision = cur.revision + 1L,
                            )
                        }
                        hydrateEntitiesFor(loadedReviews)
                    }
                    is Result.Error -> {
                        val msg = ErrorMessageProvider.getMessage(reviewsRes.error)
                        _state.update { cur ->
                            cur.copy(
                                userId = fetchedUser?.id ?: userId,
                                ownerDisplayName = fetchedUser?.attributes?.username.orEmpty(),
                                reviewsPage = cur.reviewsPage.withInitialError(msg),
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!snapshot.reviewsPage.canLoadMore) return
        val nextUrl = snapshot.reviewsPage.nextUrl ?: return

        _state.update { it.copy(reviewsPage = it.reviewsPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyReviews(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserReviews(snapshot.userId, next = nextUrl, limit = 25)
            }
            when (res) {
                is Result.Success -> {
                    val newReviews = res.data.data
                    _state.update { cur ->
                        cur.copy(
                            reviewsPage = cur.reviewsPage.appendItems(newReviews, res.data.next) { it.id },
                            revision = cur.revision + 1L,
                        )
                    }
                    hydrateEntitiesFor(newReviews)
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    _state.update { cur ->
                        cur.copy(reviewsPage = cur.reviewsPage.withLoadMoreError(msg))
                    }
                }
            }
        }
    }

    private suspend fun hydrateEntitiesFor(reviews: List<Review>) {
        if (reviews.isEmpty()) return
        val current = _state.value

        val showIds = reviews.flatMap { it.relationships?.shows?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.shows }.distinct()
        val litIds = reviews.flatMap { it.relationships?.literatures?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.literatures }.distinct()
        val gameIds = reviews.flatMap { it.relationships?.games?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.games }.distinct()
        val episodeIds = reviews.flatMap { it.relationships?.episodes?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.episodes }.distinct()
        val songIds = reviews.flatMap { it.relationships?.songs?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.songs }.distinct()
        val characterIds = reviews.flatMap { it.relationships?.characters?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.characters }.distinct()
        val personIds = reviews.flatMap { it.relationships?.people?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.people }.distinct()
        val studioIds = reviews.flatMap { it.relationships?.studios?.data.orEmpty().map { r -> r.id } }
            .filter { it.isNotBlank() && it !in current.studios }.distinct()

        val hasAnyToFetch = showIds.isNotEmpty() || litIds.isNotEmpty() || gameIds.isNotEmpty() ||
            episodeIds.isNotEmpty() || songIds.isNotEmpty() || characterIds.isNotEmpty() ||
            personIds.isNotEmpty() || studioIds.isNotEmpty()
        if (!hasAnyToFetch) return

        _state.update { it.copy(isHydratingEntities = true) }
        try {
            coroutineScope {
                val showsD = if (showIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Show>(ItemType.Show, showIds) } else null
                val litsD = if (litIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, litIds) } else null
                val gamesD = if (gameIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Game>(ItemType.Game, gameIds) } else null
                val epsD = if (episodeIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Episode>(ItemType.Episode, episodeIds) } else null
                val songsD = if (songIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Song>(ItemType.Song, songIds) } else null
                val charsD = if (characterIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Character>(ItemType.Character, characterIds) } else null
                val peopleD = if (personIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Person>(ItemType.Person, personIds) } else null
                val studiosD = if (studioIds.isNotEmpty()) async { itemBatchFetcher.fetchTyped<Studio>(ItemType.Studio, studioIds) } else null

                val fetchedShows = showsD?.await().orEmpty()
                val fetchedLits = litsD?.await().orEmpty()
                val fetchedGames = gamesD?.await().orEmpty()
                val fetchedEps = epsD?.await().orEmpty()
                val fetchedSongs = songsD?.await().orEmpty()
                val fetchedChars = charsD?.await().orEmpty()
                val fetchedPeople = peopleD?.await().orEmpty()
                val fetchedStudios = studiosD?.await().orEmpty()

                _state.update { cur ->
                    cur.copy(
                        shows = cur.shows + fetchedShows,
                        literatures = cur.literatures + fetchedLits,
                        games = cur.games + fetchedGames,
                        episodes = cur.episodes + fetchedEps,
                        songs = cur.songs + fetchedSongs,
                        characters = cur.characters + fetchedChars,
                        people = cur.people + fetchedPeople,
                        studios = cur.studios + fetchedStudios,
                        isHydratingEntities = false,
                        revision = cur.revision + 1L,
                    )
                }
            }
        } finally {
            _state.update { if (it.isHydratingEntities) it.copy(isHydratingEntities = false) else it }
        }
    }

    fun selectFilter(filter: ReviewEntityFilter) {
        _state.update { it.copy(selectedFilter = filter) }
    }

    fun clearActionError() {
        _state.update { it.copy(actionError = null) }
    }

    suspend fun voteReview(reviewId: String, isHelpful: Boolean): String? {
        if (!hasSession()) return "Please sign in to vote on reviews."
        val current = _state.value
        val previousPage = current.reviewsPage
        val target = previousPage.items.firstOrNull { it.id == reviewId } ?: return null
        val updated = target.withImmutableVote(isHelpful)
        val desiredVote = updated.attributes.isHelpful

        _state.update { cur ->
            cur.copy(
                reviewsPage = cur.reviewsPage.copy(
                    items = cur.reviewsPage.items.map { if (it.id == reviewId) updated else it }
                ),
                actionError = null,
                revision = cur.revision + 1L,
            )
        }

        return when (val res = kurozoraKit.review().voteReview(reviewId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                val msg = ErrorMessageProvider.getMessage(res.error)
                _state.update { cur ->
                    cur.copy(
                        reviewsPage = previousPage,
                        actionError = msg,
                        revision = cur.revision + 1L,
                    )
                }
                msg
            }
        }
    }

    suspend fun reportReview(reviewId: String, reason: ReportReason, details: String?): String? {
        if (!hasSession()) return "Please sign in to report a review."
        return when (val res = kurozoraKit.review().reportReview(reviewId, reason, details?.trim()?.ifBlank { null })) {
            is Result.Success -> null
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }

    suspend fun deleteReview(reviewId: String): String? {
        if (!hasSession()) return "Please sign in to delete a review."
        val current = _state.value
        val previousPage = current.reviewsPage
        val previousTotal = current.totalReviewsCount

        _state.update { cur ->
            cur.copy(
                reviewsPage = cur.reviewsPage.copy(
                    items = cur.reviewsPage.items.filterNot { it.id == reviewId }
                ),
                totalReviewsCount = cur.totalReviewsCount?.let { (it - 1).coerceAtLeast(0) },
                actionError = null,
                revision = cur.revision + 1L,
            )
        }

        return when (val res = kurozoraKit.review().deleteReview(reviewId)) {
            is Result.Success -> null
            is Result.Error -> {
                val msg = ErrorMessageProvider.getMessage(res.error)
                _state.update { cur ->
                    cur.copy(
                        reviewsPage = previousPage,
                        totalReviewsCount = previousTotal,
                        actionError = msg,
                        revision = cur.revision + 1L,
                    )
                }
                msg
            }
        }
    }
}
