package app.kurozora.core.offline

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared singleton bridging `MainViewModel`'s offline queue drain engine with:
 * - `SettingsViewModel` / `DataStorageSettingsSubScreen` ("Sync Now" manual trigger + live syncing state)
 * - Open read ViewModels (`Library`, `Favorite`, `Reminder`, `Schedule`, `Profile`, `Explore`) so they
 *   can silently refresh after queued offline actions finish syncing.
 */
class OfflineSyncCoordinator {
    private val _syncCompletedEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val syncCompletedEvents: SharedFlow<Int> = _syncCompletedEvents.asSharedFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    @Volatile
    private var drainHandler: (suspend () -> Int)? = null

    fun registerDrainHandler(handler: suspend () -> Int) {
        drainHandler = handler
    }

    fun clearDrainHandler(handler: (suspend () -> Int)? = null) {
        if (handler == null || drainHandler === handler) {
            drainHandler = null
        }
    }

    fun setSyncing(syncing: Boolean) {
        _isSyncing.value = syncing
    }

    fun notifySyncCompleted(syncedCount: Int) {
        _syncCompletedEvents.tryEmit(syncedCount)
    }

    /**
     * Triggers an immediate manual drain via the registered handler (typically `MainViewModel.drainOfflineQueue`).
     * Returns the number of successfully synced actions.
     */
    suspend fun requestSyncNow(): Int = drainHandler?.invoke() ?: 0
}
