package app.kurozora.core.local.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import app.kurozora.core.settings.AccountManager
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

/**
 * One-shot WorkManager worker flushing pending [app.kurozora.core.local.outbox.LibraryOutbox]
 * operations and pulling library deltas once connectivity is available.
 *
 * Intentionally runs as standard background work (never expedited / no foreground service).
 */
class OutboxFlushWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val accountManager = koin.getOrNull<AccountManager>() ?: return Result.retry()
        val librarySyncEngine = koin.getOrNull<LibrarySyncEngine>() ?: return Result.retry()

        val accountId = accountManager.activeAccount.value?.id?.takeIf { it.isNotBlank() }
            ?: return Result.success()

        val syncResult = librarySyncEngine.syncAll(
            accountId = accountId,
            forceOutbox = false,
        )

        if (syncResult.abortedAccountMismatch || syncResult.pausedForAuth) {
            return Result.success()
        }

        val throttledUntil = syncResult.throttledUntilEpochMs
        if (throttledUntil != null) {
            val delaySeconds = ((throttledUntil - System.currentTimeMillis()) / 1000L)
                .coerceAtLeast(1L)
            LibraryBackgroundSyncScheduler.scheduleOutboxFlush(
                context = applicationContext,
                delaySeconds = delaySeconds,
            )
            return Result.success()
        }

        return if (!syncResult.pausedForAuth && syncResult.remainingOutboxCount > 0) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}

/**
 * Periodic WorkManager worker refreshing the active user's local library cache every 6 hours.
 *
 * Intentionally runs as standard background work (never expedited / no foreground service).
 */
class LibraryRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val accountManager = koin.getOrNull<AccountManager>() ?: return Result.retry()
        val librarySyncEngine = koin.getOrNull<LibrarySyncEngine>() ?: return Result.retry()

        val accountId = accountManager.activeAccount.value?.id?.takeIf { it.isNotBlank() }
            ?: return Result.success()

        val syncResult = librarySyncEngine.syncAll(
            accountId = accountId,
            forceOutbox = false,
        )

        if (syncResult.abortedAccountMismatch || syncResult.pausedForAuth) {
            return Result.success()
        }

        val throttledUntil = syncResult.throttledUntilEpochMs
        if (throttledUntil != null) {
            val delaySeconds = ((throttledUntil - System.currentTimeMillis()) / 1000L)
                .coerceAtLeast(1L)
            LibraryBackgroundSyncScheduler.scheduleOutboxFlush(
                context = applicationContext,
                delaySeconds = delaySeconds,
            )
            return Result.success()
        }

        return if (!syncResult.succeeded && syncResult.remainingOutboxCount > 0) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}

/**
 * Schedules and cancels WorkManager background sync tasks for [LibrarySyncEngine].
 *
 * Never uses `setExpedited` or foreground services, honoring the manifest's `FOREGROUND_SERVICE`
 * removal policy.
 */
object LibraryBackgroundSyncScheduler {
    const val OUTBOX_FLUSH_WORK_NAME = "kurozora_library_outbox_flush"
    const val PERIODIC_REFRESH_WORK_NAME = "kurozora_library_periodic_refresh"
    const val SYNC_WORK_TAG = "kurozora_library_sync"

    fun scheduleOutboxFlush(
        context: Context,
        delaySeconds: Long = 0L,
    ) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val requestBuilder = OneTimeWorkRequestBuilder<OutboxFlushWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS,
                )
                .addTag(SYNC_WORK_TAG)

            if (delaySeconds > 0L) {
                requestBuilder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            }

            val policy = if (delaySeconds == 0L) {
                ExistingWorkPolicy.KEEP
            } else {
                ExistingWorkPolicy.REPLACE
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                OUTBOX_FLUSH_WORK_NAME,
                policy,
                requestBuilder.build(),
            )
        }
    }

    fun schedulePeriodicRefresh(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<LibraryRefreshWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS,
                )
                .addTag(SYNC_WORK_TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_REFRESH_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }

    fun cancelAll(context: Context) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(OUTBOX_FLUSH_WORK_NAME)
            workManager.cancelUniqueWork(PERIODIC_REFRESH_WORK_NAME)
            workManager.cancelAllWorkByTag(SYNC_WORK_TAG)
        }
    }
}
