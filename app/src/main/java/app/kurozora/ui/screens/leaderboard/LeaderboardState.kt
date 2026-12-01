package app.kurozora.ui.screens.leaderboard

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.user.User

data class LeaderboardState(
    val paged: PagedState<User> = PagedState(isLoading = true),
    val isRefreshing: Boolean = false,
) {
    /** Ranked entries preserving the exact server-ranked order from `/v1/leaderboards/reputation`. */
    val entries: List<User>
        get() = paged.items

    val isLoading: Boolean
        get() = paged.isLoading

    val errorMessage: String?
        get() = paged.error
}
