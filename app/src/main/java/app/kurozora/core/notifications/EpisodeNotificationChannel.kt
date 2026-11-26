package app.kurozora.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Manages the Android notification channel for Episode Broadcast Reminders.
 * Safe to call idempotently from [app.kurozora.KurozoraApplication.onCreate] and workers.
 */
object EpisodeNotificationChannel {
    const val CHANNEL_EPISODE_REMINDERS = "kurozora_episode_reminders"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_EPISODE_REMINDERS)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_EPISODE_REMINDERS,
            "Episode Broadcast Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts when your reminded anime episodes are about to air."
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }
}
