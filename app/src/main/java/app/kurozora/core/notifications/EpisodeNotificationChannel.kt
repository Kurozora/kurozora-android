package app.kurozora.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import app.kurozora.core.i18n.AndroidAppStrings
import app.kurozora.ui.R

/**
 * Manages the Android notification channel for Episode Broadcast Reminders.
 * Safe to call idempotently from [app.kurozora.KurozoraApplication.onCreate] and workers.
 */
object EpisodeNotificationChannel {
    const val CHANNEL_EPISODE_REMINDERS = "kurozora_episode_reminders"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // Re-registering an existing channel only refreshes its name and description, so this
        // keeps the system settings label in the language picked in Kurozora.
        val strings = AndroidAppStrings(context)
        val channel = NotificationChannel(
            CHANNEL_EPISODE_REMINDERS,
            strings.get(R.string.notification_channel_reminders_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = strings.get(R.string.notification_channel_reminders_description)
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }
}
