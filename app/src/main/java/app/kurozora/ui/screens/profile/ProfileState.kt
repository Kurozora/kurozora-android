package app.kurozora.ui.screens.profile

import app.kurozora.core.util.PagedState
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.achievement.Achievement

data class ProfileState(
    val user: User? = null,
    val isSelf: Boolean = false,
    val activeAchievementTooltip: Achievement? = null,
    val selectedLibraryStatusTab: KKLibrary.Status = KKLibrary.Status.INPROGRESS,
    val selectedLibrarySortType: KKLibrary.SortType = KKLibrary.SortType.NONE,
    val selectedLibrarySortOption: KKLibrary.Option = KKLibrary.Option.ASCENDING,
    val selectedFavoriteKind: KKLibrary.Kind = KKLibrary.Kind.SHOWS,
    val selectedRatingsEntityFilter: String = "ALL",
    val viewerLibraryStatuses: Map<String, KKLibrary.Status> = emptyMap(),
    val isFollowing: Boolean = false,
    val isFollowUpdating: Boolean = false,
    val isBlocked: Boolean = false,
    val isBlockUpdating: Boolean = false,
    val actionError: String? = null,
    val feedActionBanner: String? = null,
    val pendingFeedHeartIds: Set<String> = emptySet(),
    val pendingFeedPinIds: Set<String> = emptySet(),
    val pendingFeedReshareIds: Set<String> = emptySet(),
    val deletingFeedMessage: FeedMessage? = null,
    val isDeletingFeedMessage: Boolean = false,
    val timedOutErrorToken: Long = 0L,
    val achievementsPage: PagedState<Achievement> = PagedState(),
    val followersPage: PagedState<User> = PagedState(),
    val followingPage: PagedState<User> = PagedState(),
    val showsLibraryPage: PagedState<Show> = PagedState(),
    val literaturesLibraryPage: PagedState<Literature> = PagedState(),
    val gamesLibraryPage: PagedState<Game> = PagedState(),
    val favoriteShowsPage: PagedState<Show> = PagedState(),
    val favoriteLiteraturesPage: PagedState<Literature> = PagedState(),
    val favoriteGamesPage: PagedState<Game> = PagedState(),
    val remindedShowsPage: PagedState<Show> = PagedState(),
    val feedMessagesPage: PagedState<FeedMessage> = PagedState(),
    val reviewsPage: PagedState<Review> = PagedState(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val achievements: List<Achievement> get() = achievementsPage.items
    val followers: List<User> get() = followersPage.items
    val following: List<User> get() = followingPage.items
    val showsLibrary: List<Show> get() = showsLibraryPage.items
    val literaturesLibrary: List<Literature> get() = literaturesLibraryPage.items
    val gamesLibrary: List<Game> get() = gamesLibraryPage.items
    val favoriteShows: List<Show> get() = favoriteShowsPage.items
    val favoriteLiteratures: List<Literature> get() = favoriteLiteraturesPage.items
    val favoriteGames: List<Game> get() = favoriteGamesPage.items
    val remindedShows: List<Show> get() = remindedShowsPage.items
    val feedMessages: List<FeedMessage> get() = feedMessagesPage.items
    val reviews: List<Review> get() = reviewsPage.items
}
