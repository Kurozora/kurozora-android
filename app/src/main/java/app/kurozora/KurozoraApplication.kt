package app.kurozora

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import app.kurozora.core.notifications.EpisodeNotificationChannel
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.di.appModule
import app.kurozora.widget.WidgetSyncBridge
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import org.koin.android.ext.android.getKoin
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

/**
 * Application entry point initializing Koin DI, warming up [KurozoraKit], and configuring
 * Coil 3's [SingletonImageLoader] with Ktor3 network fetcher + disk/memory caches
 * (matching `kurozora-android`'s `KurozoraApp`).
 */
class KurozoraApplication : Application(), SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) {
                    startedActivities++
                }
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) {
                    startedActivities = (startedActivities - 1).coerceAtLeast(0)
                    if (startedActivities == 0 && !activity.isChangingConfigurations) {
                        AndroidAppIconManager.applyPendingLauncherIcon(applicationContext)
                    }
                }
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )
        startKoin {
            androidContext(this@KurozoraApplication)
            modules(appModule)
        }
        EpisodeNotificationChannel.ensureCreated(this)
        // Warm up KurozoraKit singleton and schedule background workers off the main thread.
        appScope.launch {
            getKoin().get<KurozoraKit>()
            val settingsManager = getKoin().get<SettingsManager>()
            if (settingsManager.isEpisodeReminderNotificationsEnabled()) {
                EpisodeReminderScheduler.syncPeriodicSchedule(this@KurozoraApplication, enabled = true)
            }
            WidgetSyncBridge.schedulePeriodicWidgetRefresh(this@KurozoraApplication)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val crossfadeEnabled = runCatching {
            getKoin().get<SettingsManager>().isImageCrossfadeEnabled()
        }.getOrDefault(true)

        return ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .crossfade(crossfadeEnabled)
            .build()
    }
}
