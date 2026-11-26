package app.kurozora.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.kurozora.core.config.AppConfig
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.widget.WidgetSnapshotStore
import app.kurozora.widget.WidgetSyncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.show.Show
import kurozorakit.shared.KurozoraError
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit
import kurozorakit.shared.Result as KitResult

/**
 * Stage-1 periodic/on-demand worker fetching up to 2 pages of reminded shows, updating the Glance
 * widget's `upNextReminders`, pruning expired dedupe keys, canceling stale notifications, and
 * scheduling unique [EpisodeReminderNotifyWorker] jobs for broadcasts within the next 24 hours.
 */
class ReminderSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val settingsManager = koin.getOrNull<SettingsManager>() ?: return Result.retry()
        val accountManager = koin.getOrNull<AccountManager>()
        val appConfig = koin.getOrNull<AppConfig>()
        val kurozoraKit = koin.getOrNull<KurozoraKit>() ?: return Result.retry()

        val workManager = WorkManager.getInstance(applicationContext)

        if (!settingsManager.isEpisodeReminderNotificationsEnabled()) {
            workManager.cancelAllWorkByTag(EpisodeReminderScheduler.EPISODE_NOTIFY_WORK_TAG)
            settingsManager.setScheduledReminderCount(0)
            return Result.success()
        }

        val hasSession = (accountManager?.hasActiveSession() == true) || (appConfig?.useMockKit == true)
        if (!hasSession) {
            workManager.cancelAllWorkByTag(EpisodeReminderScheduler.EPISODE_NOTIFY_WORK_TAG)
            settingsManager.setScheduledReminderCount(0)
            return Result.success()
        }

        val remindedShows = mutableListOf<Show>()
        var nextUrl: String? = null
        for (page in 0 until MAX_REMINDER_PAGES) {
            when (
                val res = kurozoraKit.user().getMyReminders(
                    libraryKind = KKLibrary.Kind.SHOWS,
                    next = nextUrl,
                    limit = PAGE_LIMIT,
                )
            ) {
                is KitResult.Success -> {
                    remindedShows += res.data.data.shows.orEmpty()
                    nextUrl = res.data.next?.takeIf { it.isNotBlank() }
                    if (nextUrl == null) break
                }
                is KitResult.Error -> {
                    if (page == 0) {
                        return if (res.error is KurozoraError.AuthenticationError) {
                            settingsManager.setScheduledReminderCount(0)
                            Result.success()
                        } else {
                            Result.retry()
                        }
                    }
                    break
                }
            }
        }

        val distinctShows = remindedShows.distinctBy { it.id }
        val nowEpochMs = System.currentTimeMillis()
        val nowEpochSeconds = nowEpochMs / 1_000L

        // Synergy: keep Glance widget's Up Next Reminders fresh on every reminder sync
        runCatching {
            WidgetSnapshotStore(applicationContext).updateUpNextReminders(
                shows = distinctShows,
                isAuthenticated = true,
                nowEpochMs = nowEpochMs,
            )
            WidgetSyncBridge.pushWidgetUiUpdate(applicationContext)
        }

        val alreadyNotifiedKeys = settingsManager.pruneNotifiedBroadcastKeys(nowEpochSeconds)
        val leadMinutes = settingsManager.getEpisodeReminderLeadMinutes()
        val planned = EpisodeReminderPlanner.planUpcomingReminders(
            shows = distinctShows,
            nowEpochMs = nowEpochMs,
            leadMinutes = leadMinutes,
            alreadyNotifiedKeys = alreadyNotifiedKeys,
        )

        val plannedWorkNames = planned
            .map { EpisodeReminderScheduler.notifyWorkName(it.showId, it.broadcastEpochSeconds) }
            .toSet()

        // Cancel any previously scheduled episode alert whose show/broadcast is no longer planned
        cancelStalePlannedWork(workManager, plannedWorkNames)

        planned.forEach { plan ->
            val workName = EpisodeReminderScheduler.notifyWorkName(plan.showId, plan.broadcastEpochSeconds)
            val inputData = workDataOf(
                EpisodeReminderNotifyWorker.KEY_SHOW_ID to plan.showId,
                EpisodeReminderNotifyWorker.KEY_SHOW_TITLE to plan.showTitle,
                EpisodeReminderNotifyWorker.KEY_BROADCAST_EPOCH_SEC to plan.broadcastEpochSeconds,
                EpisodeReminderNotifyWorker.KEY_LEAD_MINUTES to plan.leadMinutes,
                EpisodeReminderNotifyWorker.KEY_DEDUPE_KEY to plan.dedupeKey,
            )
            val request = OneTimeWorkRequestBuilder<EpisodeReminderNotifyWorker>()
                .setInitialDelay(plan.triggerDelayMs, TimeUnit.MILLISECONDS)
                .setInputData(inputData)
                .addTag(EpisodeReminderScheduler.EPISODE_NOTIFY_WORK_TAG)
                .addTag(workName)
                .build()

            workManager.enqueueUniqueWork(
                workName,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        settingsManager.setScheduledReminderCount(planned.size)
        return Result.success()
    }

    private suspend fun cancelStalePlannedWork(
        workManager: WorkManager,
        activeWorkNames: Set<String>,
    ) {
        if (activeWorkNames.isEmpty()) {
            workManager.cancelAllWorkByTag(EpisodeReminderScheduler.EPISODE_NOTIFY_WORK_TAG)
            return
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val infos = workManager.getWorkInfosByTag(EpisodeReminderScheduler.EPISODE_NOTIFY_WORK_TAG).get()
                infos.forEach { info ->
                    val isPending = info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED
                    if (isPending && info.tags.none { it in activeWorkNames }) {
                        workManager.cancelWorkById(info.id)
                    }
                }
            }
        }
    }

    companion object {
        private const val MAX_REMINDER_PAGES = 2
        private const val PAGE_LIMIT = 50
    }
}
