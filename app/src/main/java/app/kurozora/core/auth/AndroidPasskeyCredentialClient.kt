package app.kurozora.core.auth

import android.content.Context
import android.os.Build
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import app.kurozora.core.settings.AndroidAppIconManager

/**
 * Production [PasskeyCredentialClient] backed by Jetpack Credential Manager (`androidx.credentials`).
 */
class AndroidPasskeyCredentialClient : PasskeyCredentialClient {

    override val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    override val defaultPasskeyName: String
        get() = Build.MODEL?.trim()?.takeIf { it.isNotBlank() } ?: "Android Passkey"

    override suspend fun createPasskey(
        activityContext: Context,
        requestJson: String,
    ): PasskeyClientResult {
        if (!isSupported) return PasskeyClientResult.Unsupported
        val manager = CredentialManager.create(activityContext)
        val request = CreatePublicKeyCredentialRequest(requestJson = requestJson)
        AndroidAppIconManager.suppressNextBackgroundApply()
        return try {
            val response = manager.createCredential(
                context = activityContext,
                request = request,
            )
            val publicKeyResponse = response as? CreatePublicKeyCredentialResponse
            val json = publicKeyResponse?.registrationResponseJson
            if (json.isNullOrBlank()) {
                PasskeyClientResult.Error("Passkey provider returned an empty registration response.")
            } else {
                PasskeyClientResult.Success(json)
            }
        } catch (_: CreateCredentialCancellationException) {
            PasskeyClientResult.Cancelled
        } catch (_: CreateCredentialUnsupportedException) {
            PasskeyClientResult.Unsupported
        } catch (e: CreateCredentialException) {
            PasskeyClientResult.Error(e.errorMessage?.toString() ?: e.localizedMessage ?: "Failed to create passkey.")
        } catch (e: Exception) {
            PasskeyClientResult.Error(e.localizedMessage ?: "Failed to create passkey.")
        }
    }

    override suspend fun getPasskey(
        activityContext: Context,
        requestJson: String,
        preferImmediatelyAvailable: Boolean,
    ): PasskeyClientResult {
        if (!isSupported) return PasskeyClientResult.Unsupported
        val manager = CredentialManager.create(activityContext)
        val option = GetPublicKeyCredentialOption(requestJson = requestJson)
        val request = GetCredentialRequest(
            credentialOptions = listOf(option),
            preferImmediatelyAvailableCredentials = preferImmediatelyAvailable,
        )
        AndroidAppIconManager.suppressNextBackgroundApply()
        return try {
            val result = manager.getCredential(
                context = activityContext,
                request = request,
            )
            val cred = result.credential as? PublicKeyCredential
            val json = cred?.authenticationResponseJson
            if (json.isNullOrBlank()) {
                PasskeyClientResult.Error("Passkey provider returned an empty assertion response.")
            } else {
                PasskeyClientResult.Success(json)
            }
        } catch (_: GetCredentialCancellationException) {
            PasskeyClientResult.Cancelled
        } catch (_: NoCredentialException) {
            PasskeyClientResult.NoCredentialsAvailable
        } catch (_: GetCredentialUnsupportedException) {
            PasskeyClientResult.Unsupported
        } catch (e: GetCredentialException) {
            PasskeyClientResult.Error(e.errorMessage?.toString() ?: e.localizedMessage ?: "Failed to verify passkey.")
        } catch (e: Exception) {
            PasskeyClientResult.Error(e.localizedMessage ?: "Failed to verify passkey.")
        }
    }
}
