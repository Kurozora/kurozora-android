package app.kurozora.core.local.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.core.realtime.UserNotificationEvent
import kurozorakit.data.enums.UserNotificationType
import kotlin.math.roundToInt

/**
 * Moderation-relevant real-time events parsed from `notification.created` on `private-users.{id}`.
 */
enum class ModerationRealtimeEvent {
    TIMED_OUT,
    TIMEOUT_EXPIRED,
}

internal fun classifyModerationNotificationEvent(
    event: UserNotificationEvent.NotificationReceived,
): ModerationRealtimeEvent? {
    when (event.notification?.attributes?.type) {
        UserNotificationType.UserTimedOut -> return ModerationRealtimeEvent.TIMED_OUT
        UserNotificationType.UserTimeoutExpired -> return ModerationRealtimeEvent.TIMEOUT_EXPIRED
        else -> Unit
    }
    val raw = event.rawData?.lowercase().orEmpty()
    return when {
        "user-timeout-expired" in raw || "usertimeoutexpired" in raw ->
            ModerationRealtimeEvent.TIMEOUT_EXPIRED
        "user-timed-out" in raw || "usertimedout" in raw ->
            ModerationRealtimeEvent.TIMED_OUT
        else -> null
    }
}

/**
 * A change to the signed-in user's notifications, pushed on `private-users.{id}`.
 * The badge count is re-read from the server after each change, so these carry no ids.
 */
enum class NotificationRealtimeChange {
    /** A new notification arrived (any type, moderation included). */
    RECEIVED,

    /** Notifications were marked read or unread on another device or session. */
    READ_STATE_CHANGED,

    /** Notifications were deleted on another device or session. */
    DELETED,
}

internal fun classifyNotificationChange(event: UserNotificationEvent): NotificationRealtimeChange? = when (event) {
    is UserNotificationEvent.NotificationReceived -> NotificationRealtimeChange.RECEIVED
    is UserNotificationEvent.NotificationRead -> NotificationRealtimeChange.READ_STATE_CHANGED
    is UserNotificationEvent.NotificationDeleted -> NotificationRealtimeChange.DELETED
    else -> null
}

/**
 * Snapshot of an active server-side library import job reported via Laravel Reverb.
 */
data class LibraryImportProgress(
    val processedCount: Int,
    val totalCount: Int,
) {
    val fraction: Float
        get() = if (totalCount > 0) {
            (processedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Leak-free bridge connecting [KurozoraKit.webSocket] private user channel events
 * (`user.state.changed` and `library.import.progressed`) to [LibrarySyncEngine].
 *
 * - Automatically no-ops when running in Mock Mode (`kurozoraKit.mockState != null`).
 * - Cancels previous collectors and disconnects cleanly on account switches or [stop].
 * - Exposes pure-JVM entrypoints [onUserStateChanged] and [onImportProgressed] for unit tests.
 */
class LibraryRealtimeBridge(
    private val kurozoraKit: KurozoraKit,
    private val librarySyncEngine: LibrarySyncEngine,
    private val importClearDelayMs: Long = DEFAULT_IMPORT_CLEAR_DELAY_MS,
) {
    private val lock = Any()

    private val _importProgress = MutableStateFlow<LibraryImportProgress?>(null)
    val importProgress: StateFlow<LibraryImportProgress?> = _importProgress.asStateFlow()

    private val _moderationEvents = MutableSharedFlow<ModerationRealtimeEvent>(extraBufferCapacity = 8)
    val moderationEvents: SharedFlow<ModerationRealtimeEvent> = _moderationEvents.asSharedFlow()

    private val _notificationChanges = MutableSharedFlow<NotificationRealtimeChange>(extraBufferCapacity = 16)
    val notificationChanges: SharedFlow<NotificationRealtimeChange> = _notificationChanges.asSharedFlow()

    private var activeAccountId: String? = null
    private var activeScope: CoroutineScope? = null
    private var collectorJob: Job? = null
    private var importClearJob: Job? = null
    private var hasConnectedSocket: Boolean = false

    /**
     * Connects [KurozoraKit.webSocket] for [accountId] (subscribing to `private-users.{accountId}`)
     * and collects realtime library/user-state events within [scope].
     */
    fun start(scope: CoroutineScope, accountId: String) {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isEmpty()) {
            stop()
            return
        }
        if (kurozoraKit.mockState != null) {
            return
        }

        val previousCollector: Job?
        val previousClear: Job?
        synchronized(lock) {
            if (activeAccountId == cleanAccountId && collectorJob?.isActive == true) {
                return
            }
            previousCollector = collectorJob
            previousClear = importClearJob
            collectorJob = null
            importClearJob = null
            activeAccountId = cleanAccountId
            activeScope = scope
            _importProgress.value = null
        }

        previousCollector?.cancel()
        previousClear?.cancel()

        val ws = kurozoraKit.webSocket()
        synchronized(lock) {
            hasConnectedSocket = true
        }
        ws.connect(userId = cleanAccountId)

        val job = scope.launch {
            ws.notificationEvents.collect { event ->
                when (event) {
                    is UserNotificationEvent.UserStateChanged -> {
                        val version = event.stateVersion
                        if (version != null) {
                            onUserStateChanged(cleanAccountId, version)
                        } else {
                            librarySyncEngine.syncAll(
                                accountId = cleanAccountId,
                                forceOutbox = false,
                            )
                        }
                    }

                    is UserNotificationEvent.LibraryImportProgressed -> {
                        val (processed, total) = resolveImportCounts(event)
                        onImportProgressed(
                            processedCount = processed,
                            totalCount = total,
                            accountId = cleanAccountId,
                            scope = scope,
                        )
                    }

                    is UserNotificationEvent.NotificationReceived -> {
                        onNotificationReceived(event)
                    }

                    is UserNotificationEvent.NotificationRead,
                    is UserNotificationEvent.NotificationDeleted -> onNotificationEvent(event)
                }
            }
        }

        synchronized(lock) {
            if (activeAccountId == cleanAccountId) {
                collectorJob = job
            } else {
                job.cancel()
            }
        }
    }

    fun onNotificationReceived(event: UserNotificationEvent.NotificationReceived) {
        onNotificationEvent(event)
        val parsed = classifyModerationNotificationEvent(event) ?: return
        _moderationEvents.tryEmit(parsed)
    }

    /** Pure-JVM testable entrypoint for `notification.created/read/deleted` events. */
    fun onNotificationEvent(event: UserNotificationEvent) {
        val change = classifyNotificationChange(event) ?: return
        _notificationChanges.tryEmit(change)
    }

    internal fun classifyModerationEvent(
        event: UserNotificationEvent.NotificationReceived,
    ): ModerationRealtimeEvent? = classifyModerationNotificationEvent(event)

    /**
     * Cancels active collectors, resets import progress, and disconnects the WebSocket if connected.
     */
    fun stop() {
        val jobToCancel: Job?
        val clearToCancel: Job?
        val shouldDisconnect: Boolean
        synchronized(lock) {
            jobToCancel = collectorJob
            clearToCancel = importClearJob
            collectorJob = null
            importClearJob = null
            activeAccountId = null
            activeScope = null
            _importProgress.value = null
            shouldDisconnect = hasConnectedSocket
            hasConnectedSocket = false
        }
        jobToCancel?.cancel()
        clearToCancel?.cancel()
        if (shouldDisconnect && kurozoraKit.mockState == null) {
            runCatching { kurozoraKit.webSocket().disconnect() }
        }
    }

    /**
     * Forwards network connectivity transitions to the underlying [KKWebSocket] when active.
     */
    fun onConnectivityChanged(isOnline: Boolean) {
        val isConnected = synchronized(lock) { hasConnectedSocket }
        if (isConnected && kurozoraKit.mockState == null) {
            runCatching { kurozoraKit.webSocket().onConnectivityChanged(isOnline) }
        }
    }

    /**
     * Pure-JVM testable entrypoint for `user.state.changed` events.
     * Delegates to [LibrarySyncEngine.serverStateAdvanced] for echo suppression and delta sync.
     */
    suspend fun onUserStateChanged(
        accountId: String,
        stateVersion: Long,
    ): LibrarySyncResult? {
        val cleanId = accountId.trim()
        if (cleanId.isEmpty()) return null
        return librarySyncEngine.serverStateAdvanced(
            accountId = cleanId,
            incomingVersion = stateVersion,
        )
    }

    /**
     * Pure-JVM testable entrypoint for `library.import.progressed` events.
     * Updates [importProgress] and, once `processedCount >= totalCount && totalCount > 0`,
     * triggers a delta sync pass before clearing [importProgress] after a brief delay.
     */
    fun onImportProgressed(
        processedCount: Int,
        totalCount: Int,
        accountId: String? = null,
        scope: CoroutineScope? = null,
    ) {
        val safeTotal = totalCount.coerceAtLeast(0)
        val safeProcessed = if (safeTotal > 0) {
            processedCount.coerceIn(0, safeTotal)
        } else {
            processedCount.coerceAtLeast(0)
        }
        if (safeTotal <= 0 && safeProcessed <= 0) {
            _importProgress.value = null
            return
        }

        _importProgress.value = LibraryImportProgress(
            processedCount = safeProcessed,
            totalCount = safeTotal,
        )

        if (safeTotal > 0 && safeProcessed >= safeTotal) {
            val targetAccountId: String?
            val targetScope: CoroutineScope?
            val previousClear: Job?
            synchronized(lock) {
                targetAccountId = accountId?.trim()?.takeIf { it.isNotEmpty() } ?: activeAccountId
                targetScope = scope ?: activeScope
                previousClear = importClearJob
                importClearJob = null
            }
            previousClear?.cancel()

            if (targetAccountId != null && targetScope != null) {
                val clearJob = targetScope.launch {
                    librarySyncEngine.syncAll(
                        accountId = targetAccountId,
                        forceOutbox = false,
                    )
                    if (importClearDelayMs > 0L) {
                        delay(importClearDelayMs)
                    }
                    val currentActive = synchronized(lock) { activeAccountId }
                    if (currentActive == null || currentActive == targetAccountId) {
                        _importProgress.value = null
                    }
                }
                synchronized(lock) {
                    importClearJob = clearJob
                }
            }
        }
    }

    private fun resolveImportCounts(
        event: UserNotificationEvent.LibraryImportProgressed,
    ): Pair<Int, Int> {
        val processed = event.processedCount
        val total = event.totalCount
        if (processed != null && total != null) {
            return processed to total
        }
        if (event.status.equals("completed", ignoreCase = true)) {
            val resolvedTotal = (total ?: processed ?: 100).coerceAtLeast(1)
            return resolvedTotal to resolvedTotal
        }
        val normalizedFraction = when {
            event.progress > 1.0 -> (event.progress / 100.0).coerceIn(0.0, 1.0)
            else -> event.progress.coerceIn(0.0, 1.0)
        }
        return (normalizedFraction * 100.0).roundToInt().coerceIn(0, 100) to 100
    }

    companion object {
        const val DEFAULT_IMPORT_CLEAR_DELAY_MS = 2_500L
    }
}
