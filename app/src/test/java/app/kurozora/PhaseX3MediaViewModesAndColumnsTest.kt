package app.kurozora

import androidx.lifecycle.viewModelScope
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.resolveBrowseDefaultColumns
import app.kurozora.ui.components.resolveMediaGridColumns
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Phase X-3 unit tests verifying:
 * 1. `resolveMediaGridColumns` across List/Detailed/Banner/Compact/Big, 2..5 columns, breakpoints, and `isGame`.
 * 2. `resolveBrowseDefaultColumns` for Auto (`0`) vs explicit `2..5` across phone/tablet/desktop.
 * 3. Account-scoped persistence, isolation, reactive reload, and reset of Library & Browse view mode/column settings
 *    across `SettingsManager`, `KurozoraAppState`, and `SettingsViewModel`.
 * 4. `SettingsSearchScreen` indexing `BROWSE_DEFAULT_VIEW_MODE` & `BROWSE_GRID_COLUMNS`.
 * 5. Static verification of all 7 media list screens wiring `MediaDisplayModeButton`, adaptive `MediaCard`/`GameCard`
 *    `BoxWithConstraints` + `.fillMaxHeight(0.68f)`, Anime-only `ReminderScreen`, and 7-locale string parity.
 */
class PhaseX3MediaViewModesAndColumnsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun srcMainRoot(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun javaRoot(): File = File(srcMainRoot(), "java")

    private fun resRoot(): File = File(srcMainRoot(), "res")

    @Test
    fun resolveMediaGridColumns_handlesAllModesBreakpointsClampingAndGames() {
        // List & Detailed modes use responsive horizontal card columns (1/2/3 across phone/tablet/desktop)
        assertEquals(1, resolveMediaGridColumns(MediaCardViewMode.List, 5, 360f, isGame = false))
        assertEquals(2, resolveMediaGridColumns(MediaCardViewMode.List, 5, 600f, isGame = false))
        assertEquals(3, resolveMediaGridColumns(MediaCardViewMode.List, 2, 840f, isGame = false))
        assertEquals(1, resolveMediaGridColumns(MediaCardViewMode.List, 4, 360f, isGame = true))
        assertEquals(2, resolveMediaGridColumns(MediaCardViewMode.List, 4, 600f, isGame = true))
        assertEquals(3, resolveMediaGridColumns(MediaCardViewMode.List, 2, 840f, isGame = true))
        assertEquals(2, resolveMediaGridColumns(MediaCardViewMode.Detailed, 5, 600f, isGame = false))

        // Banner always resolves to 1 full-width column
        assertEquals(1, resolveMediaGridColumns(MediaCardViewMode.Banner, 4, 840f, isGame = false))

        // Compact & Big respect preferred columns clamped strictly to 2..5
        for (cols in 2..5) {
            assertEquals(cols, resolveMediaGridColumns(MediaCardViewMode.Compact, cols, 360f, isGame = false))
            assertEquals(cols, resolveMediaGridColumns(MediaCardViewMode.Big, cols, 360f, isGame = true))
        }
        assertEquals(2, resolveMediaGridColumns(MediaCardViewMode.Compact, 0, 360f))
        assertEquals(2, resolveMediaGridColumns(MediaCardViewMode.Big, 1, 600f))
        assertEquals(5, resolveMediaGridColumns(MediaCardViewMode.Compact, 9, 840f))
        assertEquals(5, resolveMediaGridColumns(MediaCardViewMode.Big, 99, 840f))
    }

    @Test
    fun resolveBrowseDefaultColumns_handlesAutoAndExplicitOverrides() {
        // Explicit 2..5 always wins regardless of viewport or mode
        for (explicit in 2..5) {
            assertEquals(explicit, resolveBrowseDefaultColumns(explicit, MediaCardViewMode.Compact, 360f))
            assertEquals(explicit, resolveBrowseDefaultColumns(explicit, MediaCardViewMode.Big, 840f))
            assertEquals(explicit, resolveBrowseDefaultColumns(explicit, MediaCardViewMode.List, 600f))
        }

        // Auto (0) resolves smart viewport defaults
        assertEquals(3, resolveBrowseDefaultColumns(0, MediaCardViewMode.Compact, 360f))
        assertEquals(4, resolveBrowseDefaultColumns(0, MediaCardViewMode.Compact, 600f))
        assertEquals(5, resolveBrowseDefaultColumns(0, MediaCardViewMode.Compact, 840f))

        assertEquals(2, resolveBrowseDefaultColumns(0, MediaCardViewMode.Big, 360f))
        assertEquals(3, resolveBrowseDefaultColumns(0, MediaCardViewMode.Big, 600f))
        assertEquals(4, resolveBrowseDefaultColumns(0, MediaCardViewMode.Big, 840f))

        assertEquals(1, resolveBrowseDefaultColumns(0, MediaCardViewMode.List, 360f))
        assertEquals(1, resolveBrowseDefaultColumns(0, MediaCardViewMode.List, 840f))
    }

    @Test
    fun browseAndLibraryDisplayDefaults_persistPerAccountReloadReactivelyAndResetCleanly() = runBlocking {
        val store = InMemoryKeyValueStore()
        val sm = SettingsManager(store)
        val am = AccountManager(sm)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
        }

        // Guest defaults
        assertEquals(MediaCardViewMode.Compact, sm.getDefaultLibraryViewMode())
        assertEquals(3, sm.getDefaultLibraryGridColumns())
        assertNull(sm.getDefaultBrowseViewMode())
        assertEquals(0, sm.getDefaultBrowseGridColumns())

        val appState = KurozoraAppState(kurozoraKit = kit, accountManager = am, settingsManager = sm)
        assertEquals(MediaCardViewMode.Compact, appState.defaultLibraryViewMode)
        assertEquals(3, appState.defaultLibraryGridColumns)
        assertNull(appState.defaultBrowseViewMode)
        assertEquals(0, appState.defaultBrowseGridColumns)

        // Configure User A ("101")
        am.addAccount(AccountUser(id = "101", token = "tok-A", username = "Alice", profileUrl = null, userJson = ""))
        appState.reloadPreferencesFromSettings()
        appState.updateDefaultLibraryViewMode(MediaCardViewMode.Big)
        appState.updateDefaultLibraryGridColumns(4)
        appState.updateDefaultBrowseViewMode(MediaCardViewMode.Compact)
        appState.updateDefaultBrowseGridColumns(5)

        // Clamping check on browse columns
        sm.setDefaultBrowseGridColumns(99)
        assertEquals(5, sm.getDefaultBrowseGridColumns())
        sm.setDefaultBrowseGridColumns(1)
        assertEquals(2, sm.getDefaultBrowseGridColumns())
        sm.setDefaultBrowseGridColumns(0)
        assertEquals(0, sm.getDefaultBrowseGridColumns())
        appState.updateDefaultBrowseGridColumns(5)

        // Configure User B ("202") with distinct defaults
        am.addAccount(AccountUser(id = "202", token = "tok-B", username = "Bob", profileUrl = null, userJson = ""))
        appState.reloadPreferencesFromSettings()
        assertEquals(MediaCardViewMode.Compact, appState.defaultLibraryViewMode)
        assertEquals(3, appState.defaultLibraryGridColumns)
        assertNull(appState.defaultBrowseViewMode)
        assertEquals(0, appState.defaultBrowseGridColumns)

        appState.updateDefaultLibraryViewMode(MediaCardViewMode.List)
        appState.updateDefaultLibraryGridColumns(2)
        appState.updateDefaultBrowseViewMode(MediaCardViewMode.Big)
        appState.updateDefaultBrowseGridColumns(3)

        // SettingsViewModel reacts automatically to scope switches
        val settingsVm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = am,
            settingsManager = sm,
            keyValueStore = store,
        )
        assertEquals(MediaCardViewMode.List, settingsVm.state.value.defaultLibraryViewMode)
        assertEquals(2, settingsVm.state.value.defaultLibraryGridColumns)
        assertEquals(MediaCardViewMode.Big, settingsVm.state.value.defaultBrowseViewMode)
        assertEquals(3, settingsVm.state.value.defaultBrowseGridColumns)

        // Switch back to User A -> AppState and SettingsViewModel restore User A cleanly
        am.switchAccount("101")
        appState.reloadPreferencesFromSettings()
        delay(20L)
        assertEquals(MediaCardViewMode.Big, appState.defaultLibraryViewMode)
        assertEquals(4, appState.defaultLibraryGridColumns)
        assertEquals(MediaCardViewMode.Compact, appState.defaultBrowseViewMode)
        assertEquals(5, appState.defaultBrowseGridColumns)
        assertEquals(MediaCardViewMode.Big, settingsVm.state.value.defaultLibraryViewMode)
        assertEquals(4, settingsVm.state.value.defaultLibraryGridColumns)
        assertEquals(MediaCardViewMode.Compact, settingsVm.state.value.defaultBrowseViewMode)
        assertEquals(5, settingsVm.state.value.defaultBrowseGridColumns)

        // Reset local preferences for User A -> User A resets, User B stays untouched!
        appState.resetLocalPreferences()
        assertEquals(MediaCardViewMode.Compact, appState.defaultLibraryViewMode)
        assertEquals(3, appState.defaultLibraryGridColumns)
        assertNull(appState.defaultBrowseViewMode)
        assertEquals(0, appState.defaultBrowseGridColumns)

        am.switchAccount("202")
        appState.reloadPreferencesFromSettings()
        assertEquals(MediaCardViewMode.List, appState.defaultLibraryViewMode)
        assertEquals(2, appState.defaultLibraryGridColumns)
        assertEquals(MediaCardViewMode.Big, appState.defaultBrowseViewMode)
        assertEquals(3, appState.defaultBrowseGridColumns)

        settingsVm.viewModelScope.cancel()
    }

    @Test
    fun settingsSearchIndex_includesBrowseDisplayDefaultsUnderBrowseCategory() {
        val index = buildSettingsSearchIndex(isAuthenticated = true)
        val viewModeEntry = index.firstOrNull { it.key == SettingsPrefKeys.BROWSE_DEFAULT_VIEW_MODE }
        val gridColsEntry = index.firstOrNull { it.key == SettingsPrefKeys.BROWSE_GRID_COLUMNS }

        assertNotNull("BROWSE_DEFAULT_VIEW_MODE must be indexed in SettingsSearchScreen", viewModeEntry)
        assertNotNull("BROWSE_GRID_COLUMNS must be indexed in SettingsSearchScreen", gridColsEntry)
        assertEquals(SettingsCategory.BROWSE, viewModeEntry?.category)
        assertEquals(SettingsCategory.BROWSE, gridColsEntry?.category)
    }

    @Test
    fun allSevenMediaListScreensAndAdaptiveCardsAndSevenLocaleStringsMatchPhaseX3Contract() {
        val sevenScreens = listOf(
            "app/kurozora/ui/screens/library/LibraryScreen.kt",
            "app/kurozora/ui/screens/favorite/FavoriteScreen.kt",
            "app/kurozora/ui/screens/reminder/ReminderScreen.kt",
            "app/kurozora/ui/screens/list/ItemListScreen.kt",
            "app/kurozora/ui/screens/search/SearchScreen.kt",
            "app/kurozora/ui/screens/airseason/AirSeasonScreen.kt",
            "app/kurozora/ui/screens/profile/ProfileScreen.kt",
        )
        sevenScreens.forEach { relPath ->
            val text = File(javaRoot(), relPath).readText()
            assertTrue("$relPath must wire MediaDisplayModeButton", text.contains("MediaDisplayModeButton("))
            assertTrue("$relPath must use resolveMediaGridColumns", text.contains("resolveMediaGridColumns("))
        }

        // Strict ReminderScreen Anime-only invariant
        val reminderText = File(javaRoot(), "app/kurozora/ui/screens/reminder/ReminderScreen.kt").readText()
        assertFalse("ReminderScreen must remain Anime-only (no LITERATURES)", reminderText.contains("KKLibrary.Kind.LITERATURES"))
        assertFalse("ReminderScreen must remain Anime-only (no GAMES)", reminderText.contains("KKLibrary.Kind.GAMES"))

        // Adaptive MediaCard & GameCard Big mode invariants
        val mediaCardText = File(javaRoot(), "app/kurozora/ui/components/cards/MediaCard.kt").readText()
        assertTrue("MediaCard must use BoxWithConstraints for adaptive 2..5 cols", mediaCardText.contains("BoxWithConstraints("))
        assertTrue("MediaCard Big mode must use fillMaxHeight(0.68f) scrim", mediaCardText.contains(".fillMaxHeight(0.68f)"))
        assertFalse("MediaCard Big mode must not hardcode height(140.dp) scrim", mediaCardText.contains(".height(140.dp)"))

        val gameCardText = File(javaRoot(), "app/kurozora/ui/components/cards/GameCard.kt").readText()
        assertTrue("GameCard must use BoxWithConstraints for adaptive 2..5 cols", gameCardText.contains("BoxWithConstraints("))
        assertTrue("GameCard Big mode must keep fillMaxHeight(0.68f) scrim", gameCardText.contains(".fillMaxHeight(0.68f)"))
        assertFalse("GameCard Big mode must not hardcode height(132.dp) scrim", gameCardText.contains(".height(132.dp)"))

        // 7-locale string key parity for all 10 new Phase X-3 strings
        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )
        val requiredKeys = listOf(
            "media_display_view_mode",
            "media_display_grid_columns",
            "media_display_compact",
            "media_display_big",
            "media_display_list",
            "media_display_auto",
            "media_display_reset_default",
            "settings_browse_display_group",
            "settings_browse_default_view_mode",
            "settings_browse_grid_columns",
        )
        localeDirs.forEach { dir ->
            val xml = File(resRoot(), "$dir/strings.xml").readText()
            requiredKeys.forEach { key ->
                assertTrue(
                    "$dir/strings.xml must define string key '$key'",
                    xml.contains("""name="$key"""")
                )
            }
        }
    }
}
