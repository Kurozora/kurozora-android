package app.kurozora.ui.screens.profile.settings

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
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.passkey.Passkey
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

data class PasskeysSettingsState(
    val passkeys: List<Passkey> = emptyList(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val errorMessage: String? = null,
    val identityErrorMessage: String? = null,
    val statusMessage: String? = null,
)

/**
 * ViewModel for native Passkey management (`/settings/account/passkeys`):
 * lists registered passkeys, registers new passkeys via Jetpack Credential Manager,
 * and deletes existing passkeys with unified [IdentityCredential] confirmation.
 */
class PasskeysSettingsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val passkeyClient: PasskeyCredentialClient = AndroidPasskeyCredentialClient(),
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    val client: PasskeyCredentialClient
        get() = passkeyClient

    private val _state = MutableStateFlow(PasskeysSettingsState())
    val state: StateFlow<PasskeysSettingsState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun defaultPasskeyName(): String {
        val manufacturer = runCatching { Build.MANUFACTURER }.getOrNull().orEmpty().trim()
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty().trim()
        val combined = when {
            model.isBlank() -> "Android Device"
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        return combined.replaceFirstChar { it.uppercase() }.take(60)
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityErrorMessage = null) }
    }

    fun clearBanners() {
        _state.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun loadPasskeys(forceRefresh: Boolean = false) {
        if (!hasSession()) return
        if (_state.value.isLoading && !forceRefresh) return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = kurozoraKit.user().getPasskeys()) {
                is Result.Success -> {
                    val sorted = res.data.data.sortedByDescending { it.attributes.createdAt }
                    _state.update {
                        it.copy(
                            passkeys = sorted,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun addPasskey(
        context: Context,
        identity: IdentityCredential,
        name: String,
        onSyncedUser: (User) -> Unit = {},
        onAdded: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        val cleanName = name.trim().ifBlank { defaultPasskeyName() }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    isMutating = true,
                    identityErrorMessage = null,
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            val optionsRes = kurozoraKit.user().getPasskeyRegistrationOptions(identity)
            if (optionsRes is Result.Error) {
                _state.update {
                    it.copy(
                        isMutating = false,
                        identityErrorMessage = ErrorMessageProvider.getMessage(optionsRes.error),
                    )
                }
                return@launch
            }
            val requestJson = (optionsRes as Result.Success).data.data.firstOrNull()?.rawRequestJson
            if (requestJson.isNullOrBlank()) {
                _state.update {
                    it.copy(
                        isMutating = false,
                        identityErrorMessage = strings.get(R.string.passkeys_error_registration_options),
                    )
                }
                return@launch
            }

            // Dismiss confirmation modal once identity was verified and options fetched
            onAdded()

            when (val clientResult = passkeyClient.createPasskey(context, requestJson)) {
                is PasskeyClientResult.Success -> {
                    when (val storeRes = kurozoraKit.user().addPasskey(clientResult.responseJson, cleanName)) {
                        is Result.Success -> {
                            val created = storeRes.data.data.firstOrNull()
                            _state.update { current ->
                                val nextList = if (created != null) {
                                    (listOf(created) + current.passkeys).distinctBy { it.id }
                                } else {
                                    current.passkeys
                                }
                                current.copy(
                                    passkeys = nextList,
                                    isMutating = false,
                                    errorMessage = null,
                                )
                            }
                            refreshUserProfile(onSyncedUser)
                            if (created == null) {
                                loadPasskeys(forceRefresh = true)
                            }
                        }
                        is Result.Error -> {
                            _state.update {
                                it.copy(
                                    isMutating = false,
                                    errorMessage = ErrorMessageProvider.getMessage(storeRes.error),
                                )
                            }
                        }
                    }
                }
                PasskeyClientResult.Cancelled -> {
                    _state.update { it.copy(isMutating = false) }
                }
                PasskeyClientResult.Unsupported -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = strings.get(R.string.passkey_unsupported_error),
                        )
                    }
                }
                PasskeyClientResult.NoCredentialsAvailable -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = strings.get(R.string.passkey_no_provider_error),
                        )
                    }
                }
                is PasskeyClientResult.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = clientResult.message.ifBlank { strings.get(R.string.passkey_create_failed_error) },
                        )
                    }
                }
            }
        }
    }

    fun deletePasskey(
        credentialId: String,
        identity: IdentityCredential,
        onSyncedUser: (User) -> Unit = {},
        onDeleted: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isMutating = true,
                    identityErrorMessage = null,
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            when (val res = kurozoraKit.user().deletePasskey(credentialId, identity)) {
                is Result.Success -> {
                    _state.update { current ->
                        current.copy(
                            passkeys = current.passkeys.filterNot { it.id == credentialId },
                            isMutating = false,
                            identityErrorMessage = null,
                        )
                    }
                    refreshUserProfile(onSyncedUser)
                    onDeleted()
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            identityErrorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    private fun refreshUserProfile(onSyncedUser: (User) -> Unit) {
        viewModelScope.launch {
            val res = kurozoraKit.user().getMyProfile()
            if (res is Result.Success) {
                val user = res.data.data.firstOrNull() ?: return@launch
                val token = accountManager?.activeAccount?.value?.token
                if (accountManager != null && (accountManager.activeAccount.value?.id == user.id || !token.isNullOrBlank())) {
                    accountManager.updateCurrentUser(user, token)
                }
                onSyncedUser(user)
            }
        }
    }
}
