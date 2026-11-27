package app.kurozora.core.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages real Android home-screen / app-drawer launcher icon switching via
 * `<activity-alias>` components generated in `app/build.gradle.kts` (`LauncherAlias_<safeId>`).
 *
 * Always enables the target alias BEFORE disabling any previously active alias using
 * [PackageManager.DONT_KILL_APP] so Android never sees 0 enabled launcher entries.
 * Persists pending launcher icon changes in [SettingsManager] so they survive Process Death,
 * and supports one-shot background-apply suppression while external pickers or share sheets are open.
 */
object AndroidAppIconManager {

    const val DEFAULT_ICON_ID = "default"

    @Volatile
    private var pendingIconId: String? = null

    @Volatile
    private var pendingAllSafeIds: List<String> = emptyList()

    @Volatile
    private var persistedSettingsManager: SettingsManager? = null

    @Volatile
    private var defaultAllSafeIds: List<String> = emptyList()

    private val suppressNextBackgroundApplyFlag = AtomicBoolean(false)

    fun aliasClassName(safeId: String): String = "app.kurozora.ui.LauncherAlias_$safeId"

    /**
     * Attaches root-level [SettingsManager] persistence and restores any pending launcher icon
     * swap persisted before Process Death.
     */
    fun attachPersistence(
        settingsManager: SettingsManager,
        allSafeIds: List<String>,
    ) {
        synchronized(this) {
            persistedSettingsManager = settingsManager
            defaultAllSafeIds = allSafeIds.toList()
            if (pendingIconId == null) {
                val restored = settingsManager.getPendingLauncherIconId()
                if (!restored.isNullOrBlank() && restored in allSafeIds) {
                    pendingIconId = restored
                    pendingAllSafeIds = allSafeIds.toList()
                }
            }
        }
    }

    internal fun resetForTesting() {
        synchronized(this) {
            pendingIconId = null
            pendingAllSafeIds = emptyList()
            persistedSettingsManager = null
            defaultAllSafeIds = emptyList()
            suppressNextBackgroundApplyFlag.set(false)
        }
    }

    /**
     * Suppresses the next background-exit [applyPendingLauncherIcon] flush so launching external
     * pickers (`OpenDocument`, `GetContent`, `CreateDocument`) or share/browser sheets never kills
     * the activity before the user returns.
     */
    fun suppressNextBackgroundApply() {
        suppressNextBackgroundApplyFlag.set(true)
    }

    /**
     * Clears any active background-apply suppression once the host Activity resumes.
     */
    fun consumeSuppressionOnResume() {
        suppressNextBackgroundApplyFlag.set(false)
    }

    fun isBackgroundApplySuppressed(): Boolean = suppressNextBackgroundApplyFlag.get()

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
        settingsManager: SettingsManager? = null,
    ): Boolean {
        if (targetSafeId !in allSafeIds) return false
        if (context != null && getActiveLauncherIconId(context, allSafeIds) == targetSafeId) {
            clearPendingLauncherIcon(settingsManager)
            return false
        }
        synchronized(this) {
            if (settingsManager != null) {
                persistedSettingsManager = settingsManager
            }
            pendingIconId = targetSafeId
            pendingAllSafeIds = allSafeIds.toList()
            (settingsManager ?: persistedSettingsManager)?.setPendingLauncherIconId(targetSafeId)
        }
        return true
    }

    fun getPendingLauncherIconId(settingsManager: SettingsManager? = null): String? = synchronized(this) {
        pendingIconId ?: (settingsManager ?: persistedSettingsManager)?.getPendingLauncherIconId()
    }

    fun hasPendingLauncherIconChange(settingsManager: SettingsManager? = null): Boolean =
        getPendingLauncherIconId(settingsManager) != null

    fun clearPendingLauncherIcon(settingsManager: SettingsManager? = null) {
        synchronized(this) {
            pendingIconId = null
            pendingAllSafeIds = emptyList()
            (settingsManager ?: persistedSettingsManager)?.setPendingLauncherIconId(null)
        }
    }

    /**
     * Atomically consumes any scheduled launcher icon change and applies it via
     * [applyLauncherIcon]. Safe to invoke from background lifecycle callbacks or an explicit
     * user-confirmed "Apply Now" action.
     *
     * When [ignoreSuppression] is `false` (background lifecycle flush) and
     * [suppressNextBackgroundApply] is active, this is a no-op that preserves the pending icon
     * until a subsequent real background exit.
     */
    fun applyPendingLauncherIcon(
        context: Context,
        ignoreSuppression: Boolean = false,
    ): Boolean {
        if (!ignoreSuppression && suppressNextBackgroundApplyFlag.get()) {
            return false
        }
        val (targetId, ids) = synchronized(this) {
            val id = pendingIconId ?: persistedSettingsManager?.getPendingLauncherIconId() ?: return false
            val all = pendingAllSafeIds.ifEmpty { defaultAllSafeIds }
            if (all.isEmpty()) return false
            pendingIconId = null
            pendingAllSafeIds = emptyList()
            persistedSettingsManager?.setPendingLauncherIconId(null)
            id to all
        }
        if (ignoreSuppression) {
            suppressNextBackgroundApplyFlag.set(false)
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
