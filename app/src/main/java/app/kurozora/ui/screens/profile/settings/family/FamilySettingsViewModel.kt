package app.kurozora.ui.screens.profile.settings.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.family.ChildAccountUpdate
import kurozorakit.shared.Result

private val FAMILY_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

data class FamilySettingsState(
    val children: List<User> = emptyList(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val isInviting: Boolean = false,
    val inviteEmail: String = "",
    val inviteSentSuccess: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val identityErrorMessage: String? = null,
) {
    val canAddMoreChildren: Boolean
        get() = children.size < MAX_CHILDREN

    val isInviteEmailValid: Boolean
        get() = FAMILY_EMAIL_REGEX.matches(inviteEmail.trim())

    val canSendInvite: Boolean
        get() = !isInviting && canAddMoreChildren && isInviteEmailValid

    companion object {
        const val MAX_CHILDREN = 6
    }
}

/**
 * Pure helper computing allowed TV rating codes for a child account.
 * Adult ratings (`5` = R18+, `-1` = All) are hidden unless the parent already permits them
 * or the child already holds one (matching `MeFamilyController` / `kurozora-app`).
 */
object FamilyTvRatingRules {
    val STANDARD_CHILD_RATINGS = listOf(1, 2, 3, 4) // NR, G, PG-12, R15+
    val ADULT_RATINGS = setOf(-1, 5) // All, R18+

    fun allowedRatingsForChild(parentPreferredRating: Int?, childCurrentRating: Int?): List<Int> {
        val allowAdult = (parentPreferredRating in ADULT_RATINGS) || (childCurrentRating in ADULT_RATINGS)
        return if (allowAdult) {
            listOf(-1, 1, 2, 3, 4, 5)
        } else {
            STANDARD_CHILD_RATINGS
        }
    }

    fun labelForRating(value: Int): String = when (value) {
        -1 -> "All"
        1 -> "NR (Not Rated)"
        2 -> "G (General)"
        3 -> "PG-12 (Parental Guidance)"
        4 -> "R15+ (Restricted 15+)"
        5 -> "R18+ (Adults Only)"
        else -> "PG-12 (Parental Guidance)"
    }
}

/**
 * ViewModel powering Family / Parent-Child account management (`/settings/account/family`,
 * `/settings/account/family/create`, and `/settings/account/family/{childId}`).
 */
class FamilySettingsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    private val _state = MutableStateFlow(FamilySettingsState())
    val state: StateFlow<FamilySettingsState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun loadFamily(forceRefresh: Boolean = false) {
        if (!hasSession()) return
        if (_state.value.isLoading && !forceRefresh) return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = kurozoraKit.user().getFamily()) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            children = res.data.data,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun updateInviteEmail(value: String) {
        _state.update {
            it.copy(
                inviteEmail = value.take(254),
                inviteSentSuccess = false,
                errorMessage = null,
            )
        }
    }

    fun clearBanners() {
        _state.update {
            it.copy(
                statusMessage = null,
                errorMessage = null,
                inviteSentSuccess = false,
            )
        }
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityErrorMessage = null) }
    }

    fun inviteChildByEmail() {
        val current = _state.value
        if (!current.canSendInvite || !hasSession()) return
        val email = current.inviteEmail.trim()

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isInviting = true,
                    errorMessage = null,
                    inviteSentSuccess = false,
                    statusMessage = null,
                )
            }
            when (val res = kurozoraKit.user().inviteToFamily(email)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            inviteEmail = "",
                            isInviting = false,
                            inviteSentSuccess = true,
                            errorMessage = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isInviting = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun createChildAccount(
        username: String,
        email: String,
        password: String,
        profileImage: ByteArray? = null,
        onCreated: (User) -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            when (
                val res = kurozoraKit.user().createChildAccount(
                    username = username.trim(),
                    email = email.trim(),
                    password = password,
                    profileImage = profileImage,
                )
            ) {
                is Result.Success -> {
                    val created = res.data.data.firstOrNull()
                    if (created != null) {
                        _state.update { current ->
                            current.copy(
                                children = (listOf(created) + current.children).distinctBy { it.id },
                                isMutating = false,
                                errorMessage = null,
                            )
                        }
                        onCreated(created)
                    } else {
                        _state.update { it.copy(isMutating = false) }
                        loadFamily(forceRefresh = true)
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun updateChildAccount(
        childId: String,
        update: ChildAccountUpdate,
        onUpdated: (User) -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            when (val res = kurozoraKit.user().updateChildAccount(childId, update)) {
                is Result.Success -> {
                    val updated = res.data.data.firstOrNull()
                    if (updated != null) {
                        _state.update { current ->
                            current.copy(
                                children = current.children.map { if (it.id == updated.id) updated else it },
                                isMutating = false,
                                errorMessage = null,
                            )
                        }
                        onUpdated(updated)
                    } else {
                        _state.update { it.copy(isMutating = false) }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun disconnectChildAccount(
        childId: String,
        identity: IdentityCredential,
        onDisconnected: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, identityErrorMessage = null, errorMessage = null) }
            when (val res = kurozoraKit.user().disconnectChildAccount(childId, identity)) {
                is Result.Success -> {
                    _state.update { current ->
                        current.copy(
                            children = current.children.filterNot { it.id == childId },
                            isMutating = false,
                            identityErrorMessage = null,
                        )
                    }
                    onDisconnected()
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            identityErrorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }
}
