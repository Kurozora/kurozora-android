package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.formatByteSize
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.search.SearchTab
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.screens.settings.components.Preference
import app.kurozora.ui.screens.settings.components.findHighlightedPreferenceIndex
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhaseN3PreferenceInfrastructureTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createMockKit(): KurozoraKit = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
        requireAuthForMeEndpoints = false
    }

    // -------------------------------------------------------------------------
    // 1. SettingsManager Persistence & resetLocalPreferences() (Auth Preserved)
    // -------------------------------------------------------------------------

    @Test
    fun settingsManager_persistsAllNewPreferencesAndResetsWithoutTouchingAuthTokens() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)

        // Seed an authenticated account with a bearer token
        val account = AccountUser(
            id = "user-777",
            token = "secret-bearer-token-777",
            username = "Kirito",
            profileUrl = null,
            userJson = "",
        )
        accountManager.addAccount(account)
        assertTrue(accountManager.hasActiveSession())
        assertEquals("secret-bearer-token-777", accountManager.activeAccount.value?.token)

        // Verify clean defaults before mutation
        assertTrue(settingsManager.isImageCrossfadeEnabled())
        assertEquals(KKLibrary.Kind.SHOWS, settingsManager.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.Compact, settingsManager.getDefaultLibraryViewMode())
        assertEquals(3, settingsManager.getDefaultLibraryGridColumns())
        assertFalse(settingsManager.isHideFillersByDefault())
        assertEquals(KKSearchScope.kurozora, settingsManager.getDefaultSearchScope())
        assertTrue(settingsManager.isLyricsShowRomajiByDefault())
        assertEquals("", settingsManager.getLyricsDefaultTranslation())
        assertTrue(settingsManager.isShowUnreadNotificationBadge())
        assertEquals(80, settingsManager.getScrobbleThreshold())
        assertFalse(settingsManager.isDiscordRichPresenceEnabled())

        // Mutate every single local preference (including out-of-range coercions)
        settingsManager.saveSelectedTheme(KurozoraThemes.Sakura)
        settingsManager.setImageCrossfadeEnabled(false)
        settingsManager.setDefaultLibraryKind(KKLibrary.Kind.GAMES)
        settingsManager.setDefaultLibraryViewMode(MediaCardViewMode.List)
        settingsManager.setDefaultLibraryGridColumns(99) // coerced -> 5
        settingsManager.setHideFillersByDefault(true)
        settingsManager.setDefaultSearchScope(KKSearchScope.library)
        settingsManager.setLyricsShowRomajiByDefault(false)
        settingsManager.setLyricsDefaultTranslation("ja")
        settingsManager.setShowUnreadNotificationBadge(false)
        settingsManager.setScrobbleThreshold(10) // coerced -> 50
        settingsManager.setDiscordRichPresenceEnabled(true)
        settingsManager.setBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, true)
        settingsManager.setBooleanPref(SettingsManager.PREF_HAPTICS, false)
        settingsManager.setBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, false)
        settingsManager.setBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, false)

        // Simulate cold restart with a fresh SettingsManager backed by the same store
        val restarted = SettingsManager(store)
        assertEquals(KurozoraThemes.Sakura.id, restarted.restoreSelectedTheme().id)
        assertFalse(restarted.isImageCrossfadeEnabled())
        assertEquals(KKLibrary.Kind.GAMES, restarted.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.List, restarted.getDefaultLibraryViewMode())
        assertEquals(5, restarted.getDefaultLibraryGridColumns())
        assertTrue(restarted.isHideFillersByDefault())
        assertEquals(KKSearchScope.library, restarted.getDefaultSearchScope())
        assertFalse(restarted.isLyricsShowRomajiByDefault())
        assertEquals("ja", restarted.getLyricsDefaultTranslation())
        assertFalse(restarted.isShowUnreadNotificationBadge())
        assertEquals(50, restarted.getScrobbleThreshold())
        assertTrue(restarted.isDiscordRichPresenceEnabled())

        // Verify lower/upper clamping
        restarted.setDefaultLibraryGridColumns(1)
        assertEquals(2, restarted.getDefaultLibraryGridColumns())
        restarted.setScrobbleThreshold(150)
        assertEquals(100, restarted.getScrobbleThreshold())

        // Reset all local preferences
        restarted.resetLocalPreferences()

        // Confirm every local preference returned to defaults
        assertEquals(KurozoraThemes.KurozoraDefault.id, restarted.restoreSelectedTheme().id)
        assertTrue(restarted.isImageCrossfadeEnabled())
        assertEquals(KKLibrary.Kind.SHOWS, restarted.getDefaultLibraryKind())
        assertEquals(MediaCardViewMode.Compact, restarted.getDefaultLibraryViewMode())
        assertEquals(3, restarted.getDefaultLibraryGridColumns())
        assertFalse(restarted.isHideFillersByDefault())
        assertEquals(KKSearchScope.kurozora, restarted.getDefaultSearchScope())
        assertTrue(restarted.isLyricsShowRomajiByDefault())
        assertEquals("", restarted.getLyricsDefaultTranslation())
        assertTrue(restarted.isShowUnreadNotificationBadge())
        assertEquals(80, restarted.getScrobbleThreshold())
        assertFalse(restarted.isDiscordRichPresenceEnabled())
        assertFalse(restarted.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, false))
        assertTrue(restarted.getBooleanPref(SettingsManager.PREF_HAPTICS, true))
        assertTrue(restarted.getBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, true))
        assertTrue(restarted.getBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, true))

        // Confirm auth session & tokens in AccountManager remain 100% untouched!
        val restoredAccounts = AccountManager(restarted)
        assertTrue(restoredAccounts.hasActiveSession())
        assertNotNull(restoredAccounts.activeAccount.value)
        assertEquals("user-777", restoredAccounts.activeAccount.value?.id)
        assertEquals("secret-bearer-token-777", restoredAccounts.activeAccount.value?.token)
        assertEquals(1, restoredAccounts.getAllAccounts().size)
    }

    @Test
    fun appState_hydratesAndPersistsReactivePreferencesAndResetsCleanly() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        settingsManager.setBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, true)
        settingsManager.setBooleanPref(SettingsManager.PREF_HAPTICS, false)
        settingsManager.setImageCrossfadeEnabled(false)
        settingsManager.setShowUnreadNotificationBadge(false)
        settingsManager.setBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, false)
        settingsManager.setBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, false)
        settingsManager.setLyricsShowRomajiByDefault(false)
        settingsManager.setLyricsDefaultTranslation("tr")

        val appState = KurozoraAppState(settingsManager = settingsManager)
        assertTrue(appState.showSpoilersByDefault)
        assertFalse(appState.hapticsEnabled)
        assertFalse(appState.imageCrossfadeEnabled)
        assertFalse(appState.showUnreadNotificationBadge)
        assertFalse(appState.trailerAutoPlay)
        assertFalse(appState.warnTrailersOnCellular)
        assertFalse(appState.showLyricsRomaji)
        assertEquals("tr", appState.lyricsTranslationLanguage)

        // Update reactive setters and confirm persistence
        appState.updateShowSpoilersByDefault(false)
        appState.updateHapticsEnabled(true)
        appState.updateImageCrossfadeEnabled(true)
        appState.updateShowUnreadNotificationBadge(true)
        appState.updateTrailerAutoPlay(true)
        appState.updateWarnTrailersOnCellular(true)
        appState.updateLyricsDefaults(showRomaji = true, translationLanguage = "en")

        assertFalse(settingsManager.getBooleanPref(SettingsManager.PREF_SHOW_SPOILERS, true))
        assertTrue(settingsManager.getBooleanPref(SettingsManager.PREF_HAPTICS, false))
        assertTrue(settingsManager.isImageCrossfadeEnabled())
        assertTrue(settingsManager.isShowUnreadNotificationBadge())
        assertTrue(settingsManager.getBooleanPref(SettingsManager.PREF_TRAILER_AUTO_PLAY, false))
        assertTrue(settingsManager.getBooleanPref(SettingsManager.PREF_WARN_TRAILERS_ON_CELLULAR, false))
        assertTrue(settingsManager.isLyricsShowRomajiByDefault())
        assertEquals("en", settingsManager.getLyricsDefaultTranslation())

        // Reset local preferences via AppState
        appState.resetLocalPreferences()
        assertEquals("", appState.lyricsTranslationLanguage)
        assertTrue(appState.showLyricsRomaji)
        assertEquals(KurozoraThemes.KurozoraDefault.id, appState.currentTheme.id)
    }

    // -------------------------------------------------------------------------
    // 2. ViewModels Honoring Persisted SettingsManager Defaults
    // -------------------------------------------------------------------------

    @Test
    fun libraryAndSeasonAndSearchViewModels_honorPersistedSettingsManagerDefaults() {
        val kit = createMockKit()
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store).apply {
            setDefaultLibraryKind(KKLibrary.Kind.LITERATURES)
            setDefaultLibraryViewMode(MediaCardViewMode.List)
            setDefaultLibraryGridColumns(4)
            setHideFillersByDefault(true)
            setDefaultSearchScope(KKSearchScope.library)
        }

        val libraryVm = LibraryViewModel(
            kurozoraKit = kit,
            settingsManager = settingsManager,
        )
        assertEquals(KKLibrary.Kind.LITERATURES, libraryVm.state.value.selectedKind)
        assertEquals(MediaCardViewMode.List, libraryVm.state.value.mediaCard)
        assertEquals(4, libraryVm.state.value.columnCount)

        val seasonVm = SeasonDetailViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            settingsManager = settingsManager,
        )
        assertTrue(seasonVm.state.value.hideFillers)
        assertEquals("HIDE FILLERS", seasonVm.state.value.selectedCanonFilter)

        val searchVm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = store,
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
            settingsManager = settingsManager,
        )
        // Authenticated global search honors KKSearchScope.library default
        searchVm.configureCatalog(
            catalogType = "search",
            title = "Search Kurozora",
            subtitle = null,
            initialQuery = "",
            isAuthenticated = true,
        )
        assertEquals(KKSearchScope.library, searchVm.state.value.scope)
        assertEquals(SearchTab.libraryTabs, searchVm.state.value.availableTabs)

        // Guest global search falls back safely to KKSearchScope.kurozora (no doomed 401)
        val guestSearchVm = SearchViewModel(
            kurozoraKit = kit,
            itemBatchFetcher = ItemBatchFetcher(kit),
            keyValueStore = store,
            debounceMillis = 0L,
            suggestionsDebounceMillis = 0L,
            settingsManager = settingsManager,
        )
        guestSearchVm.configureCatalog(
            catalogType = "search",
            title = "Search Kurozora",
            subtitle = null,
            initialQuery = "",
            isAuthenticated = false,
        )
        assertEquals(KKSearchScope.kurozora, guestSearchVm.state.value.scope)
        assertEquals(SearchTab.globalTabs, guestSearchVm.state.value.availableTabs)
    }

    // -------------------------------------------------------------------------
    // 3. formatByteSize & findHighlightedPreferenceIndex Pure JVM Tests
    // -------------------------------------------------------------------------

    @Test
    fun formatByteSize_formatsZeroBytesKbMbAndGbAccurately() {
        assertEquals("0 B", formatByteSize(0L))
        assertEquals("0 B", formatByteSize(-42L))
        assertEquals("512 B", formatByteSize(512L))
        assertEquals("840 KB", formatByteSize(840L * 1024L))
        assertEquals("12.4 MB", formatByteSize((12.4 * 1024.0 * 1024.0).toLong()))
        assertEquals("1.25 GB", formatByteSize((1.25 * 1024.0 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun findHighlightedPreferenceIndex_flattensEnabledAndDisabledGroupsAccurately() {
        val prefs: List<Preference> = listOf(
            // Index 0: standalone top-level item
            Preference.PreferenceItem.TextPreference(
                key = "top_banner",
                title = "Top Banner",
            ),
            // Group 1 (enabled):
            // Index 1: header "Appearance"
            // Index 2: item "pref_theme" (enabled)
            // Index 3: item "pref_hidden_item" (disabled -> occupies AnimatedVisibility slot, not highlightable)
            // Index 4: item "pref_spoilers" (enabled)
            // Index 5: 12dp group spacer (since another enabled group follows)
            Preference.PreferenceGroup(
                title = "Appearance",
                enabled = true,
                preferenceItems = listOf(
                    Preference.PreferenceItem.TextPreference(key = "pref_theme", title = "Theme"),
                    Preference.PreferenceItem.SwitchPreference(
                        key = "pref_hidden_item",
                        title = "Disabled Item",
                        checked = false,
                        enabled = false,
                        onCheckedChanged = {},
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        key = "pref_spoilers",
                        title = "Show Spoilers",
                        checked = false,
                        onCheckedChanged = {},
                    ),
                ),
            ),
            // Group 2 (disabled -> skipped completely, 0 slots emitted!)
            Preference.PreferenceGroup(
                title = "Disabled Group",
                enabled = false,
                preferenceItems = listOf(
                    Preference.PreferenceItem.TextPreference(key = "pref_inside_disabled_group", title = "Hidden"),
                ),
            ),
            // Group 3 (enabled):
            // Index 6: header "Library"
            // Index 7: item "pref_grid_columns" (enabled)
            Preference.PreferenceGroup(
                title = "Library",
                enabled = true,
                preferenceItems = listOf(
                    Preference.PreferenceItem.SliderPreference(
                        key = "pref_grid_columns",
                        title = "Grid Columns",
                        value = 3,
                        valueRange = 2..5,
                        onValueChanged = {},
                    ),
                ),
            ),
        )

        assertEquals(0, findHighlightedPreferenceIndex(prefs, "top_banner"))
        assertEquals(2, findHighlightedPreferenceIndex(prefs, "pref_theme"))
        assertEquals(-1, findHighlightedPreferenceIndex(prefs, "pref_hidden_item"))
        assertEquals(4, findHighlightedPreferenceIndex(prefs, "pref_spoilers"))
        assertEquals(-1, findHighlightedPreferenceIndex(prefs, "pref_inside_disabled_group"))
        assertEquals(7, findHighlightedPreferenceIndex(prefs, "pref_grid_columns"))
        assertEquals(-1, findHighlightedPreferenceIndex(prefs, null))
        assertEquals(-1, findHighlightedPreferenceIndex(prefs, ""))
        assertEquals(-1, findHighlightedPreferenceIndex(prefs, "non_existent_key"))
    }
}
