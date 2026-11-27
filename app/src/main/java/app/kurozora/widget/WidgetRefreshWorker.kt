package app.kurozora.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.kurozora.core.config.AppConfig
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.theme.KurozoraColorTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.data.models.show.Show
import kurozorakit.shared.KurozoraError
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kurozorakit.shared.Result as KitResult

/**
 * Background [CoroutineWorker] refreshing the local [WidgetSnapshotStore] for [KurozoraScheduleWidget].
 *
 * Guest-safe: fetches public `/v1/schedule` for all users and ONLY calls `/v1/me/reminders` or
 * `/v1/me/library` when `accountManager.hasActiveSession() || appConfig.useMockKit` is true.
 */
class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val kurozoraKit = koin.getOrNull<KurozoraKit>() ?: return Result.retry()
        val accountManager = koin.getOrNull<AccountManager>()
        val settingsManager = koin.getOrNull<SettingsManager>()
        val appConfig = koin.getOrNull<AppConfig>()

        val nowEpochMs = System.currentTimeMillis()
        val today = LocalDate.now(ZoneId.systemDefault())
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val dateLabel = today.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))

        val scheduleResult = kurozoraKit.schedule().getSchedule(
            type = KKScheduleType.shows,
            date = todayIso,
        )
        val todayShows: List<Show> = when (scheduleResult) {
            is KitResult.Success -> scheduleResult.data.data
                .flatMap { it.relationships.shows?.data.orEmpty() }
                .distinctBy { it.id }
            is KitResult.Error -> {
                if (scheduleResult.error is KurozoraError.NetworkError || scheduleResult.error is KurozoraError.OfflineError) {
                    return Result.retry()
                }
                emptyList()
            }
        }

        val isAuthenticated = (accountManager?.hasActiveSession() == true) || (appConfig?.useMockKit == true)
        var upNextShows: List<Show> = emptyList()
        if (isAuthenticated) {
            when (val remRes = kurozoraKit.user().getMyReminders(KKLibrary.Kind.SHOWS, next = null, limit = 25)) {
                is KitResult.Success -> {
                    upNextShows = remRes.data.data.shows.orEmpty()
                }
                is KitResult.Error -> Unit
            }
            if (upNextShows.isEmpty()) {
                when (
                    val libRes = kurozoraKit.user().getMyLibrary(
                        libraryKind = KKLibrary.Kind.SHOWS,
                        libraryStatus = KKLibrary.Status.INPROGRESS,
                        sortType = KKLibrary.SortType.NONE,
                        sortOption = null,
                        next = null,
                        limit = 15,
                    )
                ) {
                    is KitResult.Success -> {
                        upNextShows = libRes.data.data.shows.orEmpty()
                    }
                    is KitResult.Error -> Unit
                }
            }
        }

        val store = WidgetSnapshotStore(applicationContext)
        val activeTheme = settingsManager?.restoreSelectedTheme()
        if (activeTheme != null) {
            store.updateThemePalette(activeTheme)
        }
        store.updateTodaySchedule(
            shows = todayShows,
            dateIso = todayIso,
            dateLabel = dateLabel,
            nowEpochMs = nowEpochMs,
        )
        store.updateUpNextReminders(
            shows = upNextShows,
            isAuthenticated = isAuthenticated,
            nowEpochMs = nowEpochMs,
        )

        WidgetSyncBridge.pushWidgetUiUpdate(applicationContext)
        return Result.success()
    }
}

/**
 * Safe bridge connecting ViewModels, [app.kurozora.ui.state.KurozoraAppState], and [app.kurozora.KurozoraApplication]
 * to [WidgetSnapshotStore] & [WidgetRefreshWorker] without breaking pure-JVM unit tests where no
 * Android [Context] or Koin runtime is active.
 */
object WidgetSyncBridge {
    const val PERIODIC_WIDGET_WORK_NAME = "kurozora_widget_refresh"
    const val IMMEDIATE_WIDGET_WORK_NAME = "kurozora_widget_refresh_immediate"

    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun resolveAndroidContext(): Context? = runCatching {
        GlobalContext.getOrNull()?.getOrNull<Context>()
    }.getOrNull()

    fun schedulePeriodicWidgetRefresh(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(4, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WIDGET_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }

    fun triggerImmediateWidgetRefresh(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WIDGET_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    suspend fun pushWidgetUiUpdate(context: Context) {
        runCatching {
            KurozoraScheduleWidget().updateAll(context)
        }
    }

    fun onTodayScheduleLoaded(
        shows: List<Show>,
        dateIso: String,
        dateLabel: String,
    ) {
        val context = resolveAndroidContext() ?: return
        bridgeScope.launch {
            runCatching {
                WidgetSnapshotStore(context).updateTodaySchedule(
                    shows = shows,
                    dateIso = dateIso,
                    dateLabel = dateLabel,
                    nowEpochMs = System.currentTimeMillis(),
                )
                pushWidgetUiUpdate(context)
            }
        }
    }

    fun onRemindersLoaded(
        shows: List<Show>,
        isAuthenticated: Boolean,
        contextOverride: Context? = null,
    ) {
        val context = contextOverride ?: resolveAndroidContext() ?: return
        bridgeScope.launch {
            runCatching {
                WidgetSnapshotStore(context).updateUpNextReminders(
                    shows = shows,
                    isAuthenticated = isAuthenticated,
                    nowEpochMs = System.currentTimeMillis(),
                )
                pushWidgetUiUpdate(context)
            }
        }
    }

    fun onThemeChanged(
        tokens: KurozoraColorTokens,
        contextOverride: Context? = null,
    ) {
        val context = contextOverride ?: resolveAndroidContext() ?: return
        bridgeScope.launch {
            runCatching {
                WidgetSnapshotStore(context).updateThemePalette(tokens)
                pushWidgetUiUpdate(context)
            }
        }
    }
}
