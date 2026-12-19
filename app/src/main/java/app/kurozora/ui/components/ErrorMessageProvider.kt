package app.kurozora.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.kurozora.ui.R
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

enum class ErrorType {
    Offline,
    Network,
    Server,
    NotFound,
    Authentication,
    Unknown,
}

fun errorTypeFromError(error: KurozoraError): ErrorType = when (error) {
    is KurozoraError.OfflineError -> ErrorType.Offline
    is KurozoraError.NetworkError -> ErrorType.Network
    is KurozoraError.ApiError -> ErrorType.Server
    is KurozoraError.NotFoundError -> ErrorType.NotFound
    is KurozoraError.AuthenticationError -> ErrorType.Authentication
    is KurozoraError.RateLimitError -> ErrorType.Server
    is KurozoraError.StorageError -> ErrorType.Unknown
    is KurozoraError.ValidationError -> ErrorType.Unknown
    is KurozoraError.UnknownError -> ErrorType.Unknown
}

@StringRes
fun errorMessageRes(type: ErrorType): Int = when (type) {
    ErrorType.Offline -> R.string.error_offline
    ErrorType.Network -> R.string.error_network
    ErrorType.Server -> R.string.error_server
    ErrorType.NotFound -> R.string.error_not_found
    ErrorType.Authentication -> R.string.error_authentication
    ErrorType.Unknown -> R.string.error_unknown
}

@StringRes
fun errorMessageRes(error: KurozoraError): Int = errorMessageRes(errorTypeFromError(error))

@Composable
fun localizedErrorMessage(error: KurozoraError): String {
    val type = errorTypeFromError(error)
    if (type == ErrorType.Unknown && !error.message.isNullOrBlank()) {
        return error.message.orEmpty()
    }
    return stringResource(errorMessageRes(type))
}

fun errorMessage(type: ErrorType, defaultMessage: String? = null): String = when (type) {
    ErrorType.Offline -> "You are currently offline. Changes will sync when connection returns."
    ErrorType.Network -> "Unable to connect to the server. Please check your internet connection and try again."
    ErrorType.Server -> "The server encountered an error. Please try again later."
    ErrorType.NotFound -> "The requested content could not be found. It may have been removed."
    ErrorType.Authentication -> "You need to sign in to access this feature."
    ErrorType.Unknown -> defaultMessage ?: "An unexpected error occurred. Please try again."
}

fun getErrorMessage(result: Result<*>): String {
    val error = result.errorOrNull() ?: return errorMessage(ErrorType.Unknown)
    return ErrorMessageProvider.getMessage(error)
}

object ErrorMessageProvider {
    @StringRes
    fun getMessageRes(error: KurozoraError): Int = errorMessageRes(error)

    fun getMessage(error: KurozoraError): String {
        val type = errorTypeFromError(error)
        return errorMessage(type, error.message)
    }

    /**
     * Returns the server's specific domain detail message when available (for example email
     * verification prompts on 403, stale edit conflicts on 409, field validation on 422,
     * moderation timeouts on 423, or rate/pending caps on 429), falling back to [getMessage].
     */
    fun getDetailedMessage(error: KurozoraError): String {
        val raw = error.message?.trim().orEmpty()
        val isGeneric = raw.isBlank() ||
            raw.equals("Authentication failed", ignoreCase = true) ||
            raw.equals("Access forbidden", ignoreCase = true) ||
            raw.equals("Resource not found", ignoreCase = true) ||
            raw.equals("Rate limit exceeded", ignoreCase = true) ||
            raw.startsWith("Network error with status code:", ignoreCase = true)
        return when (error) {
            is KurozoraError.ApiError,
            is KurozoraError.ValidationError,
            is KurozoraError.RateLimitError,
            is KurozoraError.AuthenticationError -> if (!isGeneric) raw else getMessage(error)
            else -> getMessage(error)
        }
    }
}
