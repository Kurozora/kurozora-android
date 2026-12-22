package app.kurozora.ui.screens.contribution.staff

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
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.Suggestion
import kurozorakit.shared.Result
import kurozorakit.shared.isConflict

// ─── Staff Review Queue ───────────────────────────────────────────────────────

data class PendingStaffAction(
    val contributionId: String,
    val changeIds: List<Int>,
    /** The server's reason for a 409, shown when asking whether to approve anyway. */
    val message: String? = null,
)

data class StaffReviewUiState(
    val paged: PagedState<Contribution> = PagedState(),
    val isRefreshing: Boolean = false,
    val busyIds: Set<String> = emptySet(),
    val handledChangeIds: Set<String> = emptySet(),
    val pendingReject: PendingStaffAction? = null,
    val pendingConflictConfirm: PendingStaffAction? = null,
)

class StaffReviewViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(StaffReviewUiState())
    val state: StateFlow<StaffReviewUiState> = _state.asStateFlow()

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
            when (val res = kurozoraKit.contribution().getStaffReview(next = null, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(res.data.data, res.data.next) { c -> c.id },
                        isRefreshing = false,
                        handledChangeIds = emptySet(),
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withInitialError(ErrorMessageProvider.getDetailedMessage(res.error)),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val p = _state.value.paged
        if (!p.canLoadMore) return
        val cursor = p.nextUrl ?: return
        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getStaffReview(next = cursor, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(paged = it.paged.appendItems(res.data.data, res.data.next) { c -> c.id })
                }
                is Result.Error -> _state.update {
                    it.copy(paged = it.paged.withLoadMoreError(ErrorMessageProvider.getDetailedMessage(res.error)))
                }
            }
        }
    }

    fun approve(
        contributionId: String,
        changeIds: List<Int> = emptyList(),
        isConflictConfirmed: Boolean = false,
        onApplied: (() -> Unit)? = null,
    ) {
        if (contributionId in _state.value.busyIds) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    busyIds = it.busyIds + contributionId,
                    pendingConflictConfirm = null,
                )
            }
            when (val res = kurozoraKit.contribution().approveContribution(contributionId, changeIds, isConflictConfirmed)) {
                is Result.Success -> {
                    markHandled(contributionId, changeIds)
                    onApplied?.invoke()
                }
                is Result.Error -> {
                    val message = ErrorMessageProvider.getDetailedMessage(res.error)
                    _state.update { it.copy(busyIds = it.busyIds - contributionId) }
                    when {
                        // The server answers 409 both when a field changed since the change was suggested
                        // (approving again replaces it) and when the change is no longer pending.
                        // Its own message tells the reviewer which one it is.
                        res.error.isConflict && !isConflictConfirmed -> _state.update {
                            it.copy(pendingConflictConfirm = PendingStaffAction(contributionId, changeIds, message))
                        }
                        // Still a conflict after confirming: the change was reviewed, withdrawn, or its
                        // field can't be edited anymore, so it no longer belongs in the queue.
                        res.error.isConflict -> {
                            markHandled(contributionId, changeIds)
                            topBannerState?.showError(message)
                        }
                        else -> topBannerState?.showError(message)
                    }
                }
            }
        }
    }

    fun openRejectPrompt(contributionId: String, changeIds: List<Int> = emptyList()) {
        _state.update { it.copy(pendingReject = PendingStaffAction(contributionId, changeIds)) }
    }

    fun dismissDialogs() {
        _state.update { it.copy(pendingReject = null, pendingConflictConfirm = null) }
    }

    fun confirmReject(note: String) {
        val action = _state.value.pendingReject ?: return
        if (note.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(busyIds = it.busyIds + action.contributionId, pendingReject = null) }
            when (val res = kurozoraKit.contribution().rejectContribution(action.contributionId, action.changeIds, note.trim())) {
                is Result.Success -> markHandled(action.contributionId, action.changeIds)
                is Result.Error -> {
                    _state.update { it.copy(busyIds = it.busyIds - action.contributionId) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    private fun markHandled(contributionId: String, changeIds: List<Int>) {
        _state.update { cur ->
            val targetContrib = cur.paged.items.firstOrNull { it.id == contributionId }
            val newlyHandled = if (changeIds.isEmpty()) {
                targetContrib?.attributes?.changes.orEmpty().map { it.id }.toSet()
            } else {
                changeIds.map { it.toString() }.toSet()
            }
            val allHandled = cur.handledChangeIds + newlyHandled
            val remainingItems = if (changeIds.isEmpty() || (targetContrib != null && targetContrib.attributes.changes.all { it.id in allHandled })) {
                cur.paged.items.filterNot { it.id == contributionId }
            } else cur.paged.items
            cur.copy(
                paged = cur.paged.copy(items = remainingItems),
                busyIds = cur.busyIds - contributionId,
                handledChangeIds = allHandled,
            )
        }
    }
}

// ─── Importer Suggestions ─────────────────────────────────────────────────────

data class ImporterSuggestionsUiState(
    val paged: PagedState<Suggestion> = PagedState(),
    val isRefreshing: Boolean = false,
    val busyIds: Set<String> = emptySet(),
)

class ImporterSuggestionsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(ImporterSuggestionsUiState())
    val state: StateFlow<ImporterSuggestionsUiState> = _state.asStateFlow()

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
            when (val res = kurozoraKit.contribution().getSuggestions(next = null, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(res.data.data, res.data.next) { s -> s.id },
                        isRefreshing = false,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withInitialError(ErrorMessageProvider.getDetailedMessage(res.error)),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val p = _state.value.paged
        if (!p.canLoadMore) return
        val cursor = p.nextUrl ?: return
        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getSuggestions(next = cursor, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(paged = it.paged.appendItems(res.data.data, res.data.next) { s -> s.id })
                }
                is Result.Error -> _state.update {
                    it.copy(paged = it.paged.withLoadMoreError(ErrorMessageProvider.getDetailedMessage(res.error)))
                }
            }
        }
    }

    fun accept(suggestionId: String) = handleSuggestion(suggestionId, accept = true)
    fun dismiss(suggestionId: String) = handleSuggestion(suggestionId, accept = false)

    private fun handleSuggestion(suggestionId: String, accept: Boolean) {
        if (suggestionId in _state.value.busyIds) return
        viewModelScope.launch {
            _state.update { it.copy(busyIds = it.busyIds + suggestionId) }
            val res = if (accept) kurozoraKit.contribution().acceptSuggestion(suggestionId)
            else kurozoraKit.contribution().dismissSuggestion(suggestionId)
            when (res) {
                is Result.Success -> _state.update { cur ->
                    cur.copy(
                        paged = cur.paged.copy(items = cur.paged.items.filterNot { it.id == suggestionId }),
                        busyIds = cur.busyIds - suggestionId,
                    )
                }
                is Result.Error -> {
                    _state.update { it.copy(busyIds = it.busyIds - suggestionId) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}

// ─── Entry History & Reverts ──────────────────────────────────────────────────

data class EntryHistoryUiState(
    val paged: PagedState<Contribution> = PagedState(),
    val isRefreshing: Boolean = false,
    val busyChangeIds: Set<String> = emptySet(),
    val revertedChangeIds: Set<String> = emptySet(),
    val pendingRevertChangeId: String? = null,
)

class EntryHistoryViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EntryHistoryUiState())
    val state: StateFlow<EntryHistoryUiState> = _state.asStateFlow()

    private var activeKind: ContributionEntryKind? = null
    private var activeEntryId: String? = null
    private var hasLoadedOnce = false

    fun load(kind: ContributionEntryKind, entryId: String, forceRefresh: Boolean = false, silent: Boolean = false) {
        if (!forceRefresh && !silent && activeKind == kind && activeEntryId == entryId && hasLoadedOnce) return
        val sameTarget = activeKind == kind && activeEntryId == entryId
        activeKind = kind
        activeEntryId = entryId
        hasLoadedOnce = true
        val hasExisting = sameTarget && _state.value.paged.items.isNotEmpty()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = if (hasExisting || forceRefresh) it.paged.copy(error = null) else it.paged.startInitialLoad(),
                    isRefreshing = forceRefresh && !silent,
                )
            }
            when (val res = kurozoraKit.contribution().getEntryHistory(kind, entryId, next = null, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(res.data.data, res.data.next) { c -> c.id },
                        isRefreshing = false,
                        revertedChangeIds = emptySet(),
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(
                        paged = it.paged.withInitialError(ErrorMessageProvider.getDetailedMessage(res.error)),
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val p = _state.value.paged
        if (!p.canLoadMore) return
        val cursor = p.nextUrl ?: return
        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getEntryHistory(kind, entryId, next = cursor, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(paged = it.paged.appendItems(res.data.data, res.data.next) { c -> c.id })
                }
                is Result.Error -> _state.update {
                    it.copy(paged = it.paged.withLoadMoreError(ErrorMessageProvider.getDetailedMessage(res.error)))
                }
            }
        }
    }

    fun openRevertPrompt(changeId: String) {
        _state.update { it.copy(pendingRevertChangeId = changeId) }
    }

    fun dismissRevertPrompt() {
        _state.update { it.copy(pendingRevertChangeId = null) }
    }

    fun confirmRevert(note: String, onReverted: (() -> Unit)? = null) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val changeId = _state.value.pendingRevertChangeId ?: return
        if (note.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(busyChangeIds = it.busyChangeIds + changeId, pendingRevertChangeId = null) }
            when (val res = kurozoraKit.contribution().revertChange(kind, entryId, changeId, note.trim())) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            busyChangeIds = it.busyChangeIds - changeId,
                            revertedChangeIds = it.revertedChangeIds + changeId,
                        )
                    }
                    onReverted?.invoke()
                }
                is Result.Error -> {
                    _state.update { it.copy(busyChangeIds = it.busyChangeIds - changeId) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}
