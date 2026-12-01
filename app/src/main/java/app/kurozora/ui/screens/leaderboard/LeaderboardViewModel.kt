package app.kurozora.ui.screens.leaderboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.explore.ItemType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `LeaderboardViewModel` wired directly to `kurozoraKit.leaderboard().getReputationLeaderboard()`
 * with cursor pagination (`PagedState<User>`) and ordered batch hydration via `ItemBatchFetcher`.
 */
class LeaderboardViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardState())
    val state: StateFlow<LeaderboardState> = _state.asStateFlow()

    fun refresh() = fetchLeaderboard(isRefresh = true)

    fun fetchLeaderboard(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = it.paged.startInitialLoad(clearExisting = false),
                    isRefreshing = isRefresh,
                )
            }

            when (val res = kurozoraKit.leaderboard().getReputationLeaderboard(next = null, limit = 25)) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val hydrated = hydrateOrderedUsers(ids)
                    _state.update {
                        it.copy(
                            paged = it.paged.replaceItems(
                                newItems = hydrated,
                                newNext = res.data.next,
                                keySelector = { user -> user.id },
                            ),
                            isRefreshing = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            paged = it.paged.withInitialError(
                                message = ErrorMessageProvider.getMessage(res.error),
                                offline = res.error is KurozoraError.OfflineError,
                            ),
                            isRefreshing = false,
                        )
                    }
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
            when (val res = kurozoraKit.leaderboard().getReputationLeaderboard(next = cursor, limit = 25)) {
                is Result.Success -> {
                    val ids = res.data.data.map { it.id }
                    val hydrated = hydrateOrderedUsers(ids)
                    _state.update {
                        it.copy(
                            paged = it.paged.appendItems(
                                newItems = hydrated,
                                newNext = res.data.next,
                                keySelector = { user -> user.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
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
    }

    private suspend fun hydrateOrderedUsers(ids: List<String>): List<User> {
        if (ids.isEmpty()) return emptyList()
        val usersMap = itemBatchFetcher.fetchTyped<User>(ItemType.User, ids)
        return ids.distinct().mapNotNull { usersMap[it] }
    }
}
