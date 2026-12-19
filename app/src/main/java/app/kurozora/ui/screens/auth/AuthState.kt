package app.kurozora.ui.screens.auth

enum class TwoFactorInputMode {
    TOTP,
    RECOVERY,
}

enum class TwoFactorErrorType {
    INVALID_TOTP_FORMAT,
    INVALID_RECOVERY_FORMAT,
    INVALID_TOTP_CODE,
    INVALID_RECOVERY_CODE,
    SESSION_EXPIRED,
    UNEXPECTED_RESPONSE,
}

/**
 * Formatting, sanitization, and client-side validation matching `kurozora-web`'s
 * `TwoFactorChallengeRequest` (`digits:6` and `^[A-Za-z0-9]{10}-[A-Za-z0-9]{10}$`).
 */
object TwoFactorFormatter {
    const val TOTP_LENGTH = 6
    const val RECOVERY_RAW_LENGTH = 20
    const val RECOVERY_GROUP_SIZE = 10

    private val TOTP_REGEX = Regex("^\\d{6}$")
    private val RECOVERY_RAW_REGEX = Regex("^[A-Za-z0-9]{20}$")
    private val RECOVERY_HYPHENATED_REGEX = Regex("^[A-Za-z0-9]{10}-[A-Za-z0-9]{10}$")

    fun sanitizeTotpInput(input: String): String =
        input.filter { it in '0'..'9' }.take(TOTP_LENGTH)

    fun formatTotp(rawDigits: String): String {
        val clean = sanitizeTotpInput(rawDigits)
        return if (clean.length <= 3) {
            clean
        } else {
            "${clean.substring(0, 3)} ${clean.substring(3)}"
        }
    }

    fun isValidTotp(input: String): Boolean =
        TOTP_REGEX.matches(input.trim().replace(" ", ""))

    fun sanitizeRecoveryInput(input: String): String =
        input.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }
            .take(RECOVERY_RAW_LENGTH)

    fun formatRecoveryCode(rawInput: String): String {
        val clean = sanitizeRecoveryInput(rawInput)
        return if (clean.length <= RECOVERY_GROUP_SIZE) {
            clean
        } else {
            "${clean.substring(0, RECOVERY_GROUP_SIZE)}-${clean.substring(RECOVERY_GROUP_SIZE)}"
        }
    }

    fun isValidRecoveryCode(input: String): Boolean {
        val trimmed = input.trim()
        return RECOVERY_RAW_REGEX.matches(trimmed) || RECOVERY_HYPHENATED_REGEX.matches(trimmed)
    }
}

data class TwoFactorChallengeState(
    val challengeToken: String,
    val inputMode: TwoFactorInputMode = TwoFactorInputMode.TOTP,
    val rawInput: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val errorType: TwoFactorErrorType? = null,
    val failedAttempts: Int = 0,
) {
    val formattedInput: String
        get() = when (inputMode) {
            TwoFactorInputMode.TOTP -> TwoFactorFormatter.formatTotp(rawInput)
            TwoFactorInputMode.RECOVERY -> TwoFactorFormatter.formatRecoveryCode(rawInput)
        }

    val isSubmittable: Boolean
        get() = when (inputMode) {
            TwoFactorInputMode.TOTP -> TwoFactorFormatter.isValidTotp(rawInput)
            TwoFactorInputMode.RECOVERY -> TwoFactorFormatter.isValidRecoveryCode(rawInput)
        }
}

data class AuthState(
    val mode: String = "sign-in", // "sign-in", "sign-up", "forgot-password"
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val profileImageBytes: ByteArray? = null,
    val profileImageFileName: String? = null,
    val twoFactorChallenge: TwoFactorChallengeState? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val errorType: TwoFactorErrorType? = null,
    val statusMessage: String? = null,
) {
    val twoFactorChallengeToken: String?
        get() = twoFactorChallenge?.challengeToken

    val otpCode: String
        get() = twoFactorChallenge?.rawInput.orEmpty()

    val useRecoveryCode: Boolean
        get() = twoFactorChallenge?.inputMode == TwoFactorInputMode.RECOVERY
}
