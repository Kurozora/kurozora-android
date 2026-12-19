package app.kurozora.ui

import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.screens.main.MainScreen
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.shouldUseLightSystemBarIcons
import org.koin.core.context.GlobalContext

class MainActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = AppLocaleManager.readPersistedLanguageSetting(newBase)
        super.attachBaseContext(AppLocaleManager.applyLocaleToBaseContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val initialTheme = GlobalContext.getOrNull()
            ?.getOrNull<SettingsManager>()
            ?.restoreSelectedTheme()
            ?: KurozoraThemes.KurozoraDefault
        val initialBgColorInt = initialTheme.bgPrimary.toArgb()
        val useLightSystemBarIcons = shouldUseLightSystemBarIcons(initialTheme.bgPrimary)

        window.setBackgroundDrawable(ColorDrawable(initialBgColorInt))

        val systemBarStyle = if (useLightSystemBarIcons) {
            SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            )
        } else {
            SystemBarStyle.dark(
                scrim = Color.TRANSPARENT,
            )
        }
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            try {
                val splashView = splashViewProvider.view
                splashView.setBackgroundColor(initialBgColorInt)
                ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                    duration = SPLASH_EXIT_DURATION_MS
                    doOnEnd { splashViewProvider.remove() }
                    start()
                }
            } catch (_: Throwable) {
                splashViewProvider.remove()
            }
        }

        if (savedInstanceState == null) {
            dispatchDeepLinkIntent(intent)
        }
        setContent {
            MainScreen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchDeepLinkIntent(intent)
    }

    private fun dispatchDeepLinkIntent(incoming: Intent?) {
        if (incoming == null) return
        val bus = GlobalContext.getOrNull()?.get<DeepLinkBus>() ?: return
        val internalRoute = incoming.getStringExtra(EXTRA_DEEP_LINK_ROUTE)
        if (!internalRoute.isNullOrBlank()) {
            incoming.removeExtra(EXTRA_DEEP_LINK_ROUTE)
            if (isTrustedInternalRoute(internalRoute)) {
                bus.emitRoute(internalRoute)
            }
            return
        }
        if (incoming.action == Intent.ACTION_VIEW) {
            val rawUri = incoming.dataString
            if (!rawUri.isNullOrBlank()) {
                bus.emitUrl(rawUri)
            }
        }
    }

    companion object {
        const val EXTRA_DEEP_LINK_ROUTE = "app.kurozora.extra.DEEP_LINK_ROUTE"
        private const val SPLASH_EXIT_DURATION_MS = 180L

        fun isTrustedInternalRoute(route: String): Boolean =
            KurozoraDeepLinkParser.isTrustedInternalRoute(route)
    }
}
