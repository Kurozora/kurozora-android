package app.kurozora

import app.kurozora.core.local.sync.NotificationRealtimeChange
import app.kurozora.core.local.sync.classifyNotificationChange
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.core.realtime.UserNotificationEvent
import kurozorakit.data.enums.ReadStatus
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.shared.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The unread badge follows every realtime notification change, not only moderation ones. */
class NotificationBadgeRealtimeTest {

    private fun unread(id: String) = UserNotification(
        id = id,
        type = "user-notifications",
        href = "/v1/me/notifications/$id",
        attributes = UserNotification.Attributes(
            type = UserNotificationType.NewFollower,
            isRead = false,
            payload = UserNotification.Payload(),
            description = "Someone followed you.",
        ),
    )

    private suspend fun serverUnreadCount(kit: KurozoraKit): Int {
        val result = kit.user().getMyNotifications()
        check(result is Result.Success)
        return result.data.data.count { it.attributes.readStatus != ReadStatus.read }
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(15L)
        }
    }

    @Test
    fun everyNotificationEventMapsToABadgeChange() {
        assertEquals(
            NotificationRealtimeChange.RECEIVED,
            classifyNotificationChange(UserNotificationEvent.NotificationReceived(null, "n-1", null)),
        )
        assertEquals(
            NotificationRealtimeChange.READ_STATE_CHANGED,
            classifyNotificationChange(UserNotificationEvent.NotificationRead(listOf("n-1"))),
        )
        assertEquals(
            NotificationRealtimeChange.DELETED,
            classifyNotificationChange(UserNotificationEvent.NotificationDeleted(emptyList(), clearAll = true)),
        )
        assertNull(classifyNotificationChange(UserNotificationEvent.UserStateChanged(stateVersion = 3L)))
    }

    @Test
    fun realtimeChangesShowAtOnceThenSettleOnTheServerCount() = runBlocking {
        val kit = KurozoraKit.mock()
        val appState = KurozoraAppState(kurozoraKit = kit, scope = this)
        appState.applyAuthenticatedUser(kit.mockState!!.currentUser())

        appState.refreshUnreadNotificationsCount()
        val base = serverUnreadCount(kit)
        assertEquals(base, appState.unreadNotificationsCount)

        // Two notifications land on the server but only one event reaches us: the badge bumps
        // right away, and the debounced re-read settles on the real count.
        kit.mockState!!.withLock { notifications += listOf(unread("rt-1"), unread("rt-2")) }
        appState.onNotificationRealtimeChange(NotificationRealtimeChange.RECEIVED)
        assertEquals(base + 1, appState.unreadNotificationsCount)
        assertEquals(1, appState.notificationsRevision)
        awaitUntil { appState.unreadNotificationsCount == base + 2 }

        // Everything deleted on another device: the badge clears without a local action.
        kit.mockState!!.withLock { notifications.clear() }
        appState.onNotificationRealtimeChange(NotificationRealtimeChange.DELETED)
        assertEquals(2, appState.notificationsRevision)
        awaitUntil { appState.unreadNotificationsCount == 0 }
    }

    @Test
    fun guestsIgnoreRealtimeNotificationChanges() = runBlocking {
        val kit = KurozoraKit.mock()
        val appState = KurozoraAppState(kurozoraKit = kit, scope = this)

        appState.onNotificationRealtimeChange(NotificationRealtimeChange.RECEIVED)
        appState.scheduleUnreadCountRefresh(delayMs = 0L)

        assertEquals(0, appState.unreadNotificationsCount)
        assertEquals(0, appState.notificationsRevision)
    }
}
