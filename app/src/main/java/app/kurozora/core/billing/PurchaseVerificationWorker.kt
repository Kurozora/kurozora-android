package app.kurozora.core.billing

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

/**
 * Retries backend verification for purchases that were paid but not confirmed (offline, 5xx, or
 * not yet acknowledged/consumed). Google refunds purchases that stay unacknowledged for 3 days,
 * so it keeps trying with exponential backoff (capped at 5 hours by WorkManager) until then.
 */
class PurchaseVerificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val coordinator = GlobalContext.getOrNull()?.getOrNull<BillingCoordinator>() ?: return Result.retry()
        val summary = coordinator.sync(SyncReason.BACKGROUND)
        return when {
            summary.skipped -> Result.success()
            summary.needsRetry && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "billing_purchase_verification"

        /** 30 s doubling to the 5 h cap: about 3 days of attempts. */
        const val MAX_ATTEMPTS = 24
    }
}

class WorkManagerVerificationScheduler(private val context: Context) : VerificationScheduler {

    override fun schedule() {
        val request = OneTimeWorkRequestBuilder<PurchaseVerificationWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // KEEP: a run already backing off must not restart its attempt count.
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(PurchaseVerificationWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(PurchaseVerificationWorker.UNIQUE_WORK_NAME)
    }
}
