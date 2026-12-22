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
                            newItems = groupChangesByContribution(emptyList(), res.data.data),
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
                        // The server pages by change, so a contribution's changes can span pages:
                        // merge them into the card that is already on screen.
                        paged = current.paged.replaceItems(
                            newItems = groupChangesByContribution(current.paged.items, res.data.data),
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

    /**
     * Votes on one change. The server requires a note when rejecting, so a reject
     * without one is refused here instead of making a request that is bound to fail.
     */
    fun vote(changeId: String, isApproved: Boolean, note: String? = null) {
        if (changeId in _state.value.votingChangeIds) return
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        if (!isApproved && cleanNote == null) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    votingChangeIds = it.votingChangeIds + changeId,
                    pendingRejectChangeId = null,
                )
            }
            when (val res = kurozoraKit.contribution().voteOnChange(changeId, isApproved, cleanNote)) {
                is Result.Success -> _state.update { current ->
                    val remaining = removeChange(current.paged.items, changeId)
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

    companion object {
        /**
         * `GET /v1/contributions/review` returns one item per pending change, each carrying its
         * contribution's ID. Keying those by ID would drop all but one change of a contribution,
         * so the changes are folded into a single card per contribution instead.
         */
        internal fun groupChangesByContribution(
            existing: List<Contribution>,
            incoming: List<Contribution>,
        ): List<Contribution> {
            val grouped = LinkedHashMap<String, Contribution>(existing.size + incoming.size)
            (existing + incoming).forEach { item ->
                if (item.id.isBlank()) return@forEach
                val previous = grouped[item.id]
                grouped[item.id] = if (previous == null) {
                    item
                } else {
                    val knownIds = previous.attributes.changes.mapTo(HashSet()) { it.id }
                    val added = item.attributes.changes.filter { it.id !in knownIds }
                    previous.copy(attributes = previous.attributes.copy(changes = previous.attributes.changes + added))
                }
            }
            return grouped.values.toList()
        }

        /** Removes one voted change, and its card once no change is left to vote on. */
        internal fun removeChange(items: List<Contribution>, changeId: String): List<Contribution> =
            items.mapNotNull { contribution ->
                val changes = contribution.attributes.changes
                if (changes.none { it.id == changeId }) return@mapNotNull contribution
                val remaining = changes.filterNot { it.id == changeId }
                if (remaining.isEmpty()) null
                else contribution.copy(attributes = contribution.attributes.copy(changes = remaining))
            }
    }
}
