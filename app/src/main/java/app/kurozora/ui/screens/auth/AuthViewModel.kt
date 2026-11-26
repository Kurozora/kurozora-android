package app.kurozora.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.misc.SignInResult
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

/**
 * `AuthViewModel` wired directly to `kurozorakit-android` (`auth().signIn`, `submitTwoFactorChallenge`,
 * `signUp`, `resetPassword`) with real input validation in Live API mode.
 */
class AuthViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val isMockMode: Boolean
        get() = kurozoraKit.mockState != null

    fun setMode(mode: String) {
        _state.update {
            it.copy(
                mode = mode,
                errorMessage = null,
                statusMessage = null,
                twoFactorChallengeToken = null,
                otpCode = "",
            )
        }
    }

    fun updateUsername(value: String) = _state.update { it.copy(username = value, errorMessage = null) }
    fun updateEmail(value: String) = _state.update { it.copy(email = value, errorMessage = null) }
    fun updatePassword(value: String) = _state.update { it.copy(password = value, errorMessage = null) }
    fun updateConfirmPassword(value: String) = _state.update { it.copy(confirmPassword = value, errorMessage = null) }
    fun updateOtpCode(value: String) = _state.update { it.copy(otpCode = value, errorMessage = null) }
    fun toggleUseRecoveryCode() = _state.update { it.copy(useRecoveryCode = !it.useRecoveryCode, otpCode = "", errorMessage = null) }
    fun cancelTwoFactor() = _state.update { it.copy(twoFactorChallengeToken = null, otpCode = "", errorMessage = null) }

    fun signIn(onAuthenticated: (User, String) -> Unit) {
        val current = _state.value
        val email = current.email.trim().ifBlank { if (isMockMode) "mock@kurozora.app" else "" }
        val password = current.password.ifBlank { if (isMockMode) "password123" else "" }

        if (email.isBlank() || password.isBlank()) {
            _state.update { it.copy(errorMessage = "Please enter both your email address and password.") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            when (val result = kurozoraKit.auth().signIn(email, password)) {
                is Result.Success -> {
                    when (val signInResult = result.data) {
                        is SignInResult.SignedIn -> {
                            val user = signInResult.response.data.firstOrNull()
                            val token = signInResult.response.authenticationToken
                            _state.update { it.copy(isLoading = false, twoFactorChallengeToken = null) }
                            if (user != null) {
                                accountManager?.updateCurrentUser(user, token)
                                onAuthenticated(user, token)
                            }
                        }
                        is SignInResult.RequiresTwoFactor -> {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    twoFactorChallengeToken = signInResult.challengeToken,
                                    statusMessage = "Two-factor authentication required. Enter your 6-digit code.",
                                )
                            }
                        }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(result.error),
                        )
                    }
                }
            }
        }
    }

    fun submitTwoFactor(onAuthenticated: (User, String) -> Unit) {
        val current = _state.value
        val token = current.twoFactorChallengeToken ?: return
        val code = current.otpCode.trim()
        if (code.isBlank()) {
            _state.update { it.copy(errorMessage = "Please enter your verification code.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (current.useRecoveryCode) {
                kurozoraKit.auth().submitTwoFactorChallenge(challengeToken = token, recoveryCode = code)
            } else {
                kurozoraKit.auth().submitTwoFactorChallenge(challengeToken = token, otp = code)
            }
            when (result) {
                is Result.Success -> {
                    val user = result.data.data.firstOrNull()
                    val authToken = result.data.authenticationToken
                    _state.update { it.copy(isLoading = false, twoFactorChallengeToken = null, otpCode = "") }
                    if (user != null) {
                        accountManager?.updateCurrentUser(user, authToken)
                        onAuthenticated(user, authToken)
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(result.error),
                        )
                    }
                }
            }
        }
    }

    fun signUp(onAuthenticated: (User, String) -> Unit) {
        val current = _state.value
        val username = current.username.trim().ifBlank { if (isMockMode) "kurozora_fan" else "" }
        val email = current.email.trim().ifBlank { if (isMockMode) "newuser@kurozora.app" else "" }
        val password = current.password.ifBlank { if (isMockMode) "password123" else "" }

        if (username.isBlank() || email.isBlank() || password.isBlank()) {
            _state.update { it.copy(errorMessage = "Please complete username, email, and password.") }
            return
        }
        if (current.confirmPassword.isNotBlank() && current.password != current.confirmPassword) {
            _state.update { it.copy(errorMessage = "Passwords do not match.") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = kurozoraKit.auth().signUp(username, email, password)) {
                is Result.Success -> {
                    val user = result.data.data.firstOrNull()
                    val token = result.data.authenticationToken
                    _state.update { it.copy(isLoading = false) }
                    if (user != null) {
                        accountManager?.updateCurrentUser(user, token)
                        onAuthenticated(user, token)
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(result.error),
                        )
                    }
                }
            }
        }
    }

    fun resetPassword() {
        val email = _state.value.email.trim()
        if (email.isBlank()) {
            _state.update { it.copy(errorMessage = "Please enter your email address.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            when (val result = kurozoraKit.auth().resetPassword(email)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Password reset link sent to $email.",
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(result.error),
                        )
                    }
                }
            }
        }
    }
}
