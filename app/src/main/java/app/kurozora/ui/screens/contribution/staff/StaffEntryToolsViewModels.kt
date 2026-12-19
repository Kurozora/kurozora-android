package app.kurozora.ui.screens.contribution.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.util.PagedState
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.TopBannerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.EditableMatch
import kurozorakit.data.models.contribution.EpisodeRenumbering
import kurozorakit.data.models.contribution.EpisodeToolForm
import kurozorakit.data.models.contribution.FieldLock
import kurozorakit.data.models.contribution.LockableField
import kurozorakit.data.models.contribution.MergePlan
import kurozorakit.data.models.contribution.RefreshSource
import kurozorakit.shared.Result

// ─── Entry Locks ──────────────────────────────────────────────────────────────

data class EntryLocksUiState(
    val locks: List<FieldLock> = emptyList(),
    val lockableFields: List<LockableField> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSubmitting: Boolean = false,
    val releasingIds: Set<String> = emptySet(),
    val identityError: String? = null,
)

class EntryLocksViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EntryLocksUiState())
    val state: StateFlow<EntryLocksUiState> = _state.asStateFlow()

    private var activeKind: ContributionEntryKind? = null
    private var activeEntryId: String? = null

    fun load(kind: ContributionEntryKind, entryId: String, forceRefresh: Boolean = false, silent: Boolean = false) {
        if (!forceRefresh && !silent && activeKind == kind && activeEntryId == entryId && _state.value.lockableFields.isNotEmpty()) return
        val sameTarget = activeKind == kind && activeEntryId == entryId
        activeKind = kind
        activeEntryId = entryId
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = !sameTarget || it.lockableFields.isEmpty(),
                    error = null,
                    identityError = null,
                )
            }
            val locksDef = async { kurozoraKit.contribution().getEntryLocks(kind, entryId) }
            val fieldsDef = async { kurozoraKit.contribution().getLockableFields(kind, entryId) }
            val locksRes = locksDef.await()
            val fieldsRes = fieldsDef.await()
            when (locksRes) {
                is Result.Success -> _state.update {
                    it.copy(
                        isLoading = false,
                        locks = locksRes.data.data,
                        lockableFields = (fieldsRes as? Result.Success)?.data?.data ?: it.lockableFields,
                    )
                }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, error = ErrorMessageProvider.getDetailedMessage(locksRes.error))
                }
            }
        }
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityError = null) }
    }

    fun lockField(
        fieldKey: String?,
        blocksImporters: Boolean,
        blocksContributors: Boolean,
        reason: String,
        password: String?,
        onSuccess: () -> Unit,
    ) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, identityError = null) }
            val cred = password?.takeIf { it.isNotBlank() }?.let { IdentityCredential.Password(it) }
            when (
                val res = kurozoraKit.contribution().lockField(
                    kind = kind,
                    entryId = entryId,
                    field = fieldKey,
                    isBlockingImporters = blocksImporters,
                    isBlockingContributors = blocksContributors,
                    reason = reason.trim(),
                    identityCredential = cred,
                )
            ) {
                is Result.Success -> {
                    _state.update { it.copy(isSubmitting = false) }
                    onSuccess()
                    load(kind, entryId, forceRefresh = true)
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getDetailedMessage(res.error)
                    _state.update { it.copy(isSubmitting = false, identityError = if (cred != null) msg else null) }
                    if (cred == null) topBannerState?.showError(msg)
                }
            }
        }
    }

    fun releaseLock(lockId: String) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        if (lockId in _state.value.releasingIds) return
        viewModelScope.launch {
            _state.update { it.copy(releasingIds = it.releasingIds + lockId) }
            when (val res = kurozoraKit.contribution().releaseLock(kind, entryId, lockId)) {
                is Result.Success -> {
                    _state.update { it.copy(releasingIds = it.releasingIds - lockId) }
                    load(kind, entryId, forceRefresh = true)
                }
                is Result.Error -> {
                    _state.update { it.copy(releasingIds = it.releasingIds - lockId) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}

// ─── Refresh from Sources ─────────────────────────────────────────────────────

data class RefreshSourcesUiState(
    val sources: List<RefreshSource> = emptyList(),
    val selectedKeys: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val submitted: Boolean = false,
)

class RefreshSourcesViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(RefreshSourcesUiState())
    val state: StateFlow<RefreshSourcesUiState> = _state.asStateFlow()

    private var activeKind: ContributionEntryKind? = null
    private var activeEntryId: String? = null

    fun load(kind: ContributionEntryKind, entryId: String) {
        activeKind = kind
        activeEntryId = entryId
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, submitted = false) }
            when (val res = kurozoraKit.contribution().getRefreshSources(kind, entryId)) {
                is Result.Success -> {
                    val available = res.data.data.filter { it.missing == null }.map { it.key }.toSet()
                    _state.update {
                        it.copy(isLoading = false, sources = res.data.data, selectedKeys = available)
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, error = ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun toggleSource(key: String) {
        _state.update { cur ->
            val next = if (key in cur.selectedKeys) cur.selectedKeys - key else cur.selectedKeys + key
            cur.copy(selectedKeys = next)
        }
    }

    fun submit() {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val selected = _state.value.selectedKeys.toList()
        if (selected.isEmpty() || _state.value.isSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true) }
            when (val res = kurozoraKit.contribution().refreshEntry(kind, entryId, selected)) {
                is Result.Success -> _state.update { it.copy(isSubmitting = false, submitted = true) }
                is Result.Error -> {
                    _state.update { it.copy(isSubmitting = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun consumeSubmitted() {
        _state.update { it.copy(submitted = false) }
    }
}

// ─── Season Episode Tools ─────────────────────────────────────────────────────

data class EpisodeToolsUiState(
    val form: EpisodeToolForm? = null,
    val selectedTool: String = "add",
    val options: Map<String, String> = emptyMap(),
    val note: String = "",
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val applied: Boolean = false,
    val searchResults: List<EditableMatch> = emptyList(),
    val isSearching: Boolean = false,
)

class EpisodeToolsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EpisodeToolsUiState())
    val state: StateFlow<EpisodeToolsUiState> = _state.asStateFlow()

    private var activeSeasonId: String? = null
    private var previewDebounceJob: Job? = null
    private var searchJob: Job? = null

    fun load(seasonId: String, tool: String = "add", options: Map<String, String> = emptyMap()) {
        activeSeasonId = seasonId
        previewDebounceJob?.cancel()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    selectedTool = tool,
                    options = options,
                    note = "",
                    applied = false,
                )
            }
            fetchForm(seasonId, tool, options)
        }
    }

    fun consumeApplied() {
        _state.update { it.copy(applied = false, note = "") }
    }

    fun selectTool(tool: String) {
        val seasonId = activeSeasonId ?: return
        previewDebounceJob?.cancel()
        viewModelScope.launch {
            _state.update { it.copy(selectedTool = tool, options = emptyMap(), isLoading = true) }
            fetchForm(seasonId, tool, emptyMap())
        }
    }

    fun updateOption(key: String, value: String, resetDependentChoices: Boolean = false) {
        val seasonId = activeSeasonId ?: return
        val nextOptions = _state.value.options.toMutableMap()
        if (resetDependentChoices) {
            _state.value.form?.fields.orEmpty()
                .filter { it.kind == "choice" && it.key != key }
                .forEach { nextOptions.remove(it.key) }
        }
        if (value.isBlank()) nextOptions.remove(key) else nextOptions[key] = value
        _state.update { it.copy(options = nextOptions) }
        previewDebounceJob?.cancel()
        previewDebounceJob = viewModelScope.launch {
            delay(400L)
            fetchForm(seasonId, _state.value.selectedTool, nextOptions)
        }
    }

    fun updateNote(note: String) {
        _state.update { it.copy(note = note) }
    }

    fun searchField(fieldKey: String, query: String) {
        val seasonId = activeSeasonId ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250L)
            _state.update { it.copy(isSearching = true) }
            when (val res = kurozoraKit.contribution().searchEditableMatches(ContributionEntryKind.SEASON, seasonId, fieldKey, query)) {
                is Result.Success -> _state.update { it.copy(searchResults = res.data.data, isSearching = false) }
                is Result.Error -> _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            }
        }
    }

    fun apply() {
        val seasonId = activeSeasonId ?: return
        val cur = _state.value
        val form = cur.form ?: return
        if (!form.canApply || cur.isSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true) }
            when (
                val res = kurozoraKit.contribution().useEpisodeTool(
                    seasonId = seasonId,
                    tool = cur.selectedTool,
                    options = cur.options,
                    note = cur.note.trim().takeIf { it.isNotEmpty() },
                )
            ) {
                is Result.Success -> _state.update { it.copy(isSubmitting = false, applied = true) }
                is Result.Error -> {
                    _state.update { it.copy(isSubmitting = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    private suspend fun fetchForm(seasonId: String, tool: String, options: Map<String, String>) {
        when (val res = kurozoraKit.contribution().getEpisodeToolForm(seasonId, tool, options)) {
            is Result.Success -> _state.update { cur ->
                val mergedOpts = cur.options.toMutableMap()
                res.data.data.fields.forEach { f ->
                    if (f.key !in mergedOpts && !f.value.isNullOrBlank()) mergedOpts[f.key] = f.value!!
                }
                cur.copy(isLoading = false, form = res.data.data, options = mergedOpts)
            }
            is Result.Error -> _state.update {
                it.copy(isLoading = false, error = ErrorMessageProvider.getDetailedMessage(res.error))
            }
        }
    }
}

// ─── Renumber Episodes ────────────────────────────────────────────────────────

data class RenumberEpisodesUiState(
    val isAiredOrder: Boolean = false,
    val isNumberingOverall: Boolean = true,
    val note: String = "",
    val preview: List<EpisodeRenumbering> = emptyList(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val applied: Boolean = false,
)

class RenumberEpisodesViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(RenumberEpisodesUiState())
    val state: StateFlow<RenumberEpisodesUiState> = _state.asStateFlow()

    private var activeSeasonId: String? = null

    fun load(seasonId: String) {
        activeSeasonId = seasonId
        _state.update { it.copy(applied = false, note = "", error = null) }
        refreshPreview()
    }

    fun consumeApplied() {
        _state.update { it.copy(applied = false, note = "") }
    }

    fun setOrder(isAiredOrder: Boolean) {
        _state.update { it.copy(isAiredOrder = isAiredOrder) }
        refreshPreview()
    }

    fun setNumberOverall(overall: Boolean) {
        _state.update { it.copy(isNumberingOverall = overall) }
        refreshPreview()
    }

    fun updateNote(note: String) {
        _state.update { it.copy(note = note) }
    }

    private fun refreshPreview() {
        val seasonId = activeSeasonId ?: return
        val cur = _state.value
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            when (val res = kurozoraKit.contribution().getEpisodeRenumbering(seasonId, cur.isAiredOrder, cur.isNumberingOverall)) {
                is Result.Success -> _state.update { it.copy(isLoading = false, preview = res.data.data) }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, error = ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun submit() {
        val seasonId = activeSeasonId ?: return
        val cur = _state.value
        if (cur.note.isBlank() || cur.preview.isEmpty() || cur.isSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true) }
            when (
                val res = kurozoraKit.contribution().renumberEpisodes(
                    seasonId = seasonId,
                    isAiredOrder = cur.isAiredOrder,
                    isNumberingOverall = cur.isNumberingOverall,
                    note = cur.note.trim(),
                )
            ) {
                is Result.Success -> _state.update { it.copy(isSubmitting = false, applied = true) }
                is Result.Error -> {
                    _state.update { it.copy(isSubmitting = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
}

// ─── Admin Entry Removal (Delete / Merge) & Deleted Entries ───────────────────

enum class EntryRemovalMode { DELETE, MERGE }

data class EntryRemovalUiState(
    val mode: EntryRemovalMode = EntryRemovalMode.DELETE,
    val isLoading: Boolean = false,
    val error: String? = null,
    val pendingContribution: Contribution? = null,
    val duplicateMatches: List<EditableMatch> = emptyList(),
    val keeperMatch: EditableMatch? = null,
    val mergePlan: MergePlan? = null,
    val isLoadingMergePlan: Boolean = false,
    val note: String = "",
    val searchResults: List<EditableMatch> = emptyList(),
    val isSearching: Boolean = false,
    val isSubmitting: Boolean = false,
    val identityError: String? = null,
    val completed: Boolean = false,
)

class EntryRemovalViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EntryRemovalUiState())
    val state: StateFlow<EntryRemovalUiState> = _state.asStateFlow()

    private var activeKind: ContributionEntryKind? = null
    private var activeEntryId: String? = null
    private var searchJob: Job? = null

    fun load(kind: ContributionEntryKind, entryId: String, mode: EntryRemovalMode) {
        activeKind = kind
        activeEntryId = entryId
        viewModelScope.launch {
            _state.update { EntryRemovalUiState(mode = mode, isLoading = true) }
            val res = if (mode == EntryRemovalMode.DELETE) {
                kurozoraKit.contribution().getPendingDelete(kind, entryId)
            } else {
                kurozoraKit.contribution().getPendingMerge(kind, entryId)
            }
            when (res) {
                is Result.Success -> _state.update {
                    it.copy(isLoading = false, pendingContribution = res.data.data.firstOrNull())
                }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, error = ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun updateNote(note: String) {
        _state.update { it.copy(note = note) }
    }

    fun searchEntries(query: String) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val field = if (_state.value.mode == EntryRemovalMode.DELETE) "duplicate_of" else "keeper_id"
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250L)
            _state.update { it.copy(isSearching = true) }
            when (val res = kurozoraKit.contribution().searchEditableMatches(kind, entryId, field, query)) {
                is Result.Success -> _state.update { it.copy(searchResults = res.data.data, isSearching = false) }
                is Result.Error -> _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            }
        }
    }

    fun addDuplicate(match: EditableMatch) {
        _state.update { cur ->
            if (cur.duplicateMatches.any { it.value == match.value }) cur
            else cur.copy(duplicateMatches = cur.duplicateMatches + match)
        }
    }

    fun removeDuplicate(match: EditableMatch) {
        _state.update { cur ->
            cur.copy(duplicateMatches = cur.duplicateMatches.filterNot { it.value == match.value })
        }
    }

    fun selectKeeper(match: EditableMatch) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val keeperId = match.value.stringValue ?: return
        _state.update { it.copy(keeperMatch = match, mergePlan = null, isLoadingMergePlan = true) }
        viewModelScope.launch {
            when (val res = kurozoraKit.contribution().getMergePlan(kind, entryId, keeperId)) {
                is Result.Success -> _state.update { it.copy(mergePlan = res.data.data, isLoadingMergePlan = false) }
                is Result.Error -> {
                    _state.update { it.copy(isLoadingMergePlan = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun submitWithPassword(password: String) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val cur = _state.value
        if (cur.note.isBlank() || cur.isSubmitting) return
        val cred = IdentityCredential.Password(password)
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, identityError = null) }
            val res = if (cur.mode == EntryRemovalMode.DELETE) {
                val dupIds = cur.duplicateMatches.mapNotNull { it.value.intValue }
                kurozoraKit.contribution().deleteEntry(kind, entryId, dupIds, cur.note.trim(), cred)
            } else {
                val keeperId = cur.keeperMatch?.value?.intValue ?: return@launch
                kurozoraKit.contribution().mergeEntry(kind, entryId, keeperId, cur.note.trim(), cred)
            }
            when (res) {
                is Result.Success -> _state.update { it.copy(isSubmitting = false, completed = true) }
                is Result.Error -> _state.update {
                    it.copy(isSubmitting = false, identityError = ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun cancelPending() {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true) }
            val res = if (_state.value.mode == EntryRemovalMode.DELETE) {
                kurozoraKit.contribution().cancelDelete(kind, entryId)
            } else {
                kurozoraKit.contribution().cancelMerge(kind, entryId)
            }
            when (res) {
                is Result.Success -> load(kind, entryId, _state.value.mode)
                is Result.Error -> {
                    _state.update { it.copy(isSubmitting = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun approvePendingWithPassword(password: String) {
        val kind = activeKind ?: return
        val entryId = activeEntryId ?: return
        val cred = IdentityCredential.Password(password)
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, identityError = null) }
            val res = if (_state.value.mode == EntryRemovalMode.DELETE) {
                kurozoraKit.contribution().approveDelete(kind, entryId, cred)
            } else {
                kurozoraKit.contribution().approveMerge(kind, entryId, cred)
            }
            when (res) {
                is Result.Success -> _state.update { it.copy(isSubmitting = false, completed = true) }
                is Result.Error -> _state.update {
                    it.copy(isSubmitting = false, identityError = ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }
    fun consumeCompleted() {
        _state.update { it.copy(completed = false, identityError = null) }
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityError = null) }
    }
}

data class DeletedEntriesUiState(
    val paged: PagedState<Contribution> = PagedState(),
    val isRefreshing: Boolean = false,
    val busyIds: Set<String> = emptySet(),
    val identityError: String? = null,
)

class DeletedEntriesViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(DeletedEntriesUiState())
    val state: StateFlow<DeletedEntriesUiState> = _state.asStateFlow()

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
            when (val res = kurozoraKit.contribution().getDeletedEntries(next = null, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(
                        paged = it.paged.replaceItems(res.data.data, res.data.next) { c -> c.id },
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

    fun clearIdentityError() {
        _state.update { it.copy(identityError = null) }
    }

    fun loadMore() {
        val p = _state.value.paged
        if (!p.canLoadMore) return
        val cursor = p.nextUrl ?: return
        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val res = kurozoraKit.contribution().getDeletedEntries(next = cursor, limit = 25)) {
                is Result.Success -> _state.update {
                    it.copy(paged = it.paged.appendItems(res.data.data, res.data.next) { c -> c.id })
                }
                is Result.Error -> _state.update {
                    it.copy(paged = it.paged.withLoadMoreError(ErrorMessageProvider.getDetailedMessage(res.error)))
                }
            }
        }
    }

    fun cancelPending(contribution: Contribution) {
        val kind = contribution.attributes.entryKind ?: return
        val entryId = contribution.attributes.entryID ?: return
        val isMerge = contribution.attributes.kind == kurozorakit.data.enums.ContributionKind.MERGE
        viewModelScope.launch {
            _state.update { it.copy(busyIds = it.busyIds + contribution.id) }
            val res = if (isMerge) kurozoraKit.contribution().cancelMerge(kind, entryId)
            else kurozoraKit.contribution().cancelDelete(kind, entryId)
            when (res) {
                is Result.Success -> _state.update { cur ->
                    cur.copy(
                        paged = cur.paged.copy(items = cur.paged.items.filterNot { it.id == contribution.id }),
                        busyIds = cur.busyIds - contribution.id,
                    )
                }
                is Result.Error -> {
                    _state.update { it.copy(busyIds = it.busyIds - contribution.id) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun approvePending(contribution: Contribution, password: String, onDone: () -> Unit) {
        val kind = contribution.attributes.entryKind ?: return
        val entryId = contribution.attributes.entryID ?: return
        val isMerge = contribution.attributes.kind == kurozorakit.data.enums.ContributionKind.MERGE
        val cred = IdentityCredential.Password(password)
        viewModelScope.launch {
            _state.update { it.copy(busyIds = it.busyIds + contribution.id, identityError = null) }
            val res = if (isMerge) kurozoraKit.contribution().approveMerge(kind, entryId, cred)
            else kurozoraKit.contribution().approveDelete(kind, entryId, cred)
            when (res) {
                is Result.Success -> {
                    _state.update { it.copy(busyIds = it.busyIds - contribution.id) }
                    onDone()
                    load(forceRefresh = true)
                }
                is Result.Error -> _state.update {
                    it.copy(
                        busyIds = it.busyIds - contribution.id,
                        identityError = ErrorMessageProvider.getDetailedMessage(res.error),
                    )
                }
            }
        }
    }

    fun restoreOrUndo(contribution: Contribution, note: String, password: String, onDone: () -> Unit) {
        val kind = contribution.attributes.entryKind ?: return
        val entryId = contribution.attributes.entryID ?: return
        val isMerge = contribution.attributes.kind == kurozorakit.data.enums.ContributionKind.MERGE
        val cred = IdentityCredential.Password(password)
        viewModelScope.launch {
            _state.update { it.copy(busyIds = it.busyIds + contribution.id, identityError = null) }
            val res = if (isMerge) kurozoraKit.contribution().undoMerge(kind, entryId, note.trim(), cred)
            else kurozoraKit.contribution().restoreEntry(kind, entryId, note.trim(), cred)
            when (res) {
                is Result.Success -> {
                    _state.update { cur ->
                        cur.copy(
                            paged = cur.paged.copy(items = cur.paged.items.filterNot { it.id == contribution.id }),
                            busyIds = cur.busyIds - contribution.id,
                        )
                    }
                    onDone()
                }
                is Result.Error -> _state.update {
                    it.copy(
                        busyIds = it.busyIds - contribution.id,
                        identityError = ErrorMessageProvider.getDetailedMessage(res.error),
                    )
                }
            }
        }
    }
}
