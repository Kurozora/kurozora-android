package app.kurozora.core.i18n

import android.content.Context
import androidx.annotation.StringRes

/**
 * Resolves string resources in the language picked in Kurozora's settings for code that has no
 * Compose context, such as ViewModels building banner, status, and validation messages.
 */
fun interface AppStrings {
    fun get(@StringRes id: Int, vararg args: Any): String

    companion object {
        /**
         * Resource-free stand-in for pure-JVM unit tests, where Android resources can't load.
         * Returns `@string/<id>` followed by any arguments, so tests can compare against [get].
         */
        val ResourceIds: AppStrings = AppStrings { id, args ->
            if (args.isEmpty()) "@string/$id" else "@string/$id(${args.joinToString(", ")})"
        }
    }
}

/**
 * Production [AppStrings] that reads the persisted app language on every call, so messages follow
 * a language change made in Settings without restarting the app.
 */
class AndroidAppStrings(private val context: Context) : AppStrings {
    override fun get(@StringRes id: Int, vararg args: Any): String {
        val localized = AppLocaleManager.applyLocaleToBaseContext(
            context,
            AppLocaleManager.readPersistedLanguageSetting(context),
        )
        return localized.getString(id, *args)
    }
}
