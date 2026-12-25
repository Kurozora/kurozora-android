package app.kurozora.ui.screens.main

import app.kurozora.core.billing.BillingCoordinator
import app.kurozora.core.billing.SyncReason
import app.kurozora.ui.R
import app.kurozora.core.i18n.AndroidAppStrings
import app.kurozora.core.i18n.AppStrings
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.auth.AppLockManager
import app.kurozora.core.config.AppConfig
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.i18n.LocalizedActivityContextWrapper
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.local.sync.LibraryBackgroundSyncScheduler
import app.kurozora.core.local.sync.LibraryRealtimeBridge
import app.kurozora.core.local.sync.LibrarySyncEngine
import app.kurozora.core.media.SongAudioPlayerManager
import app.kurozora.core.media.SongLinkResolver
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.DeepLinkRequest
import app.kurozora.core.navigation.DeepLinkResolver
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.components.AppStatusBar
import app.kurozora.ui.components.AppStatusBarItem
import app.kurozora.ui.components.AppStatusBarKind
import app.kurozora.ui.components.LocalHapticsEnabled
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.LocalTranslationTargetLanguage
import app.kurozora.ui.components.LocalTranslationWifiOnly
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.components.resolveStatusBarColors
import app.kurozora.ui.components.security.AppLockOverlay
import org.koin.core.context.GlobalContext
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.navigation.AppNavHost
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraSystemBarAppearance
import app.kurozora.ui.theme.KurozoraTheme
import app.kurozora.ui.theme.LocalKurozoraColors
import app.kurozora.widget.WidgetSyncBridge
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.shared.Result
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/**
 * `MainViewModel` matching `kurozora-android` guest-safe startup:
 * - Only syncs `/v1/me/...` when `AccountManager.activeAccount` has a valid session token (or in Mock Mode).
 * - Observes `ConnectivityObserver` and drains `OfflineActionQueue` when reconnecting.
 */
class MainViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager,
    private val connectivityObserver: ConnectivityObserver,
    private val offlineActionQueue: OfflineActionQueue,
    private val userActionHandler: UserActionHandler,
    val topBannerState: TopBannerState,
    appConfig: AppConfig,
    private val settingsManager: SettingsManager? = null,
    val deepLinkBus: DeepLinkBus = DeepLinkBus(),
    private val deepLinkResolver: DeepLinkResolver = DeepLinkResolver(kurozoraKit),
    private val songAudioPlayerManager: SongAudioPlayerManager? = null,
    val offlineSyncCoordinator: OfflineSyncCoordinator = OfflineSyncCoordinator(),
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val libraryStore: LibraryStore? = null,
    private val watchedEpisodesStore: WatchedEpisodesStore? = null,
    private val librarySyncEngine: LibrarySyncEngine? = null,
    private val libraryRealtimeBridge: LibraryRealtimeBridge? = null,
    private val appContext: Context? = null,
    /** Hydrates the local stores off Main; tests pass their own dispatcher. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val strings: AppStrings = appContext?.let { AndroidAppStrings(it) } ?: AppStrings.ResourceIds

    val appState = KurozoraAppState(
        initialAuthenticated = appConfig.useMockKit || accountManager.hasActiveSession(),
        kurozoraKit = kurozoraKit,
        userActionHandler = userActionHandler,
        accountManager = accountManager,
        appConfig = appConfig,
        scope = viewModelScope,
        settingsManager = settingsManager,
        songAudioPlayerManager = songAudioPlayerManager,
        localSnapshotCache = localSnapshotCache,
        offlineActionQueue = offlineActionQueue,
        strings = strings,
    )

    val syncCompletedEvents: SharedFlow<Int>
        get() = offlineSyncCoordinator.syncCompletedEvents

    private val drainMutex = Mutex()
    private val drainCallback: suspend () -> Int = { drainOfflineQueue(showBackOnlineIfEmpty = false) }
    private var accountLocalSyncJob: Job? = null

    private val _seenOnboarding = MutableStateFlow(true)
    val seenOnboarding: StateFlow<Boolean> = _seenOnboarding.asStateFlow()

    init {
        offlineSyncCoordinator.registerDrainHandler(drainCallback)
        if (appState.isAuthenticated && appState.hasActiveSessionToken()) {
            viewModelScope.launch {
                appState.syncAuthenticatedUserFromKit()
            }
        }
        observeLocalLibraryOverlays()
        observeLocalWatchedEpisodes()
        observeAccountChanges()
        observeSessionExpiry()
        observeConnectivity()
        observeAudioPlayback()
    }

    private fun observeSessionExpiry() {
        viewModelScope.launch {
            accountManager.sessionExpiredEvents.collect {
                if (appState.isAuthenticated) {
                    appState.clearLocalSessionState()
                    settingsManager?.setActiveScope(SettingsManager.GUEST_SCOPE)
                    appState.reloadPreferencesFromSettings()
                    appState.resetNavigationForSessionChange()
                    appState.presentAlert(
                        title = strings.get(R.string.session_expired_title),
                        message = strings.get(R.string.session_expired_message),
                    )
                    appState.navigate("/sign-in")
                }
            }
        }
    }

    private fun resolveActiveAccountId(): String? =
        accountManager.activeAccount.value
            ?.takeIf { it.token.isNotBlank() || appState.isMockKitMode }
            ?.id
            ?.takeIf { it.isNotBlank() }

    private fun observeLocalLibraryOverlays() {
        val store = libraryStore ?: return
        viewModelScope.launch {
            store.overlayCache.collect { overlays ->
                val activeAccountId = resolveActiveAccountId() ?: return@collect
                appState.syncFromLocalLibraryOverlays(activeAccountId, overlays)
            }
        }
    }

    private fun observeLocalWatchedEpisodes() {
        val store = watchedEpisodesStore ?: return
        viewModelScope.launch {
            store.watchedMap.collect { watchedMap ->
                val activeAccountId = resolveActiveAccountId() ?: return@collect
                appState.syncFromLocalWatchedEpisodes(activeAccountId, watchedMap)
            }
        }
    }

    private fun observeAudioPlayback() {
        val manager = songAudioPlayerManager ?: return
        viewModelScope.launch {
            manager.state.collect { audioState ->
                appState.syncAudioPlaybackState(audioState)
            }
        }
    }

    override fun onCleared() {
        offlineSyncCoordinator.clearDrainHandler(drainCallback)
        accountLocalSyncJob?.cancel()
        libraryRealtimeBridge?.stop()
        songAudioPlayerManager?.stop()
        super.onCleared()
    }

    private fun observeAccountChanges() {
        var lastObservedScope = SettingsManager.scopeForAccount(
            accountManager.activeAccount.value
                ?.takeIf { it.token.isNotBlank() || appState.isMockKitMode }
                ?.id
        )
        var lastLocalAccountId: String? = null
        viewModelScope.launch {
            accountManager.activeAccount.collect { account ->
                offlineActionQueue.refreshPendingCount()
                val validAccount = account?.takeIf { it.token.isNotBlank() || appState.isMockKitMode }
                val activeAccountId = validAccount?.id?.takeIf { it.isNotBlank() }
                val nextScope = SettingsManager.scopeForAccount(validAccount?.id)
                val scopeChanged = nextScope != lastObservedScope
                if (validAccount == null && !appState.isMockKitMode) {
                    appState.clearLocalSessionState()
                } else if (account != null) {
                    val switchingBetweenUsers = appState.currentUserId.isNotBlank() && account.id != appState.currentUserId
                    if (switchingBetweenUsers) {
                        appState.clearUserMutationCaches()
                    }
                    appState.isAuthenticated = true
                    appState.currentUserId = account.id
                    if (switchingBetweenUsers) {
                        appState.currentUser = null
                        appState.currentUserHandle = account.username
                        appState.currentUserDisplayName = account.username.ifBlank { "Guest" }
                        appState.currentUserEmail = ""
                        appState.currentUserBio = ""
                    } else if (account.username.isNotBlank() && appState.currentUserDisplayName == "Guest") {
                        appState.currentUserDisplayName = account.username
                    }
                    accountManager.currentUser.value?.takeIf { it.id == account.id }?.let { user ->
                        appState.currentUser = user
                        appState.currentUserHandle = user.attributes.slug.ifBlank { user.attributes.username }
                        appState.currentUserDisplayName = user.attributes.username
                        if (!user.attributes.email.isNullOrBlank()) {
                            appState.currentUserEmail = user.attributes.email.orEmpty()
                        }
                        appState.currentUserBio = user.attributes.biography.orEmpty()
                    }
                }
                if (scopeChanged) {
                    lastObservedScope = nextScope
                    settingsManager?.setActiveScopeForAccount(validAccount?.id)
                    appState.reloadPreferencesFromSettings()
                }
                if (activeAccountId != lastLocalAccountId) {
                    val previousLocalAccountId = lastLocalAccountId
                    lastLocalAccountId = activeAccountId
                    accountLocalSyncJob?.cancel()
                    accountLocalSyncJob = null
                    previousLocalAccountId?.let { librarySyncEngine?.cancelForAccount(it) }
                    libraryRealtimeBridge?.stop()
                    if (activeAccountId != null) {
                        libraryRealtimeBridge?.start(viewModelScope, activeAccountId)
                        appContext?.let { LibraryBackgroundSyncScheduler.schedulePeriodicRefresh(it) }
                        accountLocalSyncJob = viewModelScope.launch {
                            withContext(ioDispatcher) {
                                libraryStore?.hydrateAccount(activeAccountId)
                                watchedEpisodesStore?.hydrateAccount(activeAccountId)
                            }
                            if (resolveActiveAccountId() == activeAccountId) {
                                libraryStore?.let { store ->
                                    appState.syncFromLocalLibraryOverlays(activeAccountId, store.overlayCache.value)
                                }
                                watchedEpisodesStore?.let { store ->
                                    appState.syncFromLocalWatchedEpisodes(activeAccountId, store.watchedMap.value)
                                }
                                librarySyncEngine?.syncAll(activeAccountId, forceOutbox = false)
                            }
                        }
                    } else {
                        appContext?.let { LibraryBackgroundSyncScheduler.cancelAll(it) }
                    }
                }
            }
        }
    }

    private fun observeConnectivity() {
        var wasOffline = false
        var isFirstEmission = true
        viewModelScope.launch {
            connectivityObserver.status.collect { status ->
                libraryRealtimeBridge?.onConnectivityChanged(status == ConnectivityStatus.Online)
                when (status) {
                    ConnectivityStatus.Offline -> {
                        wasOffline = true
                        isFirstEmission = false
                        topBannerState.showOffline()
                    }
                    ConnectivityStatus.Online -> {
                        if (wasOffline) {
                            wasOffline = false
                            isFirstEmission = false
                            drainOfflineQueue(showBackOnlineIfEmpty = true)
                        } else if (isFirstEmission) {
                            isFirstEmission = false
                            if (offlineActionQueue.load().isNotEmpty()) {
                                drainOfflineQueue(showBackOnlineIfEmpty = false)
                            } else {
                                topBannerState.dismiss()
                            }
                        } else if (offlineActionQueue.load().isNotEmpty()) {
                            drainOfflineQueue(showBackOnlineIfEmpty = false)
                        } else {
                            topBannerState.dismiss()
                        }
                    }
                }
            }
        }
    }

    /**
     * Replays all pending local library outbox mutations via [LibrarySyncEngine] and any remaining
     * [OfflineActionQueue] mutations guarded by [drainMutex]:
     * - Never double-enqueues (`enqueueOnFailure = false`).
     * - Replays all `itemIds` on `LibraryUpdate` and supports `EpisodeWatchToggle`.
     * - Increments and persists `attempts + 1` on failures, dropping actions after [OfflineActionQueue.MAX_ATTEMPTS].
     * - Drives [topBannerState] (`showSyncing` -> `showSuccess` / partial pending info),
     *   syncs user state, and emits [syncCompletedEvents] so open ViewModels refresh silently.
     */
    suspend fun drainOfflineQueue(showBackOnlineIfEmpty: Boolean = true): Int = drainMutex.withLock {
        val activeAccountId = resolveActiveAccountId()
        val pending = offlineActionQueue.load()
        if (pending.isEmpty() && (activeAccountId == null || librarySyncEngine == null)) {
            if (showBackOnlineIfEmpty) {
                topBannerState.showBackOnline(pendingCount = 0, duration = 3.seconds)
            }
            return@withLock 0
        }

        offlineSyncCoordinator.setSyncing(true)
        if (pending.isNotEmpty()) {
            topBannerState.showSyncingCount(pending.size)
        }

        val remaining = mutableListOf<QueuedAction>()
        var localSentCount = 0
        var localRemainingCount = 0
        var legacySyncedCount = 0

        try {
            if (activeAccountId != null && librarySyncEngine != null) {
                val localResult = librarySyncEngine.syncAll(
                    accountId = activeAccountId,
                    forceOutbox = true,
                )
                localSentCount = localResult.sentOutboxCount
                localRemainingCount = localResult.remainingOutboxCount
            }

            if (pending.isNotEmpty()) {
                for (action in pending) {
                    val result: Result<*> = when (action) {
                        is QueuedAction.LibraryUpdate -> {
                            val kind = runCatching { KKLibrary.Kind.valueOf(action.kind) }.getOrDefault(KKLibrary.Kind.SHOWS)
                            val status = runCatching { KKLibrary.Status.valueOf(action.status) }.getOrDefault(KKLibrary.Status.PLANNING)
                            val ids = action.itemIds.filter { it.isNotBlank() }.distinct()
                            if (ids.isEmpty()) {
                                legacySyncedCount++
                                continue
                            }
                            userActionHandler.updateLibraryStatusBatch(
                                itemIds = ids,
                                newStatus = status,
                                kind = kind,
                                enqueueOnFailure = false,
                            )
                        }
                        is QueuedAction.FavoriteToggle -> {
                            val kind = runCatching { KKLibrary.Kind.valueOf(action.kind) }.getOrDefault(KKLibrary.Kind.SHOWS)
                            userActionHandler.updateFavorite(
                                itemId = action.itemId,
                                kind = kind,
                                isFavorited = action.isFavorited,
                                enqueueOnFailure = false,
                            )
                        }
                        is QueuedAction.ReminderToggle -> {
                            val kind = runCatching { KKLibrary.Kind.valueOf(action.kind) }.getOrDefault(KKLibrary.Kind.SHOWS)
                            userActionHandler.updateReminder(
                                itemId = action.itemId,
                                kind = kind,
                                isReminded = action.isReminded,
                                enqueueOnFailure = false,
                            )
                        }
                        is QueuedAction.EpisodeWatchToggle -> {
                            userActionHandler.toggleEpisodeWatched(
                                episodeId = action.episodeId,
                                desiredWatched = action.watched,
                                enqueueOnFailure = false,
                            )
                        }
                        is QueuedAction.Follow -> userActionHandler.toggleFollow(
                            userId = action.userId,
                            enqueueOnFailure = false,
                        )
                        is QueuedAction.Block -> userActionHandler.toggleBlock(
                            userId = action.userId,
                            enqueueOnFailure = false,
                        )
                    }

                    if (result is Result.Error) {
                        val updated = action.withAttempts(action.attempts + 1)
                        if (updated.attempts < OfflineActionQueue.MAX_ATTEMPTS) {
                            remaining += updated
                        }
                    } else {
                        legacySyncedCount++
                    }
                }

                offlineActionQueue.save(remaining)
            }

            val totalSyncedCount = localSentCount + legacySyncedCount
            val totalRemainingCount = localRemainingCount + remaining.size

            when {
                totalSyncedCount > 0 && totalRemainingCount == 0 -> {
                    topBannerState.showSyncedCount(
                        count = totalSyncedCount,
                        duration = 3.seconds,
                    )
                }
                totalRemainingCount > 0 -> {
                    topBannerState.showBackOnline(
                        pendingCount = totalRemainingCount,
                        duration = 3.seconds,
                    )
                }
                pending.isNotEmpty() -> {
                    topBannerState.showSyncedCount(
                        count = 0,
                        duration = 3.seconds,
                    )
                }
                showBackOnlineIfEmpty -> {
                    topBannerState.showBackOnline(
                        pendingCount = 0,
                        duration = 3.seconds,
                    )
                }
            }

            if (totalSyncedCount > 0) {
                appState.syncAuthenticatedUserFromKit()
                offlineSyncCoordinator.notifySyncCompleted(totalSyncedCount)
            }

            totalSyncedCount
        } finally {
            offlineSyncCoordinator.setSyncing(false)
        }
    }

    fun markOnboardingSeen() {
        _seenOnboarding.value = true
    }

    suspend fun handleDeepLink(request: DeepLinkRequest) {
        try {
            val resolvedRoute = deepLinkResolver.resolve(request)
            if (!resolvedRoute.isNullOrBlank()) {
                appState.navigate(resolvedRoute)
            }
        } finally {
            deepLinkBus.consume(request)
        }
    }
}

@Composable
fun MainScreen(
    viewModel: MainViewModel = kurozoraViewModel()
) {
    val seenOnboarding by viewModel.seenOnboarding.collectAsState()
    val appState = viewModel.appState
    val activeStatusBarItem by viewModel.topBannerState.activeItem.collectAsState()
    val pendingDeepLink by viewModel.deepLinkBus.pending.collectAsState()

    // Persist active route & back-stack across Android Process Death while keeping external deep links dominant.
    var savedNavHistory by rememberSaveable(
        stateSaver = listSaver(
            save = { it },
            restore = { it },
        )
    ) {
        mutableStateOf(appState.navigationHistorySnapshot())
    }
    remember(appState) {
        val restoredLast = savedNavHistory.lastOrNull()
        if (appState.currentRoute == "/" && !restoredLast.isNullOrBlank() &&
            (restoredLast != "/" || savedNavHistory.size > 1)
        ) {
            appState.restoreNavigationState(restoredLast, savedNavHistory)
        }
        true
    }
    val currentNavHistory = appState.navigationHistorySnapshot()
    LaunchedEffect(appState.currentRoute, currentNavHistory) {
        savedNavHistory = currentNavHistory
    }

    LaunchedEffect(pendingDeepLink?.requestId) {
        val request = pendingDeepLink ?: return@LaunchedEffect
        viewModel.handleDeepLink(request)
    }

    val baseContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Creating the coordinator starts per-account purchase syncing (docs/play-billing-plan.md §6.2).
    val billingCoordinator = remember { GlobalContext.getOrNull()?.getOrNull<BillingCoordinator>() }
    val billingScope = rememberCoroutineScope()
    LaunchedEffect(billingCoordinator, appState) {
        // Entitlements only come from the backend: reload /v1/me after it granted a purchase.
        billingCoordinator?.entitlementsChanged?.collect { appState.syncAuthenticatedUserFromKit() }
    }
    DisposableEffect(lifecycleOwner, appState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appState.syncPendingLauncherIconState()
                // Realtime events are missed while the socket is down in the background.
                appState.scheduleUnreadCountRefresh(delayMs = 0L)
                // Purchases may have completed while away (pending payment approved, app killed mid-purchase).
                billingCoordinator?.let { billingScope.launch { it.sync(SyncReason.APP_RESUMED) } }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var previousSyncedScope by remember { mutableStateOf(appState.activeSettingsScope) }
    LaunchedEffect(appState.activeSettingsScope) {
        if (previousSyncedScope == appState.activeSettingsScope) return@LaunchedEffect
        previousSyncedScope = appState.activeSettingsScope
        AppLocaleManager.syncSystemAppLocales(baseContext, appState.appLanguageCode)
        AndroidAppIconManager.scheduleLauncherIconChange(
            targetSafeId = appState.selectedAppIcon.id,
            allSafeIds = UiCatalogData.appIcons.map { it.id },
            context = baseContext,
        )
        appState.syncPendingLauncherIconState()
        WidgetSyncBridge.onThemeChanged(appState.currentTheme, contextOverride = baseContext)
        if (appState.isAuthenticated || appState.isMockKitMode) {
            EpisodeReminderScheduler.syncPeriodicSchedule(
                baseContext,
                enabled = appState.episodeReminderNotificationsEnabled,
            )
            if (appState.episodeReminderNotificationsEnabled) {
                EpisodeReminderScheduler.triggerImmediateSync(baseContext)
            }
            WidgetSyncBridge.triggerImmediateWidgetRefresh(baseContext)
        } else {
            EpisodeReminderScheduler.cancelAllEpisodeReminders(baseContext)
            WidgetSyncBridge.onRemindersLoaded(emptyList(), isAuthenticated = false)
        }
    }

    val externalLaunchScope = rememberCoroutineScope()
    DisposableEffect(appState, baseContext) {
        val launcher: (kurozorakit.data.models.song.Song, app.kurozora.core.media.MusicStreamingService) -> Unit = { song, preferred ->
            externalLaunchScope.launch {
                val resolvedService = ExternalLinkUtils.resolvePreferredStreamingService(song, preferred)
                val url = SongLinkResolver.shared.resolveServiceUrl(song, resolvedService)
                if (!ExternalLinkUtils.openExternalUrl(baseContext, url)) {
                    appState.presentAlert(resolvedService.displayName, url)
                }
            }
        }
        appState.externalSongLauncher = launcher
        onDispose {
            if (appState.externalSongLauncher === launcher) {
                appState.externalSongLauncher = null
            }
        }
    }
    val baseConfiguration = LocalConfiguration.current
    val systemLocale = remember(baseConfiguration) { AppLocaleManager.getSystemLocale() }
    val effectiveLang = appState.effectiveLanguageCode(systemLocale)
    val translationTargetLang = AppLocaleManager.resolveTranslationTargetLanguageCode(
        settingCode = appState.appLanguageCode,
        systemLocale = systemLocale,
    )

    val localizedEnvironment = remember(effectiveLang, baseConfiguration, baseContext) {
        val targetLocale = Locale.forLanguageTag(effectiveLang)
        Locale.setDefault(targetLocale)
        val localizedConfig = Configuration(baseConfiguration).apply {
            setLocale(targetLocale)
            setLayoutDirection(targetLocale)
        }
        val localizedContext = baseContext.createConfigurationContext(localizedConfig)
        val wrappedContext = LocalizedActivityContextWrapper(
            base = baseContext,
            localizedResources = localizedContext.resources,
            localizedAssets = localizedContext.assets,
        )
        val layoutDirection = if (localizedConfig.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            LayoutDirection.Rtl
        } else {
            LayoutDirection.Ltr
        }
        Triple(localizedConfig, localizedContext.resources, wrappedContext to layoutDirection)
    }

    val localizedConfig = localizedEnvironment.first
    val localizedResources = localizedEnvironment.second
    val (wrappedContext, layoutDirection) = localizedEnvironment.third

    SideEffect {
        val targetViewDirection = if (layoutDirection == LayoutDirection.Rtl) {
            View.LAYOUT_DIRECTION_RTL
        } else {
            View.LAYOUT_DIRECTION_LTR
        }
        baseContext.findHostActivity()?.window?.decorView?.let { decor ->
            if (decor.layoutDirection != targetViewDirection) {
                decor.layoutDirection = targetViewDirection
            }
        }
    }

    val appLockManager = remember {
        GlobalContext.getOrNull()?.getOrNull<AppLockManager>()
    }
    val isAppLocked by (appLockManager?.isLocked ?: remember { MutableStateFlow(false) }).collectAsState()
    val appLockLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(appLockLifecycleOwner, appLockManager) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> appLockManager?.onAppBackgrounded()
                Lifecycle.Event.ON_START -> appLockManager?.onAppForegrounded()
                else -> Unit
            }
        }
        appLockLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { appLockLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CompositionLocalProvider(
        LocalConfiguration provides localizedConfig,
        LocalResources provides localizedResources,
        LocalContext provides wrappedContext,
        LocalLayoutDirection provides layoutDirection,
        LocalHapticsEnabled provides appState.hapticsEnabled,
        LocalTranslationTargetLanguage provides translationTargetLang,
        LocalTranslationWifiOnly provides appState.translationWifiOnly,
        LocalTopBannerState provides viewModel.topBannerState,
    ) {
        KurozoraTheme(tokens = appState.currentTheme) {
            val colors = LocalKurozoraColors.current
            val (targetStatusBarColor, _) = resolveStatusBarColors(
                item = activeStatusBarItem,
                defaultThemeColors = colors,
            )
            val animatedStatusBarColor by animateColorAsState(
                targetValue = targetStatusBarColor,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                label = "systemStatusBarColor",
            )

            KurozoraSystemBarAppearance(
                statusBarColor = animatedStatusBarColor,
                navigationBarColor = colors.bgPrimary,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.bgPrimary)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bgPrimary)
                ) {
                    // 1. Synced Android System Status Bar Scrim (seamlessly matches AppStatusBar or bgPrimary)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(animatedStatusBarColor)
                            .windowInsetsTopHeight(WindowInsets.statusBars)
                    )

                    // 2. Smoothly Expanding/Collapsing Push-Down AppStatusBar
                    AppStatusBar(state = viewModel.topBannerState)

                    // 3. Main App Content (slides smoothly down/up with zero overlap)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                            .consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
                    ) {
                        if (!seenOnboarding) {
                            app.kurozora.ui.screens.welcome.WelcomeScreen(
                                pageSlug = "welcome",
                                appState = appState
                            )
                        } else {
                            AppNavHost(appState = appState)
                        }
                    }

                    // 4. Bottom System Navigation Bar / IME Scrim (edge-to-edge safe with keyboard resize)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bgPrimary)
                            .windowInsetsBottomHeight(WindowInsets.navigationBars.union(WindowInsets.ime))
                    )
                }

                if (isAppLocked) {
                    AppLockOverlay(
                        onUnlocked = { appLockManager?.unlock() },
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
