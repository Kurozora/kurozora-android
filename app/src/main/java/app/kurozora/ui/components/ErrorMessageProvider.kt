package app.kurozora.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.kurozora.ui.R
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result
import kurozorakit.shared.isAccountTimedOut

enum class ErrorType {
    Offline,
    Network,
    Server,
    NotFound,
    Authentication,
    Forbidden,
    AccountTimedOut,
    Unknown,
}

fun errorTypeFromError(error: KurozoraError): ErrorType = when {
    error.isAccountTimedOut -> ErrorType.AccountTimedOut
    error is KurozoraError.OfflineError -> ErrorType.Offline
    error is KurozoraError.NetworkError -> ErrorType.Network
    error is KurozoraError.ApiError -> ErrorType.Server
    error is KurozoraError.NotFoundError -> ErrorType.NotFound
    error is KurozoraError.AuthenticationError -> ErrorType.Authentication
    error is KurozoraError.ForbiddenError -> ErrorType.Forbidden
    error is KurozoraError.RateLimitError -> ErrorType.Server
    error is KurozoraError.StorageError -> ErrorType.Unknown
    error is KurozoraError.ValidationError -> ErrorType.Unknown
    error is KurozoraError.UnknownError -> ErrorType.Unknown
    else -> ErrorType.Unknown
}

@StringRes
fun errorMessageRes(type: ErrorType): Int = when (type) {
    ErrorType.Offline -> R.string.error_offline
    ErrorType.Network -> R.string.error_network
    ErrorType.Server -> R.string.error_server
    ErrorType.NotFound -> R.string.error_not_found
    ErrorType.Authentication -> R.string.error_authentication
    ErrorType.Forbidden -> R.string.error_forbidden
    ErrorType.AccountTimedOut -> R.string.error_account_timed_out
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
    ErrorType.Forbidden -> "You do not have permission to perform this action."
    ErrorType.AccountTimedOut -> "Your account is currently suspended. Open suspension details to view the reason or submit an appeal."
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
        if (error.isAccountTimedOut) {
            return errorMessage(ErrorType.AccountTimedOut)
        }
        val raw = error.message?.trim().orEmpty()
        val isGeneric = raw.isBlank() ||
            raw.equals("Authentication failed", ignoreCase = true) ||
            raw.equals("Access forbidden", ignoreCase = true) ||
            raw.equals("Resource not found", ignoreCase = true) ||
            raw.equals("Rate limit exceeded", ignoreCase = true) ||
            raw.equals("Locked", ignoreCase = true) ||
            raw.startsWith("Network error with status code:", ignoreCase = true)
        return when (error) {
            is KurozoraError.ApiError,
            is KurozoraError.ValidationError,
            is KurozoraError.RateLimitError,
            is KurozoraError.AuthenticationError,
            is KurozoraError.ForbiddenError -> if (!isGeneric) raw else getMessage(error)
            else -> getMessage(error)
        }
    }
}
