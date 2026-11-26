package app.kurozora.ui.screens.profile.settings

import app.kurozora.core.util.PagedState
import kurozorakit.data.models.user.session.Session

data class ActiveSessionsState(
    val paged: PagedState<Session> = PagedState(),
    val accessTokenIds: Set<String> = emptySet(),
    val accessTokensNextUrl: String? = null,
    val webSessionsNextUrl: String? = null,
    val isSelectMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val confirmDeleteSession: Session? = null,
    val isSignOutAllConfirmOpen: Boolean = false,
    val statusMessage: String? = null,
    val actionError: String? = null,
    val isMutating: Boolean = false,
) {
    /** Backward-compatible accessor over [paged]. */
    val sessions: List<Session>
        get() = paged.items

    val isLoading: Boolean
        get() = paged.isLoading

    val errorMessage: String?
        get() = paged.error
}
