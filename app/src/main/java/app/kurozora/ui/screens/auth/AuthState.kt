package app.kurozora.ui.screens.auth

data class AuthState(
    val mode: String = "sign-in", // "sign-in", "sign-up", "forgot-password"
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val twoFactorChallengeToken: String? = null,
    val otpCode: String = "",
    val useRecoveryCode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
)
