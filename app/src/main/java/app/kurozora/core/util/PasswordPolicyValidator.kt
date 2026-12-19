package app.kurozora.core.util

/**
 * Pure-JVM password strength & policy validator matching `kurozora-web`'s `ValidatePassword` rule:
 * - 5 to 255 characters
 * - At least one uppercase letter (`password != password.lowercase()`)
 * - At least one numeric digit (`0-9`)
 * - At least one special character (`[\W_]` — non-alphanumeric or underscore)
 */
data class PasswordValidationResult(
    val hasValidLength: Boolean,
    val hasUppercase: Boolean,
    val hasDigit: Boolean,
    val hasSpecialChar: Boolean,
) {
    val isValid: Boolean
        get() = hasValidLength && hasUppercase && hasDigit && hasSpecialChar
}

object PasswordPolicyValidator {
    const val MIN_LENGTH = 5
    const val MAX_LENGTH = 255

    private val DIGIT_REGEX = Regex("[0-9]")
    private val SPECIAL_CHAR_REGEX = Regex("[^A-Za-z0-9]")

    fun evaluate(password: String): PasswordValidationResult {
        val lengthOk = password.length in MIN_LENGTH..MAX_LENGTH
        val hasUpper = password != password.lowercase()
        val hasDigit = DIGIT_REGEX.containsMatchIn(password)
        val hasSpecial = SPECIAL_CHAR_REGEX.containsMatchIn(password)
        return PasswordValidationResult(
            hasValidLength = lengthOk,
            hasUppercase = hasUpper,
            hasDigit = hasDigit,
            hasSpecialChar = hasSpecial,
        )
    }

    fun isValid(password: String): Boolean = evaluate(password).isValid
}
