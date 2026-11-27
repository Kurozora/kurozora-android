package app.kurozora.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.ui.screens.main.MainScreen
import org.koin.core.context.GlobalContext

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = AppLocaleManager.readPersistedLanguageSetting(newBase)
        super.attachBaseContext(AppLocaleManager.applyLocaleToBaseContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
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

        fun isTrustedInternalRoute(route: String): Boolean =
            KurozoraDeepLinkParser.isTrustedInternalRoute(route)
    }
}
