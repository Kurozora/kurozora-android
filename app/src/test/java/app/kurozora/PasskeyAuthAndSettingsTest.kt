package app.kurozora

import android.content.Context
import app.kurozora.core.auth.PasskeyClientResult
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.profile.settings.PasskeysSettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PasskeyAuthAndSettingsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(10L)
            }
        }
    }

    private class FakePasskeyClient(
        override val isSupported: Boolean = true,
        override val defaultPasskeyName: String = "Pixel 9",
        var nextGetResult: PasskeyClientResult = PasskeyClientResult.Success("""{"id":"pk-auth-1","type":"public-key"}"""),
        var nextCreateResult: PasskeyClientResult = PasskeyClientResult.Success("""{"id":"pk-new-1","type":"public-key"}"""),
    ) : PasskeyCredentialClient {
        var lastGetRequestJson: String? = null
        var lastCreateRequestJson: String? = null

        override suspend fun getPasskey(
            activityContext: Context,
            requestJson: String,
            preferImmediatelyAvailable: Boolean,
        ): PasskeyClientResult {
            lastGetRequestJson = requestJson
            return nextGetResult
        }

        override suspend fun createPasskey(activityContext: Context, requestJson: String): PasskeyClientResult {
            lastCreateRequestJson = requestJson
            return nextCreateResult
        }
    }

    /** Dummy Context stub (never dereferenced by FakePasskeyClient). */
    private fun fakeContext(): Context =
        android.content.ContextWrapper(null)

    @Test
    fun authViewModel_passkeySignInSupportsDirectAndTwoFactorChallenge() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        val fakeClient = FakePasskeyClient()

        val vm = AuthViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            passkeyClient = fakeClient,
        )

        // 1. Direct passkey sign-in
        var authedToken: String? = null
        vm.signInWithPasskey(fakeContext()) { _, token -> authedToken = token }
        awaitUntil { authedToken != null || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertTrue(!authedToken.isNullOrBlank())
        assertNotNull(fakeClient.lastGetRequestJson)

        // 2. Passkey sign-in when 2FA is enabled -> transitions to TwoFactorChallengeState
        kit.mockState?.withLock { twoFactorEnabled = true }
        vm.signInWithPasskey(fakeContext()) { _, _ -> }
        awaitUntil { vm.state.value.twoFactorChallenge != null || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertNotNull(vm.state.value.twoFactorChallenge)
    }

    @Test
    fun authViewModel_passkeySignUpCreatesAccountAndSignsInImmediately() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        val fakeClient = FakePasskeyClient()

        val vm = AuthViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            passkeyClient = fakeClient,
        )
        vm.setMode("sign-up")
        vm.updateUsername("passkey_hero")
        vm.updateEmail("passkey_hero@kurozora.app")

        var authedToken: String? = null
        vm.signUpWithPasskey(fakeContext(), passkeyName = "Pixel 9") { _, token -> authedToken = token }
        awaitUntil { authedToken != null || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertTrue(!authedToken.isNullOrBlank())
        assertNotNull(fakeClient.lastCreateRequestJson)
    }

    @Test
    fun passkeysSettings_addsListsAndDeletesPasskeys() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "kuro", profileUrl = null, userJson = ""))
        val fakeClient = FakePasskeyClient()

        val vm = PasskeysSettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            passkeyClient = fakeClient,
        )
        vm.loadPasskeys(forceRefresh = true)
        awaitUntil { !vm.state.value.isLoading }

        // Add passkey
        vm.addPasskey(
            context = fakeContext(),
            identity = IdentityCredential.Password("Current1!"),
            name = "My Pixel",
        )
        awaitUntil { vm.state.value.passkeys.any { it.attributes.name == "My Pixel" } || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        val added = vm.state.value.passkeys.first { it.attributes.name == "My Pixel" }

        // Delete passkey
        var deleted = false
        vm.deletePasskey(added.id, IdentityCredential.Password("Current1!")) { deleted = true }
        awaitUntil { deleted || vm.state.value.identityErrorMessage != null }
        assertTrue(deleted)
        assertFalse(vm.state.value.passkeys.any { it.id == added.id })
    }
}
