package app.kurozora.ui.screens.profile

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.ProfileSnapshot
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.offline.isQueuedOffline
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.feed.contracts.FeedCapabilities
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.withBlockState
import app.kurozora.core.util.withFollowState
import app.kurozora.core.util.withImmutableEdit
import app.kurozora.core.util.withImmutableHeart
import app.kurozora.core.util.withImmutablePin
import app.kurozora.core.util.withImmutableReplyDelta
import app.kurozora.core.util.withImmutableReshare
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedMessageChange
import app.kurozora.ui.screens.feed.FeedMessageSync
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.BlockStatus
import kurozorakit.data.enums.FollowStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ReportReason
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageRequest
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.achievement.Achievement
import kurozorakit.shared.Result
import kurozorakit.shared.isAccountTimedOut

/**
 * `ProfileViewModel` wired directly to `kurozorakit-android` `User` models.
 *
 * Supports both own profile (`/me`, `/profile/{currentUserId}`) and other users' profiles
 * (`/profile/{userId}`), parallel section loading, Achievements, distinct Followers & Following,
 * all 3 Favorite media kinds (Anime, Manga, Games), Reviews, Follow/Block optimistic updates with
 * immutable rollback, viewer-scoped library status hydration on other users' profiles, and cursor
 * pagination across all sub-tabs.
 */
class ProfileViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
    private val userActionHandler: UserActionHandler? = null,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
    private val messageSync: FeedMessageSync? = null,
    composerEvents: FeedComposerEvents? = null,
    private val capabilities: FeedCapabilities = FeedCapabilities.Current,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    private var lastRequestedUserId: String? = null
    private var lastLoadedRequestedId: String? = null
    private var lastLoadedUserId: String? = null
    private var lastLoadedScope: String? = null

    init {
        if (offlineSyncCoordinator != null) {
            viewModelScope.launch {
                offlineSyncCoordinator.syncCompletedEvents.collect { syncedCount ->
                    val target = lastRequestedUserId
                    if (syncedCount > 0 && target != null) {
                        refresh(target)
                    }
                }
            }
        }
        messageSync?.let { sync ->
            viewModelScope.launch {
                sync.changes.collect { change ->
                    if (change.source !== this@ProfileViewModel) onFeedMessageChange(change)
                }
            }
        }
        composerEvents?.let { events ->
            viewModelScope.launch { events.results.collect(::onFeedComposerResult) }
        }
    }

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        LocalSnapshotCache.scopeForAccount(accountManager?.activeAccount?.value?.id)

    fun refresh(userId: String) = fetchUserDetails(userId = userId, isRefresh = true, forceRefresh = true)

    fun fetchUserDetails(userId: String, isRefresh: Boolean = false, forceRefresh: Boolean = false) {
        val scope = activeScope()
        val currentState = _state.value
        if (!forceRefresh &&
            !isRefresh &&
            currentState.user != null &&
            !currentState.isLoading &&
            lastLoadedScope == scope &&
            (lastLoadedRequestedId == userId || lastLoadedUserId == userId || currentState.user.id == userId)
        ) {
            return
        }
        lastRequestedUserId = userId
        viewModelScope.launch {
            val activeId = accountManager?.activeAccount?.value?.id
            val isSelf = hasSession() && (userId.isBlank() || userId == activeId || userId == "me")

            // Stale-while-revalidate: hydrate own profile from LocalSnapshotCache or AccountManager.currentUser immediately
            val cachedProfileSnapshot = if (isSelf) localSnapshotCache?.readSelfProfile(scope)?.data else null
            val fallbackCachedUser = if (isSelf) cachedProfileSnapshot?.user ?: accountManager?.currentUser?.value else null
            if (isSelf && fallbackCachedUser != null) {
                _state.update { cur ->
                    val snap = cachedProfileSnapshot
                    cur.copy(
                        user = fallbackCachedUser,
                        isSelf = true,
                        isLoading = false,
                        isRefreshing = isRefresh,
                        errorMessage = null,
                        actionError = null,
                        achievementsPage = if (snap != null) cur.achievementsPage.replaceItems(snap.achievements, null) { it.id } else cur.achievementsPage,
                        favoriteShowsPage = if (snap != null) cur.favoriteShowsPage.replaceItems(snap.favoriteShows, null) { it.id } else cur.favoriteShowsPage,
                        favoriteLiteraturesPage = if (snap != null) cur.favoriteLiteraturesPage.replaceItems(snap.favoriteLiteratures, null) { it.id } else cur.favoriteLiteraturesPage,
                        favoriteGamesPage = if (snap != null) cur.favoriteGamesPage.replaceItems(snap.favoriteGames, null) { it.id } else cur.favoriteGamesPage,
                        showsLibraryPage = if (snap != null) cur.showsLibraryPage.replaceItems(snap.showsLibrary, null) { it.id } else cur.showsLibraryPage,
                        literaturesLibraryPage = if (snap != null) cur.literaturesLibraryPage.replaceItems(snap.literaturesLibrary, null) { it.id } else cur.literaturesLibraryPage,
                        gamesLibraryPage = if (snap != null) cur.gamesLibraryPage.replaceItems(snap.gamesLibrary, null) { it.id } else cur.gamesLibraryPage,
                        remindedShowsPage = if (snap != null) cur.remindedShowsPage.replaceItems(snap.remindedShows, null) { it.id } else cur.remindedShowsPage,
                    )
                }
            } else {
                _state.update {
                    val keepContent = isRefresh && it.user != null
                    it.copy(
                        isLoading = !keepContent,
                        isRefreshing = isRefresh,
                        errorMessage = null,
                        actionError = null,
                    )
                }
            }

            val userRes = if (isSelf) {
                kurozoraKit.user().getMyProfile()
            } else if (userId.isNotBlank()) {
                kurozoraKit.auth().getUserProfile(userId)
            } else {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = strings.get(R.string.error_sign_in_to_view_profile),
                    )
                }
                return@launch
            }

            val sdkUser = when (userRes) {
                is Result.Success -> userRes.data.data.firstOrNull()
                is Result.Error -> {
                    val isOffline = userRes.error.isOfflineOrTransportError()
                    if (isSelf && isOffline && (fallbackCachedUser != null || _state.value.user != null)) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                            )
                        }
                        return@launch
                    }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = ErrorMessageProvider.getMessage(userRes.error),
                        )
                    }
                    return@launch
                }
            }
            if (sdkUser == null) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = strings.get(R.string.error_profile_not_found),
                    )
                }
                return@launch
            }

            val resolvedIsSelf = isSelf || (hasSession() && activeId != null && sdkUser.id == activeId)
            val clear = !isRefresh && cachedProfileSnapshot == null
            lastLoadedRequestedId = userId
            lastLoadedUserId = sdkUser.id
            lastLoadedScope = scope

            _state.update {
                it.copy(
                    user = sdkUser,
                    isSelf = resolvedIsSelf,
                    isFollowing = sdkUser.attributes.followStatus == FollowStatus.followed,
                    isBlocked = sdkUser.attributes.blockStatus == BlockStatus.BLOCKED,
                    isLoading = false,
                    errorMessage = null,
                    achievementsPage = it.achievementsPage.startInitialLoad(clearExisting = clear),
                    followersPage = it.followersPage.startInitialLoad(clearExisting = clear),
                    followingPage = it.followingPage.startInitialLoad(clearExisting = clear),
                    reviewsPage = it.reviewsPage.startInitialLoad(clearExisting = clear),
                    favoriteShowsPage = it.favoriteShowsPage.startInitialLoad(clearExisting = clear),
                    favoriteLiteraturesPage = it.favoriteLiteraturesPage.startInitialLoad(clearExisting = clear),
                    favoriteGamesPage = it.favoriteGamesPage.startInitialLoad(clearExisting = clear),
                    showsLibraryPage = it.showsLibraryPage.startInitialLoad(clearExisting = clear),
                    literaturesLibraryPage = it.literaturesLibraryPage.startInitialLoad(clearExisting = clear),
                    gamesLibraryPage = it.gamesLibraryPage.startInitialLoad(clearExisting = clear),
                )
            }

            val targetUserId = sdkUser.id
            val statusTab = _state.value.selectedLibraryStatusTab
            val sortType = _state.value.selectedLibrarySortType
            val sortOption = if (sortType == KKLibrary.SortType.NONE) null else _state.value.selectedLibrarySortOption

            coroutineScope {
                val achievementsD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyAchievements(limit = 25)
                    else kurozoraKit.user().getUserAchievements(targetUserId, limit = 25)
                }
                val followersD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyFollowers(limit = 25)
                    else kurozoraKit.auth().getUserFollowers(targetUserId, limit = 25)
                }
                val followingD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyFollowing(limit = 25)
                    else kurozoraKit.auth().getUserFollowing(targetUserId, limit = 25)
                }
                val reviewsD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyReviews(limit = 25)
                    else kurozoraKit.auth().getUserReviews(targetUserId, limit = 25)
                }
                val feedD = async { kurozoraKit.auth().getUserFeedMessages(targetUserId, limit = 20) }
                val showsLibD = async {
                    if (resolvedIsSelf) {
                        kurozoraKit.user().getMyLibrary(KKLibrary.Kind.SHOWS, statusTab, sortType, sortOption, limit = 25)
                    } else {
                        kurozoraKit.auth().getUserLibrary(targetUserId, KKLibrary.Kind.SHOWS, statusTab, sortType, sortOption, limit = 25)
                    }
                }
                val litLibD = async {
                    if (resolvedIsSelf) {
                        kurozoraKit.user().getMyLibrary(KKLibrary.Kind.LITERATURES, statusTab, sortType, sortOption, limit = 25)
                    } else {
                        kurozoraKit.auth().getUserLibrary(targetUserId, KKLibrary.Kind.LITERATURES, statusTab, sortType, sortOption, limit = 25)
                    }
                }
                val gameLibD = async {
                    if (resolvedIsSelf) {
                        kurozoraKit.user().getMyLibrary(KKLibrary.Kind.GAMES, statusTab, sortType, sortOption, limit = 25)
                    } else {
                        kurozoraKit.auth().getUserLibrary(targetUserId, KKLibrary.Kind.GAMES, statusTab, sortType, sortOption, limit = 25)
                    }
                }
                val favShowsD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyFavorites(KKLibrary.Kind.SHOWS, limit = 25)
                    else kurozoraKit.auth().getUserFavorites(targetUserId, KKLibrary.Kind.SHOWS, limit = 25)
                }
                val favLitsD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyFavorites(KKLibrary.Kind.LITERATURES, limit = 25)
                    else kurozoraKit.auth().getUserFavorites(targetUserId, KKLibrary.Kind.LITERATURES, limit = 25)
                }
                val favGamesD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyFavorites(KKLibrary.Kind.GAMES, limit = 25)
                    else kurozoraKit.auth().getUserFavorites(targetUserId, KKLibrary.Kind.GAMES, limit = 25)
                }
                val remindersD = async {
                    if (resolvedIsSelf) kurozoraKit.user().getMyReminders(libraryKind = KKLibrary.Kind.SHOWS, limit = 25) else null
                }

                val achievementsRes = achievementsD.await()
                val followersRes = followersD.await()
                val followingRes = followingD.await()
                val reviewsRes = reviewsD.await()
                val feedRes = feedD.await()
                val showsLibRes = showsLibD.await()
                val litLibRes = litLibD.await()
                val gameLibRes = gameLibD.await()
                val favShowsRes = favShowsD.await()
                val favLitsRes = favLitsD.await()
                val favGamesRes = favGamesD.await()
                val remindersRes = remindersD.await()

                val followerIds = (followersRes as? Result.Success)?.data?.data?.map { it.id }.orEmpty()
                val followingIds = (followingRes as? Result.Success)?.data?.data?.map { it.id }.orEmpty()
                val allUserIds = (followerIds + followingIds).distinct()
                val userMap = if (allUserIds.isNotEmpty()) {
                    itemBatchFetcher.fetchTyped<User>(ItemType.User, allUserIds)
                } else emptyMap()
                val followers = followerIds.mapNotNull { userMap[it] }
                val following = followingIds.mapNotNull { userMap[it] }

                _state.update { current ->
                    if (current.user?.id != targetUserId) return@update current.copy(isRefreshing = false)
                    current.copy(
                        isRefreshing = false,
                        achievementsPage = when (achievementsRes) {
                            is Result.Success -> current.achievementsPage.replaceItems(achievementsRes.data.data, achievementsRes.data.next) { it.id }
                            is Result.Error -> if (achievementsRes.error.isOfflineOrTransportError() && current.achievementsPage.items.isNotEmpty()) {
                                current.achievementsPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.achievementsPage.withInitialError(ErrorMessageProvider.getMessage(achievementsRes.error))
                            }
                        },
                        followersPage = when (followersRes) {
                            is Result.Success -> current.followersPage.replaceItems(followers, followersRes.data.next) { it.id }
                            is Result.Error -> current.followersPage.withInitialError(ErrorMessageProvider.getMessage(followersRes.error))
                        },
                        followingPage = when (followingRes) {
                            is Result.Success -> current.followingPage.replaceItems(following, followingRes.data.next) { it.id }
                            is Result.Error -> current.followingPage.withInitialError(ErrorMessageProvider.getMessage(followingRes.error))
                        },
                        reviewsPage = when (reviewsRes) {
                            is Result.Success -> current.reviewsPage.replaceItems(reviewsRes.data.data, reviewsRes.data.next) { it.id }
                            is Result.Error -> current.reviewsPage.withInitialError(ErrorMessageProvider.getMessage(reviewsRes.error))
                        },
                        feedMessagesPage = when (feedRes) {
                            is Result.Success -> current.feedMessagesPage.replaceItems(feedRes.data.data, feedRes.data.next) { it.id }
                            is Result.Error -> current.feedMessagesPage.withInitialError(ErrorMessageProvider.getMessage(feedRes.error))
                        },
                        showsLibraryPage = when (showsLibRes) {
                            is Result.Success -> current.showsLibraryPage.replaceItems(showsLibRes.data.data.shows.orEmpty(), showsLibRes.data.next) { it.id }
                            is Result.Error -> if (showsLibRes.error.isOfflineOrTransportError() && current.showsLibraryPage.items.isNotEmpty()) {
                                current.showsLibraryPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.showsLibraryPage.withInitialError(ErrorMessageProvider.getMessage(showsLibRes.error))
                            }
                        },
                        literaturesLibraryPage = when (litLibRes) {
                            is Result.Success -> current.literaturesLibraryPage.replaceItems(litLibRes.data.data.literatures.orEmpty(), litLibRes.data.next) { it.id }
                            is Result.Error -> if (litLibRes.error.isOfflineOrTransportError() && current.literaturesLibraryPage.items.isNotEmpty()) {
                                current.literaturesLibraryPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.literaturesLibraryPage.withInitialError(ErrorMessageProvider.getMessage(litLibRes.error))
                            }
                        },
                        gamesLibraryPage = when (gameLibRes) {
                            is Result.Success -> current.gamesLibraryPage.replaceItems(gameLibRes.data.data.games.orEmpty(), gameLibRes.data.next) { it.id }
                            is Result.Error -> if (gameLibRes.error.isOfflineOrTransportError() && current.gamesLibraryPage.items.isNotEmpty()) {
                                current.gamesLibraryPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.gamesLibraryPage.withInitialError(ErrorMessageProvider.getMessage(gameLibRes.error))
                            }
                        },
                        favoriteShowsPage = when (favShowsRes) {
                            is Result.Success -> current.favoriteShowsPage.replaceItems(favShowsRes.data.data.shows.orEmpty(), favShowsRes.data.next) { it.id }
                            is Result.Error -> if (favShowsRes.error.isOfflineOrTransportError() && current.favoriteShowsPage.items.isNotEmpty()) {
                                current.favoriteShowsPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.favoriteShowsPage.withInitialError(ErrorMessageProvider.getMessage(favShowsRes.error))
                            }
                        },
                        favoriteLiteraturesPage = when (favLitsRes) {
                            is Result.Success -> current.favoriteLiteraturesPage.replaceItems(favLitsRes.data.data.literatures.orEmpty(), favLitsRes.data.next) { it.id }
                            is Result.Error -> if (favLitsRes.error.isOfflineOrTransportError() && current.favoriteLiteraturesPage.items.isNotEmpty()) {
                                current.favoriteLiteraturesPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.favoriteLiteraturesPage.withInitialError(ErrorMessageProvider.getMessage(favLitsRes.error))
                            }
                        },
                        favoriteGamesPage = when (favGamesRes) {
                            is Result.Success -> current.favoriteGamesPage.replaceItems(favGamesRes.data.data.games.orEmpty(), favGamesRes.data.next) { it.id }
                            is Result.Error -> if (favGamesRes.error.isOfflineOrTransportError() && current.favoriteGamesPage.items.isNotEmpty()) {
                                current.favoriteGamesPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.favoriteGamesPage.withInitialError(ErrorMessageProvider.getMessage(favGamesRes.error))
                            }
                        },
                        remindedShowsPage = when (remindersRes) {
                            is Result.Success -> current.remindedShowsPage.replaceItems(remindersRes.data.data.shows.orEmpty(), remindersRes.data.next) { it.id }
                            is Result.Error -> if (remindersRes.error.isOfflineOrTransportError() && current.remindedShowsPage.items.isNotEmpty()) {
                                current.remindedShowsPage.copy(isLoading = false, error = null, isOffline = true)
                            } else {
                                current.remindedShowsPage.withInitialError(ErrorMessageProvider.getMessage(remindersRes.error))
                            }
                            null -> PagedState()
                        },
                    )
                }

                if (resolvedIsSelf && localSnapshotCache != null) {
                    val latest = _state.value
                    localSnapshotCache.writeSelfProfile(
                        scope = scope,
                        snapshot = ProfileSnapshot(
                            user = latest.user,
                            achievements = latest.achievementsPage.items,
                            favoriteShows = latest.favoriteShowsPage.items,
                            favoriteLiteratures = latest.favoriteLiteraturesPage.items,
                            favoriteGames = latest.favoriteGamesPage.items,
                            showsLibrary = latest.showsLibraryPage.items,
                            literaturesLibrary = latest.literaturesLibraryPage.items,
                            gamesLibrary = latest.gamesLibraryPage.items,
                            remindedShows = latest.remindedShowsPage.items,
                        ),
                    )
                } else if (!resolvedIsSelf) {
                    val latest = _state.value
                    if (latest.user?.id == targetUserId) {
                        hydrateViewerLibraryStatuses(
                            showIds = latest.showsLibrary.map { it.id } + latest.favoriteShows.map { it.id },
                            literatureIds = latest.literaturesLibrary.map { it.id } + latest.favoriteLiteratures.map { it.id },
                            gameIds = latest.gamesLibrary.map { it.id } + latest.favoriteGames.map { it.id },
                            force = isRefresh,
                        )
                    }
                }
            }
        }
    }

    fun loadMoreAchievements() {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        if (!snapshot.achievementsPage.canLoadMore) return
        val nextUrl = snapshot.achievementsPage.nextUrl
        _state.update { it.copy(achievementsPage = it.achievementsPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyAchievements(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.user().getUserAchievements(targetId, next = nextUrl, limit = 25)
            }
            _state.update { cur ->
                when (res) {
                    is Result.Success -> cur.copy(
                        achievementsPage = cur.achievementsPage.appendItems(res.data.data, res.data.next) { it.id }
                    )
                    is Result.Error -> cur.copy(
                        achievementsPage = cur.achievementsPage.withLoadMoreError(ErrorMessageProvider.getMessage(res.error))
                    )
                }
            }
        }
    }

    fun loadMoreFollowers() {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        if (!snapshot.followersPage.canLoadMore) return
        val nextUrl = snapshot.followersPage.nextUrl
        _state.update { it.copy(followersPage = it.followersPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyFollowers(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserFollowers(targetId, next = nextUrl, limit = 25)
            }
            when (res) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val map = if (ids.isNotEmpty()) itemBatchFetcher.fetchTyped<User>(ItemType.User, ids) else emptyMap()
                    val hydrated = ids.mapNotNull { map[it] }
                    _state.update { cur ->
                        cur.copy(followersPage = cur.followersPage.appendItems(hydrated, res.data.next) { it.id })
                    }
                }
                is Result.Error -> _state.update { cur ->
                    cur.copy(followersPage = cur.followersPage.withLoadMoreError(ErrorMessageProvider.getMessage(res.error)))
                }
            }
        }
    }

    fun loadMoreFollowing() {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        if (!snapshot.followingPage.canLoadMore) return
        val nextUrl = snapshot.followingPage.nextUrl
        _state.update { it.copy(followingPage = it.followingPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyFollowing(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserFollowing(targetId, next = nextUrl, limit = 25)
            }
            when (res) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val map = if (ids.isNotEmpty()) itemBatchFetcher.fetchTyped<User>(ItemType.User, ids) else emptyMap()
                    val hydrated = ids.mapNotNull { map[it] }
                    _state.update { cur ->
                        cur.copy(followingPage = cur.followingPage.appendItems(hydrated, res.data.next) { it.id })
                    }
                }
                is Result.Error -> _state.update { cur ->
                    cur.copy(followingPage = cur.followingPage.withLoadMoreError(ErrorMessageProvider.getMessage(res.error)))
                }
            }
        }
    }

    fun loadMoreReviews() {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        if (!snapshot.reviewsPage.canLoadMore) return
        val nextUrl = snapshot.reviewsPage.nextUrl
        _state.update { it.copy(reviewsPage = it.reviewsPage.startLoadMore()) }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyReviews(next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserReviews(targetId, next = nextUrl, limit = 25)
            }
            _state.update { cur ->
                when (res) {
                    is Result.Success -> cur.copy(
                        reviewsPage = cur.reviewsPage.appendItems(res.data.data, res.data.next) { it.id }
                    )
                    is Result.Error -> cur.copy(
                        reviewsPage = cur.reviewsPage.withLoadMoreError(ErrorMessageProvider.getMessage(res.error))
                    )
                }
            }
        }
    }

    fun loadMoreFavorites(kind: KKLibrary.Kind) {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        val page: PagedState<*> = when (kind) {
            KKLibrary.Kind.SHOWS -> snapshot.favoriteShowsPage
            KKLibrary.Kind.LITERATURES -> snapshot.favoriteLiteraturesPage
            KKLibrary.Kind.GAMES -> snapshot.favoriteGamesPage
        }
        if (!page.canLoadMore) return
        val nextUrl = page.nextUrl
        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> cur.copy(favoriteShowsPage = cur.favoriteShowsPage.startLoadMore())
                KKLibrary.Kind.LITERATURES -> cur.copy(favoriteLiteraturesPage = cur.favoriteLiteraturesPage.startLoadMore())
                KKLibrary.Kind.GAMES -> cur.copy(favoriteGamesPage = cur.favoriteGamesPage.startLoadMore())
            }
        }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyFavorites(kind, next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserFavorites(targetId, kind, next = nextUrl, limit = 25)
            }
            _state.update { cur ->
                when (res) {
                    is Result.Success -> when (kind) {
                        KKLibrary.Kind.SHOWS -> cur.copy(
                            favoriteShowsPage = cur.favoriteShowsPage.appendItems(res.data.data.shows.orEmpty(), res.data.next) { it.id }
                        )
                        KKLibrary.Kind.LITERATURES -> cur.copy(
                            favoriteLiteraturesPage = cur.favoriteLiteraturesPage.appendItems(res.data.data.literatures.orEmpty(), res.data.next) { it.id }
                        )
                        KKLibrary.Kind.GAMES -> cur.copy(
                            favoriteGamesPage = cur.favoriteGamesPage.appendItems(res.data.data.games.orEmpty(), res.data.next) { it.id }
                        )
                    }
                    is Result.Error -> {
                        val msg = ErrorMessageProvider.getMessage(res.error)
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(favoriteShowsPage = cur.favoriteShowsPage.withLoadMoreError(msg))
                            KKLibrary.Kind.LITERATURES -> cur.copy(favoriteLiteraturesPage = cur.favoriteLiteraturesPage.withLoadMoreError(msg))
                            KKLibrary.Kind.GAMES -> cur.copy(favoriteGamesPage = cur.favoriteGamesPage.withLoadMoreError(msg))
                        }
                    }
                }
            }
            if (!snapshot.isSelf && res is Result.Success) {
                when (kind) {
                    KKLibrary.Kind.SHOWS -> hydrateViewerLibraryStatuses(
                        showIds = res.data.data.shows.orEmpty().map { it.id },
                    )
                    KKLibrary.Kind.LITERATURES -> hydrateViewerLibraryStatuses(
                        literatureIds = res.data.data.literatures.orEmpty().map { it.id },
                    )
                    KKLibrary.Kind.GAMES -> hydrateViewerLibraryStatuses(
                        gameIds = res.data.data.games.orEmpty().map { it.id },
                    )
                }
            }
        }
    }

    fun loadMoreLibrary(kind: KKLibrary.Kind) {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        val page: PagedState<*> = when (kind) {
            KKLibrary.Kind.SHOWS -> snapshot.showsLibraryPage
            KKLibrary.Kind.LITERATURES -> snapshot.literaturesLibraryPage
            KKLibrary.Kind.GAMES -> snapshot.gamesLibraryPage
        }
        if (!page.canLoadMore) return
        val nextUrl = page.nextUrl
        val statusTab = snapshot.selectedLibraryStatusTab
        val sortType = snapshot.selectedLibrarySortType
        val sortOption = if (sortType == KKLibrary.SortType.NONE) null else snapshot.selectedLibrarySortOption

        _state.update { cur ->
            when (kind) {
                KKLibrary.Kind.SHOWS -> cur.copy(showsLibraryPage = cur.showsLibraryPage.startLoadMore())
                KKLibrary.Kind.LITERATURES -> cur.copy(literaturesLibraryPage = cur.literaturesLibraryPage.startLoadMore())
                KKLibrary.Kind.GAMES -> cur.copy(gamesLibraryPage = cur.gamesLibraryPage.startLoadMore())
            }
        }
        viewModelScope.launch {
            val res = if (snapshot.isSelf) {
                kurozoraKit.user().getMyLibrary(kind, statusTab, sortType, sortOption, next = nextUrl, limit = 25)
            } else {
                kurozoraKit.auth().getUserLibrary(targetId, kind, statusTab, sortType, sortOption, next = nextUrl, limit = 25)
            }
            _state.update { cur ->
                when (res) {
                    is Result.Success -> when (kind) {
                        KKLibrary.Kind.SHOWS -> cur.copy(
                            showsLibraryPage = cur.showsLibraryPage.appendItems(res.data.data.shows.orEmpty(), res.data.next) { it.id }
                        )
                        KKLibrary.Kind.LITERATURES -> cur.copy(
                            literaturesLibraryPage = cur.literaturesLibraryPage.appendItems(res.data.data.literatures.orEmpty(), res.data.next) { it.id }
                        )
                        KKLibrary.Kind.GAMES -> cur.copy(
                            gamesLibraryPage = cur.gamesLibraryPage.appendItems(res.data.data.games.orEmpty(), res.data.next) { it.id }
                        )
                    }
                    is Result.Error -> {
                        val msg = ErrorMessageProvider.getMessage(res.error)
                        when (kind) {
                            KKLibrary.Kind.SHOWS -> cur.copy(showsLibraryPage = cur.showsLibraryPage.withLoadMoreError(msg))
                            KKLibrary.Kind.LITERATURES -> cur.copy(literaturesLibraryPage = cur.literaturesLibraryPage.withLoadMoreError(msg))
                            KKLibrary.Kind.GAMES -> cur.copy(gamesLibraryPage = cur.gamesLibraryPage.withLoadMoreError(msg))
                        }
                    }
                }
            }
            if (!snapshot.isSelf && res is Result.Success) {
                when (kind) {
                    KKLibrary.Kind.SHOWS -> hydrateViewerLibraryStatuses(
                        showIds = res.data.data.shows.orEmpty().map { it.id },
                    )
                    KKLibrary.Kind.LITERATURES -> hydrateViewerLibraryStatuses(
                        literatureIds = res.data.data.literatures.orEmpty().map { it.id },
                    )
                    KKLibrary.Kind.GAMES -> hydrateViewerLibraryStatuses(
                        gameIds = res.data.data.games.orEmpty().map { it.id },
                    )
                }
            }
        }
    }

    private fun reloadLibrarySections() {
        val snapshot = _state.value
        val targetId = snapshot.user?.id ?: return
        val isSelf = snapshot.isSelf
        val statusTab = snapshot.selectedLibraryStatusTab
        val sortType = snapshot.selectedLibrarySortType
        val sortOption = if (sortType == KKLibrary.SortType.NONE) null else snapshot.selectedLibrarySortOption

        viewModelScope.launch {
            _state.update {
                it.copy(
                    showsLibraryPage = it.showsLibraryPage.startInitialLoad(clearExisting = true),
                    literaturesLibraryPage = it.literaturesLibraryPage.startInitialLoad(clearExisting = true),
                    gamesLibraryPage = it.gamesLibraryPage.startInitialLoad(clearExisting = true),
                )
            }
            coroutineScope {
                val showsD = async {
                    if (isSelf) kurozoraKit.user().getMyLibrary(KKLibrary.Kind.SHOWS, statusTab, sortType, sortOption, limit = 25)
                    else kurozoraKit.auth().getUserLibrary(targetId, KKLibrary.Kind.SHOWS, statusTab, sortType, sortOption, limit = 25)
                }
                val litsD = async {
                    if (isSelf) kurozoraKit.user().getMyLibrary(KKLibrary.Kind.LITERATURES, statusTab, sortType, sortOption, limit = 25)
                    else kurozoraKit.auth().getUserLibrary(targetId, KKLibrary.Kind.LITERATURES, statusTab, sortType, sortOption, limit = 25)
                }
                val gamesD = async {
                    if (isSelf) kurozoraKit.user().getMyLibrary(KKLibrary.Kind.GAMES, statusTab, sortType, sortOption, limit = 25)
                    else kurozoraKit.auth().getUserLibrary(targetId, KKLibrary.Kind.GAMES, statusTab, sortType, sortOption, limit = 25)
                }
                val showsRes = showsD.await()
                val litsRes = litsD.await()
                val gamesRes = gamesD.await()

                _state.update { cur ->
                    cur.copy(
                        showsLibraryPage = when (showsRes) {
                            is Result.Success -> cur.showsLibraryPage.replaceItems(showsRes.data.data.shows.orEmpty(), showsRes.data.next) { it.id }
                            is Result.Error -> cur.showsLibraryPage.withInitialError(ErrorMessageProvider.getMessage(showsRes.error))
                        },
                        literaturesLibraryPage = when (litsRes) {
                            is Result.Success -> cur.literaturesLibraryPage.replaceItems(litsRes.data.data.literatures.orEmpty(), litsRes.data.next) { it.id }
                            is Result.Error -> cur.literaturesLibraryPage.withInitialError(ErrorMessageProvider.getMessage(litsRes.error))
                        },
                        gamesLibraryPage = when (gamesRes) {
                            is Result.Success -> cur.gamesLibraryPage.replaceItems(gamesRes.data.data.games.orEmpty(), gamesRes.data.next) { it.id }
                            is Result.Error -> cur.gamesLibraryPage.withInitialError(ErrorMessageProvider.getMessage(gamesRes.error))
                        },
                    )
                }
                if (!isSelf) {
                    hydrateViewerLibraryStatuses(
                        showIds = (showsRes as? Result.Success)?.data?.data?.shows?.map { it.id }.orEmpty(),
                        literatureIds = (litsRes as? Result.Success)?.data?.data?.literatures?.map { it.id }.orEmpty(),
                        gameIds = (gamesRes as? Result.Success)?.data?.data?.games?.map { it.id }.orEmpty(),
                    )
                }
            }
        }
    }

    fun toggleAchievementTooltip(achievement: Achievement?) {
        _state.update {
            it.copy(
                activeAchievementTooltip = if (it.activeAchievementTooltip?.id == achievement?.id) null else achievement
            )
        }
    }

    fun selectLibraryStatusTab(status: KKLibrary.Status) {
        if (_state.value.selectedLibraryStatusTab == status) return
        _state.update { it.copy(selectedLibraryStatusTab = status) }
        reloadLibrarySections()
    }

    fun selectLibrarySort(sortType: KKLibrary.SortType, sortOption: KKLibrary.Option? = null) {
        val resolvedOption = sortOption ?: sortType.optionValue.firstOrNull() ?: KKLibrary.Option.NONE
        _state.update {
            it.copy(
                selectedLibrarySortType = sortType,
                selectedLibrarySortOption = resolvedOption,
            )
        }
        reloadLibrarySections()
    }

    fun selectFavoriteKind(kind: KKLibrary.Kind) {
        _state.update { it.copy(selectedFavoriteKind = kind) }
    }

    fun selectRatingsEntityFilter(filter: String) {
        _state.update { it.copy(selectedRatingsEntityFilter = filter) }
    }

    fun clearActionError() {
        _state.update { it.copy(actionError = null) }
    }

    private fun viewerStatusKey(kind: KKLibrary.Kind, itemId: String): String =
        "${kind.value}:$itemId"

    /**
     * Immediately updates the cached viewer-scoped library status for [itemId] when the viewer
     * modifies their own library status from another user's profile card.
     */
    fun recordViewerLibraryStatus(kind: KKLibrary.Kind, itemId: String, status: KKLibrary.Status) {
        _state.update { cur ->
            cur.copy(viewerLibraryStatuses = cur.viewerLibraryStatuses + (viewerStatusKey(kind, itemId) to status))
        }
    }

    /**
     * Hydrates the authenticated viewer's own library statuses for visible items on another user's
     * profile via parallel batch endpoints (`GET /v1/anime?ids=...`, `GET /v1/manga?ids=...`,
     * `GET /v1/games?ids=...`), because `/v1/users/{otherId}/library` and `/favorites` return
     * `attributes.library` scoped to the profile owner rather than the viewer.
     */
    private fun hydrateViewerLibraryStatuses(
        showIds: List<String> = emptyList(),
        literatureIds: List<String> = emptyList(),
        gameIds: List<String> = emptyList(),
        force: Boolean = false,
    ) {
        if (_state.value.isSelf || !hasSession()) return
        val cached = if (force) emptyMap() else _state.value.viewerLibraryStatuses
        val missingShows = showIds.filter { it.isNotBlank() }.distinct()
            .filter { viewerStatusKey(KKLibrary.Kind.SHOWS, it) !in cached }
        val missingLits = literatureIds.filter { it.isNotBlank() }.distinct()
            .filter { viewerStatusKey(KKLibrary.Kind.LITERATURES, it) !in cached }
        val missingGames = gameIds.filter { it.isNotBlank() }.distinct()
            .filter { viewerStatusKey(KKLibrary.Kind.GAMES, it) !in cached }
        if (missingShows.isEmpty() && missingLits.isEmpty() && missingGames.isEmpty()) return

        viewModelScope.launch {
            val fetched = LinkedHashMap<String, KKLibrary.Status>()
            coroutineScope {
                val showsD = async {
                    if (missingShows.isNotEmpty()) itemBatchFetcher.fetchTyped<Show>(ItemType.Show, missingShows) else emptyMap()
                }
                val litsD = async {
                    if (missingLits.isNotEmpty()) itemBatchFetcher.fetchTyped<Literature>(ItemType.Literature, missingLits) else emptyMap()
                }
                val gamesD = async {
                    if (missingGames.isNotEmpty()) itemBatchFetcher.fetchTyped<Game>(ItemType.Game, missingGames) else emptyMap()
                }
                val hydratedShows = showsD.await()
                val hydratedLits = litsD.await()
                val hydratedGames = gamesD.await()

                missingShows.forEach { id ->
                    fetched[viewerStatusKey(KKLibrary.Kind.SHOWS, id)] =
                        hydratedShows[id]?.attributes?.library?.status ?: KKLibrary.Status.NONE
                }
                missingLits.forEach { id ->
                    fetched[viewerStatusKey(KKLibrary.Kind.LITERATURES, id)] =
                        hydratedLits[id]?.attributes?.library?.status ?: KKLibrary.Status.NONE
                }
                missingGames.forEach { id ->
                    fetched[viewerStatusKey(KKLibrary.Kind.GAMES, id)] =
                        hydratedGames[id]?.attributes?.library?.status ?: KKLibrary.Status.NONE
                }
            }
            if (fetched.isNotEmpty()) {
                _state.update { cur ->
                    if (cur.isSelf) {
                        cur
                    } else {
                        val merged = if (force) {
                            cur.viewerLibraryStatuses + fetched
                        } else {
                            fetched + cur.viewerLibraryStatuses
                        }
                        cur.copy(viewerLibraryStatuses = merged)
                    }
                }
            }
        }
    }

    fun toggleFollow() {
        val snapshot = _state.value
        val prevUser = snapshot.user ?: return
        if (!hasSession() || snapshot.isFollowUpdating) return

        val prevFollowing = snapshot.isFollowing
        val nextFollowing = !prevFollowing
        val optimisticUser = prevUser.withFollowState(
            followed = nextFollowing,
            followerDelta = if (nextFollowing) 1 else -1
        )

        _state.update {
            it.copy(
                user = optimisticUser,
                isFollowing = nextFollowing,
                isFollowUpdating = true,
                actionError = null,
            )
        }
        viewModelScope.launch {
            val res = userActionHandler?.toggleFollow(prevUser.id)
                ?: kurozoraKit.auth().updateFollowStatus(prevUser.id)
            when (res) {
                is Result.Success -> {
                    val serverFollowed = res.data.data.followStatus == FollowStatus.followed
                    _state.update { cur ->
                        if (cur.user?.id != prevUser.id) return@update cur
                        val finalUser = prevUser.withFollowState(
                            followed = serverFollowed,
                            followerDelta = when {
                                serverFollowed == prevFollowing -> 0
                                serverFollowed -> 1
                                else -> -1
                            }
                        )
                        cur.copy(
                            user = finalUser,
                            isFollowing = serverFollowed,
                            isFollowUpdating = false,
                        )
                    }
                }
                is Result.Error -> {
                    val queuedOffline = userActionHandler != null && res.isQueuedOffline()
                    _state.update { cur ->
                        if (cur.user?.id != prevUser.id) return@update cur
                        if (queuedOffline) {
                            cur.copy(isFollowUpdating = false, actionError = null)
                        } else {
                            cur.copy(
                                user = prevUser,
                                isFollowing = prevFollowing,
                                isFollowUpdating = false,
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else cur.timedOutErrorToken,
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun reportFeedMessage(
        messageId: String,
        reason: ReportReason,
        details: String?,
    ): String? {
        if (!hasSession()) return strings.get(R.string.error_sign_in_to_report)
        return when (
            val res = kurozoraKit.feed().reportFeedMessage(
                messageId = messageId,
                reason = reason,
                details = details?.trim()?.ifBlank { null },
            )
        ) {
            is Result.Success -> null
            is Result.Error -> {
                if (res.error.isAccountTimedOut) {
                    _state.update { it.copy(timedOutErrorToken = System.nanoTime()) }
                }
                ErrorMessageProvider.getDetailedMessage(res.error)
            }
        }
    }

    fun removeFeedMessagesByAuthor(authorId: String) {
        val cleanId = authorId.trim()
        if (cleanId.isBlank()) return
        _state.update { cur ->
            val filtered = cur.feedMessagesPage.items.filterNot { msg ->
                msg.relationships.users.data.firstOrNull()?.id == cleanId ||
                    msg.relationships.parent?.data?.firstOrNull()?.relationships?.users?.data?.firstOrNull()?.id == cleanId
            }
            val matchesOwner = cur.user?.id == cleanId
            cur.copy(
                feedMessagesPage = cur.feedMessagesPage.copy(items = filtered),
                user = if (matchesOwner) cur.user?.withBlockState(true) else cur.user,
                isBlocked = if (matchesOwner) true else cur.isBlocked,
            )
        }
    }

    fun clearFeedActionBanner() {
        _state.update { it.copy(feedActionBanner = null) }
    }

    fun toggleFeedHeart(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingFeedHeartIds) return
        val snapshot = _state.value.feedMessagesPage.items.firstOrNull { it.id == messageId } ?: return
        val prevHeart = snapshot.attributes.isHearted == true
        val prevCount = snapshot.attributes.metrics.heartCount
        val nextHeart = !prevHeart
        val nextCount = (prevCount + if (nextHeart) 1 else -1).coerceAtLeast(0)

        _state.update { it.copy(pendingFeedHeartIds = it.pendingFeedHeartIds + messageId) }
        updateFeedMessage(messageId) { it.withImmutableHeart(nextHeart, nextCount) }
        publishFeedMessage(messageId)

        viewModelScope.launch {
            try {
                when (val res = kurozoraKit.feed().heartFeedMessage(messageId)) {
                    is Result.Success -> {
                        val serverHeart = res.data.data.isHearted
                        if (serverHeart != null && serverHeart != nextHeart) {
                            val reconciledCount = (prevCount +
                                if (serverHeart && !prevHeart) 1
                                else if (!serverHeart && prevHeart) -1
                                else 0).coerceAtLeast(0)
                            updateFeedMessage(messageId) { it.withImmutableHeart(serverHeart, reconciledCount) }
                            publishFeedMessage(messageId)
                        }
                    }
                    is Result.Error -> {
                        updateFeedMessage(messageId) { it.withImmutableHeart(prevHeart, prevCount) }
                        publishFeedMessage(messageId)
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingFeedHeartIds = it.pendingFeedHeartIds - messageId) }
            }
        }
    }

    fun reshareFeedMessage(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingFeedReshareIds) return
        val snapshot = _state.value.feedMessagesPage.items.firstOrNull { it.id == messageId } ?: return
        if (snapshot.attributes.isReShared && !capabilities.unReshare) return
        val prevReshared = snapshot.attributes.isReShared
        val prevCount = snapshot.attributes.metrics.reShareCount

        _state.update { it.copy(pendingFeedReshareIds = it.pendingFeedReshareIds + messageId) }
        updateFeedMessage(messageId) { it.withImmutableReshare(true, prevCount + 1) }
        publishFeedMessage(messageId)

        viewModelScope.launch {
            try {
                val content = snapshot.displayContent()
                    .ifBlank { "Re-shared" }
                    .take(FeedMessage.maxCharacterLimit)
                when (
                    val res = kurozoraKit.feed().postFeedMessage(
                        FeedMessageRequest(
                            content = content,
                            parentIdentity = messageId,
                            isReply = false,
                            isReShare = true,
                        )
                    )
                ) {
                    is Result.Success -> {
                        val created = res.data.data
                        if (created.isNotEmpty()) {
                            messageSync?.emit(FeedMessageChange.Created(created, this@ProfileViewModel))
                            prependOwnFeedMessages(created)
                        }
                        _state.update {
                            it.copy(feedActionBanner = strings.get(R.string.feed_banner_reshared), actionError = null)
                        }
                    }
                    is Result.Error -> {
                        updateFeedMessage(messageId) { it.withImmutableReshare(prevReshared, prevCount) }
                        publishFeedMessage(messageId)
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingFeedReshareIds = it.pendingFeedReshareIds - messageId) }
            }
        }
    }

    fun toggleFeedPin(messageId: String) {
        if (!hasSession() || messageId in _state.value.pendingFeedPinIds) return
        val snapshot = _state.value.feedMessagesPage.items.firstOrNull { it.id == messageId } ?: return
        val prevPinned = snapshot.attributes.isPinned
        val nextPinned = !prevPinned

        _state.update { it.copy(pendingFeedPinIds = it.pendingFeedPinIds + messageId) }
        updateFeedMessage(messageId) { it.withImmutablePin(nextPinned) }
        publishFeedMessage(messageId)

        viewModelScope.launch {
            try {
                when (val res = kurozoraKit.feed().pinFeedMessage(messageId)) {
                    is Result.Success -> {
                        val serverPinned = res.data.data.isPinned ?: nextPinned
                        updateFeedMessage(messageId) { it.withImmutablePin(serverPinned) }
                        publishFeedMessage(messageId)
                        messageSync?.emit(FeedMessageChange.Pinned(messageId, serverPinned, this@ProfileViewModel))
                        _state.update {
                            it.copy(
                                feedActionBanner = strings.get(
                                    if (serverPinned) R.string.feed_banner_post_pinned else R.string.feed_banner_post_unpinned
                                ),
                                actionError = null,
                            )
                        }
                    }
                    is Result.Error -> {
                        updateFeedMessage(messageId) { it.withImmutablePin(prevPinned) }
                        publishFeedMessage(messageId)
                        _state.update {
                            it.copy(
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                            )
                        }
                    }
                }
            } finally {
                _state.update { it.copy(pendingFeedPinIds = it.pendingFeedPinIds - messageId) }
            }
        }
    }

    fun requestDeleteFeedMessage(message: FeedMessage) {
        _state.update { it.copy(deletingFeedMessage = message, actionError = null) }
    }

    fun dismissDeleteFeedMessage() {
        _state.update { it.copy(deletingFeedMessage = null, isDeletingFeedMessage = false) }
    }

    fun confirmDeleteFeedMessage() {
        val target = _state.value.deletingFeedMessage ?: return
        if (!hasSession() || _state.value.isDeletingFeedMessage) return
        viewModelScope.launch {
            _state.update { it.copy(isDeletingFeedMessage = true, actionError = null) }
            when (val res = kurozoraKit.feed().deleteFeedMessage(target.id)) {
                is Result.Success -> {
                    _state.update { cur ->
                        cur.copy(
                            feedMessagesPage = cur.feedMessagesPage.copy(
                                items = cur.feedMessagesPage.items.filterNot { it.id == target.id }
                            ),
                            deletingFeedMessage = null,
                            isDeletingFeedMessage = false,
                            feedActionBanner = strings.get(R.string.feed_banner_post_deleted),
                            actionError = null,
                        )
                    }
                    messageSync?.emit(FeedMessageChange.Removed(target.id, this@ProfileViewModel))
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isDeletingFeedMessage = false,
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                            timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                        )
                    }
                }
            }
        }
    }

    private fun onFeedMessageChange(change: FeedMessageChange) {
        when (change) {
            is FeedMessageChange.Updated -> updateFeedMessage(change.message.id) { change.message }
            is FeedMessageChange.Removed -> _state.update { cur ->
                cur.copy(
                    feedMessagesPage = cur.feedMessagesPage.copy(
                        items = cur.feedMessagesPage.items.filterNot { it.id == change.messageId }
                    )
                )
            }
            is FeedMessageChange.Pinned -> updateFeedMessage(change.messageId) { it.withImmutablePin(change.isPinned) }
            is FeedMessageChange.UserBlocked -> removeFeedMessagesByAuthor(change.userId)
            is FeedMessageChange.Created -> prependOwnFeedMessages(change.messages)
            is FeedMessageChange.Bookmarked,
            is FeedMessageChange.PollVoted,
            is FeedMessageChange.UserMuted,
            is FeedMessageChange.ConversationMuted -> Unit
        }
    }

    private fun onFeedComposerResult(result: FeedComposerResult) {
        when (result) {
            is FeedComposerResult.Edited -> updateFeedMessage(result.messageId) {
                it.withImmutableEdit(result.content, result.isNSFW, result.isSpoiler)
            }
            is FeedComposerResult.Posted -> {
                val target = result.target
                if (result.mode == ComposerMode.REPLY && target != null) {
                    updateFeedMessage(target.id) { it.withImmutableReplyDelta(+1) }
                } else {
                    if (result.mode == ComposerMode.QUOTE && target != null) {
                        updateFeedMessage(target.id) {
                            it.withImmutableReshare(true, it.attributes.metrics.reShareCount + 1)
                        }
                    }
                    prependOwnFeedMessages(result.created)
                }
            }
        }
    }

    private fun prependOwnFeedMessages(messages: List<FeedMessage>) {
        if (messages.isEmpty()) return
        val profileUserId = _state.value.user?.id ?: return
        val matching = messages.filter { msg ->
            msg.relationships.users.data.firstOrNull()?.id == profileUserId
        }
        if (matching.isEmpty()) return
        _state.update { cur ->
            val merged = LinkedHashMap<String, FeedMessage>(matching.size + cur.feedMessagesPage.items.size)
            matching.forEach { merged[it.id] = it }
            cur.feedMessagesPage.items.forEach { merged.putIfAbsent(it.id, it) }
            cur.copy(feedMessagesPage = cur.feedMessagesPage.copy(items = merged.values.toList()))
        }
    }

    private fun updateFeedMessage(messageId: String, transform: (FeedMessage) -> FeedMessage) {
        _state.update { cur ->
            if (cur.feedMessagesPage.items.none { it.id == messageId }) return@update cur
            cur.copy(
                feedMessagesPage = cur.feedMessagesPage.copy(
                    items = cur.feedMessagesPage.items.map { if (it.id == messageId) transform(it) else it }
                )
            )
        }
    }

    private fun publishFeedMessage(messageId: String) {
        val sync = messageSync ?: return
        _state.value.feedMessagesPage.items.firstOrNull { it.id == messageId }?.let {
            sync.emit(FeedMessageChange.Updated(it, this))
        }
    }

    fun toggleBlock() {
        val snapshot = _state.value
        val prevUser = snapshot.user ?: return
        if (!hasSession() || snapshot.isBlockUpdating) return

        val prevBlocked = snapshot.isBlocked
        val nextBlocked = !prevBlocked
        val optimisticUser = prevUser.withBlockState(nextBlocked)

        _state.update {
            it.copy(
                user = optimisticUser,
                isBlocked = nextBlocked,
                isBlockUpdating = true,
                actionError = null,
            )
        }
        viewModelScope.launch {
            val res = userActionHandler?.toggleBlock(prevUser.id)
                ?: kurozoraKit.auth().updateBlockStatus(prevUser.id)
            when (res) {
                is Result.Success -> {
                    val serverBlocked = res.data.data.blockStatus == BlockStatus.BLOCKED
                    _state.update { cur ->
                        if (cur.user?.id != prevUser.id) return@update cur
                        cur.copy(
                            user = cur.user.withBlockState(serverBlocked),
                            isBlocked = serverBlocked,
                            isBlockUpdating = false,
                        )
                    }
                }
                is Result.Error -> {
                    val queuedOffline = userActionHandler != null && res.isQueuedOffline()
                    _state.update { cur ->
                        if (cur.user?.id != prevUser.id) return@update cur
                        if (queuedOffline) {
                            cur.copy(isBlockUpdating = false, actionError = null)
                        } else {
                            cur.copy(
                                user = prevUser,
                                isBlocked = prevBlocked,
                                isBlockUpdating = false,
                                actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                                timedOutErrorToken = if (res.error.isAccountTimedOut) System.nanoTime() else cur.timedOutErrorToken,
                            )
                        }
                    }
                }
            }
        }
    }

    fun consumeTimedOutError() {
        _state.update { it.copy(timedOutErrorToken = 0L) }
    }
}
