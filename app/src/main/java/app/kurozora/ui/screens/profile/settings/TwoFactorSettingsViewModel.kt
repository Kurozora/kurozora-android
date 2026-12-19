package app.kurozora.ui.screens.profile.settings

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.auth.TwoFactorFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.user.User
import kurozorakit.shared.Result

sealed class TwoFactorPhase {
    data object Off : TwoFactorPhase()
    data class SettingUp(
        val setupKey: String,
        val setupURL: String,
        val totpCode: String = "",
    ) : TwoFactorPhase()
    data class Enabled(
        val recoveryCodes: List<String>? = null,
    ) : TwoFactorPhase()
}

data class TwoFactorSettingsState(
    val phase: TwoFactorPhase = TwoFactorPhase.Off,
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val errorMessage: String? = null,
    val identityErrorMessage: String? = null,
    val statusMessage: String? = null,
)

/**
 * ViewModel for native Two-Factor Authentication enrollment & management
 * (`/settings/account/two-factor`):
 * `Off` -> `SettingUp` (QR + `otpauth://` + manual secret + 6-digit TOTP confirm) ->
 * `Enabled` (view/copy/save/regenerate 8 recovery codes, disable).
 */
class TwoFactorSettingsViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
) : ViewModel() {

    val kit: KurozoraKit
        get() = kurozoraKit

    private val _state = MutableStateFlow(TwoFactorSettingsState())
    val state: StateFlow<TwoFactorSettingsState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    fun syncFromUser(user: User?, refreshFromServer: Boolean = true, onSyncedUser: (User) -> Unit = {}) {
        val enabled = user?.attributes?.twoFactorIsEnabled == true
        _state.update { current ->
            when {
                current.phase is TwoFactorPhase.SettingUp && !enabled -> current
                enabled && current.phase is TwoFactorPhase.Enabled -> current
                enabled -> current.copy(phase = TwoFactorPhase.Enabled())
                else -> current.copy(phase = TwoFactorPhase.Off)
            }
        }
        if (refreshFromServer && hasSession()) {
            refreshUserProfile(onSyncedUser)
        }
    }

    fun clearIdentityError() {
        _state.update { it.copy(identityErrorMessage = null) }
    }

    fun clearBanners() {
        _state.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun updateSetupTotpCode(raw: String) {
        val clean = TwoFactorFormatter.sanitizeTotpInput(raw)
        _state.update { current ->
            val setup = current.phase as? TwoFactorPhase.SettingUp ?: return@update current
            current.copy(
                phase = setup.copy(totpCode = clean),
                errorMessage = null,
            )
        }
    }

    fun cancelSetup() {
        _state.update {
            it.copy(
                phase = TwoFactorPhase.Off,
                errorMessage = null,
                statusMessage = null,
            )
        }
    }

    fun beginEnableTwoFactor(
        identity: IdentityCredential,
        onStarted: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isMutating = true,
                    errorMessage = null,
                    identityErrorMessage = null,
                    statusMessage = null,
                )
            }
            when (val res = kurozoraKit.user().enableTwoFactor(identity)) {
                is Result.Success -> {
                    val attrs = res.data.data.firstOrNull()?.attributes
                    val key = attrs?.setupKey.orEmpty()
                    val url = attrs?.setupURL.orEmpty()
                    if (key.isNotBlank() && url.isNotBlank()) {
                        _state.update {
                            it.copy(
                                phase = TwoFactorPhase.SettingUp(setupKey = key, setupURL = url),
                                isMutating = false,
                                identityErrorMessage = null,
                            )
                        }
                        onStarted()
                    } else {
                        _state.update {
                            it.copy(
                                isMutating = false,
                                identityErrorMessage = strings.get(R.string.two_factor_error_unexpected_setup),
                            )
                        }
                    }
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

    fun confirmSetup(onSyncedUser: (User) -> Unit = {}) {
        val setup = _state.value.phase as? TwoFactorPhase.SettingUp ?: return
        if (!TwoFactorFormatter.isValidTotp(setup.totpCode) || _state.value.isMutating || !hasSession()) return
        val code = TwoFactorFormatter.sanitizeTotpInput(setup.totpCode)
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, errorMessage = null, statusMessage = null) }
            when (val res = kurozoraKit.user().confirmTwoFactor(code)) {
                is Result.Success -> {
                    val recoveryCodes = res.data.data.firstOrNull()?.attributes?.recoveryCodes.orEmpty()
                    _state.update {
                        it.copy(
                            phase = TwoFactorPhase.Enabled(recoveryCodes = recoveryCodes),
                            isMutating = false,
                            errorMessage = null,
                        )
                    }
                    refreshUserProfile(onSyncedUser)
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
        }
    }

    fun viewRecoveryCodes(
        identity: IdentityCredential,
        onLoaded: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, identityErrorMessage = null, errorMessage = null) }
            when (val res = kurozoraKit.user().getTwoFactorRecoveryCodes(identity)) {
                is Result.Success -> {
                    val codes = res.data.data.firstOrNull()?.attributes?.recoveryCodes.orEmpty()
                    _state.update {
                        it.copy(
                            phase = TwoFactorPhase.Enabled(recoveryCodes = codes),
                            isMutating = false,
                            identityErrorMessage = null,
                        )
                    }
                    onLoaded()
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

    fun regenerateRecoveryCodes(
        identity: IdentityCredential,
        onRegenerated: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, identityErrorMessage = null, errorMessage = null) }
            when (val res = kurozoraKit.user().regenerateTwoFactorRecoveryCodes(identity)) {
                is Result.Success -> {
                    val codes = res.data.data.firstOrNull()?.attributes?.recoveryCodes.orEmpty()
                    _state.update {
                        it.copy(
                            phase = TwoFactorPhase.Enabled(recoveryCodes = codes),
                            isMutating = false,
                            identityErrorMessage = null,
                        )
                    }
                    onRegenerated()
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

    fun disableTwoFactor(
        identity: IdentityCredential,
        onSyncedUser: (User) -> Unit = {},
        onDisabled: () -> Unit = {},
    ) {
        if (!hasSession() || _state.value.isMutating) return
        viewModelScope.launch {
            _state.update { it.copy(isMutating = true, identityErrorMessage = null, errorMessage = null) }
            when (val res = kurozoraKit.user().disableTwoFactor(identity)) {
                is Result.Success -> {
                    _state.update {
                        it.copy(
                            phase = TwoFactorPhase.Off,
                            isMutating = false,
                            identityErrorMessage = null,
                        )
                    }
                    refreshUserProfile(onSyncedUser)
                    onDisabled()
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

    fun setStatusMessage(message: String?) {
        _state.update { it.copy(statusMessage = message) }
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
                val enabled = user.attributes.twoFactorIsEnabled == true
                _state.update { current ->
                    when {
                        current.phase is TwoFactorPhase.SettingUp && !enabled -> current
                        enabled && current.phase is TwoFactorPhase.Enabled -> current
                        enabled -> current.copy(phase = TwoFactorPhase.Enabled())
                        else -> current.copy(phase = TwoFactorPhase.Off)
                    }
                }
            }
        }
    }
}
