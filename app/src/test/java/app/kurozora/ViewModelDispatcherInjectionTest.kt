package app.kurozora

import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.config.AppConfig
import app.kurozora.core.local.db.InMemoryLocalDatabaseGateway
import app.kurozora.core.local.outbox.LibraryOutbox
import app.kurozora.core.local.store.LibraryStore
import app.kurozora.core.local.store.WatchedEpisodesStore
import app.kurozora.core.local.sync.LibrarySyncEngine
import app.kurozora.core.network.StaticConnectivityObserver
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.main.MainViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/**
 * The dispatchers [LibraryViewModel] and [MainViewModel] use off Main come from their
 * constructors, so tests can run that work on a dispatcher they control.
 */
class ViewModelDispatcherInjectionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** Counts what it is handed and runs it on [Dispatchers.Default]. */
    private class CountingDispatcher : CoroutineDispatcher() {
        val dispatches = AtomicInteger(0)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches.incrementAndGet()
            Dispatchers.Default.dispatch(context, block)
        }
    }

    private val accountId = "1001"

    private fun mockKit(): KurozoraKit = KurozoraKit.Builder()
        .mockMode {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }
        .build()

    private fun signedInAccountManager(): AccountManager =
        AccountManager(SettingsManager(InMemoryKeyValueStore())).apply {
            addAccount(AccountUser(id = accountId, token = "tok", username = "Nami", userJson = ""))
        }

    @Test
    fun libraryViewModelQueriesTheLocalStoreOnTheInjectedDispatcher() = runBlocking {
        val kit = mockKit()
        val accountManager = signedInAccountManager()
        val gateway = InMemoryLocalDatabaseGateway()
        val libraryStore = LibraryStore(gateway)
        val outbox = LibraryOutbox(kit, gateway, libraryStore, WatchedEpisodesStore(gateway))
        val syncEngine = LibrarySyncEngine(
            kurozoraKit = kit,
            gateway = gateway,
            libraryStore = libraryStore,
            outbox = outbox,
            activeAccountIdProvider = { accountManager.activeAccount.value?.id },
        )
        val background = CountingDispatcher()

        val vm = mainDispatcherRule.track(
            LibraryViewModel(
                kurozoraKit = kit,
                accountManager = accountManager,
                libraryStore = libraryStore,
                libraryOutbox = outbox,
                librarySyncEngine = syncEngine,
                backgroundDispatcher = background,
            )
        )
        vm.triggerSync()

        awaitUntil(description = "library to be served from the local store") {
            vm.state.value.isServingLocalStore
        }
        awaitUntil(description = "a local query on the injected dispatcher") {
            background.dispatches.get() > 0
        }
    }

    @Test
    fun mainViewModelHydratesLocalStoresOnTheInjectedDispatcher() = runBlocking {
        val kit = mockKit()
        val accountManager = signedInAccountManager()
        val gateway = InMemoryLocalDatabaseGateway()
        val queue = OfflineActionQueue(accountManager)
        val io = CountingDispatcher()

        mainDispatcherRule.track(
            MainViewModel(
                kurozoraKit = kit,
                accountManager = accountManager,
                connectivityObserver = StaticConnectivityObserver(),
                offlineActionQueue = queue,
                userActionHandler = UserActionHandler(kit, queue),
                topBannerState = TopBannerState(),
                appConfig = AppConfig(useMockKit = true),
                libraryStore = LibraryStore(gateway),
                watchedEpisodesStore = WatchedEpisodesStore(gateway),
                ioDispatcher = io,
            )
        )

        awaitUntil(description = "account hydration on the injected dispatcher") {
            io.dispatches.get() > 0
        }
    }
}
