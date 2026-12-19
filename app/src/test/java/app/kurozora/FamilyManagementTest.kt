package app.kurozora

import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.family.FamilySettingsViewModel
import app.kurozora.ui.screens.profile.settings.family.FamilyTvRatingRules
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.api.AccountUser
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.family.ChildAccountUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FamilyManagementTest {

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
    fun familyTvRatingRules_hidesAdultRatingsUnlessParentOrChildAlreadyPermitsThem() {
        assertEquals(listOf(1, 2, 3, 4), FamilyTvRatingRules.allowedRatingsForChild(parentPreferredRating = 3, childCurrentRating = 2))
        assertEquals(listOf(-1, 1, 2, 3, 4, 5), FamilyTvRatingRules.allowedRatingsForChild(parentPreferredRating = 5, childCurrentRating = 2))
        assertEquals(listOf(-1, 1, 2, 3, 4, 5), FamilyTvRatingRules.allowedRatingsForChild(parentPreferredRating = -1, childCurrentRating = 3))
        assertEquals(listOf(-1, 1, 2, 3, 4, 5), FamilyTvRatingRules.allowedRatingsForChild(parentPreferredRating = 3, childCurrentRating = 5))
    }

    @Test
    fun familyViewModel_createsUpdatesInvitesAndDisconnectsChildAccounts() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val settings = SettingsManager(rootStore = store, authStore = store)
        val accountManager = AccountManager(settings)
        accountManager.addAccount(AccountUser(id = "1001", token = "tok|sec", username = "parent", profileUrl = null, userJson = ""))

        val vm = FamilySettingsViewModel(kurozoraKit = kit, accountManager = accountManager)
        vm.loadFamily(forceRefresh = true)
        awaitUntil { !vm.state.value.isLoading }

        // Create child
        var createdChild: User? = null
        vm.createChildAccount(
            username = "little_kuro",
            email = "kid@kurozora.app",
            password = "KidPass1!",
        ) { createdChild = it }
        awaitUntil { createdChild != null || vm.state.value.errorMessage != null }
        assertEquals(null, vm.state.value.errorMessage)
        val child = createdChild!!
        assertTrue(vm.state.value.children.any { it.id == child.id })

        // Update child settings
        var updatedChild: User? = null
        vm.updateChildAccount(
            childId = child.id,
            update = ChildAccountUpdate(
                preferredLanguage = "ja",
                preferredTVRating = 2,
                preferredTimezone = "Asia/Tokyo",
                ratingStyle = RatingStyle.quickReaction,
            ),
        ) { updatedChild = it }
        awaitUntil { updatedChild != null || vm.state.value.errorMessage != null }
        assertEquals(2, updatedChild?.attributes?.preferredTVRating)
        assertEquals("ja", updatedChild?.attributes?.preferredLanguage)
        assertEquals(RatingStyle.quickReaction, updatedChild?.attributes?.ratingStyle)

        // Invite existing user
        vm.updateInviteEmail("teen@kurozora.app")
        vm.inviteChildByEmail()
        awaitUntil { vm.state.value.inviteSentSuccess || vm.state.value.errorMessage != null }
        assertTrue(vm.state.value.inviteSentSuccess)
        assertEquals("", vm.state.value.inviteEmail)

        // Disconnect child with Passkey identity
        var disconnected = false
        vm.disconnectChildAccount(child.id, IdentityCredential.Passkey("""{"id":"cred-1"}""")) {
            disconnected = true
        }
        awaitUntil { disconnected || vm.state.value.identityErrorMessage != null }
        assertTrue(disconnected)
        assertFalse(vm.state.value.children.any { it.id == child.id })
    }

    @Test
    fun appState_identifiesChildAccountWhenParentRelationshipPresent() = runBlocking {
        val kit = KurozoraKit.mock()
        val me = (kit.user().getMyProfile() as kurozorakit.shared.Result.Success).data.data.first()
        val parent = me.copy(id = "999", attributes = me.attributes.copy(slug = "mom", username = "Mom"))
        val childUser = me.copy(
            relationships = (me.relationships ?: User.Relationships()).copy(
                parent = UserResponse(listOf(parent), next = null),
            ),
        )

        val appState = KurozoraAppState(initialAuthenticated = true, kurozoraKit = kit)
        appState.applyAuthenticatedUser(me, token = "tok|sec")
        assertFalse(appState.isChildAccount)

        appState.syncUpdatedUserProfile(childUser)
        assertTrue(appState.isChildAccount)
        assertEquals("Mom", appState.familyParent?.attributes?.username)
    }
}
