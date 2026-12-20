package app.kurozora

import app.kurozora.ui.R
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.profile.settings.ChangePasswordViewModel
import app.kurozora.ui.screens.profile.settings.TwoFactorPhase
import app.kurozora.ui.screens.profile.settings.TwoFactorSettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ChangePasswordTwoFactorAndSignUpTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(10L)
            }
        }
    }

    @Test
    fun changePassword_validatesPolicyAndUpdatesViaIdentityCredential() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "kuro", profileUrl = null, userJson = ""))

        val vm = ChangePasswordViewModel(kurozoraKit = kit, accountManager = accountManager)
        vm.updateNewPassword("weak")
        vm.updateConfirmPassword("weak")
        assertFalse(vm.state.value.canSubmit)

        vm.updateNewPassword("Strong1!")
        vm.updateConfirmPassword("Strong2!")
        assertTrue(vm.state.value.showMismatchError)
        assertFalse(vm.state.value.canSubmit)

        vm.updateConfirmPassword("Strong1!")
        assertTrue(vm.state.value.canSubmit)

        var succeeded = false
        vm.submitWithIdentity(IdentityCredential.Password("OldPass1!")) { succeeded = true }
        awaitUntil { succeeded || vm.state.value.identityErrorMessage != null }
        assertEquals(null, vm.state.value.identityErrorMessage)
        assertTrue(succeeded)
        assertTrue(vm.state.value.passwordUpdatedSuccess)
        assertEquals("", vm.state.value.newPassword)
    }

    @Test
    fun twoFactorSettings_fullLifecycleEnableConfirmRecoveryRegenerateDisable() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "kuro", profileUrl = null, userJson = ""))

        val vm = TwoFactorSettingsViewModel(kurozoraKit = kit, accountManager = accountManager)
        assertEquals(TwoFactorPhase.Off, vm.state.value.phase)

        // 1. Enable -> SettingUp
        vm.beginEnableTwoFactor(IdentityCredential.Password("Current1!"))
        awaitUntil { vm.state.value.phase is TwoFactorPhase.SettingUp }
        val setup = vm.state.value.phase as TwoFactorPhase.SettingUp
        assertTrue(setup.setupKey.isNotBlank())
        assertTrue(setup.setupURL.startsWith("otpauth://"))

        // 2. Confirm with 6-digit TOTP -> Enabled with 8 recovery codes
        vm.updateSetupTotpCode("123456")
        vm.confirmSetup()
        awaitUntil { vm.state.value.phase is TwoFactorPhase.Enabled }
        val enabled1 = vm.state.value.phase as TwoFactorPhase.Enabled
        val initialCodes = enabled1.recoveryCodes.orEmpty()
        assertEquals(8, initialCodes.size)

        // 3. Regenerate recovery codes -> new codes
        vm.regenerateRecoveryCodes(IdentityCredential.Passkey("""{"id":"cred-1"}"""))
        awaitUntil {
            val cur = (vm.state.value.phase as? TwoFactorPhase.Enabled)?.recoveryCodes
            cur != null && cur != initialCodes
        }
        val regenerated = (vm.state.value.phase as TwoFactorPhase.Enabled).recoveryCodes.orEmpty()
        assertEquals(8, regenerated.size)
        assertNotEquals(initialCodes, regenerated)

        // 4. Disable -> Off
        vm.disableTwoFactor(IdentityCredential.Password("Current1!"))
        awaitUntil { vm.state.value.phase is TwoFactorPhase.Off }
        assertEquals(TwoFactorPhase.Off, vm.state.value.phase)
    }

    @Test
    fun signUp_rejectsWeakOrBlankConfirmAndAutoSignsInAfterEmptyLiveSuccess() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        val vm = AuthViewModel(kurozoraKit = kit, accountManager = accountManager)
        vm.setMode("sign-up")
        vm.updateUsername("newmember")
        vm.updateEmail("newmember@kurozora.app")
        val avatarBytes = byteArrayOf(12, 34, 56, 78)
        vm.updateProfileImage(avatarBytes, "avatar.jpg")
        assertArrayEquals(avatarBytes, vm.state.value.profileImageBytes)

        // Rejects weak password
        vm.updatePassword("weak")
        vm.updateConfirmPassword("weak")
        vm.signUp { _, _ -> }
        assertTrue(vm.state.value.errorMessage != null)

        // Rejects blank confirmPassword (fixes old bypass!)
        vm.updatePassword("Valid1!")
        vm.updateConfirmPassword("")
        vm.signUp { _, _ -> }
        assertEquals(AppStrings.ResourceIds.get(R.string.change_password_mismatch), vm.state.value.errorMessage)

        // Valid signup -> POST /users -> auto POST /users/signin -> authenticated!
        vm.updateConfirmPassword("Valid1!")
        var authedToken: String? = null
        vm.signUp { _, token -> authedToken = token }
        awaitUntil { authedToken != null || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertTrue(!authedToken.isNullOrBlank())
        val recorded = kit.mockState!!.recordedRequests
        assertTrue(recorded.any { it.method == "POST" && it.path.trim('/').endsWith("users") })
        assertTrue(recorded.any { it.method == "POST" && it.path.trim('/').endsWith("users/signin") })
    }
}
