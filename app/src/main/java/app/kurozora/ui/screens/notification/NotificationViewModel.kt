package app.kurozora.ui.screens.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PagedState
import app.kurozora.core.util.isReadUi
import app.kurozora.core.util.withImmutableReadStatus
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.ReadStatus
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `NotificationViewModel` wired directly to `kurozorakit-android` `UserNotification` models.
 * Supports cursor pagination (`PagedState`), single & batch read/unread toggles with rollback,
 * Mark All Read, single delete, and Clear All, strictly gated behind active auth session.
 */
class NotificationViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationState())
    val state: StateFlow<NotificationState> = _state.asStateFlow()

    private var lastLoadedScope: String? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    private fun activeScope(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: if (kurozoraKit.mockState != null) "mock" else "guest"

    fun refresh() = fetchNotifications(isRefresh = true, forceRefresh = true)

    /** Quiet reload (no pull-to-refresh spinner) after a realtime change; skipped during multi-select. */
    fun reloadAfterRealtimeChange() {
        if (_state.value.isSelectMode) return
        fetchNotifications(forceRefresh = true)
    }

    fun fetchNotifications(isRefresh: Boolean = false, forceRefresh: Boolean = false) {
        if (!hasSession()) {
            lastLoadedScope = null
            _state.update {
                it.copy(
                    paged = PagedState(),
                    isSelectMode = false,
                    selectedIds = emptySet(),
                    isRefreshing = false,
                    actionError = null,
                )
            }
            return
        }
        val scope = activeScope()
        if (!forceRefresh &&
            !isRefresh &&
            lastLoadedScope == scope &&
            _state.value.paged.items.isNotEmpty()
        ) {
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    paged = it.paged.startInitialLoad(clearExisting = false),
                    isRefreshing = isRefresh,
                    actionError = null,
                )
            }
            when (val result = kurozoraKit.user().getMyNotifications(next = null, limit = 25)) {
                is Result.Success -> {
                    lastLoadedScope = scope
                    _state.update {
                        it.copy(
                            paged = it.paged.replaceItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { notif -> notif.id },
                            ),
                            isRefreshing = false,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            paged = it.paged.withInitialError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            ),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun loadMore() {
        if (!hasSession()) return
        val current = _state.value.paged
        if (!current.canLoadMore) return
        val cursor = current.nextUrl ?: return

        viewModelScope.launch {
            _state.update { it.copy(paged = it.paged.startLoadMore()) }
            when (val result = kurozoraKit.user().getMyNotifications(next = cursor, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            paged = it.paged.appendItems(
                                newItems = result.data.data,
                                newNext = result.data.next,
                                keySelector = { notif -> notif.id },
                            )
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            paged = it.paged.withLoadMoreError(
                                message = ErrorMessageProvider.getMessage(result.error),
                                offline = result.error is KurozoraError.OfflineError,
                            )
                        )
                    }
                }
            }
        }
    }

    fun toggleSelectMode() {
        _state.update {
            it.copy(
                isSelectMode = !it.isSelectMode,
                selectedIds = emptySet(),
                actionError = null,
            )
        }
    }

    fun exitSelectMode() {
        _state.update { it.copy(isSelectMode = false, selectedIds = emptySet()) }
    }

    fun toggleItemSelection(id: String) {
        _state.update { current ->
            val next = if (id in current.selectedIds) current.selectedIds - id else current.selectedIds + id
            current.copy(selectedIds = next)
        }
    }

    fun selectAll() {
        _state.update { current ->
            val allIds = current.notifications.map { it.id }.toSet()
            current.copy(selectedIds = if (current.selectedIds.size == allIds.size) emptySet() else allIds)
        }
    }

    fun toggleNotificationRead(id: String) {
        val snapshot = _state.value.notifications.firstOrNull { it.id == id } ?: return
        val nextStatus = if (snapshot.isReadUi) ReadStatus.unread else ReadStatus.read
        updateSingleNotificationRead(id, snapshot, nextStatus)
    }

    fun markItemRead(id: String) {
        val snapshot = _state.value.notifications.firstOrNull { it.id == id } ?: return
        if (snapshot.isReadUi) return
        updateSingleNotificationRead(id, snapshot, ReadStatus.read)
    }

    private fun updateSingleNotificationRead(
        id: String,
        snapshot: kurozorakit.data.models.user.notification.UserNotification,
        nextStatus: ReadStatus,
    ) {
        _state.update { current ->
            current.copy(
                paged = current.paged.copy(
                    items = current.paged.items.map { notif ->
                        if (notif.id == id) notif.withImmutableReadStatus(nextStatus) else notif
                    }
                ),
                actionError = null,
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            when (val res = kurozoraKit.user().updateMyNotification(id, nextStatus)) {
                is Result.Success -> Unit
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            paged = current.paged.copy(
                                items = current.paged.items.map { notif ->
                                    if (notif.id == id) snapshot else notif
                                }
                            ),
                            actionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun markAllRead() {
        val currentItems = _state.value.notifications
        val unreadIds = currentItems.filterNot { it.isReadUi }.map { it.id }
        if (unreadIds.isEmpty()) return
        val snapshotList = currentItems

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(
                    items = current.paged.items.map { it.withImmutableReadStatus(ReadStatus.read) }
                ),
                isSelectMode = false,
                selectedIds = emptySet(),
                actionError = null,
                actionBanner = "All notifications marked as read.",
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            var firstError: String? = null
            val failedIds = mutableSetOf<String>()
            for (id in unreadIds) {
                val res = kurozoraKit.user().updateMyNotification(id, ReadStatus.read)
                if (res is Result.Error) {
                    failedIds += id
                    if (firstError == null) firstError = ErrorMessageProvider.getMessage(res.error)
                }
            }
            if (failedIds.isNotEmpty()) {
                val snapshotById = snapshotList.associateBy { it.id }
                _state.update { current ->
                    current.copy(
                        paged = current.paged.copy(
                            items = current.paged.items.map { notif ->
                                if (notif.id in failedIds) snapshotById[notif.id] ?: notif else notif
                            }
                        ),
                        actionBanner = null,
                        actionError = firstError,
                    )
                }
            }
        }
    }

    fun toggleSelectedReadStatus() {
        val current = _state.value
        val targets = current.selectedIds.ifEmpty { current.notifications.map { it.id }.toSet() }
        if (targets.isEmpty()) return
        val anyUnread = current.notifications.any { it.id in targets && !it.isReadUi }
        val nextStatus = if (anyUnread) ReadStatus.read else ReadStatus.unread
        val snapshotById = current.notifications.associateBy { it.id }

        _state.update { state ->
            state.copy(
                paged = state.paged.copy(
                    items = state.paged.items.map { notif ->
                        if (notif.id in targets) notif.withImmutableReadStatus(nextStatus) else notif
                    }
                ),
                isSelectMode = false,
                selectedIds = emptySet(),
                actionError = null,
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            var firstError: String? = null
            val failedIds = mutableSetOf<String>()
            for (id in targets) {
                val res = kurozoraKit.user().updateMyNotification(id, nextStatus)
                if (res is Result.Error) {
                    failedIds += id
                    if (firstError == null) firstError = ErrorMessageProvider.getMessage(res.error)
                }
            }
            if (failedIds.isNotEmpty()) {
                _state.update { state ->
                    state.copy(
                        paged = state.paged.copy(
                            items = state.paged.items.map { notif ->
                                if (notif.id in failedIds) snapshotById[notif.id] ?: notif else notif
                            }
                        ),
                        actionError = firstError,
                    )
                }
            }
        }
    }

    fun deleteNotification(id: String) {
        val snapshotList = _state.value.notifications
        if (snapshotList.none { it.id == id }) return

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(
                    items = current.paged.items.filterNot { it.id == id }
                ),
                selectedIds = current.selectedIds - id,
                actionError = null,
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            when (val res = kurozoraKit.user().deleteMyNotification(id)) {
                is Result.Success -> {
                    _state.update { it.copy(actionBanner = "Notification deleted.") }
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            paged = current.paged.copy(items = snapshotList),
                            actionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun requestDeleteSelected() {
        if (_state.value.selectedIds.isNotEmpty()) {
            _state.update { it.copy(isDeleteConfirmOpen = true) }
        }
    }

    fun dismissDeleteConfirm() {
        _state.update { it.copy(isDeleteConfirmOpen = false) }
    }

    fun confirmDeleteSelected() {
        val idsToDelete = _state.value.selectedIds.toList()
        if (idsToDelete.isEmpty()) return
        val snapshotList = _state.value.notifications

        _state.update { current ->
            current.copy(
                paged = current.paged.copy(
                    items = current.paged.items.filterNot { it.id in current.selectedIds }
                ),
                isSelectMode = false,
                selectedIds = emptySet(),
                isDeleteConfirmOpen = false,
                actionError = null,
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            when (val res = kurozoraKit.user().deleteMyNotifications(idsToDelete)) {
                is Result.Success -> {
                    _state.update { it.copy(actionBanner = "Selected notifications deleted.") }
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            paged = current.paged.copy(items = snapshotList),
                            actionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun requestClearAll() {
        if (_state.value.notifications.isNotEmpty()) {
            _state.update { it.copy(isClearAllConfirmOpen = true) }
        }
    }

    fun dismissClearAll() {
        _state.update { it.copy(isClearAllConfirmOpen = false) }
    }

    fun confirmClearAll() {
        val snapshotList = _state.value.notifications
        _state.update { current ->
            current.copy(
                paged = current.paged.copy(items = emptyList(), nextUrl = null),
                isSelectMode = false,
                selectedIds = emptySet(),
                isClearAllConfirmOpen = false,
                actionError = null,
            )
        }
        if (!hasSession()) return
        viewModelScope.launch {
            when (val res = kurozoraKit.user().deleteAllMyNotifications()) {
                is Result.Success -> {
                    _state.update { it.copy(actionBanner = "All notifications cleared.") }
                }
                is Result.Error -> {
                    _state.update { current ->
                        current.copy(
                            paged = current.paged.copy(items = snapshotList),
                            actionError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun clearBanners() {
        _state.update { it.copy(actionError = null, actionBanner = null) }
    }
}
