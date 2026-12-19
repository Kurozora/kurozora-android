package app.kurozora.ui.screens.profile.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.ProfileSnapshot
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.profile.edit.EditProfileValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.update.UserUpdate
import kurozorakit.shared.Result

private val SIMPLE_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

data class PersonalInformationState(
    val originalUser: User? = null,
    val originalUsername: String = "",
    val originalEmail: String = "",
    val usernameInput: String = "",
    val emailInput: String = "",
    val pendingEmail: String? = null,
    val emailIsVerified: Boolean = true,
    val canChangeUsername: Boolean = false,
    val isSubscribed: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isRefreshing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingEmailJustRequested: Boolean = false,
) {
    val canEditUsername: Boolean
        get() = canChangeUsername || isSubscribed

    val trimmedUsername: String
        get() = usernameInput.trim()

    val trimmedEmail: String
        get() = emailInput.trim()

    val isUsernameChanged: Boolean
        get() = canEditUsername && trimmedUsername != originalUsername

    val isEmailChanged: Boolean
        get() = trimmedEmail.isNotEmpty() && !trimmedEmail.equals(originalEmail, ignoreCase = true)

    val isUsernameValid: Boolean
        get() = !isUsernameChanged || EditProfileValidator.isValidUsername(trimmedUsername)

    val isEmailValid: Boolean
        get() = !isEmailChanged || SIMPLE_EMAIL_REGEX.matches(trimmedEmail)

    val hasChanges: Boolean
        get() = isUsernameChanged || isEmailChanged

    val canSave: Boolean
        get() = !isSaving && hasChanges && isUsernameValid && isEmailValid
}

/**
 * ViewModel for the Personal Information settings screen (`/settings/account/personal-info`),
 * handling `@username` (`slug`) changes and dual-confirmed email changes (`pendingEmail`).
 */
class PersonalInformationViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(PersonalInformationState())
    val state: StateFlow<PersonalInformationState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun load(fallbackUser: User? = null, onSyncedUser: (User) -> Unit = {}) {
        val seedUser = fallbackUser ?: accountManager?.currentUser?.value
        if (seedUser != null) {
            _state.update { current ->
                if (current.originalUser == null || !current.hasChanges) {
                    applyUserToState(current, seedUser, preserveEdits = false)
                } else {
                    applyUserToState(current, seedUser, preserveEdits = true)
                }
            }
        }
        refresh(onSyncedUser = onSyncedUser, initialLoad = seedUser == null)
    }

    fun refresh(onSyncedUser: (User) -> Unit = {}, initialLoad: Boolean = false) {
        if (!hasSession()) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = initialLoad,
                    isRefreshing = !initialLoad,
                )
            }
            when (val res = kurozoraKit.user().getMyProfile()) {
                is Result.Success -> {
                    val freshUser = res.data.data.firstOrNull()
                    if (freshUser != null) {
                        syncPersistence(freshUser)
                        onSyncedUser(freshUser)
                        _state.update { current ->
                            applyUserToState(
                                current = current,
                                user = freshUser,
                                preserveEdits = current.hasChanges,
                            ).copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _state.update { it.copy(isLoading = false, isRefreshing = false) }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (initialLoad) ErrorMessageProvider.getMessage(res.error) else it.errorMessage,
                        )
                    }
                }
            }
        }
    }

    fun updateUsernameInput(value: String) {
        val sanitized = value.removePrefix("@").take(EditProfileValidator.MAX_USERNAME_LENGTH + 8)
        _state.update {
            it.copy(
                usernameInput = sanitized,
                errorMessage = null,
                statusMessage = null,
                pendingEmailJustRequested = false,
            )
        }
    }

    fun updateEmailInput(value: String) {
        _state.update {
            it.copy(
                emailInput = value.take(254),
                errorMessage = null,
                statusMessage = null,
                pendingEmailJustRequested = false,
            )
        }
    }

    fun clearBanners() {
        _state.update {
            it.copy(
                statusMessage = null,
                errorMessage = null,
                pendingEmailJustRequested = false,
            )
        }
    }

    fun saveChanges(
        onSyncedUser: (User) -> Unit = {},
        onSaved: (pendingEmailRequested: Boolean) -> Unit = {},
    ) {
        val current = _state.value
        if (!current.canSave || !hasSession()) return

        val usernameDiff = if (current.isUsernameChanged) current.trimmedUsername else null
        val emailDiff = if (current.isEmailChanged) current.trimmedEmail else null
        if (usernameDiff == null && emailDiff == null) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    statusMessage = null,
                    pendingEmailJustRequested = false,
                )
            }
            when (
                val res = kurozoraKit.user().updateMyProfile(
                    UserUpdate(
                        username = usernameDiff,
                        email = emailDiff,
                    )
                )
            ) {
                is Result.Success -> {
                    val data = res.data.data
                    val baseUser = _state.value.originalUser ?: accountManager?.currentUser?.value
                    val updatedPendingEmail = data.pendingEmail?.takeIf { it.isNotBlank() }
                        ?: if (emailDiff != null) emailDiff else baseUser?.attributes?.pendingEmail
                    val nextSlug = data.username?.takeIf { it.isNotBlank() }
                        ?: usernameDiff
                        ?: _state.value.originalUsername
                    val updatedUser = baseUser?.copy(
                        attributes = baseUser.attributes.copy(
                            slug = nextSlug,
                            pendingEmail = updatedPendingEmail,
                            canChangeUsername = if (usernameDiff != null && !baseUser.attributes.isSubscribed) {
                                false
                            } else {
                                baseUser.attributes.canChangeUsername
                            },
                        ),
                    )
                    if (updatedUser != null) {
                        syncPersistence(updatedUser)
                        onSyncedUser(updatedUser)
                    }
                    val requestedEmailChange = emailDiff != null
                    _state.update { stateNow ->
                        val nextOriginalUsername = nextSlug
                        stateNow.copy(
                            originalUser = updatedUser ?: stateNow.originalUser,
                            originalUsername = nextOriginalUsername,
                            usernameInput = nextOriginalUsername,
                            // Email does not take effect until both old and new addresses confirm.
                            emailInput = stateNow.originalEmail,
                            pendingEmail = updatedPendingEmail,
                            canChangeUsername = updatedUser?.attributes?.canChangeUsername == true,
                            isSaving = false,
                            errorMessage = null,
                            pendingEmailJustRequested = requestedEmailChange,
                            statusMessage = res.data.message?.takeIf { it.isNotBlank() },
                        )
                    }
                    onSaved(requestedEmailChange)
                    // Background authoritative refresh
                    refresh(onSyncedUser = onSyncedUser, initialLoad = false)
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    private fun applyUserToState(
        current: PersonalInformationState,
        user: User,
        preserveEdits: Boolean,
    ): PersonalInformationState {
        val attrs = user.attributes
        val slug = attrs.slug.ifBlank { attrs.username }
        val email = attrs.email.orEmpty()
        return current.copy(
            originalUser = user,
            originalUsername = slug,
            originalEmail = email,
            usernameInput = if (preserveEdits && current.isUsernameChanged) current.usernameInput else slug,
            emailInput = if (preserveEdits && current.isEmailChanged) current.emailInput else email,
            pendingEmail = attrs.pendingEmail?.takeIf { it.isNotBlank() },
            emailIsVerified = attrs.emailIsVerified != false,
            canChangeUsername = attrs.canChangeUsername == true,
            isSubscribed = attrs.isSubscribed,
        )
    }

    private fun syncPersistence(user: User) {
        val token = accountManager?.activeAccount?.value?.token
        if (accountManager != null && (accountManager.activeAccount.value?.id == user.id || !token.isNullOrBlank())) {
            accountManager.updateCurrentUser(user, token)
        }
        val cache = localSnapshotCache ?: return
        val scope = LocalSnapshotCache.scopeForAccount(
            accountManager?.activeAccount?.value?.id ?: user.id.takeIf { it.isNotBlank() }
        )
        viewModelScope.launch {
            val existing = cache.readSelfProfile(scope)?.data ?: ProfileSnapshot()
            cache.writeSelfProfile(scope, existing.copy(user = user))
        }
    }
}
