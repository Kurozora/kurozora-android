package app.kurozora.ui.screens.kotodama

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.kotodama.KotodamaArchiveEntry
import kurozorakit.data.models.kotodama.KotodamaLeaderboardEntry
import kurozorakit.data.models.kotodama.KotodamaStreakEntry
import kurozorakit.data.models.kotodama.KotodamaUserStats
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

// region Archive

/** UI state of the Kotodama archive (`/kotodama/archive`). */
data class KotodamaArchiveState(
    val paged: PagedState<KotodamaArchiveEntry> = PagedState(isLoading = true),
    val isRefreshing: Boolean = false,
)

/**
 * Lists past daily puzzles (`GET /v1/kotodama/archive`, Pro/Kurozora+ only) with cursor
 * pagination that always follows the server's `next` URL verbatim.
 */
class KotodamaArchiveViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(KotodamaArchiveState())
    val state: StateFlow<KotodamaArchiveState> = _state.asStateFlow()

    fun refresh() = load(isRefresh = true)

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(paged = it.paged.startInitialLoad(clearExisting = false), isRefreshing = isRefresh)
            }
            when (val res = kurozoraKit.kotodama().getArchiveIndex(next = null, limit = PAGE_SIZE)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(
                            newItems = res.data.data,
                            newNext = res.data.next,
                            keySelector = { entry -> entry.id },
                        ),
                        isRefreshing = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withInitialError(
                            message = ErrorMessageProvider.getDetailedMessage(res.error),
                            offline = res.error is KurozoraError.OfflineError,
                        ),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _state.value.paged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.kotodama().getArchiveIndex(next = cursor, limit = PAGE_SIZE)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.appendItems(
                            newItems = res.data.data,
                            newNext = res.data.next,
                            keySelector = { entry -> entry.id },
                        )
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withLoadMoreError(
                            message = ErrorMessageProvider.getMessage(res.error),
                            offline = res.error is KurozoraError.OfflineError,
                        )
                    )
                }
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 25
    }
}

// endregion

// region Leaderboards

/** The two Kotodama leaderboards. */
enum class KotodamaLeaderboardTab { DAILY, STREAK }

/** UI state of the Kotodama leaderboards (`/kotodama/leaderboards`). */
data class KotodamaLeaderboardsState(
    val tab: KotodamaLeaderboardTab = KotodamaLeaderboardTab.DAILY,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val daily: List<KotodamaLeaderboardEntry>? = null,
    val streak: List<KotodamaStreakEntry>? = null,
    val dailyError: String? = null,
    val streakError: String? = null,
) {
    val currentError: String?
        get() = if (tab == KotodamaLeaderboardTab.DAILY) dailyError else streakError

    val hasLoadedCurrentTab: Boolean
        get() = if (tab == KotodamaLeaderboardTab.DAILY) daily != null else streak != null
}

/**
 * Loads today's fastest solvers (`/leaderboards/daily`) and the longest streaks
 * (`/leaderboards/streak`). Both endpoints are public and return a single ranked page.
 */
class KotodamaLeaderboardsViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(KotodamaLeaderboardsState())
    val state: StateFlow<KotodamaLeaderboardsState> = _state.asStateFlow()

    fun selectTab(tab: KotodamaLeaderboardTab) {
        _state.update { it.copy(tab = tab) }
        if (!_state.value.hasLoadedCurrentTab) load()
    }

    fun refresh() = load(isRefresh = true)

    fun load(isRefresh: Boolean = false) {
        val tab = _state.value.tab
        viewModelScope.launch {
            _state.update { it.copy(isLoading = !it.hasLoadedCurrentTab, isRefreshing = isRefresh) }
            val kotodama = kurozoraKit.kotodama()
            when (tab) {
                KotodamaLeaderboardTab.DAILY -> when (val res = kotodama.getDailyLeaderboard(limit = LIMIT)) {
                    is Result.Success -> _state.update {
                        it.copy(isLoading = false, isRefreshing = false, daily = res.data.data, dailyError = null)
                    }
                    is Result.Error -> _state.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            dailyError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
                KotodamaLeaderboardTab.STREAK -> when (val res = kotodama.getStreakLeaderboard(limit = LIMIT)) {
                    is Result.Success -> _state.update {
                        it.copy(isLoading = false, isRefreshing = false, streak = res.data.data, streakError = null)
                    }
                    is Result.Error -> _state.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            streakError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val LIMIT = 50
    }
}

// endregion

// region Stats

/** UI state of the signed-in player's Kotodama stats (`/kotodama/me/stats`). */
data class KotodamaStatsState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val stats: KotodamaUserStats? = null,
    val error: String? = null,
)

/** Loads the signed-in player's lifetime Kotodama statistics (`GET /v1/kotodama/me/stats`). */
class KotodamaStatsViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(KotodamaStatsState())
    val state: StateFlow<KotodamaStatsState> = _state.asStateFlow()

    fun refresh() = load(isRefresh = true)

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = it.stats == null, isRefreshing = isRefresh, error = null) }
            when (val res = kurozoraKit.kotodama().getMyStats()) {
                is Result.Success -> _state.update {
                    it.copy(isLoading = false, isRefreshing = false, stats = res.data.stats)
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = ErrorMessageProvider.getMessage(res.error),
                    )
                }
            }
        }
    }
}

// endregion
