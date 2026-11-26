package app.kurozora.ui.screens.leaderboard

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.user.User

enum class LeaderboardSort(val label: String) {
    REPUTATION("Reputation"),
    FOLLOWERS("Followers"),
    RATINGS("Ratings"),
}

data class LeaderboardState(
    val paged: PagedState<User> = PagedState(isLoading = true),
    val sortBy: LeaderboardSort = LeaderboardSort.REPUTATION,
    val isRefreshing: Boolean = false,
) {
    /** Ranked entries sorted by [sortBy]. */
    val entries: List<User>
        get() = when (sortBy) {
            LeaderboardSort.REPUTATION -> paged.items.sortedWith(
                compareByDescending<User> { it.attributes.reputationCount }
                    .thenByDescending { it.attributes.followerCount }
            )
            LeaderboardSort.FOLLOWERS -> paged.items.sortedWith(
                compareByDescending<User> { it.attributes.followerCount }
                    .thenByDescending { it.attributes.reputationCount }
            )
            LeaderboardSort.RATINGS -> paged.items.sortedWith(
                compareByDescending<User> { it.attributes.ratingsCount }
                    .thenByDescending { it.attributes.reputationCount }
            )
        }

    val isLoading: Boolean
        get() = paged.isLoading

    val errorMessage: String?
        get() = paged.error
}
