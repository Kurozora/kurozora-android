package app.kurozora.ui.screens.contribution

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.TopBannerState
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.ContributorProgress
import kurozorakit.shared.Result

data class MyContributionsUiState(
    val paged: PagedState<Contribution> = PagedState(),
    val progress: ContributorProgress? = null,
    val isRefreshing: Boolean = false,
    val withdrawnChangeIds: Set<String> = emptySet(),
    val withdrawingChangeIds: Set<String> = emptySet(),
)

class MyContributionsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(MyContributionsUiState())
    val state: StateFlow<MyContributionsUiState> = _state.asStateFlow()

    private var loadedForStaffFlag: Boolean? = null

    fun load(includeProgress: Boolean, forceRefresh: Boolean = false, silent: Boolean = false) {
        if (!forceRefresh && !silent && loadedForStaffFlag == includeProgress && _state.value.paged.items.isNotEmpty()) return
        loadedForStaffFlag = includeProgress

        val hasExisting = _state.value.paged.items.isNotEmpty()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = if (hasExisting || forceRefresh) it.paged.copy(error = null) else it.paged.startInitialLoad(),
                    isRefreshing = forceRefresh && !silent,
                )
            }
            val listDeferred = async { kurozoraKit.contribution().getMyContributions(next = null, limit = 25) }
            val progressDeferred = if (includeProgress) {
                async { kurozoraKit.contribution().getContributorProgress() }
            } else null

            val listRes = listDeferred.await()
            val progressRes = progressDeferred?.await()

            _state.update { current ->
                val newProgress = when (progressRes) {
                    is Result.Success -> progressRes.data.data
                    else -> current.progress
                }
                val newPaged = when (listRes) {
                    is Result.Success -> current.paged.replaceItems(
                        newItems = listRes.data.data,
                        newNext = listRes.data.next,
                        keySelector = { it.id },
                    )
                    is Result.Error -> current.paged.withInitialError(
                        ErrorMessageProvider.getDetailedMessage(listRes.error),
                    )
                }
                current.copy(
                    paged = newPaged,
                    progress = if (includeProgress) newProgress else null,
                    isRefreshing = false,
                    withdrawnChangeIds = if (listRes is Result.Success) emptySet() else current.withdrawnChangeIds,
                )
            }
        }
    }

    fun loadMore() {
        val currentPaged = _state.value.paged
        if (!currentPaged.canLoadMore) return
        val cursor = currentPaged.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getMyContributions(next = cursor, limit = 25)) {
                is Result.Success -> _state.update { current ->
                    current.copy(
                        paged = current.paged.appendItems(
                            newItems = res.data.data,
                            newNext = res.data.next,
                            keySelector = { it.id },
                        ),
                    )
                }
                is Result.Error -> _state.update { current ->
                    current.copy(
                        paged = current.paged.withLoadMoreError(ErrorMessageProvider.getDetailedMessage(res.error)),
                    )
                }
            }
        }
    }

    fun withdrawChange(changeId: String) {
        if (changeId in _state.value.withdrawingChangeIds || changeId in _state.value.withdrawnChangeIds) return
        viewModelScope.launch {
            _state.update { it.copy(withdrawingChangeIds = it.withdrawingChangeIds + changeId) }
            when (val res = kurozoraKit.contribution().withdrawChange(changeId)) {
                is Result.Success -> _state.update { current ->
                    current.copy(
                        withdrawingChangeIds = current.withdrawingChangeIds - changeId,
                        withdrawnChangeIds = current.withdrawnChangeIds + changeId,
                    )
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(withdrawingChangeIds = current.withdrawingChangeIds - changeId)
                    }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}
