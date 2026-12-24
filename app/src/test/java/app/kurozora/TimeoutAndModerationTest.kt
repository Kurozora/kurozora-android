package app.kurozora

import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.local.sync.ModerationRealtimeEvent
import app.kurozora.core.local.sync.classifyModerationNotificationEvent
import app.kurozora.core.util.categoryLabel
import app.kurozora.core.util.targetRoute
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.ErrorType
import app.kurozora.ui.components.errorTypeFromError
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedViewModel
import app.kurozora.ui.screens.moderation.AppealValidationError
import app.kurozora.ui.screens.moderation.ModerationRollbackWindow
import app.kurozora.ui.screens.moderation.StaffUserModerationViewModel
import app.kurozora.ui.screens.moderation.TIMEOUT_APPEAL_MAX_LENGTH
import app.kurozora.ui.screens.moderation.TIMEOUT_ISSUE_NOTE_MAX_LENGTH
import app.kurozora.ui.screens.moderation.TimeoutCountdownUnit
import app.kurozora.ui.screens.moderation.canEditAppeal
import app.kurozora.ui.screens.moderation.canIssueTimeoutAgainst
import app.kurozora.ui.screens.moderation.computeCountdown
import app.kurozora.ui.screens.moderation.holdsAnyStaffRole
import app.kurozora.ui.screens.moderation.isAdmin
import app.kurozora.ui.screens.moderation.isCurrentlyActive
import app.kurozora.ui.screens.moderation.isModerator
import app.kurozora.ui.screens.moderation.nextCountdownRefreshDelayMillis
import app.kurozora.ui.screens.moderation.validateAppealMessage
import app.kurozora.ui.screens.moderation.validateIssueTimeoutNote
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.core.realtime.UserNotificationEvent
import kurozorakit.data.enums.ReadStatus
import kurozorakit.data.enums.TimeoutDuration
import kurozorakit.data.enums.TimeoutReason
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.enums.UserRole
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.data.models.user.timeout.TimeoutAppeal
import kurozorakit.data.models.user.timeout.TimeoutAppealResponse
import kurozorakit.shared.KurozoraError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimeoutAndModerationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun buildUser(
        id: String,
        role: UserRole? = null,
        isStaff: Boolean = false,
    ): User = User(
        id = id,
        uuid = "uuid-$id",
        type = "users",
        href = "/v1/users/$id/profile",
        attributes = User.Attributes(
            slug = "user$id",
            username = "User$id",
            isStaff = isStaff,
            role = role,
        ),
    )

    private fun buildTimeout(
        isPermanent: Boolean = false,
        expiresAt: Long? = null,
        appeal: TimeoutAppeal? = null,
    ): Timeout = Timeout(
        id = "to-1",
        type = "timeouts",
        attributes = Timeout.Attributes(
            reasonKey = TimeoutReason.spam,
            reasonLabel = "Spam",
            note = "Test note",
            isPermanent = isPermanent,
            expiresAtTimestamp = expiresAt,
            issuedAtTimestamp = 1_700_000_000L,
        ),
        relationships = appeal?.let {
            Timeout.Relationships(appeal = TimeoutAppealResponse(data = listOf(it)))
        },
    )

    private fun buildNotification(type: UserNotificationType): UserNotification = UserNotification(
        id = "n-1",
        type = "notifications",
        href = "/v1/me/notifications/n-1",
        attributes = UserNotification.Attributes(
            type = type,
            isRead = false,
            payload = UserNotification.Payload(),
            description = "Moderation update",
        ),
    )

    @Test
    fun timeoutActiveCountdownAndRefreshCadence() {
        val now = 1_000_000L

        val permanent = buildTimeout(isPermanent = true)
        assertTrue(permanent.isCurrentlyActive(now))
        assertEquals(TimeoutCountdownUnit.PERMANENT, permanent.computeCountdown(now).unit)
        assertNull(permanent.nextCountdownRefreshDelayMillis(now))

        val noExpiry = buildTimeout(isPermanent = false, expiresAt = null)
        assertTrue(noExpiry.isCurrentlyActive(now))
        assertEquals(TimeoutCountdownUnit.GENERIC, noExpiry.computeCountdown(now).unit)
        assertNull(noExpiry.nextCountdownRefreshDelayMillis(now))

        val expired = buildTimeout(expiresAt = now - 5L)
        assertFalse(expired.isCurrentlyActive(now))
        assertEquals(TimeoutCountdownUnit.ENDING, expired.computeCountdown(now).unit)
        assertNull(expired.nextCountdownRefreshDelayMillis(now))

        val days = buildTimeout(expiresAt = now + (2L * 86_400L) + 100L)
        assertEquals(TimeoutCountdownUnit.DAYS, days.computeCountdown(now).unit)
        assertEquals(2L, days.computeCountdown(now).amount)
        assertEquals(300_000L, days.nextCountdownRefreshDelayMillis(now))

        val hours = buildTimeout(expiresAt = now + 7_200L)
        assertEquals(TimeoutCountdownUnit.HOURS, hours.computeCountdown(now).unit)
        assertEquals(2L, hours.computeCountdown(now).amount)
        assertEquals(300_000L, hours.nextCountdownRefreshDelayMillis(now))

        val minutes = buildTimeout(expiresAt = now + 600L)
        assertEquals(TimeoutCountdownUnit.MINUTES, minutes.computeCountdown(now).unit)
        assertEquals(10L, minutes.computeCountdown(now).amount)
        assertEquals(30_000L, minutes.nextCountdownRefreshDelayMillis(now))

        val seconds = buildTimeout(expiresAt = now + 45L)
        assertEquals(TimeoutCountdownUnit.SECONDS, seconds.computeCountdown(now).unit)
        assertEquals(45L, seconds.computeCountdown(now).amount)
        assertEquals(1_000L, seconds.nextCountdownRefreshDelayMillis(now))
    }

    @Test
    fun canEditAppealLocksOnceModeratorResponded() {
        val noAppeal = buildTimeout(isPermanent = true, appeal = null)
        assertFalse(noAppeal.canEditAppeal)

        val pendingAppeal = TimeoutAppeal(
            id = "a-1",
            type = "timeout-appeals",
            attributes = TimeoutAppeal.Attributes(message = "Please review my timeout."),
        )
        assertTrue(buildTimeout(isPermanent = true, appeal = pendingAppeal).canEditAppeal)

        val answeredAppeal = TimeoutAppeal(
            id = "a-2",
            type = "timeout-appeals",
            attributes = TimeoutAppeal.Attributes(
                message = "Please review my timeout.",
                response = "We reviewed the posts and kept the timeout.",
                respondedAtTimestamp = 1_700_001_000L,
            ),
        )
        assertFalse(buildTimeout(isPermanent = true, appeal = answeredAppeal).canEditAppeal)
    }

    @Test
    fun roleChecksAndTargetGuardsMatchWebPolicy() {
        val regular = buildUser("1")
        val editor = buildUser("2", role = UserRole.editor)
        val mod = buildUser("3", role = UserRole.mod)
        val admin = buildUser("4", role = UserRole.admin)
        val superAdmin = buildUser("5", role = UserRole.superAdmin)
        val staffBadgeOnly = buildUser("6", role = null, isStaff = true)

        assertFalse(regular.isModerator)
        assertFalse(editor.isModerator)
        assertTrue(mod.isModerator)
        assertFalse(mod.isAdmin)
        assertTrue(admin.isModerator)
        assertTrue(admin.isAdmin)
        assertTrue(superAdmin.isModerator)
        assertTrue(superAdmin.isAdmin)
        assertTrue(staffBadgeOnly.holdsAnyStaffRole)

        assertTrue(canIssueTimeoutAgainst(mod, regular))
        assertFalse(canIssueTimeoutAgainst(mod, mod))
        assertFalse(canIssueTimeoutAgainst(mod, editor))
        assertFalse(canIssueTimeoutAgainst(mod, staffBadgeOnly))
        assertFalse(canIssueTimeoutAgainst(editor, regular))
        assertFalse(canIssueTimeoutAgainst(regular, editor))
    }

    @Test
    fun validationLimitsForAppealAndIssueNote() {
        assertEquals(AppealValidationError.TOO_SHORT, validateAppealMessage("short"))
        assertEquals(AppealValidationError.TOO_SHORT, validateAppealMessage("   123456789   "))
        assertNull(validateAppealMessage("1234567890"))
        assertNull(validateAppealMessage("a".repeat(TIMEOUT_APPEAL_MAX_LENGTH)))
        assertEquals(AppealValidationError.TOO_LONG, validateAppealMessage("a".repeat(TIMEOUT_APPEAL_MAX_LENGTH + 1)))

        assertFalse(validateIssueTimeoutNote(""))
        assertFalse(validateIssueTimeoutNote("    "))
        assertTrue(validateIssueTimeoutNote("Repeated spam links."))
        assertFalse(validateIssueTimeoutNote("n".repeat(TIMEOUT_ISSUE_NOTE_MAX_LENGTH + 1)))
    }

    @Test
    fun notificationRoutingAndRealtimeClassificationForTimeoutEvents() {
        val timedOutNotif = buildNotification(UserNotificationType.UserTimedOut)
        assertEquals("MODERATION", timedOutNotif.categoryLabel)
        assertEquals("/account/timeout", timedOutNotif.targetRoute)

        val expiredNotif = buildNotification(UserNotificationType.UserTimeoutExpired)
        assertEquals("MODERATION", expiredNotif.categoryLabel)
        assertEquals("/account/timeout", expiredNotif.targetRoute)

        assertEquals(
            ModerationRealtimeEvent.TIMED_OUT,
            classifyModerationNotificationEvent(
                UserNotificationEvent.NotificationReceived(
                    notification = timedOutNotif,
                    notificationId = "n-1",
                    rawData = null,
                )
            ),
        )
        assertEquals(
            ModerationRealtimeEvent.TIMEOUT_EXPIRED,
            classifyModerationNotificationEvent(
                UserNotificationEvent.NotificationReceived(
                    notification = null,
                    notificationId = "n-2",
                    rawData = """{"type":"user-timeout-expired","timeoutID":"12"}""",
                )
            ),
        )
        assertEquals(
            ModerationRealtimeEvent.TIMED_OUT,
            classifyModerationNotificationEvent(
                UserNotificationEvent.NotificationReceived(
                    notification = null,
                    notificationId = "n-3",
                    rawData = """{"type":"user-timed-out","timeoutID":"12"}""",
                )
            ),
        )
        assertNull(
            classifyModerationNotificationEvent(
                UserNotificationEvent.NotificationReceived(
                    notification = buildNotification(UserNotificationType.NewFollower),
                    notificationId = "n-4",
                    rawData = null,
                )
            ),
        )
    }

    @Test
    fun errorMappingDistinguishes401And403And423() {
        val forbidden = KurozoraError.ForbiddenError("Access forbidden")
        assertEquals(ErrorType.Forbidden, errorTypeFromError(forbidden))
        assertEquals(
            "You do not have permission to perform this action.",
            ErrorMessageProvider.getDetailedMessage(forbidden),
        )

        val lockedApi = KurozoraError.ApiError(code = "40023", message = "")
        assertEquals(ErrorType.AccountTimedOut, errorTypeFromError(lockedApi))
        assertTrue(ErrorMessageProvider.getDetailedMessage(lockedApi).contains("suspended", ignoreCase = true))

        val lockedNetwork = KurozoraError.NetworkError(code = 423, message = "Network error with status code: 423")
        assertEquals(ErrorType.AccountTimedOut, errorTypeFromError(lockedNetwork))
    }

    @Test
    fun syncAuthenticatedUserDoesNotLogoutOn403Forbidden() = runTest {
        val kit = KurozoraKit.mock()
        val appState = KurozoraAppState(kurozoraKit = kit, scope = this)
        val initialUser = kit.mockState!!.currentUser()
        appState.applyAuthenticatedUser(initialUser)
        assertTrue(appState.isAuthenticated)

        // Override GET /me to return HTTP 403 Forbidden (must NOT wipe session!)
        kit.mockConfig!!.overrideStatus("me", 403)
        appState.syncAuthenticatedUserFromKit()
        assertTrue(appState.isAuthenticated)
        assertEquals(initialUser.id, appState.currentUserId)

        // 423 handler sets event token without logging out
        assertTrue(appState.handleAccountTimedOutError(KurozoraError.ApiError("40023", "")))
        assertNotEquals(0L, appState.timeoutBannerEventToken)
        assertTrue(appState.isAuthenticated)
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    @Test
    fun feedViewModelPreservesDraftAndFlagsTimedOutEventOn423() = runBlocking {
        val kit = KurozoraKit.mock {
            enforceTimeoutOnWrites = true
        }
        val state = kit.mockState!!
        state.withLock {
            activeSelfTimeout = issueMockTimeout(
                userId = currentUserId,
                duration = TimeoutDuration.oneDay,
                reason = TimeoutReason.spam,
                note = "Repeated links.",
            )
        }

        val vm = FeedViewModel(kit)
        vm.openComposer(ComposerMode.NEW_MESSAGE)
        vm.updateComposerContent("Draft post preserved on 423")
        vm.postMessage()
        awaitUntil { !vm.state.value.composer.isPosting && vm.state.value.composer.errorMessage != null }

        val after = vm.state.value
        assertEquals("Draft post preserved on 423", after.composer.content)
        assertFalse(after.composer.isPosting)
        assertTrue(after.composer.errorMessage.orEmpty().contains("suspended", ignoreCase = true))
        assertNotEquals(0L, after.timedOutErrorToken)
    }

    @Test
    fun staffUserModerationViewModelLoadsAndPerformsDisciplineActions() = runBlocking {
        val kit = KurozoraKit.mock()
        val mockState = kit.mockState!!
        val targetId = mockState.users.first { it.id != mockState.currentUserId && it.attributes.role == null }.id

        val vm = StaffUserModerationViewModel(kit, strings = AppStrings.ResourceIds)
        vm.load(targetId, canModerate = true, canEditCatalog = true, forceRefresh = true)
        awaitUntil { vm.state.value.targetUser != null && !vm.state.value.isLoadingTimeout }

        assertEquals(targetId, vm.state.value.targetUser?.id)
        assertNull(vm.state.value.activeTimeout)

        vm.resetContributorTier()
        awaitUntil { !vm.state.value.isActionInProgress && vm.state.value.actionSuccess != null }
        assertTrue(vm.state.value.actionSuccess != null)

        val issued = mockState.withLock {
            issueMockTimeout(targetId, TimeoutDuration.threeDays, TimeoutReason.harassment, "Warning note")
        }
        vm.onTimeoutIssued(issued)
        assertEquals(issued.id, vm.state.value.activeTimeout?.id)

        vm.rollbackContributions(
            window = ModerationRollbackWindow.ONE_DAY,
            note = "Vandalism cleanup",
            credential = IdentityCredential.Password("mock-pass"),
        )
        awaitUntil { !vm.state.value.isActionInProgress && vm.state.value.actionSuccess != null }
        assertTrue(vm.state.value.actionSuccess != null)

        vm.freezeUser(
            window = ModerationRollbackWindow.ONE_WEEK,
            duration = TimeoutDuration.sevenDays,
            reason = TimeoutReason.spam,
            note = "Spam rollback and freeze",
            credential = IdentityCredential.Password("mock-pass"),
        )
        awaitUntil { !vm.state.value.isActionInProgress && vm.state.value.actionSuccess != null }
        assertTrue(vm.state.value.actionSuccess != null)
    }
}
