package app.kurozora.core.auth

import android.content.Context

/**
 * Result of an Android Credential Manager passkey creation or assertion ceremony.
 */
sealed interface PasskeyClientResult {
    /** The authenticator produced a W3C WebAuthn JSON response string. */
    data class Success(val responseJson: String) : PasskeyClientResult

    /** The user dismissed or canceled the OS passkey sheet (not an error). */
    data object Cancelled : PasskeyClientResult

    /** No matching passkey credentials were found on this device. */
    data object NoCredentialsAvailable : PasskeyClientResult

    /** Passkeys / Credential Manager are not supported on this device or OS version. */
    data object Unsupported : PasskeyClientResult

    /** An unexpected error occurred during the passkey ceremony. */
    data class Error(val message: String) : PasskeyClientResult
}

/**
 * Testable abstraction over Jetpack Credential Manager for WebAuthn passkeys.
 *
 * Production uses `AndroidPasskeyCredentialClient`; pure-JVM unit tests supply fakes.
 */
interface PasskeyCredentialClient {
    /** Whether passkeys can be invoked on the current device. */
    val isSupported: Boolean

    /** Default human-readable name sent when storing a newly registered passkey. */
    val defaultPasskeyName: String

    /** Runs a WebAuthn registration ceremony (`CreatePublicKeyCredentialRequest`). */
    suspend fun createPasskey(activityContext: Context, requestJson: String): PasskeyClientResult

    /** Runs a WebAuthn assertion ceremony (`GetPublicKeyCredentialOption`). */
    suspend fun getPasskey(
        activityContext: Context,
        requestJson: String,
        preferImmediatelyAvailable: Boolean = false,
    ): PasskeyClientResult
}
