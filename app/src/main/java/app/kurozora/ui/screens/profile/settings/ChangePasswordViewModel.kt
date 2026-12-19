package app.kurozora.ui.screens.profile.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PasswordPolicyValidator
import app.kurozora.core.util.PasswordValidationResult
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result

data class ChangePasswordState(
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isSubmitting: Boolean = false,
    val isSendingResetEmail: Boolean = false,
    val errorMessage: String? = null,
    val identityErrorMessage: String? = null,
    val statusMessage: String? = null,
    val passwordUpdatedSuccess: Boolean = false,
    val resetEmailSentSuccess: Boolean = false,
) {
    val policy: PasswordValidationResult
        get() = PasswordPolicyValidator.evaluate(newPassword)

    val passwordsMatch: Boolean
        get() = confirmPassword.isNotEmpty() && newPassword == confirmPassword

    val showMismatchError: Boolean
        get() = confirmPassword.isNotEmpty() && newPassword != confirmPassword

    val canSubmit: Boolean
        get() = !isSubmitting && policy.isValid && passwordsMatch
}

/**
 * ViewModel for the native Change Password screen (`/settings/account/password`),
 * backed by `POST /v1/me/password` with unified [IdentityCredential] confirmation
 * and an email reset link fallback.
 */
class ChangePasswordViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    private val _state = MutableStateFlow(ChangePasswordState())
    val state: StateFlow<ChangePasswordState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun updateNewPassword(value: String) {
        _state.update {
            it.copy(
                newPassword = value.take(PasswordPolicyValidator.MAX_LENGTH + 1),
                errorMessage = null,
                statusMessage = null,
                passwordUpdatedSuccess = false,
            )
        }
    }

    fun updateConfirmPassword(value: String) {
        _state.update {
            it.copy(
                confirmPassword = value.take(PasswordPolicyValidator.MAX_LENGTH + 1),
                errorMessage = null,
                statusMessage = null,
                passwordUpdatedSuccess = false,
            )
        }
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityErrorMessage = null) }
    }

    fun submitWithIdentity(
        identity: IdentityCredential,
        onSuccess: () -> Unit = {},
    ) {
        val current = _state.value
        if (!current.canSubmit || !hasSession()) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isSubmitting = true,
                    errorMessage = null,
                    identityErrorMessage = null,
                    statusMessage = null,
                    passwordUpdatedSuccess = false,
                )
            }
            when (
                val res = kurozoraKit.user().updatePassword(
                    identity = identity,
                    newPassword = current.newPassword,
                    confirmation = current.confirmPassword,
                )
            ) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            newPassword = "",
                            confirmPassword = "",
                            isSubmitting = false,
                            errorMessage = null,
                            identityErrorMessage = null,
                            passwordUpdatedSuccess = true,
                        )
                    }
                    onSuccess()
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getMessage(res.error)
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            identityErrorMessage = msg,
                        )
                    }
                }
            }
        }
    }

    fun sendPasswordResetEmail(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || _state.value.isSendingResetEmail) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isSendingResetEmail = true,
                    errorMessage = null,
                    resetEmailSentSuccess = false,
                )
            }
            when (val res = kurozoraKit.auth().resetPassword(cleanEmail)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isSendingResetEmail = false,
                            resetEmailSentSuccess = true,
                            statusMessage = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSendingResetEmail = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }
}
