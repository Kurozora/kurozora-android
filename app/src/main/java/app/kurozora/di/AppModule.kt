package app.kurozora.di

import app.kurozora.core.feed.drafts.FeedDraftStore
import app.kurozora.core.feed.mentions.KurozoraMentionSource
import app.kurozora.core.billing.FakeBillingGateway
import app.kurozora.core.billing.FakePurchaseVerifier
import app.kurozora.core.billing.PendingPurchaseStore
import app.kurozora.core.billing.PurchaseVerifier
import app.kurozora.core.billing.UnavailablePurchaseVerifier
import app.kurozora.core.billing.VerificationScheduler
import app.kurozora.core.billing.WorkManagerVerificationScheduler
import app.kurozora.core.billing.BillingGatewayFactory
import app.kurozora.core.billing.BillingAccount
import app.kurozora.core.billing.BillingCoordinator
import app.kurozora.core.billing.BillingGateway
import app.kurozora.core.i18n.AndroidAppStrings
import app.kurozora.core.i18n.AppStrings
import android.content.Context
import app.kurozora.AndroidPlatform
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.auth.AppLockManager
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.config.AppConfig
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.local.db.KurozoraLocalDatabase
import app.kurozora.core.local.db.LocalDatabaseGateway
import app.kurozora.core.local.db.RoomLocalDatabaseGateway
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.local.sync.LibraryBackgroundSyncScheduler
import app.kurozora.core.local.sync.LibraryRealtimeBridge
import app.kurozora.core.local.sync.LibrarySyncEngine
import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.media.AndroidMediaPlayerEngine
import app.kurozora.core.media.HttpUrlConnectionSongPreviewClient
import app.kurozora.core.media.PlatformAudioEngine
import app.kurozora.core.media.SongAudioPlayerManager
import app.kurozora.core.media.SongLinkResolver
import app.kurozora.core.media.SongPreviewHttpClient
import app.kurozora.core.media.SongPreviewResolver
import app.kurozora.core.navigation.DeepLinkBus
import app.kurozora.core.navigation.DeepLinkResolver
import app.kurozora.core.network.AndroidConnectivityObserver
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.offline.FileSnapshotStorage
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.SnapshotStorage
import app.kurozora.core.settings.AccountManager
import java.io.File
import app.kurozora.core.settings.KeyValueStore
import app.kurozora.core.settings.SecureAuthKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.feed.glyphs.RecentGlyphStore
import app.kurozora.core.settings.SharedPreferencesKeyValueStore
import app.kurozora.core.translation.MlKitOnDeviceTranslationBackend
import app.kurozora.core.translation.OnDeviceTranslationManager
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.components.TopBannerState
import app.kurozora.widget.WidgetSyncBridge
import app.kurozora.core.feed.gifs.FavoriteGifStore
import app.kurozora.ui.components.messages.FeedLinkPreviewResolver
import app.kurozora.ui.screens.airseason.AirSeasonViewModel
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.charts.ChartsViewModel
import app.kurozora.ui.screens.contribution.CommunityReviewViewModel
import app.kurozora.ui.screens.contribution.MyContributionsViewModel
import app.kurozora.ui.screens.contribution.editor.CatalogEditorViewModel
import app.kurozora.ui.screens.contribution.staff.DeletedEntriesViewModel
import app.kurozora.ui.screens.contribution.staff.EntryHistoryViewModel
import app.kurozora.ui.screens.contribution.staff.EntryLocksViewModel
import app.kurozora.ui.screens.contribution.staff.EntryRemovalViewModel
import app.kurozora.ui.screens.contribution.staff.EpisodeToolsViewModel
import app.kurozora.ui.screens.contribution.staff.ImporterSuggestionsViewModel
import app.kurozora.ui.screens.contribution.staff.RefreshSourcesViewModel
import app.kurozora.ui.screens.contribution.staff.RenumberEpisodesViewModel
import app.kurozora.ui.screens.contribution.staff.StaffReviewViewModel
import app.kurozora.ui.screens.detail.character.CharacterDetailViewModel
import app.kurozora.ui.screens.detail.episode.EpisodeDetailViewModel
import app.kurozora.ui.screens.detail.game.GameDetailViewModel
import app.kurozora.ui.screens.detail.literature.LiteratureDetailViewModel
import app.kurozora.ui.screens.detail.parentalguide.ParentsGuideViewModel
import app.kurozora.ui.screens.detail.person.PersonDetailViewModel
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.detail.show.ShowDetailViewModel
import app.kurozora.ui.screens.detail.song.SongDetailViewModel
import app.kurozora.ui.screens.detail.studio.StudioDetailViewModel
import app.kurozora.ui.screens.explore.ExploreViewModel
import app.kurozora.ui.screens.favorite.FavoriteViewModel
import app.kurozora.ui.screens.feed.FeedMessageSync
import app.kurozora.ui.screens.feed.FeedViewModel
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerViewModel
import app.kurozora.ui.screens.kotodama.KotodamaArchiveViewModel
import app.kurozora.ui.screens.kotodama.KotodamaGameViewModel
import app.kurozora.ui.screens.kotodama.KotodamaGuestTokenStore
import app.kurozora.ui.screens.kotodama.KotodamaHubViewModel
import app.kurozora.ui.screens.kotodama.KotodamaLeaderboardsViewModel
import app.kurozora.ui.screens.kotodama.KotodamaStatsViewModel
import app.kurozora.ui.screens.leaderboard.LeaderboardViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.list.ItemListViewModel
import app.kurozora.ui.screens.digest.DigestViewModel
import app.kurozora.ui.screens.upnext.UpNextViewModel
import app.kurozora.ui.screens.profile.settings.LibraryEmbedsViewModel
import app.kurozora.ui.screens.main.MainViewModel
import app.kurozora.ui.screens.notification.NotificationViewModel
import app.kurozora.ui.screens.profile.ProfileViewModel
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.profile.settings.BlockedAccountsViewModel
import app.kurozora.ui.screens.profile.settings.ChangePasswordViewModel
import app.kurozora.ui.screens.profile.settings.EmailVerificationViewModel
import app.kurozora.ui.screens.profile.settings.PasskeysSettingsViewModel
import app.kurozora.ui.screens.profile.settings.PersonalInformationViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.TwoFactorSettingsViewModel
import app.kurozora.ui.screens.profile.settings.family.FamilySettingsViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileAchievementsViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileFollowListViewModel
import app.kurozora.ui.screens.profile.subscreens.ProfileReviewsViewModel
import app.kurozora.ui.screens.recap.RecapItemViewModel
import app.kurozora.ui.screens.reminder.ReminderViewModel
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.screens.trailers.TrailersViewModel
import app.kurozora.ui.screens.welcome.WelcomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kurozorakit.api.AccountUser
import kurozorakit.api.Platform
import kurozorakit.api.TokenProvider
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.UserAgent
import kurozorakit.shared.logging.LogLevel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

/**
 * [TokenProvider] backed by [AccountManager], matching `kurozora-android`'s token persistence flow.
 */
class KurozoraTokenProvider(
    private val accountManager: AccountManager,
) : TokenProvider {
    override suspend fun saveToken(user: AccountUser) {
        accountManager.addAccount(user)
    }

    override suspend fun getToken(): String? = accountManager.activeAccount.value?.token
}

/**
 * Builds the [KurozoraKit] singleton from [AppConfig].
 *
 * - When `config.useMockKit == true` (default when `KUROZORA_API_KEY` is blank), uses
 *   `kurozorakit-android`'s built-in stateful offline mock engine across all repositories.
 * - When `config.useMockKit == false` (`KUROZORA_API_KEY` provided in `local.properties`),
 *   switches automatically to live `https://api.kurozora.app/v1` with connectivity gating
 *   and 401 session expiration handling.
 */
fun provideKurozoraKit(
    config: AppConfig,
    platform: Platform,
    tokenProvider: TokenProvider,
    accountManager: AccountManager,
    connectivityObserver: ConnectivityObserver,
    memoryBufferSink: SanitizingMemoryBufferSink,
    appContext: Context? = null,
): KurozoraKit {
    val defaultLogLevel = if (BuildConfig.DEBUG) LogLevel.INFO else LogLevel.WARN
    val builder = KurozoraKit.Builder()
        .platform(platform)
        .userAgent(
            UserAgent(
                appName = config.appName,
                appVersion = config.appVersion,
                appID = config.appId,
                platformName = platform.platform,
                platformVersion = platform.platformVersion,
            )
        )
        .tokenProvider(tokenProvider)
        .onSessionExpired {
            accountManager.logout()
            accountManager.notifySessionExpired()
            WidgetSyncBridge.onRemindersLoaded(
                shows = emptyList(),
                isAuthenticated = false,
                contextOverride = appContext,
            )
            appContext?.let {
                EpisodeReminderScheduler.cancelAllEpisodeReminders(it)
                LibraryBackgroundSyncScheduler.cancelAll(it)
            }
        }
        .consoleLogging(BuildConfig.DEBUG)
        .logLevel(defaultLogLevel)
        .customSink(memoryBufferSink)

    return if (config.useMockKit) {
        builder
            .mockMode(enabled = true) {
                latencyMs = 40L
                jitterMs = 15L
                requireAuthForMeEndpoints = false
            }
            .build()
    } else {
        builder
            .apiEndpoint(config.apiEndpoint)
            .apiKey(config.apiKey)
            .isOnline { connectivityObserver.status.value == ConnectivityStatus.Online }
            .build()
    }
}

val appModule = module {
    // Core SDK & Platform Infrastructure
    single { AppConfig() }
    // Store billing: Google Play in the "play" flavor, unavailable in "foss" (F-Droid), in-memory in mock mode.
    single<BillingGateway> {
        if (get<AppConfig>().useMockKit) FakeBillingGateway() else BillingGatewayFactory.create(androidContext())
    }
    // Until the SDK can verify Play purchases (plan §4, S1), live builds sell nothing.
    single<PurchaseVerifier> {
        if (get<AppConfig>().useMockKit) FakePurchaseVerifier(get<BillingGateway>() as? FakeBillingGateway) else UnavailablePurchaseVerifier()
    }
    single { PendingPurchaseStore(get()) }
    single<VerificationScheduler> { WorkManagerVerificationScheduler(androidContext()) }
    single {
        val accountManager = get<AccountManager>()
        BillingCoordinator(
            gateway = get(),
            verifier = get(),
            pendingStore = get(),
            scheduler = get(),
            accounts = combine(accountManager.activeAccount, accountManager.currentUser) { active, user ->
                val uuid = user?.uuid?.takeIf { it.isNotBlank() }
                if (active == null || active.token.isBlank() || uuid == null) null else BillingAccount(active.id, uuid)
            },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
    single<KeyValueStore> { SharedPreferencesKeyValueStore(androidContext()) }
    single {
        SettingsManager(
            rootStore = get(),
            authStore = SecureAuthKeyValueStore(androidContext()),
        )
    }
    single<SnapshotStorage> { FileSnapshotStorage(File(androidContext().filesDir, "offline_snapshots")) }
    single { LocalSnapshotCache(get()) }
    single { OfflineSyncCoordinator() }
    single {
        AccountManager(get(), get()).also { manager ->
            val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            manager.setOnAccountRemovedListener { removedId ->
                val cleanId = removedId.trim()
                if (cleanId.isNotEmpty()) {
                    cleanupScope.launch {
                        runCatching { get<LibrarySyncEngine>().cancelForAccount(cleanId) }
                        runCatching { get<LibraryOutbox>().clearAccount(cleanId) }
                        runCatching { get<LibraryStore>().clearAccount(cleanId) }
                        runCatching { get<WatchedEpisodesStore>().clearAccount(cleanId) }
                        // Play keeps the purchases; they are picked up again on the next sign-in.
                        runCatching { get<PendingPurchaseStore>().retainTokens(cleanId, emptySet()) }
                    }
                }
            }
        }
    }
    single<TokenProvider> { KurozoraTokenProvider(get()) }
    single<ConnectivityObserver> { AndroidConnectivityObserver(androidContext()) }
    single { OfflineActionQueue(get()) }
    single {
        SanitizingMemoryBufferSink(
            capacity = 500,
            minLogLevel = if (BuildConfig.DEBUG) LogLevel.INFO else LogLevel.WARN,
        )
    }
    single<Platform> { AndroidPlatform() }
    single<PasskeyCredentialClient> { AndroidPasskeyCredentialClient() }
    single<AppStrings> { AndroidAppStrings(androidContext()) }
    single { AppLockManager(get()) }

    single {
        provideKurozoraKit(
            config = get(),
            platform = get(),
            tokenProvider = get(),
            accountManager = get(),
            connectivityObserver = get(),
            memoryBufferSink = get(),
            appContext = androidContext(),
        )
    }

    single { ItemBatchFetcher(get()) }
    single { KurozoraLocalDatabase.create(androidContext()) }
    single<LocalDatabaseGateway> { RoomLocalDatabaseGateway(get()) }
    single { LibraryStore(get()) }
    single { WatchedEpisodesStore(get()) }
    single {
        LibraryOutbox(
            kurozoraKit = get(),
            gateway = get(),
            libraryStore = get(),
            watchedEpisodesStore = get(),
            activeAccountIdProvider = { get<AccountManager>().activeAccount.value?.id },
            onOperationsEnqueued = { LibraryBackgroundSyncScheduler.scheduleOutboxFlush(androidContext()) },
        )
    }
    single {
        LibrarySyncEngine(
            kurozoraKit = get(),
            gateway = get(),
            libraryStore = get(),
            outbox = get(),
            activeAccountIdProvider = { get<AccountManager>().activeAccount.value?.id },
            strings = get(),
        )
    }
    single { LibraryRealtimeBridge(get(), get()) }
    single {
        UserActionHandler(
            kurozoraKit = get(),
            offlineActionQueue = get(),
            libraryOutbox = get(),
            libraryStore = get(),
            watchedEpisodesStore = get(),
            activeAccountIdProvider = { get<AccountManager>().activeAccount.value?.id },
        )
    }
    single { TopBannerState() }
    single { DeepLinkBus() }
    single { DeepLinkResolver(get()) }
    single { FeedLinkPreviewResolver(get()) }
    single {
        val settings = get<SettingsManager>()
        FavoriteGifStore(settings::getFeedFavoriteGifs, settings::setFeedFavoriteGifs)
    }
    single { FeedComposerEvents() }
    single { FeedMessageSync() }
    single { app.kurozora.core.feed.contracts.FeedCapabilities.Current }
    single<app.kurozora.core.feed.contracts.FeedBookmarkRepository> { app.kurozora.core.feed.contracts.UnavailableFeedBookmarkRepository }
    single<app.kurozora.core.feed.contracts.FeedActivitySource> { app.kurozora.core.feed.contracts.UnavailableFeedActivitySource }
    single<app.kurozora.core.feed.contracts.FeedPollVoteSource> { app.kurozora.core.feed.contracts.UnavailableFeedPollVoteSource }
    single<app.kurozora.core.feed.contracts.FeedMediaUploader> { app.kurozora.core.feed.contracts.UnavailableFeedMediaUploader }
    single<app.kurozora.core.feed.contracts.FeedModerationActions> { app.kurozora.core.feed.contracts.DefaultFeedModerationActions(get()) }
    single<app.kurozora.core.feed.contracts.FeedRealtimeSource> { app.kurozora.core.feed.contracts.NoOpFeedRealtimeSource }
    single<app.kurozora.core.feed.contracts.FeedSnapshotCache> { app.kurozora.core.feed.persistence.RoomFeedSnapshotCache(get()) }
    single { app.kurozora.core.feed.persistence.RoomFeedStoreMirror(get()) }
    single { app.kurozora.core.feed.persistence.FeedLegacyPrefsMigrator(get(), get()) }
    single<SongPreviewHttpClient> { HttpUrlConnectionSongPreviewClient() }
    single { SongPreviewResolver(get()) }
    single { SongLinkResolver.shared }
    single<PlatformAudioEngine> { AndroidMediaPlayerEngine(androidContext()) }
    single { SongAudioPlayerManager(get(), get()) }
    single {
        OnDeviceTranslationManager(
            backend = MlKitOnDeviceTranslationBackend(),
            fallbackBackend = null,
        )
    }

    // All 25 Screen ViewModels
    viewModel {
        MainViewModel(
            kurozoraKit = get(),
            accountManager = get(),
            connectivityObserver = get(),
            offlineActionQueue = get(),
            userActionHandler = get(),
            topBannerState = get(),
            appConfig = get(),
            settingsManager = get(),
            deepLinkBus = get(),
            deepLinkResolver = get(),
            songAudioPlayerManager = get(),
            offlineSyncCoordinator = get(),
            localSnapshotCache = get(),
            libraryStore = get(),
            watchedEpisodesStore = get(),
            librarySyncEngine = get(),
            libraryRealtimeBridge = get(),
            appContext = androidContext(),
        )
    }
    viewModel {
        ExploreViewModel(
            kurozoraKit = get(),
            itemBatchFetcher = get(),
            accountManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
        )
    }
    viewModel { SearchViewModel(get(), get(), get(), settingsManager = get()) }
    viewModel { app.kurozora.ui.screens.subscription.PurchaseStoreViewModel(get()) }
    viewModel {
        ScheduleViewModel(
            kurozoraKit = get(),
            accountManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
        )
    }
    viewModel { AirSeasonViewModel(get()) }
    viewModel { ChartsViewModel(get(), get()) }
    viewModel { ItemListViewModel(get(), get()) }
    viewModel { UpNextViewModel(get(), get()) }
    viewModel { DigestViewModel(get(), get()) }
    viewModel { LibraryEmbedsViewModel(get()) }
    viewModel { TrailersViewModel(get(), get(), get()) }

    viewModel { ShowDetailViewModel(get(), get(), get(), get(), get()) }
    viewModel { LiteratureDetailViewModel(get(), get(), get(), get(), get()) }
    viewModel { GameDetailViewModel(get(), get(), get(), get(), get()) }
    viewModel { ParentsGuideViewModel(get()) }
    viewModel { SeasonDetailViewModel(get(), get(), get(), userActionHandler = get(), strings = get()) }
    viewModel { EpisodeDetailViewModel(get(), get(), userActionHandler = get(), strings = get()) }
    viewModel { SongDetailViewModel(get(), get(), strings = get()) }
    viewModel { CharacterDetailViewModel(get(), get(), strings = get()) }
    viewModel { PersonDetailViewModel(get(), get(), strings = get()) }
    viewModel { StudioDetailViewModel(get(), get(), strings = get()) }

    viewModel { AuthViewModel(get(), get(), get(), strings = get()) }
    viewModel {
        ProfileViewModel(
            kurozoraKit = get(),
            itemBatchFetcher = get(),
            userActionHandler = get(),
            accountManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
            strings = get(),
            messageSync = get(),
            composerEvents = get(),
            capabilities = get(),
        )
    }
    viewModel { ProfileAchievementsViewModel(get(), get()) }
    viewModel { ProfileFollowListViewModel(get(), get(), get()) }
    viewModel { ProfileReviewsViewModel(get(), get(), get()) }
    viewModel {
        LibraryViewModel(
            kurozoraKit = get(),
            userActionHandler = get(),
            accountManager = get(),
            itemBatchFetcher = get(),
            settingsManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
            libraryStore = get(),
            libraryOutbox = get(),
            librarySyncEngine = get(),
            libraryRealtimeBridge = get(),
        )
    }
    viewModel {
        FavoriteViewModel(
            kurozoraKit = get(),
            userActionHandler = get(),
            accountManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
        )
    }
    viewModel {
        ReminderViewModel(
            kurozoraKit = get(),
            userActionHandler = get(),
            accountManager = get(),
            localSnapshotCache = get(),
            offlineSyncCoordinator = get(),
        )
    }
    viewModel {
        FeedViewModel(
            kurozoraKit = get(),
            accountManager = get(),
            strings = get(),
            composerEvents = get(),
            messageSync = get(),
            snapshotCache = get(),
            bookmarkRepository = get(),
            capabilities = get(),
            realtimeSource = get(),
            moderationActions = get(),
        )
    }
    viewModel {
        app.kurozora.ui.screens.feed.bookmarks.FeedBookmarksViewModel(
            kurozoraKit = get(),
            bookmarkRepository = get(),
            accountManager = get(),
            messageSync = get(),
            strings = get(),
        )
    }
    viewModel {
        app.kurozora.ui.screens.feed.activity.FeedActivityViewModel(
            kurozoraKit = get(),
            activitySource = get(),
            accountManager = get(),
            messageSync = get(),
        )
    }
    viewModel {
        app.kurozora.ui.screens.feed.thread.FeedThreadViewModel(
            kurozoraKit = get(),
            accountManager = get(),
            strings = get(),
            composerEvents = get(),
            messageSync = get(),
            bookmarkRepository = get(),
            capabilities = get(),
            moderationActions = get(),
        )
    }
    viewModel {
        val settings: SettingsManager = get()
        FeedComposerViewModel(
            get(),
            get(),
            get(),
            strings = get(),
            recentGlyphStore = RecentGlyphStore(settings::getFeedRecentGlyphs, settings::setFeedRecentGlyphs),
            mentionSource = KurozoraMentionSource(get(), get()),
            draftStore = FeedDraftStore(settings::getFeedDrafts, settings::setFeedDrafts, scope = { settings.activeScope.value }),
            favoriteGifs = get(),
            readKeyboardHeightPx = settings::getFeedKeyboardHeightPx,
            writeKeyboardHeightPx = settings::setFeedKeyboardHeightPx,
            mediaUploader = get(),
            roomStoreMirror = get(),
            legacyPrefsMigrator = get(),
        )
    }
    viewModel { NotificationViewModel(get(), get()) }
    viewModel {
        SettingsViewModel(
            kurozoraKit = get(),
            accountManager = get(),
            settingsManager = get(),
            itemBatchFetcher = get(),
            keyValueStore = get(),
            offlineActionQueue = get(),
            memoryBufferSink = get(),
            offlineSyncCoordinator = get(),
            connectivityObserver = get(),
            localSnapshotCache = get(),
            libraryStore = get(),
            libraryOutbox = get(),
            librarySyncEngine = get(),
            libraryRealtimeBridge = get(),
            strings = get(),
        )
    }
    viewModel { ActiveSessionsViewModel(get(), get(), strings = get()) }
    viewModel { BlockedAccountsViewModel(get(), get()) }
    viewModel { PersonalInformationViewModel(get(), get(), get()) }
    viewModel { EmailVerificationViewModel(get(), get()) }
    viewModel { ChangePasswordViewModel(get(), get()) }
    viewModel { TwoFactorSettingsViewModel(get(), get(), strings = get()) }
    viewModel { PasskeysSettingsViewModel(get(), get(), get(), strings = get()) }
    viewModel { FamilySettingsViewModel(get(), get()) }
    viewModel { RecapItemViewModel(get(), get(), get()) }
    viewModel { LeaderboardViewModel(get(), get()) }

    // Kotodama minigame
    single { KotodamaGuestTokenStore(get()) }
    viewModel { KotodamaHubViewModel(get()) }
    viewModel { KotodamaGameViewModel(get(), get()) }
    viewModel { KotodamaArchiveViewModel(get()) }
    viewModel { KotodamaLeaderboardsViewModel(get()) }
    viewModel { KotodamaStatsViewModel(get()) }
    viewModel { WelcomeViewModel(get()) }

    // User Contributions, Catalog Editor & Staff Tools
    viewModel { MyContributionsViewModel(get(), get()) }
    viewModel { CommunityReviewViewModel(get(), get()) }
    viewModel { CatalogEditorViewModel(get(), get()) }
    viewModel { StaffReviewViewModel(get(), get()) }
    viewModel { ImporterSuggestionsViewModel(get(), get()) }
    viewModel { EntryHistoryViewModel(get(), get()) }
    viewModel { EntryLocksViewModel(get(), get()) }
    viewModel { RefreshSourcesViewModel(get(), get()) }
    viewModel { EpisodeToolsViewModel(get(), get()) }
    viewModel { RenumberEpisodesViewModel(get(), get()) }
    viewModel { EntryRemovalViewModel(get(), get()) }
    viewModel { DeletedEntriesViewModel(get(), get()) }
    viewModel { app.kurozora.ui.screens.moderation.StaffUserModerationViewModel(get(), strings = get()) }
}
