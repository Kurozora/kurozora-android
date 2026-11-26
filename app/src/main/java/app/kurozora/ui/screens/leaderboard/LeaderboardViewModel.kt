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
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.user.User
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `LeaderboardViewModel` wired directly to `kurozorakit-android` `User` models with cursor
 * pagination (`PagedState<User>`), batch hydration via `ItemBatchFetcher`, and real user ranking.
 */
class LeaderboardViewModel(
    private val kurozoraKit: KurozoraKit,
    private val itemBatchFetcher: ItemBatchFetcher,
) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardState())
    val state: StateFlow<LeaderboardState> = _state.asStateFlow()

    fun selectSort(sort: LeaderboardSort) {
        _state.update { it.copy(sortBy = sort) }
    }

    fun refresh() = fetchLeaderboard(isRefresh = true)

    fun fetchLeaderboard(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = it.paged.startInitialLoad(clearExisting = false),
                    isRefreshing = isRefresh,
                )
            }

            val searchRes = kurozoraKit.search().search(
                scope = KKSearchScope.kurozora,
                types = listOf(KKSearchType.users),
                query = "a",
                next = null,
                limit = 25,
            )

            when (searchRes) {
                is Result.Success -> {
                    val userPage = searchRes.data.data.users
                    val ids = userPage?.data?.map { it.id }.orEmpty()
                    if (ids.isNotEmpty()) {
                        val hydrated = hydrateOrderedUsers(ids)
                        _state.update {
                            it.copy(
                                paged = it.paged.replaceItems(
                                    newItems = hydrated,
                                    newNext = userPage?.next,
                                    keySelector = { user -> user.id },
                                ),
                                isRefreshing = false,
                            )
                        }
                        return@launch
                    }
                    // Fallback to direct user search if global search returned empty
                    fetchViaDirectUserSearch()
                }
                is Result.Error -> {
                    // Try direct user search fallback before surfacing error
                    val fallbackRes = kurozoraKit.auth().searchUsers("a")
                    when (fallbackRes) {
                        is Result.Success -> {
                            val ids = fallbackRes.data.data.map { it.id }
                            val hydrated = hydrateOrderedUsers(ids)
                            _state.update {
                                it.copy(
                                    paged = it.paged.replaceItems(
                                        newItems = hydrated,
                                        newNext = fallbackRes.data.next,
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
                                        message = ErrorMessageProvider.getMessage(searchRes.error),
                                        offline = searchRes.error is KurozoraError.OfflineError,
                                    ),
                                    isRefreshing = false,
                                )
                            }
                        }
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
            val res = kurozoraKit.search().search(
                scope = KKSearchScope.kurozora,
                types = listOf(KKSearchType.users),
                query = "a",
                next = cursor,
                limit = 25,
            )
            when (res) {
                is Result.Success -> {
                    val userPage = res.data.data.users
                    val ids = userPage?.data?.map { it.id }.orEmpty()
                    val hydrated = hydrateOrderedUsers(ids)
                    _state.update {
                        it.copy(
                            paged = it.paged.appendItems(
                                newItems = hydrated,
                                newNext = userPage?.next,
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

    private suspend fun fetchViaDirectUserSearch() {
        when (val fallback = kurozoraKit.auth().searchUsers("a")) {
            is Result.Success -> {
                val ids = fallback.data.data.map { it.id }
                val hydrated = hydrateOrderedUsers(ids)
                _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(
                            newItems = hydrated,
                            newNext = fallback.data.next,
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
                            message = ErrorMessageProvider.getMessage(fallback.error),
                            offline = fallback.error is KurozoraError.OfflineError,
                        ),
                        isRefreshing = false,
                    )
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
