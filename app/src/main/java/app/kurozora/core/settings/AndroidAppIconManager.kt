package app.kurozora.core.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Manages real Android home-screen / app-drawer launcher icon switching via
 * `<activity-alias>` components generated in `app/build.gradle.kts` (`LauncherAlias_<safeId>`).
 *
 * Always enables the target alias BEFORE disabling any previously active alias using
 * [PackageManager.DONT_KILL_APP] so Android never sees 0 enabled launcher entries.
 */
object AndroidAppIconManager {

    const val DEFAULT_ICON_ID = "default"

    @Volatile
    private var pendingIconId: String? = null

    @Volatile
    private var pendingAllSafeIds: List<String> = emptyList()

    fun aliasClassName(safeId: String): String = "app.kurozora.ui.LauncherAlias_$safeId"

    /**
     * Schedules a launcher `<activity-alias>` swap to be flushed when the app moves into the
     * background so changing app icons in-app never causes Android to immediately kill the
     * foreground activity.
     *
     * Returns `true` when a deferred icon swap was scheduled, or `false` if [targetSafeId] is
     * invalid or already the active launcher icon.
     */
    fun scheduleLauncherIconChange(
        targetSafeId: String,
        allSafeIds: List<String>,
        context: Context? = null,
    ): Boolean {
        if (targetSafeId !in allSafeIds) return false
        if (context != null && getActiveLauncherIconId(context, allSafeIds) == targetSafeId) {
            clearPendingLauncherIcon()
            return false
        }
        synchronized(this) {
            pendingIconId = targetSafeId
            pendingAllSafeIds = allSafeIds.toList()
        }
        return true
    }

    fun getPendingLauncherIconId(): String? = pendingIconId

    fun hasPendingLauncherIconChange(): Boolean = pendingIconId != null

    fun clearPendingLauncherIcon() {
        synchronized(this) {
            pendingIconId = null
            pendingAllSafeIds = emptyList()
        }
    }

    /**
     * Atomically consumes any scheduled launcher icon change and applies it via
     * [applyLauncherIcon]. Safe to invoke from background lifecycle callbacks or an explicit
     * user-confirmed "Apply Now" action.
     */
    fun applyPendingLauncherIcon(context: Context): Boolean {
        val (targetId, ids) = synchronized(this) {
            val id = pendingIconId ?: return false
            val all = pendingAllSafeIds
            pendingIconId = null
            pendingAllSafeIds = emptyList()
            id to all
        }
        return applyLauncherIcon(
            context = context.applicationContext,
            targetSafeId = targetId,
            allSafeIds = ids,
        )
    }

    fun getActiveLauncherIconId(context: Context, allSafeIds: List<String>): String = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        for (safeId in allSafeIds) {
            val component = ComponentName(pkg, aliasClassName(safeId))
            if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return@runCatching safeId
            }
        }
        val defaultComponent = ComponentName(pkg, aliasClassName(DEFAULT_ICON_ID))
        if (pm.getComponentEnabledSetting(defaultComponent) == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            return@runCatching DEFAULT_ICON_ID
        }
        DEFAULT_ICON_ID
    }.getOrDefault(DEFAULT_ICON_ID)

    fun applyLauncherIcon(
        context: Context,
        targetSafeId: String,
        allSafeIds: List<String>,
    ): Boolean = runCatching {
        if (targetSafeId !in allSafeIds) return@runCatching false

        val pm = context.packageManager
        val pkg = context.packageName
        val targetComponent = ComponentName(pkg, aliasClassName(targetSafeId))

        val currentlyEnabled = buildList {
            for (safeId in allSafeIds) {
                val component = ComponentName(pkg, aliasClassName(safeId))
                val state = pm.getComponentEnabledSetting(component)
                val isEffectivelyEnabled = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && safeId == DEFAULT_ICON_ID)
                if (isEffectivelyEnabled) {
                    add(safeId to component)
                }
            }
        }

        // No-op when the target alias is already the sole active launcher icon.
        if (currentlyEnabled.size == 1 && currentlyEnabled.first().first == targetSafeId) {
            return@runCatching true
        }

        // Enable target FIRST so Android never leaves the app with 0 launcher icons.
        pm.setComponentEnabledSetting(
            targetComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        // Then disable every other currently active alias.
        for ((safeId, component) in currentlyEnabled) {
            if (safeId != targetSafeId) {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        true
    }.getOrDefault(false)
}
