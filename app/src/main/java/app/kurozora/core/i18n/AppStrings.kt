package app.kurozora.core.i18n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Resolves string resources in the language picked in Kurozora's settings for code that has no
 * Compose context, such as ViewModels building banner, status, and validation messages.
 */
fun interface AppStrings {
    fun get(@StringRes id: Int, vararg args: Any): String

    /** Plural-aware lookup; the default suits the resource-free test stand-in. */
    fun quantity(@PluralsRes id: Int, quantity: Int, vararg args: Any): String =
        if (args.isEmpty()) "@plurals/$id[$quantity]" else "@plurals/$id[$quantity](${args.joinToString(", ")})"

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
    override fun get(@StringRes id: Int, vararg args: Any): String =
        localizedContext().getString(id, *args)

    override fun quantity(@PluralsRes id: Int, quantity: Int, vararg args: Any): String =
        localizedContext().resources.getQuantityString(id, quantity, *args)

    private fun localizedContext(): Context = AppLocaleManager.applyLocaleToBaseContext(
        context,
        AppLocaleManager.readPersistedLanguageSetting(context),
    )
}
