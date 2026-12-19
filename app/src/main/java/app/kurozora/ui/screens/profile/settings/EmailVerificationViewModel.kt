package app.kurozora.ui.screens.profile.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

data class EmailVerificationState(
    val email: String = "",
    val isVerified: Boolean = false,
    val isSending: Boolean = false,
    val isRefreshing: Boolean = false,
    val resendSent: Boolean = false,
    val cooldownSeconds: Int = 0,
    val errorMessage: String? = null,
)

/**
 * ViewModel for Email Verification (`/settings/account/email-verification`):
 * triggers `POST /v1/me/email/verification-notification` with a 30-second client cooldown
 * and refreshes verification status via `GET /v1/me`.
 */
class EmailVerificationViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EmailVerificationState())
    val state: StateFlow<EmailVerificationState> = _state.asStateFlow()

    private var cooldownJob: Job? = null

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun syncFromUser(user: User?, fallbackEmail: String = "") {
        val email = user?.attributes?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail
        val verified = user?.attributes?.emailIsVerified == true
        _state.update {
            it.copy(
                email = email,
                isVerified = verified,
            )
        }
    }

    fun resendVerificationEmail(cooldownDurationSeconds: Int = DEFAULT_COOLDOWN_SECONDS) {
        val current = _state.value
        if (current.isSending || current.cooldownSeconds > 0 || !hasSession()) return

        viewModelScope.launch {
            _state.update { it.copy(isSending = true, errorMessage = null, resendSent = false) }
            when (val res = kurozoraKit.user().sendEmailVerification()) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isSending = false,
                            resendSent = true,
                            errorMessage = null,
                            cooldownSeconds = cooldownDurationSeconds.coerceAtLeast(0),
                        )
                    }
                    if (cooldownDurationSeconds > 0) {
                        startCooldown(cooldownDurationSeconds)
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isSending = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun refreshStatus(onSyncedUser: (User) -> Unit = {}) {
        if (!hasSession()) return
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, errorMessage = null) }
            when (val res = kurozoraKit.user().getMyProfile()) {
                is Result.Success -> {
                    val user = res.data.data.firstOrNull()
                    if (user != null) {
                        val token = accountManager?.activeAccount?.value?.token
                        if (accountManager != null && (accountManager.activeAccount.value?.id == user.id || !token.isNullOrBlank())) {
                            accountManager.updateCurrentUser(user, token)
                        }
                        onSyncedUser(user)
                        _state.update {
                            it.copy(
                                email = user.attributes.email.orEmpty().ifBlank { it.email },
                                isVerified = user.attributes.emailIsVerified == true,
                                isRefreshing = false,
                            )
                        }
                    } else {
                        _state.update { it.copy(isRefreshing = false) }
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    private fun startCooldown(seconds: Int) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1_000L)
                remaining -= 1
                _state.update { it.copy(cooldownSeconds = remaining) }
            }
        }
    }

    companion object {
        const val DEFAULT_COOLDOWN_SECONDS = 30
    }
}
