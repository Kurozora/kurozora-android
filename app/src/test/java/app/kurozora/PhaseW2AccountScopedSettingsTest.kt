package app.kurozora

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.newSingleThreadContext
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewModelScope
import app.kurozora.core.actions.UserActionHandler
import app.kurozora.core.config.AppConfig
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.media.MusicPlaybackMode
import app.kurozora.core.media.MusicPreviewSource
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.network.ConnectivityObserver
import app.kurozora.core.network.ConnectivityStatus
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.TopBannerState
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.main.MainViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.search.SearchTab
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class PhaseW2AccountScopedSettingsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createMockKit(): KurozoraKit = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
        requireAuthForMeEndpoints = false
    }

    private fun fakeUser(kit: KurozoraKit, id: String, username: String): User {
        val base = kit.mockState!!.currentUser()
        return base.copy(
            id = id,
            attributes = base.attributes.copy(
                slug = username.lowercase(),
                username = username,
            ),
        )
    }

    private class FakeConnectivityObserver(
        initial: ConnectivityStatus = ConnectivityStatus.Online,
    ) : ConnectivityObserver {
        private val flow = MutableStateFlow(initial)
        override val status: StateFlow<ConnectivityStatus> = flow
        override val isMetered: StateFlow<Boolean> = MutableStateFlow(false)
    }

    // -------------------------------------------------------------------------
    // 1. Full Isolation Between User A ("101"), User B ("202"), and Guest (null)
    // -------------------------------------------------------------------------

    @Test
    fun accountIsolation_swapsAllPreferencesInstantaneouslyBetweenUserAUserBAndGuest() {
        val kit = createMockKit()
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)
        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
        )

        val userA = fakeUser(kit, "101", "Alice")
        val userB = fakeUser(kit, "202", "Bob")
        val iconA = UiCatalogData.appIcons[1]
        val iconB = UiCatalogData.appIcons[2]
        val iconGuest = UiCatalogData.appIcons[3]

        // Configure Guest preferences first
        assertEquals(SettingsManager.GUEST_SCOPE, settingsManager.activeScope.value)
        assertEquals(SettingsManager.GUEST_SCOPE, appState.activeSettingsScope)
        appState.selectTheme(KurozoraThemes.DayLight, showPremiumPrompt = false)
        appState.selectAppIcon(iconGuest, showPremiumPrompt = false)
        appState.updateAppLanguage("de")
        appState.updateMusicPlaybackMode(MusicPlaybackMode.IN_APP_PREVIEW)
        appState.updatePreferredMusicService(MusicStreamingService.YOUTUBE)
        appState.updateMusicPreviewSource(MusicPreviewSource.DEEZER)
        appState.updateHapticsEnabled(true)
        appState.updateShowSpoilersByDefault(false)
        appState.updateEpisodeReminderNotificationsEnabled(false)
        appState.updateEpisodeReminderLeadMinutes(0)
        settingsManager.setDefaultLibraryKind(KKLibrary.Kind.SHOWS)
        settingsManager.setDefaultLibraryViewMode(MediaCardViewMode.Compact)
        settingsManager.setDefaultLibraryGridColumns(3)

        // Sign in as User A ("101") -> starts with clean defaults, NOT Guest prefs
        appState.applyAuthenticatedUser(userA, "token-101")
        assertEquals("user_101", settingsManager.activeScope.value)
        assertEquals("user_101", appState.activeSettingsScope)
        assertEquals(KurozoraThemes.KurozoraDefault.id, appState.currentTheme.id)
        assertEquals(AppLocaleManager.SYSTEM_CODE, appState.appLanguageCode)

        // Mutate User A's preferences + custom theme + optimistic caches
        appState.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false)
        appState.updateCustomThemeName("Alice Palette")
        appState.updateCustomThemeColor("tint", Color(0xFFFF44AA))
        appState.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false) // keep Sakura as active while custom saved
        appState.selectAppIcon(iconA, showPremiumPrompt = false)
        appState.updateAppLanguage("ja")
        appState.updateMusicPlaybackMode(MusicPlaybackMode.OPEN_PREFERRED_SERVICE)
        appState.updatePreferredMusicService(MusicStreamingService.SPOTIFY)
        appState.updateMusicPreviewSource(MusicPreviewSource.APPLE_MUSIC)
        appState.updateHapticsEnabled(false)
        appState.updateShowSpoilersByDefault(true)
        appState.updateEpisodeReminderNotificationsEnabled(true)
        appState.updateEpisodeReminderLeadMinutes(30)
        settingsManager.setDefaultLibraryKind(KKLibrary.Kind.LITERATURES)
        settingsManager.setDefaultLibraryViewMode(MediaCardViewMode.List)
        settingsManager.setDefaultLibraryGridColumns(4)
        appState.syncLocalLibraryStatus(KKLibrary.Kind.SHOWS, "show-1", KKLibrary.Status.INPROGRESS)

        // Sign in / switch to User B ("202") -> clears User A caches & starts with User B defaults
        appState.applyAuthenticatedUser(userB, "token-202")
        assertEquals("user_202", settingsManager.activeScope.value)
        assertEquals("user_202", appState.activeSettingsScope)
        assertTrue(appState.localLibrary.isEmpty())
        assertEquals(KurozoraThemes.KurozoraDefault.id, appState.currentTheme.id)
        assertEquals("Custom Theme", appState.customThemeTokens.name)
        assertEquals(UiCatalogData.appIcons.first().id, appState.selectedAppIcon.id)
        assertEquals(AppLocaleManager.SYSTEM_CODE, appState.appLanguageCode)

        // Configure distinct preferences for User B
        appState.selectTheme(KurozoraThemes.NightDark, showPremiumPrompt = false)
        appState.updateCustomThemeName("Bob Dark")
        appState.selectTheme(KurozoraThemes.NightDark, showPremiumPrompt = false)
        appState.selectAppIcon(iconB, showPremiumPrompt = false)
        appState.updateAppLanguage("tr")
        appState.updateMusicPlaybackMode(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO)
        appState.updatePreferredMusicService(MusicStreamingService.APPLE_MUSIC)
        appState.updateMusicPreviewSource(MusicPreviewSource.AUTO)
        appState.updateHapticsEnabled(true)
        appState.updateShowSpoilersByDefault(false)
        appState.updateEpisodeReminderNotificationsEnabled(true)
        appState.updateEpisodeReminderLeadMinutes(60)
        settingsManager.setDefaultLibraryKind(KKLibrary.Kind.GAMES)
        settingsManager.setDefaultLibraryViewMode(MediaCardViewMode.Detailed)
        settingsManager.setDefaultLibraryGridColumns(5)

        // Switch back to User A via AccountManager.switchAccount + reload
        accountManager.switchAccount("101")
        appState.reloadPreferencesFromSettings()
        assertEquals("user_101", settingsManager.activeScope.value)
        assertEquals("user_101", appState.activeSettingsScope)
        assertEquals(KurozoraThemes.Sakura.id, appState.currentTheme.id)
        assertEquals("Alice Palette", appState.customThemeTokens.name)
        assertEquals(iconA.id, appState.selectedAppIcon.id)
        assertEquals("ja", appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.OPEN_PREFERRED_SERVICE, appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.SPOTIFY, appState.preferredMusicService)
        assertEquals(MusicPreviewSource.APPLE_MUSIC, appState.musicPreviewSource)
        assertFalse(appState.hapticsEnabled)
        assertTrue(appState.showSpoilersByDefault)
        assertTrue(appState.episodeReminderNotificationsEnabled)
        assertEquals(30, appState.episodeReminderLeadMinutes)
        assertEquals(KKLibrary.Kind.LITERATURES, settingsManager.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.List, settingsManager.getDefaultLibraryViewMode())
        assertEquals(4, settingsManager.getDefaultLibraryGridColumns())

        // Switch to User B via applyAuthenticatedUser
        appState.applyAuthenticatedUser(userB, "token-202")
        assertEquals("user_202", appState.activeSettingsScope)
        assertEquals(KurozoraThemes.NightDark.id, appState.currentTheme.id)
        assertEquals("Bob Dark", appState.customThemeTokens.name)
        assertEquals(iconB.id, appState.selectedAppIcon.id)
        assertEquals("tr", appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO, appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.APPLE_MUSIC, appState.preferredMusicService)
        assertEquals(MusicPreviewSource.AUTO, appState.musicPreviewSource)
        assertTrue(appState.hapticsEnabled)
        assertFalse(appState.showSpoilersByDefault)
        assertEquals(60, appState.episodeReminderLeadMinutes)
        assertEquals(KKLibrary.Kind.GAMES, settingsManager.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.Detailed, settingsManager.getDefaultLibraryViewMode())
        assertEquals(5, settingsManager.getDefaultLibraryGridColumns())

        // Sign out of User B while User A is still saved -> automatically switches to User A & restores User A preferences!
        appState.signOut()
        assertTrue(appState.isAuthenticated)
        assertEquals("101", appState.currentUserId)
        assertEquals("Alice", appState.currentUserDisplayName)
        assertEquals("101", accountManager.activeAccount.value?.id)
        assertNull("Revoked User B token must be removed from saved accounts", settingsManager.getAccountById("202"))
        assertEquals(listOf("101"), accountManager.getAllAccounts().map { it.id })
        assertEquals("user_101", settingsManager.activeScope.value)
        assertEquals("user_101", appState.activeSettingsScope)
        assertEquals(KurozoraThemes.Sakura.id, appState.currentTheme.id)
        assertEquals("Alice Palette", appState.customThemeTokens.name)
        assertEquals(iconA.id, appState.selectedAppIcon.id)
        assertEquals("ja", appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.OPEN_PREFERRED_SERVICE, appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.SPOTIFY, appState.preferredMusicService)
        assertEquals(MusicPreviewSource.APPLE_MUSIC, appState.musicPreviewSource)
        assertFalse(appState.hapticsEnabled)
        assertTrue(appState.showSpoilersByDefault)
        assertTrue(appState.episodeReminderNotificationsEnabled)
        assertEquals(30, appState.episodeReminderLeadMinutes)
        assertEquals(KKLibrary.Kind.LITERATURES, settingsManager.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.List, settingsManager.getDefaultLibraryViewMode())
        assertEquals(4, settingsManager.getDefaultLibraryGridColumns())

        // Sign out of User A (now the last saved account) -> drops cleanly to Guest & restores Guest preferences!
        appState.signOut()
        assertFalse(appState.isAuthenticated)
        assertEquals("", appState.currentUserId)
        assertNull(accountManager.activeAccount.value)
        assertTrue(accountManager.getAllAccounts().isEmpty())
        assertEquals(SettingsManager.GUEST_SCOPE, settingsManager.activeScope.value)
        assertEquals(SettingsManager.GUEST_SCOPE, appState.activeSettingsScope)
        assertEquals(KurozoraThemes.DayLight.id, appState.currentTheme.id)
        assertEquals(iconGuest.id, appState.selectedAppIcon.id)
        assertEquals("de", appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.IN_APP_PREVIEW, appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.YOUTUBE, appState.preferredMusicService)
        assertEquals(MusicPreviewSource.DEEZER, appState.musicPreviewSource)
        assertFalse(appState.episodeReminderNotificationsEnabled)
        assertEquals(0, appState.episodeReminderLeadMinutes)
    }

    // -------------------------------------------------------------------------
    // 2. Cold Restart Boots Directly Into Active User's Scoped Preferences
    // -------------------------------------------------------------------------

    @Test
    @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    fun coldRestart_bootsDirectlyIntoActiveUserPreferencesAndRestoresUserAOnSwitch() = runBlocking {
        val kit = createMockKit()
        val backingStore = InMemoryKeyValueStore()
        val userA = fakeUser(kit, "101", "Alice")
        val userB = fakeUser(kit, "202", "Bob")
        val iconA = UiCatalogData.appIcons[1]
        val iconB = UiCatalogData.appIcons[2]

        // Session 1: configure User A, then switch to User B and configure User B
        run {
            val sm = SettingsManager(backingStore)
            val am = AccountManager(sm)
            val appState = KurozoraAppState(kurozoraKit = kit, accountManager = am, settingsManager = sm)

            appState.applyAuthenticatedUser(userA, "token-101")
            appState.selectTheme(KurozoraThemes.Grass, showPremiumPrompt = false)
            appState.selectAppIcon(iconA, showPremiumPrompt = false)
            appState.updateAppLanguage("es")
            appState.updateMusicPlaybackMode(MusicPlaybackMode.OPEN_PREFERRED_SERVICE)
            appState.updatePreferredMusicService(MusicStreamingService.DEEZER)

            appState.applyAuthenticatedUser(userB, "token-202")
            appState.selectTheme(KurozoraThemes.Sky, showPremiumPrompt = false)
            appState.selectAppIcon(iconB, showPremiumPrompt = false)
            appState.updateAppLanguage("fr")
            appState.updateMusicPlaybackMode(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO)
            appState.updatePreferredMusicService(MusicStreamingService.YOUTUBE_MUSIC)
        }

        // Session 2: cold restart with fresh SettingsManager, AccountManager, and MainViewModel
        val restartedSettings = SettingsManager(backingStore)
        assertEquals("202", restartedSettings.getActiveAccountId())
        assertEquals("user_202", restartedSettings.activeScope.value)

        val restartedAccountManager = AccountManager(restartedSettings)
        val json = Json { encodeDefaults = true }
        val restartedKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { _, _ ->
                val activeUser = if (restartedAccountManager.activeAccount.value?.id == userA.id) userA else userB
                MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(activeUser))))
            }
        }
        // A real, single Main thread as on a device. The rule's unconfined dispatcher resumes work on
        // whichever thread finished it, so the boot-time /me sync could apply User B on an IO thread
        // right after the test switched to User A, switching the scope back and timing out at random.
        val singleMainThread = newSingleThreadContext("test-main")
        Dispatchers.setMain(singleMainThread)
        val mainViewModel = mainDispatcherRule.track(MainViewModel(
            kurozoraKit = restartedKit,
            accountManager = restartedAccountManager,
            connectivityObserver = FakeConnectivityObserver(),
            offlineActionQueue = OfflineActionQueue(restartedAccountManager),
            userActionHandler = UserActionHandler(restartedKit, OfflineActionQueue(restartedAccountManager)),
            topBannerState = TopBannerState(),
            appConfig = AppConfig(apiKey = "test-key", useMockKit = true),
            settingsManager = restartedSettings,
        ))
        // Deterministically wait for MainViewModel.init's syncAuthenticatedUserFromKit() to finish
        withTimeout(10_000L) {
            while (mainViewModel.appState.currentUser?.id != "202") {
                delay(10L)
            }
        }

        // Boots straight into User B's preferences
        assertEquals("user_202", mainViewModel.appState.activeSettingsScope)
        assertEquals(KurozoraThemes.Sky.id, mainViewModel.appState.currentTheme.id)
        assertEquals(iconB.id, mainViewModel.appState.selectedAppIcon.id)
        assertEquals("fr", mainViewModel.appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO, mainViewModel.appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.YOUTUBE_MUSIC, mainViewModel.appState.preferredMusicService)

        // Switching back to User A via AccountManager triggers MainViewModel.observeAccountChanges() -> User A restored!
        restartedAccountManager.switchAccount("101")
        withTimeout(10_000L) {
            while (mainViewModel.appState.activeSettingsScope != "user_101") {
                delay(10L)
            }
        }
        assertEquals("user_101", mainViewModel.appState.activeSettingsScope)
        assertEquals(KurozoraThemes.Grass.id, mainViewModel.appState.currentTheme.id)
        assertEquals(iconA.id, mainViewModel.appState.selectedAppIcon.id)
        assertEquals("es", mainViewModel.appState.appLanguageCode)
        assertEquals(MusicPlaybackMode.OPEN_PREFERRED_SERVICE, mainViewModel.appState.musicPlaybackMode)
        assertEquals(MusicStreamingService.DEEZER, mainViewModel.appState.preferredMusicService)
        // Stop its work before Main goes back to the rule's dispatcher; the rule clears it later.
        mainViewModel.viewModelScope.cancel()
        Dispatchers.setMain(mainDispatcherRule.dispatcher)
        singleMainThread.close()
    }

    // -------------------------------------------------------------------------
    // 3. resetLocalPreferences() Resets ONLY Active Scope (Preserves Others & Tokens)
    // -------------------------------------------------------------------------

    @Test
    fun resetLocalPreferences_resetsOnlyActiveUserAndPreservesOtherUsersGuestAndAuthTokens() {
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)

        // Guest preference
        sm.saveSelectedTheme(KurozoraThemes.DayLight)
        sm.setAppLanguageCode("de")

        // User A ("101")
        am.addAccount(AccountUser(id = "101", token = "tok-A", username = "Alice", profileUrl = null, userJson = ""))
        sm.saveSelectedTheme(KurozoraThemes.Sakura)
        sm.setAppLanguageCode("ja")
        sm.setDefaultLibraryGridColumns(5)

        // User B ("202")
        am.addAccount(AccountUser(id = "202", token = "tok-B", username = "Bob", profileUrl = null, userJson = ""))
        sm.saveSelectedTheme(KurozoraThemes.NightDark)
        sm.setAppLanguageCode("tr")
        sm.setDefaultLibraryGridColumns(2)

        // Switch to User A and reset local preferences
        am.switchAccount("101")
        val appState = KurozoraAppState(accountManager = am, settingsManager = sm)
        assertEquals(KurozoraThemes.Sakura.id, appState.currentTheme.id)
        appState.resetLocalPreferences()

        // User A is back to defaults
        assertEquals(KurozoraThemes.KurozoraDefault.id, appState.currentTheme.id)
        assertEquals(AppLocaleManager.SYSTEM_CODE, appState.appLanguageCode)
        assertEquals(3, sm.getDefaultLibraryGridColumns())

        // Both auth tokens and saved accounts remain intact
        assertEquals("101", am.activeAccount.value?.id)
        assertEquals("tok-A", sm.getAccountById("101")?.token)
        assertEquals("tok-B", sm.getAccountById("202")?.token)

        // User B's preferences remain untouched!
        am.switchAccount("202")
        assertEquals(KurozoraThemes.NightDark.id, sm.restoreSelectedTheme().id)
        assertEquals("tr", sm.getAppLanguageCode())
        assertEquals(2, sm.getDefaultLibraryGridColumns())

        // Guest's preferences remain untouched!
        sm.setActiveScope(SettingsManager.GUEST_SCOPE)
        assertEquals(KurozoraThemes.DayLight.id, sm.restoreSelectedTheme().id)
        assertEquals("de", sm.getAppLanguageCode())
    }

    // -------------------------------------------------------------------------
    // 4. removeAccount("202") Cleans Up user_202__* Keys Without Touching User A
    // -------------------------------------------------------------------------

    @Test
    fun removeAccount_cleansUpRemovedAccountScopedKeysAndLeavesOtherAccountIntact() {
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)

        am.addAccount(AccountUser(id = "101", token = "tok-A", username = "Alice", profileUrl = null, userJson = ""))
        sm.saveSelectedTheme(KurozoraThemes.Sakura)
        sm.setAppLanguageCode("ja")
        sm.getAccountScopedSettings("101")["offline_queue"] = "[1]"

        am.addAccount(AccountUser(id = "202", token = "tok-B", username = "Bob", profileUrl = null, userJson = ""))
        sm.saveSelectedTheme(KurozoraThemes.NightDark)
        sm.setAppLanguageCode("tr")
        sm.setMusicPlaybackMode(MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO)
        sm.getAccountScopedSettings("202")["offline_queue"] = "[2]"

        // Verify user_202__* keys exist before removal
        assertTrue(store.keys().any { it.startsWith("user_202__") })

        // Remove active account "202"
        am.removeAccount("202")

        // Active scope drops back to GUEST_SCOPE and every user_202__* key is gone
        assertEquals(SettingsManager.GUEST_SCOPE, sm.activeScope.value)
        assertFalse(store.keys().any { it.startsWith("user_202__") })
        assertNull(sm.getAccountScopedSettings("202")["offline_queue"])

        // User A ("101") preferences & AccountScopedSettings remain completely intact
        assertTrue(store.keys().any { it.startsWith("user_101__") })
        assertEquals("[1]", sm.getAccountScopedSettings("101")["offline_queue"])
        am.switchAccount("101")
        assertEquals(KurozoraThemes.Sakura.id, sm.restoreSelectedTheme().id)
        assertEquals("ja", sm.getAppLanguageCode())
    }

    // -------------------------------------------------------------------------
    // 5. One-Time Legacy Unscoped Preference Migration
    // -------------------------------------------------------------------------

    @Test
    fun legacyMigration_movesUnscopedKeysIntoActiveScopeOnceAndNeverLeaksToOtherAccounts() {
        val legacyStore = InMemoryKeyValueStore()

        // Pre-populate legacy unscoped preferences + active account "101"
        legacyStore.putString(SettingsManager.ACTIVE_ACCOUNT_ID_KEY, "101")
        legacyStore.putString("app.kurozora.selected_theme_id", KurozoraThemes.Sakura.id)
        legacyStore.putString(SettingsManager.PREFERRED_LANGUAGE_KEY, "tr")
        legacyStore.putString(SettingsManager.PREF_HAPTICS, "false")
        legacyStore.putString(SettingsManager.PREF_DEFAULT_LIBRARY_GRID_COLUMNS, "5")

        // First boot with new SettingsManager runs one-time migration into user_101
        val migrated = SettingsManager(legacyStore)
        assertEquals("user_101", migrated.activeScope.value)
        assertEquals(KurozoraThemes.Sakura.id, migrated.restoreSelectedTheme().id)
        assertEquals("tr", migrated.getAppLanguageCode())
        assertFalse(migrated.getBooleanPref(SettingsManager.PREF_HAPTICS, true))
        assertEquals(5, migrated.getDefaultLibraryGridColumns())

        // Legacy unscoped keys were removed cleanly
        assertNull(legacyStore.getStringOrNull("app.kurozora.selected_theme_id"))
        assertNull(legacyStore.getStringOrNull(SettingsManager.PREFERRED_LANGUAGE_KEY))
        assertNull(legacyStore.getStringOrNull(SettingsManager.PREF_HAPTICS))
        assertNull(legacyStore.getStringOrNull(SettingsManager.PREF_DEFAULT_LIBRARY_GRID_COLUMNS))

        // Scoped keys exist under user_101__
        assertEquals("tr", legacyStore.getStringOrNull(SettingsManager.scopedKey("user_101", SettingsManager.PREFERRED_LANGUAGE_KEY)))

        // Switching to User B ("202") or Guest MUST NOT inherit migrated User A settings
        migrated.setActiveScopeForAccount("202")
        assertEquals(KurozoraThemes.KurozoraDefault.id, migrated.restoreSelectedTheme().id)
        assertEquals(AppLocaleManager.SYSTEM_CODE, migrated.getAppLanguageCode())
        assertTrue(migrated.getBooleanPref(SettingsManager.PREF_HAPTICS, true))
        assertEquals(3, migrated.getDefaultLibraryGridColumns())

        migrated.setActiveScope(SettingsManager.GUEST_SCOPE)
        assertEquals(KurozoraThemes.KurozoraDefault.id, migrated.restoreSelectedTheme().id)
        assertEquals(AppLocaleManager.SYSTEM_CODE, migrated.getAppLanguageCode())
    }

    // -------------------------------------------------------------------------
    // 6. Activity-Scoped ViewModels Reactively Reload Defaults On Scope Switch
    // -------------------------------------------------------------------------

    @Test
    fun activityScopedViewModels_reactivelyReloadPreferencesWhenActiveScopeSwitches() = runBlocking {
        val kit = createMockKit()
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)
        val batchFetcher = ItemBatchFetcher(kit)

        // Seed User A preferences
        am.addAccount(AccountUser(id = "101", token = "tok-A", username = "Alice", profileUrl = null, userJson = ""))
        sm.setDefaultLibraryKind(KKLibrary.Kind.LITERATURES)
        sm.setDefaultLibraryViewMode(MediaCardViewMode.List)
        sm.setDefaultLibraryGridColumns(4)
        sm.setHideFillersByDefault(true)
        sm.setDefaultSearchScope(KKSearchScope.library)

        // Seed User B preferences
        am.addAccount(AccountUser(id = "202", token = "tok-B", username = "Bob", profileUrl = null, userJson = ""))
        sm.setDefaultLibraryKind(KKLibrary.Kind.GAMES)
        sm.setDefaultLibraryViewMode(MediaCardViewMode.Detailed)
        sm.setDefaultLibraryGridColumns(5)
        sm.setHideFillersByDefault(false)
        sm.setDefaultSearchScope(KKSearchScope.kurozora)

        // Start with User A active and instantiate all 4 activity-scoped ViewModels
        am.switchAccount("101")
        val settingsVm = mainDispatcherRule.track(SettingsViewModel(
            kurozoraKit = kit,
            accountManager = am,
            settingsManager = sm,
            keyValueStore = store,
        ))
        val libraryVm = mainDispatcherRule.track(LibraryViewModel(
            kurozoraKit = kit,
            accountManager = am,
            itemBatchFetcher = batchFetcher,
            settingsManager = sm,
        ))
        val seasonVm = mainDispatcherRule.track(SeasonDetailViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = batchFetcher,
            settingsManager = sm,
        ))
        val searchVm = mainDispatcherRule.track(SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = batchFetcher,
            keyValueStore = store,
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
            settingsManager = sm,
        ))
        searchVm.configureCatalog(
            catalogType = "search",
            title = "Search Kurozora",
            subtitle = null,
            isAuthenticated = true,
        )
        delay(20L)

        // Confirm User A initial values across all 4 ViewModels
        assertEquals(KKLibrary.Kind.LITERATURES, settingsVm.state.value.defaultLibraryKind)
        assertEquals(KKLibrary.Kind.LITERATURES, libraryVm.state.value.selectedKind)
        assertEquals(MediaCardViewMode.List, libraryVm.state.value.mediaCard)
        assertEquals(4, libraryVm.state.value.columnCount)
        assertTrue(seasonVm.state.value.hideFillers)
        assertEquals("HIDE FILLERS", seasonVm.state.value.selectedCanonFilter)
        assertEquals(KKSearchScope.library, searchVm.state.value.scope)
        assertEquals(SearchTab.libraryTabs, searchVm.state.value.availableTabs)

        // Switch active account to User B -> all 4 ViewModels reactively reload!
        am.switchAccount("202")
        delay(20L)

        assertEquals("202", settingsVm.state.value.activeAccountId)
        assertEquals(KKLibrary.Kind.GAMES, settingsVm.state.value.defaultLibraryKind)
        assertEquals(MediaCardViewMode.Detailed, settingsVm.state.value.defaultLibraryViewMode)
        assertEquals(5, settingsVm.state.value.defaultLibraryGridColumns)
        assertFalse(settingsVm.state.value.hideFillersByDefault)
        assertEquals(KKSearchScope.kurozora, settingsVm.state.value.defaultSearchScope)

        assertEquals(KKLibrary.Kind.GAMES, libraryVm.state.value.selectedKind)
        assertEquals(MediaCardViewMode.Detailed, libraryVm.state.value.mediaCard)
        assertEquals(5, libraryVm.state.value.columnCount)

        assertFalse(seasonVm.state.value.hideFillers)
        assertEquals("ALL", seasonVm.state.value.selectedCanonFilter)

        assertEquals(KKSearchScope.kurozora, searchVm.state.value.scope)
        assertEquals(SearchTab.globalTabs, searchVm.state.value.availableTabs)

        // Switch back to User A -> all 4 ViewModels reactively restore User A defaults!
        am.switchAccount("101")
        delay(20L)

        assertEquals(KKLibrary.Kind.LITERATURES, settingsVm.state.value.defaultLibraryKind)
        assertEquals(KKLibrary.Kind.LITERATURES, libraryVm.state.value.selectedKind)
        assertEquals(MediaCardViewMode.List, libraryVm.state.value.mediaCard)
        assertEquals(4, libraryVm.state.value.columnCount)
        assertTrue(seasonVm.state.value.hideFillers)
        assertEquals("HIDE FILLERS", seasonVm.state.value.selectedCanonFilter)
        assertEquals(KKSearchScope.library, searchVm.state.value.scope)
        assertEquals(SearchTab.libraryTabs, searchVm.state.value.availableTabs)

        // Sign out to Guest -> SearchViewModel safely falls back to KKSearchScope.kurozora
        am.logout()
        delay(20L)
        assertEquals(KKSearchScope.kurozora, searchVm.state.value.scope)
        assertEquals(KKLibrary.Kind.SHOWS, libraryVm.state.value.selectedKind)
        assertFalse(seasonVm.state.value.hideFillers)
        assertNotNull(settingsVm.state.value)
    }

    // -------------------------------------------------------------------------
    // 7. Phase Y-2: AccountManager.restoreUserCurrent Clears Stale User.current,
    //    Async Sign-Out Revokes Active Token Before Auto-Switching & Syncing /v1/me,
    //    and Account Deletion Auto-Switches While Wiping Deleted Account Data
    // -------------------------------------------------------------------------

    @Test
    fun accountManager_restoreUserCurrentClearsStaleUserCurrentWhenSwitchingToBlankUserJson() {
        val kit = createMockKit()
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)
        val userA = fakeUser(kit, "101", "Alice")

        am.updateCurrentUser(userA, token = "11|tokA")
        assertEquals("101", am.currentUser.value?.id)
        assertEquals("101", User.current?.id)

        // Add User B with blank userJson and switch to it
        am.addAccount(AccountUser(id = "202", token = "22|tokB", username = "Bob", profileUrl = null, userJson = ""))
        assertEquals("202", am.activeAccount.value?.id)
        assertNull("currentUser must be cleared when userJson is blank", am.currentUser.value)
        assertNull("User.current must never retain previous account's User", User.current)
    }

    @Test
    fun asyncSignOut_revokesActiveTokenBeforeSwitchingToNextAccountAndRefreshesMe() = runBlocking {
        val revokedPath = AtomicReference<String?>(null)
        val activeIdDuringRevoke = AtomicReference<String?>(null)
        val meSyncedForId = AtomicReference<String?>(null)
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)
        val json = Json { encodeDefaults = true }

        val seedKit = createMockKit()
        val userA = fakeUser(seedKit, "101", "Alice")
        val userAUpdated = userA.copy(
            attributes = userA.attributes.copy(biography = "Fresh /v1/me bio for Alice"),
        )
        val userB = fakeUser(seedKit, "202", "Bob")

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/access-tokens/42/delete") { request, _ ->
                revokedPath.set(request.path)
                activeIdDuringRevoke.set(am.activeAccount.value?.id)
                MockRouteResponse(200, """{"data":[]}""")
            }
            onRoute("me") { _, _ ->
                meSyncedForId.set(am.activeAccount.value?.id)
                MockRouteResponse(200, json.encodeToString(UserResponse(data = listOf(userAUpdated))))
            }
        }

        val queue = OfflineActionQueue(am)
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = am,
            scope = testScope,
            settingsManager = sm,
            offlineActionQueue = queue,
        )

        // Seed User A (with Sakura theme + 1 queued offline action), a blank-token stale entry, and active User B
        appState.applyAuthenticatedUser(userA, "11|tokA")
        appState.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false)
        queue.enqueue(QueuedAction.FavoriteToggle(kind = "shows", itemId = "1"))
        sm.addOrUpdateAccount(AccountUser(id = "999", token = "", username = "EmptyToken", userJson = ""))
        appState.applyAuthenticatedUser(userB, "42|tokB")
        appState.selectTheme(KurozoraThemes.NightDark, showPremiumPrompt = false)
        assertEquals(0, queue.pendingCount.value)

        // Sign out of User B -> must revoke 42 while 202 is active, remove 202, skip blank-token, switch to 101, and sync /v1/me
        appState.signOut()

        withTimeout(5_000L) {
            while (
                revokedPath.get() == null ||
                am.activeAccount.value?.id != "101" ||
                appState.currentUserBio != "Fresh /v1/me bio for Alice"
            ) {
                delay(10L)
            }
        }

        assertEquals("me/access-tokens/42/delete", revokedPath.get()?.trimStart('/'))
        assertEquals("User B must still be active when deleteAccessToken executes", "202", activeIdDuringRevoke.get())
        assertEquals("101", meSyncedForId.get())
        assertTrue(appState.isAuthenticated)
        assertEquals("101", appState.currentUserId)
        assertEquals("user_101", appState.activeSettingsScope)
        assertEquals(KurozoraThemes.Sakura.id, appState.currentTheme.id)
        assertNull("Revoked User B entry must be removed from savedAccounts", sm.getAccountById("202"))
        assertEquals(1, queue.pendingCount.value)
        assertEquals("/", appState.currentRoute)
        testScope.cancel()
    }

    @Test
    fun completeAccountDeletion_autoSwitchesToRemainingSavedAccountAndWipesDeletedAccountDataOnly() {
        val kit = createMockKit()
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)
        val queue = OfflineActionQueue(am)
        store.putString(SearchViewModel.RECENT_SEARCHES_KEY, """["One Piece","Frieren"]""")

        val appState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = am,
            settingsManager = sm,
            offlineActionQueue = queue,
        )

        val userA = fakeUser(kit, "101", "Alice")
        val userB = fakeUser(kit, "202", "Bob")

        appState.applyAuthenticatedUser(userA, "11|tokA")
        appState.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false)
        queue.enqueue(QueuedAction.FavoriteToggle(kind = "shows", itemId = "1"))

        appState.applyAuthenticatedUser(userB, "22|tokB")
        appState.selectTheme(KurozoraThemes.NightDark, showPremiumPrompt = false)
        queue.enqueue(QueuedAction.ReminderToggle(kind = "shows", itemId = "2"))
        assertTrue(store.keys().any { it.startsWith("user_202__") })

        // Delete active User B while User A is saved -> auto-switches to User A, wipes User B data, keeps recent searches!
        appState.completeAccountDeletion(deletedAccountId = "202")

        assertTrue(appState.isAuthenticated)
        assertEquals("101", appState.currentUserId)
        assertEquals("101", am.activeAccount.value?.id)
        assertEquals("user_101", sm.activeScope.value)
        assertEquals(KurozoraThemes.Sakura.id, appState.currentTheme.id)
        assertNull(sm.getAccountById("202"))
        assertFalse("Deleted User B scoped prefs must be wiped", store.keys().any { it.startsWith("user_202__") })
        assertNull("Deleted User B offline queue must be wiped", sm.getAccountScopedSettings("202")[OfflineActionQueue.QUEUE_KEY])
        assertTrue("Remaining User A scoped prefs must stay intact", store.keys().any { it.startsWith("user_101__") })
        assertEquals("Remaining User A offline queue must stay intact", 1, queue.pendingCount.value)
        assertNotNull("Recent searches must be preserved while another account remains", store.getStringOrNull(SearchViewModel.RECENT_SEARCHES_KEY))
        assertEquals("/", appState.currentRoute)
    }
}
