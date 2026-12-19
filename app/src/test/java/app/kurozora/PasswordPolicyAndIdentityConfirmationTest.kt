package app.kurozora

import app.kurozora.core.auth.IdentityConfirmationMethod
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.PasswordPolicyValidator
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PasswordPolicyAndIdentityConfirmationTest {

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
    fun passwordPolicyValidator_enforcesAllFourServerRules() {
        assertFalse(PasswordPolicyValidator.isValid("Ab1!")) // too short (4)
        assertFalse(PasswordPolicyValidator.isValid("abcdef1!")) // no uppercase
        assertFalse(PasswordPolicyValidator.isValid("Abcdef!")) // no digit
        assertFalse(PasswordPolicyValidator.isValid("Abcdef1")) // no special char
        assertFalse(PasswordPolicyValidator.isValid("A1!" + "a".repeat(253))) // >255 chars

        val valid = PasswordPolicyValidator.evaluate("Kurozora1!")
        assertTrue(valid.hasValidLength)
        assertTrue(valid.hasUppercase)
        assertTrue(valid.hasDigit)
        assertTrue(valid.hasSpecialChar)
        assertTrue(valid.isValid)
    }

    @Test
    fun identityConfirmationMethod_prefersLastUsedAndFallsBackSafely() {
        val withPasskey = IdentityConfirmationMethod.available(passkeyIsEnabled = true, deviceSupportsPasskeys = true)
        assertEquals(listOf(IdentityConfirmationMethod.PASSKEY, IdentityConfirmationMethod.PASSWORD), withPasskey)
        assertEquals(IdentityConfirmationMethod.PASSKEY, IdentityConfirmationMethod.resolveInitial(withPasskey, null))
        assertEquals(IdentityConfirmationMethod.PASSWORD, IdentityConfirmationMethod.resolveInitial(withPasskey, "password"))

        val passwordOnly = IdentityConfirmationMethod.available(passkeyIsEnabled = false, deviceSupportsPasskeys = true)
        assertEquals(listOf(IdentityConfirmationMethod.PASSWORD), passwordOnly)
        assertEquals(IdentityConfirmationMethod.PASSWORD, IdentityConfirmationMethod.resolveInitial(passwordOnly, "passkey"))
    }

    @Test
    fun settingsManager_persistsIdentityMethodPerAccountAndAppLockAtRoot() {
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)

        settings.setActiveScopeForAccount("1001")
        settings.setIdentityConfirmationMethod("passkey")
        assertEquals("passkey", settings.getIdentityConfirmationMethod())

        settings.setActiveScopeForAccount("2002")
        assertEquals(null, settings.getIdentityConfirmationMethod())
        settings.setIdentityConfirmationMethod("password")
        assertEquals("password", settings.getIdentityConfirmationMethod())

        settings.setActiveScopeForAccount("1001")
        assertEquals("passkey", settings.getIdentityConfirmationMethod())

        settings.setAppLockEnabled(true)
        settings.setAppLockTimeoutSeconds(120)
        assertTrue(settings.isAppLockEnabled())
        assertEquals(120, settings.getAppLockTimeoutSeconds())
    }

    @Test
    fun dangerActionsAndSessions_acceptPasskeyIdentityCredential() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "tester", profileUrl = null, userJson = ""))

        val settingsVm = SettingsViewModel(
            kurozoraKit = kit,
            settingsManager = settings,
            accountManager = accountManager,
        )
        var cleared = false
        settingsVm.clearLibraryViaKit(IdentityCredential.Passkey("""{"id":"cred-1"}""")) {
            cleared = true
        }
        awaitUntil { cleared || settingsVm.state.value.dangerActionError != null }
        assertEquals(null, settingsVm.state.value.dangerActionError)
        assertTrue(cleared)

        var deleted = false
        settingsVm.deleteAccountViaKit(IdentityCredential.Passkey("""{"id":"cred-1"}""")) {
            deleted = true
        }
        awaitUntil { deleted || settingsVm.state.value.dangerActionError != null }
        assertEquals(null, settingsVm.state.value.dangerActionError)
        assertTrue(deleted)

        val sessionsVm = ActiveSessionsViewModel(kurozoraKit = kit, accountManager = accountManager)
        sessionsVm.fetchSessions(forceRefresh = true)
        awaitUntil { !sessionsVm.state.value.isLoading }
        sessionsVm.signOutAllOthers(IdentityCredential.Passkey("""{"id":"cred-1"}"""))
        awaitUntil { !sessionsVm.state.value.isMutating }
        assertEquals(null, sessionsVm.state.value.actionError)
    }
}
