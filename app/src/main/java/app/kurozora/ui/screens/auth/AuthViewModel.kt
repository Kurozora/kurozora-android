package app.kurozora.ui.screens.auth

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.auth.PasskeyClientResult
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.PasswordPolicyValidator
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.profile.edit.EditProfileValidator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.misc.SignInResult
import kurozorakit.data.models.user.User
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * `AuthViewModel` wired directly to `kurozorakit-android` (`auth().signIn`, `submitTwoFactorChallenge`,
 * `signUp`, `resetPassword`) with real input validation in Live API mode.
 */
class AuthViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val passkeyClient: PasskeyCredentialClient = AndroidPasskeyCredentialClient(),
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {
    val kit: KurozoraKit
        get() = kurozoraKit

    val isPasskeySupported: Boolean
        get() = passkeyClient.isSupported

    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private var twoFactorJob: Job? = null

    private val isMockMode: Boolean
        get() = kurozoraKit.mockState != null

    fun setMode(mode: String) {
        twoFactorJob?.cancel()
        twoFactorJob = null
        _state.update {
            it.copy(
                mode = mode,
                twoFactorChallenge = null,
                isLoading = false,
                errorMessage = null,
                errorType = null,
                statusMessage = null,
            )
        }
    }

    fun updateUsername(value: String) = _state.update { it.copy(username = value, errorMessage = null, errorType = null) }
    fun updateEmail(value: String) = _state.update { it.copy(email = value, errorMessage = null, errorType = null) }
    fun updatePassword(value: String) = _state.update { it.copy(password = value, errorMessage = null, errorType = null) }
    fun updateConfirmPassword(value: String) = _state.update { it.copy(confirmPassword = value, errorMessage = null, errorType = null) }
    fun updateProfileImage(bytes: ByteArray?, fileName: String?) =
        _state.update { it.copy(profileImageBytes = bytes, profileImageFileName = fileName, errorMessage = null) }

    fun updateTwoFactorInput(value: String) {
        _state.update { current ->
            val active = current.twoFactorChallenge ?: return@update current
            val sanitized = when (active.inputMode) {
                TwoFactorInputMode.TOTP -> TwoFactorFormatter.sanitizeTotpInput(value)
                TwoFactorInputMode.RECOVERY -> TwoFactorFormatter.sanitizeRecoveryInput(value)
            }
            current.copy(
                twoFactorChallenge = active.copy(
                    rawInput = sanitized,
                    errorMessage = null,
                    errorType = null,
                ),
            )
        }
    }

    fun updateOtpCode(value: String) = updateTwoFactorInput(value)

    fun toggleUseRecoveryCode() {
        _state.update { current ->
            val active = current.twoFactorChallenge ?: return@update current
            val nextMode = when (active.inputMode) {
                TwoFactorInputMode.TOTP -> TwoFactorInputMode.RECOVERY
                TwoFactorInputMode.RECOVERY -> TwoFactorInputMode.TOTP
            }
            current.copy(
                twoFactorChallenge = active.copy(
                    inputMode = nextMode,
                    rawInput = "",
                    errorMessage = null,
                    errorType = null,
                ),
            )
        }
    }

    fun cancelTwoFactor() {
        twoFactorJob?.cancel()
        twoFactorJob = null
        _state.update {
            it.copy(
                twoFactorChallenge = null,
                isLoading = false,
                errorMessage = null,
                errorType = null,
                statusMessage = null,
            )
        }
    }

    fun signIn(onAuthenticated: (User, String) -> Unit) {
        twoFactorJob?.cancel()
        twoFactorJob = null

        val current = _state.value
        val email = current.email.trim().ifBlank { if (isMockMode) "mock@kurozora.app" else "" }
        val password = current.password.ifBlank { if (isMockMode) "password123" else "" }

        if (email.isBlank() || password.isBlank()) {
            _state.update {
                it.copy(
                    errorMessage = strings.get(R.string.auth_error_email_password_required),
                    errorType = null,
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, errorType = null, statusMessage = null) }
            when (val result = kurozoraKit.auth().signIn(email, password)) {
                is Result.Success -> {
                    when (val signInResult = result.data) {
                        is SignInResult.SignedIn -> {
                            val user = signInResult.response.data.firstOrNull()
                            val token = signInResult.response.authenticationToken
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    twoFactorChallenge = null,
                                    errorMessage = null,
                                    errorType = null,
                                    statusMessage = null,
                                )
                            }
                            if (user != null) {
                                accountManager?.updateCurrentUser(user, token)
                                onAuthenticated(user, token)
                            }
                        }
                        is SignInResult.RequiresTwoFactor -> {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    twoFactorChallenge = TwoFactorChallengeState(
                                        challengeToken = signInResult.challengeToken,
                                        inputMode = TwoFactorInputMode.TOTP,
                                    ),
                                    errorMessage = null,
                                    errorType = null,
                                    statusMessage = null,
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
                            errorType = null,
                        )
                    }
                }
            }
        }
    }

    fun submitTwoFactor(onAuthenticated: (User, String) -> Unit) {
        val challenge = _state.value.twoFactorChallenge ?: return
        if (challenge.isLoading) return

        val mode = challenge.inputMode
        when (mode) {
            TwoFactorInputMode.TOTP -> {
                if (!TwoFactorFormatter.isValidTotp(challenge.rawInput)) {
                    _state.update { current ->
                        val active = current.twoFactorChallenge ?: return@update current
                        current.copy(
                            twoFactorChallenge = active.copy(
                                errorMessage = "Please enter a valid 6-digit authenticator code.",
                                errorType = TwoFactorErrorType.INVALID_TOTP_FORMAT,
                            ),
                        )
                    }
                    return
                }
            }
            TwoFactorInputMode.RECOVERY -> {
                if (!TwoFactorFormatter.isValidRecoveryCode(challenge.rawInput)) {
                    _state.update { current ->
                        val active = current.twoFactorChallenge ?: return@update current
                        current.copy(
                            twoFactorChallenge = active.copy(
                                errorMessage = "Please enter a valid 20-character recovery code.",
                                errorType = TwoFactorErrorType.INVALID_RECOVERY_FORMAT,
                            ),
                        )
                    }
                    return
                }
            }
        }

        val token = challenge.challengeToken
        val otp = if (mode == TwoFactorInputMode.TOTP) {
            TwoFactorFormatter.sanitizeTotpInput(challenge.rawInput)
        } else {
            null
        }
        val recoveryCode = if (mode == TwoFactorInputMode.RECOVERY) {
            TwoFactorFormatter.formatRecoveryCode(challenge.rawInput)
        } else {
            null
        }

        twoFactorJob = viewModelScope.launch {
            _state.update { current ->
                val active = current.twoFactorChallenge
                if (active == null || active.challengeToken != token) {
                    current
                } else {
                    current.copy(
                        twoFactorChallenge = active.copy(
                            isLoading = true,
                            errorMessage = null,
                            errorType = null,
                        ),
                    )
                }
            }

            val result = kurozoraKit.auth().submitTwoFactorChallenge(
                challengeToken = token,
                otp = otp,
                recoveryCode = recoveryCode,
            )

            if (!isActive || _state.value.twoFactorChallenge?.challengeToken != token) {
                return@launch
            }

            when (result) {
                is Result.Success -> {
                    val user = result.data.data.firstOrNull()
                    val authToken = result.data.authenticationToken
                    if (user != null) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                twoFactorChallenge = null,
                                errorMessage = null,
                                errorType = null,
                                statusMessage = null,
                            )
                        }
                        accountManager?.updateCurrentUser(user, authToken)
                        onAuthenticated(user, authToken)
                    } else {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                twoFactorChallenge = null,
                                errorMessage = strings.get(R.string.auth_error_unexpected_response),
                                errorType = TwoFactorErrorType.UNEXPECTED_RESPONSE,
                                statusMessage = null,
                            )
                        }
                    }
                }
                is Result.Error -> {
                    if (isTwoFactorChallengeExpired(result.error)) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                twoFactorChallenge = null,
                                errorMessage = EXPIRED_SESSION_MESSAGE,
                                errorType = TwoFactorErrorType.SESSION_EXPIRED,
                                statusMessage = null,
                            )
                        }
                    } else {
                        val (inlineMessage, inlineErrorType) = resolveTwoFactorInlineError(result.error, mode)
                        _state.update { current ->
                            val active = current.twoFactorChallenge
                            if (active == null || active.challengeToken != token) {
                                current
                            } else {
                                current.copy(
                                    twoFactorChallenge = active.copy(
                                        isLoading = false,
                                        failedAttempts = active.failedAttempts + 1,
                                        errorMessage = inlineMessage,
                                        errorType = inlineErrorType,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun signUp(onAuthenticated: (User, String) -> Unit) {
        val current = _state.value
        val useMockDefaults = isMockMode &&
            current.username.isBlank() &&
            current.email.isBlank() &&
            current.password.isBlank() &&
            current.confirmPassword.isBlank()
        val username = if (useMockDefaults) "kurozora_fan" else current.username.trim()
        val email = if (useMockDefaults) "newuser@kurozora.app" else current.email.trim()
        val password = if (useMockDefaults) "KuroPass1!" else current.password
        val confirmPassword = if (useMockDefaults) "KuroPass1!" else current.confirmPassword

        if (username.isBlank() || email.isBlank() || password.isBlank()) {
            _state.update {
                it.copy(
                    errorMessage = strings.get(R.string.auth_error_signup_fields_required),
                    errorType = null,
                )
            }
            return
        }
        val policy = PasswordPolicyValidator.evaluate(password)
        if (!policy.isValid) {
            _state.update {
                it.copy(
                    errorMessage = strings.get(R.string.auth_error_password_policy),
                    errorType = null,
                )
            }
            return
        }
        if (confirmPassword.isBlank() || password != confirmPassword) {
            _state.update { it.copy(errorMessage = strings.get(R.string.change_password_mismatch), errorType = null) }
            return
        }

        val avatarBytes = current.profileImageBytes
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, errorType = null, statusMessage = null) }
            when (val result = kurozoraKit.auth().registerAccount(username, email, password, avatarBytes)) {
                is Result.Success -> {
                    // `POST /v1/users` creates the account without returning a token — immediately follow with `signIn(email, password)`.
                    when (val signInRes = kurozoraKit.auth().signIn(email, password)) {
                        is Result.Success -> {
                            when (val signInResult = signInRes.data) {
                                is SignInResult.SignedIn -> {
                                    val user = signInResult.response.data.firstOrNull()
                                    val token = signInResult.response.authenticationToken
                                    _state.update {
                                        it.copy(
                                            isLoading = false,
                                            profileImageBytes = null,
                                            profileImageFileName = null,
                                        )
                                    }
                                    if (user != null) {
                                        accountManager?.updateCurrentUser(user, token)
                                        onAuthenticated(user, token)
                                    }
                                }
                                is SignInResult.RequiresTwoFactor -> {
                                    _state.update {
                                        it.copy(
                                            isLoading = false,
                                            twoFactorChallenge = TwoFactorChallengeState(
                                                challengeToken = signInResult.challengeToken,
                                                inputMode = TwoFactorInputMode.TOTP,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        is Result.Error -> {
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    statusMessage = strings.get(R.string.auth_status_account_created),
                                    errorMessage = null,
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
                            errorType = null,
                        )
                    }
                }
            }
        }
    }

    fun signInWithPasskey(
        context: Context,
        onAuthenticated: (User, String) -> Unit,
    ) {
        if (!passkeyClient.isSupported) {
            _state.update { it.copy(errorMessage = strings.get(R.string.passkey_unsupported_error), errorType = null) }
            return
        }
        if (_state.value.isLoading) return
        twoFactorJob?.cancel()
        twoFactorJob = null

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, errorType = null, statusMessage = null) }
            val optionsRes = kurozoraKit.auth().getPasskeySignInOptions()
            if (optionsRes is Result.Error) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(optionsRes.error))
                }
                return@launch
            }
            val requestJson = (optionsRes as Result.Success).data.data.firstOrNull()?.rawRequestJson
            if (requestJson.isNullOrBlank()) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = strings.get(R.string.auth_error_passkey_signin_options))
                }
                return@launch
            }

            when (val clientResult = passkeyClient.getPasskey(context, requestJson)) {
                is PasskeyClientResult.Success -> {
                    when (val result = kurozoraKit.auth().signInWithPasskey(clientResult.responseJson)) {
                        is Result.Success -> {
                            when (val signInResult = result.data) {
                                is SignInResult.SignedIn -> {
                                    val user = signInResult.response.data.firstOrNull()
                                    val token = signInResult.response.authenticationToken
                                    _state.update {
                                        it.copy(isLoading = false, twoFactorChallenge = null, errorMessage = null)
                                    }
                                    if (user != null) {
                                        accountManager?.updateCurrentUser(user, token)
                                        onAuthenticated(user, token)
                                    }
                                }
                                is SignInResult.RequiresTwoFactor -> {
                                    _state.update {
                                        it.copy(
                                            isLoading = false,
                                            twoFactorChallenge = TwoFactorChallengeState(
                                                challengeToken = signInResult.challengeToken,
                                                inputMode = TwoFactorInputMode.TOTP,
                                            ),
                                            errorMessage = null,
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
                PasskeyClientResult.Cancelled -> {
                    _state.update { it.copy(isLoading = false) }
                }
                PasskeyClientResult.NoCredentialsAvailable -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = strings.get(R.string.passkey_none_found_error))
                    }
                }
                PasskeyClientResult.Unsupported -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = strings.get(R.string.passkey_unsupported_error))
                    }
                }
                is PasskeyClientResult.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = clientResult.message.ifBlank { strings.get(R.string.auth_error_passkey_signin_failed) },
                        )
                    }
                }
            }
        }
    }

    fun signUpWithPasskey(
        context: Context,
        passkeyName: String? = null,
        onAuthenticated: (User, String) -> Unit,
    ) {
        if (!passkeyClient.isSupported) {
            _state.update { it.copy(errorMessage = strings.get(R.string.passkey_unsupported_error), errorType = null) }
            return
        }
        val current = _state.value
        if (current.isLoading) return
        val username = current.username.removePrefix("@").trim()
        val email = current.email.trim()
        if (!EditProfileValidator.isValidUsername(username)) {
            _state.update {
                it.copy(errorMessage = strings.get(R.string.auth_error_username_invalid))
            }
            return
        }
        if (email.isBlank() || !email.contains("@")) {
            _state.update { it.copy(errorMessage = strings.get(R.string.personal_info_email_invalid)) }
            return
        }

        val resolvedName = passkeyName?.trim()?.takeIf { it.isNotBlank() } ?: run {
            val m = runCatching { Build.MANUFACTURER }.getOrNull().orEmpty().trim()
            val d = runCatching { Build.MODEL }.getOrNull().orEmpty().trim()
            when {
                d.isBlank() -> "Android Device"
                m.isBlank() || d.startsWith(m, ignoreCase = true) -> d
                else -> "$m $d"
            }.replaceFirstChar { it.uppercase() }.take(60)
        }
        val avatarBytes = current.profileImageBytes

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, errorType = null, statusMessage = null) }
            val optionsRes = kurozoraKit.auth().getPasskeySignUpOptions(username, email)
            if (optionsRes is Result.Error) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = ErrorMessageProvider.getMessage(optionsRes.error))
                }
                return@launch
            }
            val requestJson = (optionsRes as Result.Success).data.data.firstOrNull()?.rawRequestJson
            if (requestJson.isNullOrBlank()) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = strings.get(R.string.auth_error_passkey_signup_options))
                }
                return@launch
            }

            when (val clientResult = passkeyClient.createPasskey(context, requestJson)) {
                is PasskeyClientResult.Success -> {
                    when (
                        val result = kurozoraKit.auth().signUpWithPasskey(
                            credentialJson = clientResult.responseJson,
                            name = resolvedName,
                            profileImage = avatarBytes,
                        )
                    ) {
                        is Result.Success -> {
                            val user = result.data.data.firstOrNull()
                            val token = result.data.authenticationToken
                            _state.update {
                                it.copy(
                                    isLoading = false,
                                    profileImageBytes = null,
                                    profileImageFileName = null,
                                    errorMessage = null,
                                )
                            }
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
                PasskeyClientResult.Cancelled -> {
                    _state.update { it.copy(isLoading = false) }
                }
                PasskeyClientResult.Unsupported -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = strings.get(R.string.passkey_unsupported_error))
                    }
                }
                PasskeyClientResult.NoCredentialsAvailable -> {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = strings.get(R.string.passkey_no_provider_error))
                    }
                }
                is PasskeyClientResult.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = clientResult.message.ifBlank { strings.get(R.string.passkey_create_failed_error) },
                        )
                    }
                }
            }
        }
    }

    fun resetPassword() {
        val email = _state.value.email.trim()
        if (email.isBlank()) {
            _state.update { it.copy(errorMessage = strings.get(R.string.auth_error_email_required), errorType = null) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null, errorType = null, statusMessage = null) }
            when (val result = kurozoraKit.auth().resetPassword(email)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = strings.get(R.string.change_password_reset_sent, email),
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(result.error),
                            errorType = null,
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val ERROR_CODE_EXPIRED_CHALLENGE = "40001"
        const val ERROR_CODE_INVALID_TWO_FACTOR = "40022"
        const val EXPIRED_SESSION_MESSAGE = "Your verification session has expired. Please sign in again."

        fun isTwoFactorChallengeExpired(error: KurozoraError): Boolean =
            (error as? KurozoraError.ApiError)?.code == ERROR_CODE_EXPIRED_CHALLENGE ||
                error is KurozoraError.AuthenticationError

        fun resolveTwoFactorInlineError(
            error: KurozoraError,
            mode: TwoFactorInputMode,
        ): Pair<String, TwoFactorErrorType?> {
            val apiError = error as? KurozoraError.ApiError
            if (apiError?.code == ERROR_CODE_INVALID_TWO_FACTOR) {
                val serverMsg = apiError.message.trim()
                if (serverMsg.isNotBlank() && !serverMsg.equals("API error", ignoreCase = true)) {
                    return serverMsg to null
                }
                return if (mode == TwoFactorInputMode.RECOVERY) {
                    "Invalid recovery code. Please check your code and try again." to TwoFactorErrorType.INVALID_RECOVERY_CODE
                } else {
                    "Invalid verification code. Please check your authenticator app and try again." to TwoFactorErrorType.INVALID_TOTP_CODE
                }
            }
            return ErrorMessageProvider.getMessage(error) to null
        }
    }
}
