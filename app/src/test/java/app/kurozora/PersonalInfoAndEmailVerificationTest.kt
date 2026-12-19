package app.kurozora

import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.EmailVerificationViewModel
import app.kurozora.ui.screens.profile.settings.PersonalInformationViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PersonalInfoAndEmailVerificationTest {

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
    fun personalInformation_updatesUsernameAndRequestsPendingEmail() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "kuro", profileUrl = null, userJson = ""))

        val vm = PersonalInformationViewModel(kurozoraKit = kit, accountManager = accountManager)
        vm.load()
        awaitUntil { vm.state.value.originalUser != null && !vm.state.value.isLoading }

        // Invalid email disables save
        vm.updateEmailInput("not-an-email")
        assertFalse(vm.state.value.isEmailValid)
        assertFalse(vm.state.value.canSave)

        // Valid email change triggers dual-confirmation pendingEmail
        vm.updateEmailInput("new-address@kurozora.app")
        assertTrue(vm.state.value.isEmailValid)
        assertTrue(vm.state.value.canSave)

        var requestedPending = false
        vm.saveChanges(
            onSaved = { pendingRequested -> requestedPending = pendingRequested },
        )
        awaitUntil { requestedPending || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertTrue(requestedPending)
        assertEquals("new-address@kurozora.app", vm.state.value.pendingEmail)
        assertTrue(vm.state.value.pendingEmailJustRequested)
    }

    private fun setMockEmailVerified(kit: KurozoraKit, verified: Boolean) {
        kit.mockState?.withLock {
            val idx = users.indexOfFirst { it.id == currentUserId }
            if (idx >= 0) {
                users[idx] = users[idx].copy(
                    attributes = users[idx].attributes.copy(emailIsVerified = verified),
                )
            }
        }
    }

    @Test
    fun emailVerification_resendsWithCooldownAndRefreshesVerifiedState() = runBlocking {
        val kit = KurozoraKit.mock()
        setMockEmailVerified(kit, false)
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "kuro", profileUrl = null, userJson = ""))

        val vm = EmailVerificationViewModel(kurozoraKit = kit, accountManager = accountManager)
        vm.refreshStatus()
        awaitUntil { !vm.state.value.isRefreshing }
        assertFalse(vm.state.value.isVerified)

        vm.resendVerificationEmail(cooldownDurationSeconds = 2)
        awaitUntil { vm.state.value.resendSent || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        assertTrue(vm.state.value.resendSent)
        assertTrue(vm.state.value.cooldownSeconds > 0)

        // Simulate user clicking verification link on web -> refreshStatus picks up verified=true
        setMockEmailVerified(kit, true)
        vm.refreshStatus()
        awaitUntil { vm.state.value.isVerified }
        assertTrue(vm.state.value.isVerified)
    }

    @Test
    fun appState_tracksEmailVerificationBadgeAndAuthGatesAccountSubRoutes() = runBlocking {
        val kit = KurozoraKit.mock()
        setMockEmailVerified(kit, false)
        val guestState = KurozoraAppState(initialAuthenticated = false, kurozoraKit = kit)
        guestState.navigate("/settings/account/personal-info")
        assertEquals("/sign-in", guestState.currentRoute)

        val authedState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)
        val me = (kit.user().getMyProfile() as kurozorakit.shared.Result.Success).data.data.first()
        authedState.applyAuthenticatedUser(me, token = "tok|sec")
        assertTrue(authedState.needsEmailVerification)

        val verifiedUser = me.copy(attributes = me.attributes.copy(emailIsVerified = true))
        authedState.syncUpdatedUserProfile(verifiedUser)
        assertFalse(authedState.needsEmailVerification)
    }
}
