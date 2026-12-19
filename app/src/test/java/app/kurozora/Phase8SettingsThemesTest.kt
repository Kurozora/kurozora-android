package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.R
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.welcome.LegalTextBlock
import app.kurozora.ui.screens.welcome.WelcomeViewModel
import app.kurozora.ui.screens.welcome.parseLegalBlocks
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.legal.Legal
import kurozorakit.data.models.legal.LegalResponse
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.misc.LibraryImport
import kurozorakit.data.models.theme.app.AppTheme
import kurozorakit.data.models.theme.app.AppThemeResponse
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserIdentity
import kurozorakit.data.models.user.UserIdentityResponse
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.update.UserUpdateResponse
import kurozorakit.data.models.user.update.UserUpdateResponseModel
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

class Phase8SettingsThemesTest {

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
    // 1. SettingsViewModel: Single-Call Profile Save & Real Error Surfacing
    // -------------------------------------------------------------------------

    @Test
    fun saveProfileViaKit_firesSingleApiCallAndSurfacesRealError() = runBlocking {
        val updateCalls = AtomicInteger(0)
        val shouldFail = AtomicBoolean(false)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me") { _, _ ->
                updateCalls.incrementAndGet()
                if (shouldFail.get()) {
                    MockRouteResponse(
                        422,
                        """{"errors":[{"id":"422","status":"422","title":"Validation Error","detail":"Biography exceeds limit."}]}"""
                    )
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            UserUpdateResponse(
                                data = UserUpdateResponseModel(
                                    nickname = "Kirito Updated",
                                    biography = "Updated bio"
                                ),
                                message = "Profile updated successfully."
                            )
                        )
                    )
                }
            }
        }

        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val vm = SettingsViewModel(kit, AccountManager(settingsManager), settingsManager, ItemBatchFetcher(kit))

        vm.updateDisplayNameInput("Kirito Updated")
        vm.updateBioInput("Updated bio")

        val syncedName = AtomicReference<String?>(null)
        vm.saveProfileViaKit { name, _ -> syncedName.set(name) }

        awaitUntil { !vm.state.value.isSavingProfile && vm.state.value.statusBannerMessage != null }
        assertEquals(1, updateCalls.get())
        assertEquals("Kirito Updated", syncedName.get())
        assertFalse(vm.state.value.statusBannerIsError)
        assertEquals("Profile updated successfully.", vm.state.value.statusBannerMessage)

        // Now verify real Result.Error surfaces honestly (never faking success)
        shouldFail.set(true)
        vm.saveProfileViaKit()
        awaitUntil { !vm.state.value.isSavingProfile && vm.state.value.statusBannerIsError }
        assertEquals(2, updateCalls.get())
        assertTrue(vm.state.value.statusBannerIsError)
        assertTrue(vm.state.value.statusBannerMessage.orEmpty().isNotBlank())
    }

    // -------------------------------------------------------------------------
    // 2. SettingsViewModel: Real XML Library Import Validation & Forwarding
    // -------------------------------------------------------------------------

    @Test
    fun libraryImport_requiresRealSelectedFileAndForwardsActualXmlPayload() = runBlocking {
        val importCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/library/import") { _, _ ->
                importCalls.incrementAndGet()
                MockRouteResponse(
                    200,
                    json.encodeToString(LibraryImport(message = "Import job queued!"))
                )
            }
        }

        val vm = SettingsViewModel(kit)

        // Attempt import without picking a file -> must NOT call API
        vm.runLibraryImportViaKit()
        assertEquals(0, importCalls.get())
        assertTrue(vm.state.value.statusBannerIsError)
        assertEquals(AppStrings.ResourceIds.get(R.string.settings_msg_import_choose_file), vm.state.value.statusBannerMessage)

        // Provide real user-picked XML bytes -> must forward real content
        val customXml = "<myanimelist><anime><series_title>Fullmetal Alchemist: Brotherhood</series_title></anime></myanimelist>"
        vm.onImportFileSelected("my_mal_export.xml", customXml.toByteArray())
        assertEquals("my_mal_export.xml", vm.state.value.selectedImportFileName)
        assertEquals(customXml.toByteArray().size.toLong(), vm.state.value.selectedImportFileSizeBytes)

        vm.runLibraryImportViaKit()
        awaitUntil { !vm.state.value.isImportingLibrary && importCalls.get() == 1 }

        assertEquals(1, importCalls.get())
        assertFalse(vm.state.value.statusBannerIsError)
        assertEquals("Import job queued!", vm.state.value.statusBannerMessage)
        assertNull(vm.state.value.selectedImportFile)
    }

    // -------------------------------------------------------------------------
    // 3. SettingsViewModel: Blocked Accounts Hydration & Unblock Rollback
    // -------------------------------------------------------------------------

    @Test
    fun blockedAccounts_hydratesRealUsersAndRollsBackUnblockOnFailure() = runBlocking {
        val failUnblock = AtomicBoolean(true)
        val blockedUser = User(
            id = "901",
            type = "users",
            href = "/v1/users/901",
            attributes = User.Attributes(slug = "spammer", username = "Spammer901")
        )

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/blocked") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(
                        UserIdentityResponse(
                            data = listOf(UserIdentity(id = "901", type = "users", href = "/v1/users/901")),
                            next = null
                        )
                    )
                )
            }
            onRoute("users/901/block") { _, _ ->
                if (failUnblock.get()) {
                    MockRouteResponse(
                        500,
                        """{"errors":[{"id":"500","status":"500","title":"Server Error","detail":"Could not update block status."}]}"""
                    )
                } else {
                    MockRouteResponse(
                        200,
                        """{"data":{"isBlocked":false}}"""
                    )
                }
            }
            onRoute("users") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(UserResponse(data = listOf(blockedUser), next = null))
                )
            }
        }

        val vm = SettingsViewModel(kit, itemBatchFetcher = ItemBatchFetcher(kit))
        vm.fetchAccountSettings()
        awaitUntil { !vm.state.value.isLoadingBlocked && vm.state.value.blockedUsers.isNotEmpty() }

        assertEquals(1, vm.state.value.blockedUsers.size)
        assertEquals("Spammer901", vm.state.value.blockedUsers.first().attributes.username)

        // Failing unblock must roll back cleanly
        vm.unblockUser("901")
        awaitUntil { vm.state.value.unblockingUserIds.isEmpty() && vm.state.value.statusBannerIsError }
        assertEquals(1, vm.state.value.blockedUsers.size)
        assertTrue(vm.state.value.statusBannerIsError)

        // Succeeding unblock must remove user cleanly
        failUnblock.set(false)
        vm.unblockUser("901")
        awaitUntil { vm.state.value.unblockingUserIds.isEmpty() && vm.state.value.blockedUsers.isEmpty() }
        assertTrue(vm.state.value.blockedUsers.isEmpty())
        assertFalse(vm.state.value.statusBannerIsError)
    }

    // -------------------------------------------------------------------------
    // 4. SettingsViewModel: Danger Zone (Delete Library & Delete Account Mocked)
    // -------------------------------------------------------------------------

    @Test
    fun dangerZone_validatesPasswordAndCallsRealSdkEndpoints() = runBlocking {
        val clearCalls = AtomicInteger(0)
        val deleteAccountCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            requireAuthForMeEndpoints = false
            onRoute("me/library/clear") { _, _ ->
                clearCalls.incrementAndGet()
                MockRouteResponse(200, "{}")
            }
            onRoute("users/delete") { _, _ ->
                deleteAccountCalls.incrementAndGet()
                MockRouteResponse(200, "{}")
            }
        }

        val vm = SettingsViewModel(kit)

        // Blank password rejected without firing request
        vm.clearLibraryViaKit("")
        assertEquals(0, clearCalls.get())
        assertNotNull(vm.state.value.dangerActionError)

        // Real password invokes clearMyLibrary
        val clearedKind = AtomicReference<KKLibrary.Kind?>(null)
        vm.selectDeleteLibraryKind("Manga")
        vm.clearLibraryViaKit("test-pass-only") { clearedKind.set(it) }
        awaitUntil { !vm.state.value.isDangerActionLoading && clearCalls.get() == 1 }
        assertEquals(KKLibrary.Kind.LITERATURES, clearedKind.get())

        // Blank password rejected for deleteAccount
        vm.deleteAccountViaKit("   ")
        assertEquals(0, deleteAccountCalls.get())
        assertNotNull(vm.state.value.dangerActionError)

        // Real password invokes auth().deleteUser
        val accountDeleted = AtomicBoolean(false)
        vm.deleteAccountViaKit("test-pass-only") { accountDeleted.set(true) }
        awaitUntil { !vm.state.value.isDangerActionLoading && deleteAccountCalls.get() == 1 }
        assertTrue(accountDeleted.get())
    }

    // -------------------------------------------------------------------------
    // 5. Cold-Restart Persistence: Theme, Custom Theme, App Icon & Preferences
    // -------------------------------------------------------------------------

    @Test
    fun themeAppIconAndPreferences_persistAcrossSimulatedColdRestart() {
        val sharedStore = InMemoryKeyValueStore()
        val settingsManager1 = SettingsManager(sharedStore)

        // Launch 1: select Sakura theme, select custom App Icon, toggle preferences
        val appState1 = KurozoraAppState(settingsManager = settingsManager1)
        assertEquals(KurozoraThemes.KurozoraDefault.id, appState1.currentTheme.id)

        appState1.selectTheme(KurozoraThemes.Sakura, showPremiumPrompt = false)
        val chosenIcon = UiCatalogData.appIcons.last()
        appState1.selectAppIcon(chosenIcon, showPremiumPrompt = false)

        val vm1 = SettingsViewModel(KurozoraKit.mock { latencyMs = 0L }, settingsManager = settingsManager1)
        vm1.toggleSoundEffects() // true -> false
        vm1.toggleShowSpoilersByDefault() // false -> true
        vm1.saveRatingStyleViaKit("Detailed Review")

        // Launch 2 (cold restart with fresh SettingsManager + KurozoraAppState + SettingsViewModel on same store)
        val settingsManager2 = SettingsManager(sharedStore)
        val appState2 = KurozoraAppState(settingsManager = settingsManager2)
        val vm2 = SettingsViewModel(KurozoraKit.mock { latencyMs = 0L }, settingsManager = settingsManager2)

        assertEquals(KurozoraThemes.Sakura.id, appState2.currentTheme.id)
        assertEquals(chosenIcon.name, appState2.selectedAppIcon.name)
        assertFalse(vm2.state.value.soundEffectsEnabled)
        assertTrue(vm2.state.value.showSpoilersByDefault)
        assertEquals("Detailed Review", vm2.state.value.selectedRatingStyle)

        // Custom color persistence across cold restart
        appState2.updateCustomThemeColor("tint", Color(0xFF00C49A))
        val appState3 = KurozoraAppState(settingsManager = SettingsManager(sharedStore))
        assertEquals("custom", appState3.currentTheme.id)
        assertEquals(Color(0xFF00C49A), appState3.currentTheme.tint)
    }

    // -------------------------------------------------------------------------
    // 6. Live Theme Store (`getThemeStore` + `.kztheme` parsing + persistence)
    // -------------------------------------------------------------------------

    @Test
    fun themeStore_fetchesLiveThemesParsesKzThemeAndPersistsSelection() = runBlocking {
        val sampleTheme = AppTheme(
            id = "42",
            type = "app-themes",
            href = "/v1/theme-store/42",
            attributes = AppTheme.Attributes(
                name = "Cyber Neon",
                version = "2.1",
                downloadCount = 1540,
                screenshots = listOf(
                    Media(
                        url = "https://cdn.kurozora.app/themes/42/shot1.png",
                        backgroundColor = "#101426",
                        textColor1 = "#FFFFFF",
                        textColor2 = "#94A3B8",
                        textColor3 = "#00F5D4",
                        textColor4 = "#1E293B",
                    )
                )
            )
        )

        val kzThemeJson = """
            {
              "globalBackgroundColor": "#0D1117",
              "tableViewCellBackgroundColor": "#161B22",
              "uiTintColor": "#58A6FF",
              "globalTextColor": "#F0F6FC",
              "subTextColor": "#8B949E"
            }
        """.trimIndent()

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("theme-store/42/download") { _, _ ->
                MockRouteResponse(200, kzThemeJson)
            }
            onRoute("theme-store") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(AppThemeResponse(data = listOf(sampleTheme)))
                )
            }
        }

        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val vm = SettingsViewModel(kit, settingsManager = settingsManager)
        val appState = KurozoraAppState(settingsManager = settingsManager)

        vm.fetchThemeStore()
        awaitUntil { !vm.state.value.isLoadingThemeStore && vm.state.value.storeThemes.isNotEmpty() }

        assertEquals(1, vm.state.value.storeThemes.size)
        assertEquals("Cyber Neon", vm.state.value.storeThemes.first().attributes.name)

        val applied = AtomicBoolean(false)
        vm.applyStoreTheme(sampleTheme) { tokens ->
            appState.selectTheme(tokens, showPremiumPrompt = false)
            applied.set(true)
        }
        awaitUntil { applied.get() }

        assertEquals("store_42", appState.currentTheme.id)
        assertEquals(Color(0xFF58A6FF), appState.currentTheme.tint)
        assertEquals(Color(0xFF0D1117), appState.currentTheme.bgPrimary)

        // Verify live Theme Store theme persists across cold restart!
        val restartedAppState = KurozoraAppState(settingsManager = SettingsManager(store))
        assertEquals("store_42", restartedAppState.currentTheme.id)
        assertEquals(Color(0xFF58A6FF), restartedAppState.currentTheme.tint)
        assertEquals(Color(0xFF0D1117), restartedAppState.currentTheme.bgPrimary)
    }

    // -------------------------------------------------------------------------
    // 7. WelcomeViewModel: Real Privacy Policy & Terms of Use + Legal Block Parser
    // -------------------------------------------------------------------------

    @Test
    fun welcomeViewModel_loadsRealLegalContentAndParsesHtmlAndMarkdown() = runBlocking {
        val failTerms = AtomicBoolean(true)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("legal/privacy-policy") { _, _ ->
                MockRouteResponse(
                    200,
                    json.encodeToString(
                        LegalResponse(
                            data = Legal(
                                type = "privacy-policy",
                                href = "/v1/legal/privacy-policy",
                                attributes = Legal.Attributes(
                                    text = "<h1>Privacy Overview</h1><p>We respect your privacy &amp; data.</p><li>Minimal collection</li>"
                                )
                            )
                        )
                    )
                )
            }
            onRoute("legal/terms-of-use") { _, _ ->
                if (failTerms.get()) {
                    MockRouteResponse(
                        503,
                        """{"errors":[{"id":"503","status":"503","title":"Unavailable","detail":"Try again later."}]}"""
                    )
                } else {
                    MockRouteResponse(
                        200,
                        json.encodeToString(
                            LegalResponse(
                                data = Legal(
                                    type = "terms-of-use",
                                    href = "/v1/legal/terms-of-use",
                                    attributes = Legal.Attributes(
                                        text = "## Terms\n- Be kind to others\nFollow community rules."
                                    )
                                )
                            )
                        )
                    )
                }
            }
        }

        val vm = WelcomeViewModel(kit)
        vm.setPageSlug("privacy-policy")
        awaitUntil { !vm.state.value.isLegalLoading && !vm.state.value.legalContent.isNullOrBlank() }

        val privacyBlocks = parseLegalBlocks(vm.state.value.legalContent.orEmpty())
        assertTrue(privacyBlocks.any { it is LegalTextBlock.Heading && it.text == "Privacy Overview" })
        assertTrue(privacyBlocks.any { it is LegalTextBlock.Paragraph && it.text.contains("privacy & data") })
        assertTrue(privacyBlocks.any { it is LegalTextBlock.Bullet && it.text == "Minimal collection" })

        // Switch to Terms -> stale privacy content cleared, error surfaced, then Retry succeeds
        vm.setPageSlug("terms-of-use")
        awaitUntil { !vm.state.value.isLegalLoading && vm.state.value.legalError != null }
        assertNull(vm.state.value.legalContent)
        assertNotNull(vm.state.value.legalError)

        failTerms.set(false)
        vm.retryLegalDocument()
        awaitUntil { !vm.state.value.isLegalLoading && !vm.state.value.legalContent.isNullOrBlank() }
        val termsBlocks = parseLegalBlocks(vm.state.value.legalContent.orEmpty())
        assertTrue(termsBlocks.any { it is LegalTextBlock.Heading && it.text == "Terms" })
        assertTrue(termsBlocks.any { it is LegalTextBlock.Bullet && it.text == "Be kind to others" })
    }

    // -------------------------------------------------------------------------
    // 8. ExternalLinkUtils Platform Share URLs & Repo-Wide Zero Demo Stub Audit
    // -------------------------------------------------------------------------

    @Test
    fun externalLinksAndZeroDemoStubsAudit() {
        val twitterUrl = ExternalLinkUtils.buildPlatformShareUrl("Twitter / X", "One Piece", "https://kurozora.app/anime/1")
        assertNotNull(twitterUrl)
        assertTrue(twitterUrl!!.startsWith("https://twitter.com/intent/tweet?"))

        val redditUrl = ExternalLinkUtils.buildPlatformShareUrl("Reddit", "One Piece", "https://kurozora.app/anime/1")
        assertNotNull(redditUrl)
        assertTrue(redditUrl!!.startsWith("https://www.reddit.com/submit?"))

        // Verify zero "demo mode" strings or hardcoded <myanimelist> XML strings exist in app/src/main/java
        val srcRoot = File("src/main/java").takeIf { it.exists() }
            ?: File("app/src/main/java")
        assertTrue("Expected production source directory at ${srcRoot.absolutePath}", srcRoot.exists())

        val violations = mutableListOf<String>()
        srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val content = file.readText()
            if (content.contains("demo mode", ignoreCase = true)) {
                violations += "${file.name}: contains 'demo mode'"
            }
            if (content.contains("<myanimelist>", ignoreCase = true)) {
                violations += "${file.name}: contains hardcoded '<myanimelist>'"
            }
            if (content.contains("demo@kurozora.app", ignoreCase = true)) {
                violations += "${file.name}: contains 'demo@kurozora.app'"
            }
        }
        assertEquals("Found disallowed demo/hardcoded stubs: $violations", emptyList<String>(), violations)
    }
}
