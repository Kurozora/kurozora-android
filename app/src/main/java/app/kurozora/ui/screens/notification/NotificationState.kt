package app.kurozora.ui.screens.notification

import app.kurozora.core.util.PagedState
import app.kurozora.core.util.isReadUi
import kurozorakit.data.models.user.notification.UserNotification

data class NotificationState(
    val paged: PagedState<UserNotification> = PagedState(),
    val isSelectMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val isDeleteConfirmOpen: Boolean = false,
    val isClearAllConfirmOpen: Boolean = false,
    val isRefreshing: Boolean = false,
    val actionError: String? = null,
    val actionBanner: String? = null,
) {
    /** Backward-compatible accessor over [paged]. */
    val notifications: List<UserNotification>
        get() = paged.items

    val isLoading: Boolean
        get() = paged.isLoading

    val errorMessage: String?
        get() = paged.error

    val unreadCount: Int
        get() = paged.items.count { !it.isReadUi }
}
