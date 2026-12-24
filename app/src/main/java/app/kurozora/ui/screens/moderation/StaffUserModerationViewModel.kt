package app.kurozora.ui.screens.moderation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.util.PagedState
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.TimeoutDuration
import kurozorakit.data.enums.TimeoutReason
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

data class StaffUserModerationState(
    val userId: String = "",
    val targetUser: User? = null,
    val isLoadingProfile: Boolean = false,
    val profileError: String? = null,
    val activeTimeout: Timeout? = null,
    val isLoadingTimeout: Boolean = false,
    val timeoutError: String? = null,
    val contributionsPaged: PagedState<Contribution> = PagedState(),
    val isActionInProgress: Boolean = false,
    val actionSuccess: String? = null,
    val actionError: String? = null,
)

class StaffUserModerationViewModel(
    private val kurozoraKit: KurozoraKit,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {

    private val _state = MutableStateFlow(StaffUserModerationState())
    val state: StateFlow<StaffUserModerationState> = _state.asStateFlow()

    fun load(
        userId: String,
        canModerate: Boolean,
        canEditCatalog: Boolean,
        forceRefresh: Boolean = false,
    ) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return
        if (!forceRefresh && _state.value.userId == cleanId && _state.value.targetUser != null) {
            return
        }
        _state.update {
            it.copy(
                userId = cleanId,
                isLoadingProfile = true,
                profileError = null,
                actionError = null,
            )
        }
        viewModelScope.launch {
            when (val res = kurozoraKit.auth().getUserProfile(cleanId)) {
                is Result.Success -> {
                    val user = res.data.data.firstOrNull()
                    _state.update {
                        it.copy(
                            targetUser = user,
                            activeTimeout = user?.activeTimeout ?: it.activeTimeout,
                            isLoadingProfile = false,
                            profileError = if (user == null) strings.get(R.string.error_not_found) else null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoadingProfile = false,
                            profileError = ErrorMessageProvider.getDetailedMessage(res.error),
                        )
                    }
                }
            }
            if (canModerate) {
                refreshTimeout(cleanId)
            }
            if (canEditCatalog) {
                loadContributions(cleanId, reset = true)
            }
        }
    }

    fun refreshTimeout(userId: String = _state.value.userId) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingTimeout = true, timeoutError = null) }
            when (val res = kurozoraKit.user().getUserTimeout(cleanId)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            activeTimeout = res.data.data.firstOrNull()?.takeIf { t -> t.isCurrentlyActive() },
                            isLoadingTimeout = false,
                        )
                    }
                }
                is Result.Error -> {
                    if (res.error is KurozoraError.NotFoundError) {
                        _state.update {
                            it.copy(activeTimeout = null, isLoadingTimeout = false, timeoutError = null)
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isLoadingTimeout = false,
                                timeoutError = ErrorMessageProvider.getDetailedMessage(res.error),
                            )
                        }
                    }
                }
            }
        }
    }

    fun onTimeoutIssued(timeout: Timeout) {
        _state.update {
            it.copy(
                activeTimeout = timeout,
                actionSuccess = strings.get(R.string.timeout_issue_success),
                actionError = null,
            )
        }
    }

    fun onTimeoutRevoked() {
        val name = _state.value.targetUser?.attributes?.username ?: _state.value.userId
        _state.update {
            it.copy(
                activeTimeout = null,
                actionSuccess = strings.get(R.string.timeout_revoke_success, name),
                actionError = null,
            )
        }
    }

    fun loadContributions(userId: String = _state.value.userId, reset: Boolean = false) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return
        val paged = _state.value.contributionsPaged
        if (!reset && !paged.canLoadMore) return
        val cursor = if (reset) null else paged.nextUrl

        viewModelScope.launch {
            _state.update {
                it.copy(
                    contributionsPaged = if (reset) {
                        it.contributionsPaged.startInitialLoad(clearExisting = false)
                    } else {
                        it.contributionsPaged.startLoadMore()
                    }
                )
            }
            when (val res = kurozoraKit.contribution().getStaffUserContributions(cleanId, next = cursor, limit = 25)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            contributionsPaged = if (reset) {
                                it.contributionsPaged.replaceItems(
                                    newItems = res.data.data,
                                    newNext = res.data.next,
                                    keySelector = { c -> c.id },
                                )
                            } else {
                                it.contributionsPaged.appendItems(
                                    newItems = res.data.data,
                                    newNext = res.data.next,
                                    keySelector = { c -> c.id },
                                )
                            }
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            contributionsPaged = if (reset) {
                                it.contributionsPaged.withInitialError(
                                    message = ErrorMessageProvider.getDetailedMessage(res.error),
                                    offline = res.error is KurozoraError.OfflineError,
                                )
                            } else {
                                it.contributionsPaged.withLoadMoreError(
                                    message = ErrorMessageProvider.getDetailedMessage(res.error),
                                    offline = res.error is KurozoraError.OfflineError,
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    fun resetContributorTier(onDone: () -> Unit = {}) {
        val cleanId = _state.value.userId
        if (cleanId.isBlank() || _state.value.isActionInProgress) return
        viewModelScope.launch {
            _state.update { it.copy(isActionInProgress = true, actionError = null, actionSuccess = null) }
            when (val res = kurozoraKit.contribution().resetUserContributorTier(cleanId)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionSuccess = strings.get(R.string.mod_reset_tier_success),
                        )
                    }
                    onDone()
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun rollbackContributions(
        window: ModerationRollbackWindow,
        note: String,
        credential: IdentityCredential,
        onComplete: (skippedCount: Int) -> Unit = {},
    ) {
        val cleanId = _state.value.userId
        if (cleanId.isBlank() || _state.value.isActionInProgress) return
        viewModelScope.launch {
            _state.update { it.copy(isActionInProgress = true, actionError = null, actionSuccess = null) }
            when (
                val res = kurozoraKit.contribution().rollbackUserContributions(
                    userId = cleanId,
                    sinceEpochSeconds = window.toSinceEpochSeconds(),
                    note = note.trim(),
                    identityCredential = credential,
                )
            ) {
                is Result.Success -> {
                    val skipped = res.data.data.skippedChanges.size
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionSuccess = if (skipped > 0) {
                                strings.get(R.string.mod_rollback_success_skipped, skipped)
                            } else {
                                strings.get(R.string.mod_rollback_success)
                            },
                        )
                    }
                    loadContributions(cleanId, reset = true)
                    onComplete(skipped)
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun freezeUser(
        window: ModerationRollbackWindow,
        duration: TimeoutDuration,
        reason: TimeoutReason,
        note: String,
        credential: IdentityCredential,
        onComplete: (skippedCount: Int) -> Unit = {},
    ) {
        val cleanId = _state.value.userId
        if (cleanId.isBlank() || _state.value.isActionInProgress) return
        viewModelScope.launch {
            _state.update { it.copy(isActionInProgress = true, actionError = null, actionSuccess = null) }
            when (
                val res = kurozoraKit.contribution().freezeUserContributions(
                    userId = cleanId,
                    sinceEpochSeconds = window.toSinceEpochSeconds(),
                    note = note.trim(),
                    duration = duration,
                    reason = reason,
                    identityCredential = credential,
                )
            ) {
                is Result.Success -> {
                    val skipped = res.data.data.skippedChanges.size
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionSuccess = if (skipped > 0) {
                                strings.get(R.string.mod_freeze_success_skipped, skipped)
                            } else {
                                strings.get(R.string.mod_freeze_success)
                            },
                        )
                    }
                    refreshTimeout(cleanId)
                    loadContributions(cleanId, reset = true)
                    onComplete(skipped)
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isActionInProgress = false,
                            actionError = ErrorMessageProvider.getDetailedMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun clearBanners() {
        _state.update { it.copy(actionSuccess = null, actionError = null) }
    }
}
