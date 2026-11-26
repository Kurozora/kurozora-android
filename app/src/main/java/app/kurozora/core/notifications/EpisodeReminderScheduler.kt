package app.kurozora.core.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.kurozora.core.settings.SettingsManager
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

/**
 * Schedules and cancels the two-stage battery-friendly WorkManager reminder pipeline:
 * 1. Periodic [ReminderSyncWorker] (every 6 hours, connected + battery not low)
 * 2. One-shot [EpisodeReminderNotifyWorker] alerts tagged with [EPISODE_NOTIFY_WORK_TAG]
 */
object EpisodeReminderScheduler {
    const val PERIODIC_SYNC_WORK_NAME = "kurozora_reminder_sync"
    const val IMMEDIATE_SYNC_WORK_NAME = "kurozora_reminder_sync_immediate"
    const val EPISODE_NOTIFY_WORK_TAG = "kurozora_episode_notify"

    fun notifyWorkName(showId: String, broadcastEpochSeconds: Long): String =
        "kurozora_ep_notify_${showId}_${broadcastEpochSeconds}"

    fun syncPeriodicSchedule(context: Context, enabled: Boolean) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                cancelAllEpisodeReminders(context)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<ReminderSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                PERIODIC_SYNC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }

    fun triggerImmediateSync(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<ReminderSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_SYNC_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    fun cancelAllEpisodeReminders(context: Context) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(PERIODIC_SYNC_WORK_NAME)
            workManager.cancelUniqueWork(IMMEDIATE_SYNC_WORK_NAME)
            workManager.cancelAllWorkByTag(EPISODE_NOTIFY_WORK_TAG)
        }
    }

    /**
     * Safe ViewModel-friendly hook that triggers an immediate reminder sync when running on Android
     * with Koin active AND Episode Broadcast Reminders enabled. Clean no-op in pure-JVM unit tests.
     */
    fun triggerImmediateSyncIfEnabledFromKoin() {
        runCatching {
            val koin = GlobalContext.getOrNull() ?: return
            val context = koin.getOrNull<Context>() ?: return
            val settingsManager = koin.getOrNull<SettingsManager>() ?: return
            if (settingsManager.isEpisodeReminderNotificationsEnabled()) {
                triggerImmediateSync(context)
            }
        }
    }
}
