package app.kurozora.core.util

/**
 * Validates `@username` slugs shared by account creation and account settings.
 */
object UsernameValidator {
    const val MIN_USERNAME_LENGTH = 3
    const val MAX_USERNAME_LENGTH = 30

    private val USERNAME_REGEX = Regex("^[A-Za-z0-9_-]{3,30}$")

    fun isValidUsername(value: String): Boolean = USERNAME_REGEX.matches(value)
}