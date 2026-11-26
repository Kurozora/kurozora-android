package app.kurozora

import app.kurozora.core.logging.SanitizingMemoryBufferSink
import app.kurozora.core.offline.OfflineActionQueue
import app.kurozora.core.offline.QueuedAction
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import app.kurozora.ui.screens.search.SearchViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.DiscordActivityName
import kurozorakit.data.enums.DiscordPresenceImage
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.models.user.settings.UserSetting
import kurozorakit.data.models.user.settings.UserSettingResponse
import kurozorakit.shared.Meta
import kurozorakit.shared.MetaResponse
import kurozorakit.shared.logging.LogLevel
import kurozorakit.shared.logging.LogPacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Phase N-4 unit test suite verifying:
 * 1. Mihon Settings search index & filtering across all 10 categories (breadcrumbs + highlight keys)
 * 2. Guest access to `/settings`, `/profile/settings`, `/settings/{category}` while auth-gating `/settings/sessions`
 * 3. Live `SettingsViewModel` wiring for `.ics` reminders export, search history clear, offline queue clear,
 *    sanitized SDK debug logs + log level, scrobble/Discord settings sync, app API info, and multi-account switch
 * 4. Repo-wide zero `"demo mode"` stub audit
 */
class PhaseN4MihonSettingsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. Settings Search Index & Filter (All 10 Categories, Breadcrumbs & Keys)
    // -------------------------------------------------------------------------

    @Test
    fun settingsSearchIndex_coversAll10CategoriesAndResolvesBreadcrumbsAndHighlightKeys() {
        val authIndex = buildSettingsSearchIndex(isAuthenticated = true)
        val indexedCategories = authIndex.map { it.category }.toSet()
        assertEquals(
            "Every SettingsCategory must have indexed entries",
            SettingsCategory.entries.toSet(),
            indexedCategories,
        )

        // Blank query returns empty list
        assertTrue(filterSettingsSearch(authIndex, "").isEmpty())
        assertTrue(filterSettingsSearch(authIndex, "   ").isEmpty())

        // "spoiler" -> Appearance > Display
        val spoilerHits = filterSettingsSearch(authIndex, "spoiler")
        val spoilerMatch = spoilerHits.firstOrNull { it.key == SettingsPrefKeys.APPEARANCE_SHOW_SPOILERS }
        assertNotNull("Expected spoiler preference match", spoilerMatch)
        assertEquals(SettingsCategory.APPEARANCE, spoilerMatch!!.category)
        assertEquals("Appearance > Display", spoilerMatch.breadcrumb)

        // "cache" -> Data and Storage > Storage Usage
        val cacheHits = filterSettingsSearch(authIndex, "cache")
        val cacheMatch = cacheHits.firstOrNull { it.key == SettingsPrefKeys.DATA_CLEAR_IMAGE_CACHE }
        assertNotNull("Expected image cache match", cacheMatch)
        assertEquals(SettingsCategory.DATA_STORAGE, cacheMatch!!.category)
        assertEquals("Data and Storage > Storage Usage", cacheMatch.breadcrumb)

        // "trailer" -> Playback & Media > Trailers
        val trailerHits = filterSettingsSearch(authIndex, "trailer")
        assertTrue(trailerHits.any { it.key == SettingsPrefKeys.PLAYBACK_TRAILER_AUTOPLAY && it.breadcrumb == "Playback & Media > Trailers" })
        assertTrue(trailerHits.any { it.key == SettingsPrefKeys.PLAYBACK_WARN_CELLULAR && it.breadcrumb == "Playback & Media > Trailers" })

        // "privacy" -> About > Legal
        val privacyHits = filterSettingsSearch(authIndex, "privacy")
        val privacyMatch = privacyHits.firstOrNull { it.key == SettingsPrefKeys.ABOUT_PRIVACY_POLICY }
        assertNotNull("Expected privacy policy match", privacyMatch)
        assertEquals(SettingsCategory.ABOUT, privacyMatch!!.category)
        assertEquals("About > Legal", privacyMatch.breadcrumb)

        // "xml" -> Library > Import & Reminders
        val xmlHits = filterSettingsSearch(authIndex, "xml")
        val xmlMatch = xmlHits.firstOrNull { it.key == SettingsPrefKeys.LIBRARY_IMPORT_XML }
        assertNotNull("Expected XML library import match", xmlMatch)
        assertEquals(SettingsCategory.LIBRARY, xmlMatch!!.category)
        assertEquals("Library > Import & Reminders", xmlMatch.breadcrumb)

        // Guest index still covers all 10 categories cleanly with Guest Sign In under Account
        val guestIndex = buildSettingsSearchIndex(isAuthenticated = false)
        assertEquals(SettingsCategory.entries.toSet(), guestIndex.map { it.category }.toSet())
        assertTrue(guestIndex.any { it.key == SettingsPrefKeys.ACCOUNT_GUEST_SIGN_IN })
        assertFalse(guestIndex.any { it.key == SettingsPrefKeys.ACCOUNT_DELETE_ACCOUNT })

        // Category deep-link slug resolution
        assertEquals(SettingsCategory.ABOUT, SettingsCategory.fromSlug("about"))
        assertEquals(SettingsCategory.APPEARANCE, SettingsCategory.fromSlug("appearance"))
        assertEquals(SettingsCategory.DATA_STORAGE, SettingsCategory.fromSlug("data"))
        assertEquals(SettingsCategory.DATA_STORAGE, SettingsCategory.fromSlug("data-storage"))
        assertEquals(SettingsCategory.EXTRAS, SettingsCategory.fromSlug("extras"))
        assertNull(SettingsCategory.fromSlug("nonexistent-category"))
    }

    // -------------------------------------------------------------------------
    // 2. Guest Access to /settings vs Auth-Gated /settings/sessions
    // -------------------------------------------------------------------------

    @Test
    fun guestNavigation_allowsSettingsRoutesAndStillGatesSessions() {
        val guestState = KurozoraAppState(initialAuthenticated = false)

        listOf(
            "/settings",
            "/profile/settings",
            "/settings/about",
            "/settings/appearance",
            "/settings/data",
        ).forEach { allowedRoute ->
            guestState.activeAlert = null
            guestState.navigate(allowedRoute)
            assertEquals("Guest should access $allowedRoute without redirect", allowedRoute, guestState.currentRoute)
            assertNull("Guest should not receive auth-gate alert for $allowedRoute", guestState.activeAlert)
        }

        // Sessions routes MUST remain auth-gated for guests
        listOf("/settings/sessions", "/profile/settings/sessions").forEach { gatedRoute ->
            guestState.activeAlert = null
            guestState.navigate(gatedRoute)
            assertEquals("Guest must be redirected to /sign-in for $gatedRoute", "/sign-in", guestState.currentRoute)
            assertNotNull("Expected auth-gate alert for $gatedRoute", guestState.activeAlert)
        }
    }

    // -------------------------------------------------------------------------
    // 3. SettingsViewModel: Reminders .ics Export, Search History, Offline Queue,
    //    Sanitized Logs, Scrobble/Discord Sync, App Info & Multi-Account Switcher
    // -------------------------------------------------------------------------

    @Test
    fun settingsViewModel_wiresRemindersExportHistoryQueueLogsScrobbleAndAccounts() = runBlocking {
        val failReminders = AtomicBoolean(false)
        val remindersCalls = AtomicInteger(0)
        val updateSettingsCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("info") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(MetaResponse(meta = Meta(version = "1.4.2")))
                )
            }
            onRoute("me/reminders/download") { _, _ ->
                remindersCalls.incrementAndGet()
                if (failReminders.get()) {
                    MockRouteResponse(
                        403,
                        """{"errors":[{"id":"403","status":"403","title":"Forbidden","detail":"Kurozora+ required for iCal export."}]}"""
                    )
                } else {
                    MockRouteResponse(
                        200,
                        "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Kurozora//EN\r\nEND:VCALENDAR\r\n"
                    )
                }
            }
            onRoute("me/settings") { _, _ ->
                updateSettingsCalls.incrementAndGet()
                MockRouteResponse(
                    200,
                    json.encodeToString(
                        UserSettingResponse(
                            data = listOf(
                                UserSetting(
                                    id = "1",
                                    type = "user-settings",
                                    attributes = UserSetting.Attributes(
                                        scrobbleThreshold = 90,
                                        discordRichPresenceEnabled = true,
                                        discordPresenceImage = DiscordPresenceImage.kurozora,
                                        discordActivityName = DiscordActivityName.kurozora,
                                        ratingStyle = RatingStyle.standard,
                                    )
                                )
                            )
                        )
                    )
                )
            }
        }

        val store = InMemoryKeyValueStore()
        // Pre-populate recent searches in KeyValueStore
        store.putString(
            SearchViewModel.RECENT_SEARCHES_KEY,
            json.encodeToString(listOf("One Piece", "Frieren", "Dandadan")),
        )

        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)
        accountManager.addAccount(AccountUser(id = "101", token = "tok-101", username = "Luffy", userJson = ""))
        accountManager.addAccount(AccountUser(id = "102", token = "tok-102", username = "Zoro", userJson = ""))

        val offlineQueue = OfflineActionQueue(accountManager)
        offlineQueue.enqueue(QueuedAction.FavoriteToggle(kind = "shows", itemId = "1"))
        offlineQueue.enqueue(QueuedAction.ReminderToggle(kind = "shows", itemId = "2"))

        val logSink = SanitizingMemoryBufferSink(capacity = 50, minLogLevel = LogLevel.INFO)
        logSink.log(
            LogPacket(
                timestamp = Clock.System.now(),
                level = LogLevel.INFO,
                tag = "[HTTP]",
                message = "Authorization: Bearer supersecretbearertoken1234567890 api_key=\"secretapikey987654321\"",
            )
        )

        val vm = SettingsViewModel(
            kurozoraKit = kit,
            accountManager = accountManager,
            settingsManager = settingsManager,
            keyValueStore = store,
            offlineActionQueue = offlineQueue,
            memoryBufferSink = logSink,
        )

        // Initial local counts hydrated cleanly
        assertEquals(3, vm.state.value.recentSearchCount)
        assertEquals(2, vm.state.value.pendingOfflineActionsCount)
        assertEquals(2, vm.state.value.savedAccounts.size)
        assertEquals("102", vm.state.value.activeAccountId)
        assertEquals(1, vm.state.value.debugLogCount)

        // Fetch public API info
        vm.fetchAppInfo()
        awaitUntil { vm.state.value.appApiVersion == "1.4.2" }
        assertEquals("1.4.2", vm.state.value.appApiVersion)

        // Export reminders calendar (.ics) -> success path
        val exportedBytes = AtomicReference<ByteArray?>(null)
        vm.exportRemindersCalendarViaKit { bytes -> exportedBytes.set(bytes) }
        awaitUntil { !vm.state.value.isExportingReminders && exportedBytes.get() != null }
        assertEquals(1, remindersCalls.get())
        assertTrue(exportedBytes.get()!!.decodeToString().contains("BEGIN:VCALENDAR"))
        assertFalse(vm.state.value.statusBannerIsError)

        // Export reminders calendar (.ics) -> honest Result.Error surfacing
        failReminders.set(true)
        vm.exportRemindersCalendarViaKit()
        awaitUntil { !vm.state.value.isExportingReminders && vm.state.value.statusBannerIsError }
        assertEquals(2, remindersCalls.get())
        assertTrue(vm.state.value.statusBannerIsError)

        // Clear search history
        vm.clearSearchHistory()
        assertEquals(0, vm.state.value.recentSearchCount)
        assertNull(store.getStringOrNull(SearchViewModel.RECENT_SEARCHES_KEY))

        // Clear offline queue
        vm.clearOfflineQueue()
        assertEquals(0, vm.state.value.pendingOfflineActionsCount)
        assertTrue(offlineQueue.load().isEmpty())

        // SDK Log level + sanitized log text (no secret leakage!) + clear
        vm.setSdkLogLevel(LogLevel.DEBUG)
        assertEquals(LogLevel.DEBUG, vm.state.value.sdkLogLevel)
        assertEquals(LogLevel.DEBUG, logSink.getMinLogLevel())

        val logsText = vm.getSanitizedDebugLogsText()
        assertTrue(logsText.contains("[HTTP]"))
        assertFalse("Bearer token must be redacted", logsText.contains("supersecretbearertoken1234567890"))
        assertFalse("API key must be redacted", logsText.contains("secretapikey987654321"))

        vm.clearDebugLogs()
        assertEquals(0, vm.state.value.debugLogCount)
        assertTrue(vm.getSanitizedDebugLogsText().contains("No sanitized SDK debug logs"))

        // Scrobble threshold & Discord Rich Presence persistence + API sync
        vm.updateScrobbleAndDiscordSettings(threshold = 90, discordEnabled = true)
        awaitUntil { updateSettingsCalls.get() == 1 && !vm.state.value.isSavingPreferences }
        assertEquals(90, vm.state.value.scrobbleThreshold)
        assertTrue(vm.state.value.discordRichPresenceEnabled)
        assertEquals(90, settingsManager.getScrobbleThreshold())
        assertTrue(settingsManager.isDiscordRichPresenceEnabled())

        // Multi-account switch & remove
        val switchedId = AtomicReference<String?>(null)
        vm.switchSavedAccount("101") { acc, _ -> switchedId.set(acc?.id) }
        awaitUntil { !vm.state.value.isLoading }
        assertEquals("101", switchedId.get())
        assertEquals("101", vm.state.value.activeAccountId)
        assertEquals("101", accountManager.activeAccount.value?.id)

        vm.removeSavedAccount("102")
        assertEquals(1, vm.state.value.savedAccounts.size)
        assertEquals("101", vm.state.value.savedAccounts.first().id)
    }

    // -------------------------------------------------------------------------
    // 4. Zero "demo mode" Stubs Remain Anywhere in app/src/main/java/
    // -------------------------------------------------------------------------

    @Test
    fun mainSourceTree_containsZeroDemoModeStubs() {
        val srcRoot = File("src/main/java").takeIf { it.exists() }
            ?: File("app/src/main/java")
        assertTrue("Expected production source directory at ${srcRoot.absolutePath}", srcRoot.exists())

        val violations = mutableListOf<String>()
        srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.readText().contains("demo mode", ignoreCase = true)) {
                    violations += file.path
                }
            }

        assertEquals("Found disallowed 'demo mode' stubs in: $violations", emptyList<String>(), violations)
    }
}
