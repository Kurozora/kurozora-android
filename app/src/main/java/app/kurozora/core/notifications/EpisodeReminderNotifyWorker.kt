package app.kurozora.core.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.settings.SharedPreferencesKeyValueStore
import app.kurozora.ui.MainActivity
import app.kurozora.ui.R
import org.koin.core.context.GlobalContext

/**
 * Stage-2 exact-window notification worker posting an episode broadcast reminder with an explicit
 * [MainActivity] deep-link [PendingIntent] targeting `/anime/{showId}`.
 */
class EpisodeReminderNotifyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val showId = inputData.getString(KEY_SHOW_ID)?.trim().orEmpty()
        val showTitle = inputData.getString(KEY_SHOW_TITLE)?.trim().orEmpty()
        val broadcastEpochSeconds = inputData.getLong(KEY_BROADCAST_EPOCH_SEC, 0L)
        val leadMinutes = inputData.getInt(KEY_LEAD_MINUTES, SettingsManager.DEFAULT_EPISODE_REMINDER_LEAD_MINUTES)
        val dedupeKey = inputData.getString(KEY_DEDUPE_KEY)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: EpisodeReminderPlanner.buildDedupeKey(showId, broadcastEpochSeconds)

        if (showId.isEmpty() || broadcastEpochSeconds <= 0L) {
            return Result.failure()
        }

        val settingsManager = GlobalContext.getOrNull()?.getOrNull<SettingsManager>()
            ?: SettingsManager(SharedPreferencesKeyValueStore(applicationContext))

        if (!settingsManager.isEpisodeReminderNotificationsEnabled()) {
            return Result.success()
        }

        val notificationManager = NotificationManagerCompat.from(applicationContext)
        if (!notificationManager.areNotificationsEnabled()) {
            return Result.success()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return Result.success()
            }
        }

        val nowEpochSeconds = System.currentTimeMillis() / 1_000L
        val alreadyNotified = settingsManager.pruneNotifiedBroadcastKeys(nowEpochSeconds)
        if (dedupeKey in alreadyNotified) {
            return Result.success()
        }

        settingsManager.markBroadcastNotified(dedupeKey, nowEpochSeconds)
        EpisodeNotificationChannel.ensureCreated(applicationContext)

        val route = "/anime/$showId"
        val notificationId = dedupeKey.hashCode()
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            action = "app.kurozora.notification.OPEN_ROUTE:$route:$broadcastEpochSeconds"
            putExtra(MainActivity.EXTRA_DEEP_LINK_ROUTE, route)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val displayTitle = showTitle.ifBlank { "Episode Reminder" }
        val body = EpisodeReminderPlanner.formatReminderNotificationBody(
            broadcastEpochSeconds = broadcastEpochSeconds,
            leadMinutes = leadMinutes,
        )

        val notification = NotificationCompat.Builder(
            applicationContext,
            EpisodeNotificationChannel.CHANNEL_EPISODE_REMINDERS,
        )
            .setSmallIcon(R.drawable.ic_stat_kurozora)
            .setContentTitle(displayTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            notificationManager.notify(notificationId, notification)
        }

        val remaining = (settingsManager.getScheduledReminderCount() - 1).coerceAtLeast(0)
        settingsManager.setScheduledReminderCount(remaining)
        return Result.success()
    }

    companion object {
        const val KEY_SHOW_ID = "show_id"
        const val KEY_SHOW_TITLE = "show_title"
        const val KEY_BROADCAST_EPOCH_SEC = "broadcast_epoch_sec"
        const val KEY_LEAD_MINUTES = "lead_minutes"
        const val KEY_DEDUPE_KEY = "dedupe_key"
    }
}
