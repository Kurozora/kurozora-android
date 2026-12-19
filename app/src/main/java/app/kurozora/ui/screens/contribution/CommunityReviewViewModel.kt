package app.kurozora.ui.screens.contribution

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.TopBannerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.shared.Result

data class CommunityReviewUiState(
    val paged: PagedState<Contribution> = PagedState(),
    val isRefreshing: Boolean = false,
    val votingChangeIds: Set<String> = emptySet(),
    val pendingRejectChangeId: String? = null,
)

class CommunityReviewViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(CommunityReviewUiState())
    val state: StateFlow<CommunityReviewUiState> = _state.asStateFlow()

    private var hasLoadedOnce = false

    fun load(forceRefresh: Boolean = false, silent: Boolean = false) {
        if (!forceRefresh && !silent && hasLoadedOnce) return
        hasLoadedOnce = true
        val hasExisting = _state.value.paged.items.isNotEmpty()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = if (hasExisting || forceRefresh) it.paged.copy(error = null) else it.paged.startInitialLoad(),
                    isRefreshing = forceRefresh && !silent,
                )
            }
            when (val res = kurozoraKit.contribution().getCommunityReview(next = null, limit = 25)) {
                is Result.Success -> _state.update { current ->
                    current.copy(
                        paged = current.paged.replaceItems(
                            newItems = res.data.data,
                            newNext = res.data.next,
                            keySelector = { it.id },
                        ),
                        isRefreshing = false,
                    )
                }
                is Result.Error -> _state.update { current ->
                    current.copy(
                        paged = current.paged.withInitialError(ErrorMessageProvider.getDetailedMessage(res.error)),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val currentPaged = _state.value.paged
        if (!currentPaged.canLoadMore) return
        val cursor = currentPaged.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getCommunityReview(next = cursor, limit = 25)) {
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

    fun openRejectPrompt(changeId: String) {
        _state.update { it.copy(pendingRejectChangeId = changeId) }
    }

    fun dismissRejectPrompt() {
        _state.update { it.copy(pendingRejectChangeId = null) }
    }

    fun vote(changeId: String, isApproved: Boolean, note: String? = null) {
        if (changeId in _state.value.votingChangeIds) return
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    votingChangeIds = it.votingChangeIds + changeId,
                    pendingRejectChangeId = null,
                )
            }
            when (val res = kurozoraKit.contribution().voteOnChange(changeId, isApproved, cleanNote)) {
                is Result.Success -> _state.update { current ->
                    val remaining = current.paged.items.filterNot { c ->
                        c.attributes.changes.any { it.id == changeId }
                    }
                    current.copy(
                        paged = current.paged.copy(items = remaining),
                        votingChangeIds = current.votingChangeIds - changeId,
                    )
                }
                is Result.Error -> {
                    _state.update { it.copy(votingChangeIds = it.votingChangeIds - changeId) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}
