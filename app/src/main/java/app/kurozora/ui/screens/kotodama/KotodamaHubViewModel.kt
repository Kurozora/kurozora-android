package app.kurozora.ui.screens.kotodama

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.kotodama.KotodamaGame
import kurozorakit.data.models.kotodama.KotodamaLeaderboardEntry
import kurozorakit.data.models.kotodama.KotodamaUserStats
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * UI state of the Kotodama hub (`/kotodama`).
 *
 * @property requiresSignIn `true` for guests: the daily puzzle, streak and stats need an account.
 * @property daily Today's daily game (fresh or resumed), or `null` when not loaded.
 * @property stats The signed-in player's lifetime statistics, when available.
 * @property topEntries The first few rows of today's daily leaderboard.
 * @property error The error that stopped today's puzzle from loading.
 */
data class KotodamaHubState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val requiresSignIn: Boolean = false,
    val daily: KotodamaGame? = null,
    val stats: KotodamaUserStats? = null,
    val topEntries: List<KotodamaLeaderboardEntry> = emptyList(),
    val error: KurozoraError? = null,
)

/**
 * Loads the Kotodama hub: today's daily puzzle, the player's stats and a leaderboard peek
 * (`GET /v1/kotodama/daily`, `/me/stats`, `/leaderboards/daily?limit=3`) in parallel,
 * mirroring iOS `KotodamaHubCollectionViewController.fetchDaily()`.
 */
class KotodamaHubViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(KotodamaHubState())
    val state: StateFlow<KotodamaHubState> = _state.asStateFlow()

    /**
     * Loads (or silently reloads) the hub. Guests get [KotodamaHubState.requiresSignIn] without
     * any doomed authenticated request.
     */
    fun load(isAuthenticated: Boolean, isRefresh: Boolean = false) {
        if (!isAuthenticated) {
            _state.value = KotodamaHubState(requiresSignIn = true)
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = it.daily == null,
                    isRefreshing = isRefresh,
                    requiresSignIn = false,
                    error = null,
                )
            }

            val kotodama = kurozoraKit.kotodama()
            val dailyCall = async { kotodama.getDaily() }
            val statsCall = async { kotodama.getMyStats() }
            val leaderboardCall = async { kotodama.getDailyLeaderboard(limit = PEEK_LIMIT) }

            val daily = dailyCall.await()
            val stats = (statsCall.await() as? Result.Success)?.data?.stats
            val topEntries = (leaderboardCall.await() as? Result.Success)?.data?.data

            _state.update { current ->
                when (daily) {
                    is Result.Success -> current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        daily = daily.data.game,
                        stats = stats ?: current.stats,
                        topEntries = topEntries?.take(PEEK_LIMIT) ?: current.topEntries,
                        error = null,
                    )
                    is Result.Error -> current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        stats = stats ?: current.stats,
                        topEntries = topEntries?.take(PEEK_LIMIT) ?: current.topEntries,
                        error = daily.error,
                    )
                }
            }
        }
    }

    companion object {
        /** Number of leaderboard rows shown in the hub and game peeks. */
        const val PEEK_LIMIT = 3
    }
}
